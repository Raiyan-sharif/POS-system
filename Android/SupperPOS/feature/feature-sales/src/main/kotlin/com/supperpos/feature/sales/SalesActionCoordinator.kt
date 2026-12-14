package com.supperpos.feature.sales

import com.supperpos.core.common.AppResult
import com.supperpos.core.common.Money
import com.supperpos.core.common.TimeProvider
import com.supperpos.core.common.UuidV7
import com.supperpos.core.data.auth.VerifyManagerOverrideUseCase
import com.supperpos.core.data.repository.AuditLogRepository
import com.supperpos.core.data.repository.CustomerRepository
import com.supperpos.core.data.repository.SalesRepository
import com.supperpos.core.data.repository.ShiftRepository
import com.supperpos.core.data.sales.CompleteSaleRequest
import com.supperpos.core.data.sales.CompleteSaleUseCase
import com.supperpos.core.data.sales.ProcessReturnRequest
import com.supperpos.core.data.sales.ProcessReturnUseCase
import com.supperpos.core.data.sales.SaleCartLineSpec
import com.supperpos.core.data.sales.VoidSaleUseCase
import com.supperpos.core.model.AuditLog
import com.supperpos.core.model.Customer
import com.supperpos.core.model.HeldCart
import com.supperpos.core.model.Product
import com.supperpos.core.model.SaleDetails
import com.supperpos.core.model.TaxRate
import com.supperpos.core.model.usecase.PaymentLineInput
import com.supperpos.core.model.usecase.WeightedBarcodeMode
import com.supperpos.core.model.usecase.WeightedBarcodeParser
import java.math.BigDecimal
import java.math.RoundingMode
import javax.inject.Inject

class SalesActionCoordinator @Inject constructor(
    private val completeSaleUseCase: CompleteSaleUseCase,
    private val processReturnUseCase: ProcessReturnUseCase,
    private val voidSaleUseCase: VoidSaleUseCase,
    private val customerRepository: CustomerRepository,
    private val shiftRepository: ShiftRepository,
    private val salesRepository: SalesRepository,
    private val auditLogRepository: AuditLogRepository,
    private val verifyManagerOverrideUseCase: VerifyManagerOverrideUseCase,
    private val timeProvider: TimeProvider,
    val printing: SalesPrintingCoordinator
) {

    suspend fun verifyManagerOverride(state: SalesUiState, pending: PendingSalesOverride, pin: String) =
        verifyManagerOverrideUseCase(
            businessId = state.businessId,
            branchId = state.branchId,
            deviceId = state.deviceId,
            actorUserId = state.currentUserId,
            requiredPermission = pending.permission,
            approverPin = pin,
            entityType = "sales",
            entityId = pending.entityId,
            reason = pending.reason
        )

    fun buildUpdatedCartLines(state: SalesUiState, event: SalesUiEvent.UpdateCartLine): LineUpdatePrep? {
        val existing = state.cartLines.firstOrNull { it.key == event.key }
        val qty = event.quantityText.trim().toDoubleOrNull()?.takeIf { it > 0.0 }
        val newPrice = Money.parseMajorOrNull(event.unitPriceText)?.takeIf { it.minorUnits >= 0L }
        return if (existing != null && qty != null && newPrice != null) {
            val updatedLineDiscount = SalesCartLogic.parseDiscountInput(event.discountType, event.discountText)
            val previewLines = state.cartLines.map { line ->
                if (line.key == event.key) {
                    line.copy(
                        quantity = qty,
                        unitPrice = newPrice,
                        discountType = event.discountType,
                        discountValue = updatedLineDiscount.value,
                        note = event.note
                    )
                } else {
                    line
                }
            }
            LineUpdatePrep(
                productId = existing.productId,
                priceOverridden = newPrice != existing.baseUnitPrice,
                previewLines = previewLines
            )
        } else {
            null
        }
    }

    suspend fun lookupBarcode(
        branchId: String,
        rawCode: String,
        allProducts: List<Product>,
        findDirect: suspend (String, String) -> Product?
    ): BarcodeLookupOutcome {
        val code = rawCode.trim()
        val direct = findDirect(branchId, code)
        if (direct != null) {
            return BarcodeLookupOutcome.Matched(product = direct, qty = 1.0, overridePrice = null)
        }
        val weighted = WeightedBarcodeParser.parse(code)
        val matched = weighted?.let { parsed ->
            allProducts.firstOrNull { p ->
                p.sku.equals(parsed.itemCode, ignoreCase = true) ||
                    p.primaryBarcode.endsWith(parsed.itemCode)
            }
        }
        return if (weighted != null && matched != null) {
            val qty = when (weighted.mode) {
                WeightedBarcodeMode.WEIGHT_GRAMS -> weighted.weightKg?.toDouble() ?: 1.0
                WeightedBarcodeMode.PRICE_MINOR_UNITS -> {
                    val unitMinor = matched.sellingPrice.minorUnits.coerceAtLeast(1L)
                    val embedded = weighted.embeddedPrice?.minorUnits ?: unitMinor
                    BigDecimal.valueOf(embedded)
                        .divide(BigDecimal.valueOf(unitMinor), 3, RoundingMode.HALF_UP)
                        .toDouble()
                        .coerceAtLeast(0.001)
                }
            }
            BarcodeLookupOutcome.Matched(product = matched, qty = qty, overridePrice = null)
        } else {
            BarcodeLookupOutcome.NotFound(code)
        }
    }

    suspend fun completeSale(state: SalesUiState, payments: List<PaymentLineInput>): AppResult<SaleDetails> {
        val shiftId = state.activeShift?.id.orEmpty()
        val res = completeSaleUseCase(
            CompleteSaleRequest(
                businessId = state.businessId,
                branchId = state.branchId,
                branchCode = state.branchCode,
                deviceId = state.deviceId,
                deviceCode = state.deviceCode,
                userId = state.currentUserId,
                shiftId = shiftId,
                customer = state.attachedCustomer,
                items = state.cartLines.map { line ->
                    SaleCartLineSpec(
                        key = line.key,
                        productId = line.productId,
                        variantId = line.variantId,
                        productName = line.name,
                        quantity = line.quantity,
                        unitPrice = line.unitPrice,
                        costPrice = line.costPrice,
                        discountType = line.discountType,
                        discountValue = line.discountValue,
                        taxRateBasisPoints = line.taxRateBasisPoints,
                        trackStock = line.trackStock,
                        trackBatchExpiry = line.trackBatchExpiry,
                        note = line.note
                    )
                },
                cartDiscount = SalesCartLogic.parseDiscountInput(state.cartDiscountType, state.cartDiscountText),
                couponDiscount = SalesCartLogic.toCalculationRequest(state).couponDiscount,
                taxMode = state.taxMode,
                serviceChargeFixed = Money.parseMajorOrNull(state.serviceChargeText) ?: Money.ZERO,
                roundingMode = state.roundingOption,
                payments = payments,
                allowPartialAsDue = state.allowPartialAsDue,
                note = state.saleNote,
                resumedHeldCartId = state.resumedHeldCartId
            )
        )
        return when (res) {
            is AppResult.Error -> res
            is AppResult.Success -> {
                printing.schedulePostSaleSync()
                val details = salesRepository.getSaleDetails(res.data.id)
                if (details != null) AppResult.Success(details) else AppResult.Error("Saved sale lookup failed")
            }
        }
    }

    suspend fun quickCreateCustomer(state: SalesUiState, name: String, phone: String, creditLimit: Money): Customer {
        val now = timeProvider.nowMillis()
        val customer = Customer(
            id = UuidV7.generate(now),
            businessId = state.businessId,
            branchId = state.branchId,
            name = name.trim(),
            phone = phone.trim(),
            creditLimit = creditLimit,
            createdAt = now,
            updatedAt = now
        )
        customerRepository.saveCustomer(customer, state.deviceId, state.currentUserId)
        return customer
    }

    suspend fun holdCart(state: SalesUiState, label: String, note: String) {
        val now = timeProvider.nowMillis()
        val id = UuidV7.generate(now)
        val cart = HeldCart(
            id = id,
            businessId = state.businessId,
            branchId = state.branchId,
            customerId = state.attachedCustomer?.id,
            label = label.trim().ifEmpty { "Cart ${state.heldCarts.size + 1}" },
            note = note.trim(),
            items = SalesCartLogic.toHeldCartItems(state.cartLines, id),
            createdAt = now,
            updatedAt = now
        )
        salesRepository.saveHeldCart(cart)
        salesRepository.clearActiveCartSnapshot(state.branchId)
    }

    suspend fun resumeHeldCart(cart: HeldCart, products: List<Product>, taxRates: List<TaxRate>): List<SalesCartLine> {
        val prodById = products.associateBy { it.id }
        return cart.items.mapNotNull { item ->
            val p = prodById[item.productId] ?: return@mapNotNull null
            val taxBps = taxRates.firstOrNull { it.id == p.taxRateId }?.rateBasisPoints ?: 0
            SalesCartLine(
                key = p.id,
                productId = p.id,
                variantId = item.variantId,
                name = p.nameEn,
                quantity = item.quantity,
                allowDecimal = false,
                baseUnitPrice = p.sellingPrice,
                unitPrice = item.overridePrice ?: p.sellingPrice,
                costPrice = p.costPrice,
                discountValue = item.discount.minorUnits,
                taxRateBasisPoints = taxBps,
                trackStock = p.trackStock,
                trackBatchExpiry = p.trackBatchExpiry,
                note = item.note
            )
        }
    }

    suspend fun processReturn(
        state: SalesUiState,
        saleId: String,
        event: SalesUiEvent.SubmitReturn,
        approverId: String?
    ) = processReturnUseCase(
        ProcessReturnRequest(
            saleId = saleId,
            lines = event.lines,
            refundMethod = event.refundMethod,
            reason = event.reason,
            deviceId = state.deviceId,
            userId = state.currentUserId,
            approvedByUserId = approverId
        )
    )

    suspend fun voidSale(state: SalesUiState, saleId: String, reason: String, approverId: String?) = voidSaleUseCase(
        saleId = saleId,
        reason = reason,
        deviceId = state.deviceId,
        userId = state.currentUserId,
        approvedByUserId = approverId
    )

    suspend fun openShift(state: SalesUiState, openingCash: Money, note: String) = shiftRepository.openShift(
        businessId = state.businessId,
        branchId = state.branchId,
        userId = state.currentUserId,
        deviceId = state.deviceId,
        openingCash = openingCash,
        note = note
    )

    suspend fun closeShift(state: SalesUiState, shiftId: String, countedCash: Money, note: String) =
        shiftRepository.closeShift(shiftId, countedCash, note, state.deviceId, state.currentUserId)

    suspend fun recordCashMovement(
        state: SalesUiState,
        shiftId: String,
        event: SalesUiEvent.SubmitCashMovement,
        amount: Money,
        approverId: String?
    ) {
        shiftRepository.recordCashMovement(
            businessId = state.businessId,
            branchId = state.branchId,
            shiftId = shiftId,
            isCashIn = event.isCashIn,
            amount = amount,
            reason = event.reason,
            deviceId = state.deviceId,
            userId = state.currentUserId
        )
        auditLogRepository.record(
            AuditLog(
                id = UuidV7.generate(timeProvider.nowMillis()),
                businessId = state.businessId,
                branchId = state.branchId,
                userId = state.currentUserId,
                deviceId = state.deviceId,
                action = if (event.isCashIn) "CASH_IN" else "CASH_OUT",
                entityType = "cashMovements",
                entityId = shiftId,
                approvedByUserId = approverId,
                createdAt = timeProvider.nowMillis()
            )
        )
    }

    fun reduceSimpleUiEvent(cur: SalesUiState, event: SalesUiEvent): SalesUiState? = when (event) {
        is SalesUiEvent.SelectTab -> cur.copy(selectedTab = event.tab)
        is SalesUiEvent.SearchQueryChanged -> cur.copy(
            searchQuery = event.query,
            filteredProducts = SalesCartLogic.filterProducts(cur.allProducts, event.query, cur.selectedCategoryId)
        )
        is SalesUiEvent.SelectCategory -> cur.copy(
            selectedCategoryId = event.categoryId,
            filteredProducts = SalesCartLogic.filterProducts(cur.allProducts, cur.searchQuery, event.categoryId)
        )
        is SalesUiEvent.OpenEditCartLine -> cur.copy(editingCartLineKey = event.key)
        is SalesUiEvent.SetMobileCartSheet -> cur.copy(showMobileCartSheet = event.visible)
        is SalesUiEvent.SetScannerVisible -> cur.copy(showScannerSheet = event.visible)
        is SalesUiEvent.DismissUnknownBarcode -> cur.copy(unknownBarcodePrompt = null)
        is SalesUiEvent.SetCustomerPickerVisible -> cur.copy(showCustomerPicker = event.visible)
        is SalesUiEvent.SetHoldCartVisible -> cur.copy(showHoldCartDialog = event.visible)
        is SalesUiEvent.DismissPaymentDialog -> cur.copy(showPaymentDialog = false)
        is SalesUiEvent.SetPaymentLines -> cur.copy(paymentLines = event.lines)
        else -> reduceSecondaryDialogEvent(cur, event)
    }

    private fun reduceSecondaryDialogEvent(cur: SalesUiState, event: SalesUiEvent): SalesUiState? = when (event) {
        is SalesUiEvent.TogglePartialDue -> cur.copy(allowPartialAsDue = event.allow)
        is SalesUiEvent.UpdateSaleNote -> cur.copy(saleNote = event.note)
        is SalesUiEvent.DismissCompletedReceipt -> cur.copy(lastCompletedSale = null)
        is SalesUiEvent.DismissSaleDetails -> cur.copy(
            selectedSaleDetails = null,
            showReturnDialog = false,
            showVoidDialog = false
        )
        is SalesUiEvent.SetReturnDialogVisible -> cur.copy(showReturnDialog = event.visible)
        is SalesUiEvent.SetVoidDialogVisible -> cur.copy(showVoidDialog = event.visible)
        is SalesUiEvent.SetOpenShiftVisible -> cur.copy(showOpenShiftDialog = event.visible)
        is SalesUiEvent.SetCloseShiftVisible -> cur.copy(showCloseShiftDialog = event.visible)
        is SalesUiEvent.SetCashMovementVisible -> cur.copy(showCashMovementDialog = event.visible)
        is SalesUiEvent.DismissManagerOverride -> cur.copy(pendingOverride = null)
        is SalesUiEvent.ConsumePendingPdfDispatch -> cur.copy(pendingPdfDispatch = null)
        is SalesUiEvent.ClearMessages -> cur.copy(snackbarMessage = null, errorMessage = null)
        else -> null
    }
}

sealed interface BarcodeLookupOutcome {
    data class Matched(val product: Product, val qty: Double, val overridePrice: Money?) : BarcodeLookupOutcome
    data class NotFound(val barcode: String) : BarcodeLookupOutcome
}

data class LineUpdatePrep(val productId: String, val priceOverridden: Boolean, val previewLines: List<SalesCartLine>)
