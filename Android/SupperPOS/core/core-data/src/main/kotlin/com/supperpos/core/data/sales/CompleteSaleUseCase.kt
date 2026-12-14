package com.supperpos.core.data.sales

import com.supperpos.core.common.AppResult
import com.supperpos.core.common.Money
import com.supperpos.core.common.TimeProvider
import com.supperpos.core.common.UuidV7
import com.supperpos.core.data.TransactionRunner
import com.supperpos.core.data.mapper.toDomain
import com.supperpos.core.data.repository.OutboxPayloadHelper
import com.supperpos.core.data.repository.SalesRepository
import com.supperpos.core.database.dao.CustomerDao
import com.supperpos.core.database.dao.OutboxDao
import com.supperpos.core.database.dao.SalesDao
import com.supperpos.core.database.dao.StockLedgerDao
import com.supperpos.core.database.entity.BatchEntity
import com.supperpos.core.database.entity.CustomerLedgerEntryEntity
import com.supperpos.core.database.entity.SaleEntity
import com.supperpos.core.database.entity.SaleItemEntity
import com.supperpos.core.database.entity.SalePaymentEntity
import com.supperpos.core.database.entity.StockMovementEntity
import com.supperpos.core.database.entity.StockSummaryEntity
import com.supperpos.core.model.Customer
import com.supperpos.core.model.DiscountType
import com.supperpos.core.model.OutboxOperation
import com.supperpos.core.model.RoundingModeOption
import com.supperpos.core.model.Sale
import com.supperpos.core.model.StockMovementType
import com.supperpos.core.model.TaxMode
import com.supperpos.core.model.usecase.CalculateCartTotalsUseCase
import com.supperpos.core.model.usecase.CartCalculationRequest
import com.supperpos.core.model.usecase.CartDiscountInput
import com.supperpos.core.model.usecase.CartLineInput
import com.supperpos.core.model.usecase.CartTotalsResult
import com.supperpos.core.model.usecase.PaymentLineInput
import com.supperpos.core.model.usecase.SplitPaymentValidationResult
import com.supperpos.core.model.usecase.SplitPaymentValidator
import java.math.BigDecimal
import javax.inject.Inject

data class SaleCartLineSpec(
    val key: String,
    val productId: String,
    val variantId: String? = null,
    val productName: String,
    val quantity: Double,
    val unitPrice: Money,
    val costPrice: Money,
    val discountType: DiscountType = DiscountType.FIXED_AMOUNT,
    val discountValue: Long = 0L,
    val taxRateBasisPoints: Int = 0,
    val trackStock: Boolean = true,
    val trackBatchExpiry: Boolean = false,
    val note: String = ""
)

data class CompleteSaleRequest(
    val businessId: String,
    val branchId: String,
    val branchCode: String,
    val deviceId: String,
    val deviceCode: String,
    val userId: String,
    val shiftId: String,
    val customer: Customer? = null,
    val items: List<SaleCartLineSpec>,
    val cartDiscount: CartDiscountInput = CartDiscountInput(),
    val couponDiscount: CartDiscountInput = CartDiscountInput(),
    val taxMode: TaxMode = TaxMode.EXCLUSIVE,
    val serviceChargeRateBasisPoints: Int = 0,
    val serviceChargeFixed: Money = Money.ZERO,
    val roundingMode: RoundingModeOption = RoundingModeOption.NONE,
    val payments: List<PaymentLineInput>,
    val allowPartialAsDue: Boolean = true,
    val note: String = "",
    val resumedHeldCartId: String? = null
)

class CompleteSaleUseCase @Inject constructor(
    private val salesDao: SalesDao,
    private val stockLedgerDao: StockLedgerDao,
    private val customerDao: CustomerDao,
    private val outboxDao: OutboxDao,
    private val salesRepository: SalesRepository,
    private val generateInvoiceNumberUseCase: GenerateInvoiceNumberUseCase,
    private val transactionRunner: TransactionRunner,
    private val timeProvider: TimeProvider
) {

    suspend operator fun invoke(request: CompleteSaleRequest): AppResult<Sale> {
        val precheckError = precheckRequest(request)
        if (precheckError != null) return AppResult.Error(precheckError)

        val totals = CalculateCartTotalsUseCase.calculate(
            CartCalculationRequest(
                items = request.items.map {
                    CartLineInput(
                        key = it.key,
                        unitPrice = it.unitPrice,
                        quantity = BigDecimal.valueOf(it.quantity),
                        discountType = it.discountType,
                        discountValue = it.discountValue,
                        taxRateBasisPoints = it.taxRateBasisPoints
                    )
                },
                cartDiscount = request.cartDiscount,
                couponDiscount = request.couponDiscount,
                taxMode = request.taxMode,
                serviceChargeRateBasisPoints = request.serviceChargeRateBasisPoints,
                serviceChargeFixed = request.serviceChargeFixed,
                roundingMode = request.roundingMode
            )
        )

        val freshCustomer = request.customer?.let { customerDao.getCustomerWithDue(it.id)?.toDomain() ?: it }
        val paymentValidation = SplitPaymentValidator.validate(
            grandTotal = totals.grandTotal,
            payments = request.payments,
            customer = freshCustomer,
            allowPartialAsDue = request.allowPartialAsDue
        )
        return when (paymentValidation) {
            is SplitPaymentValidationResult.Invalid -> AppResult.Error(paymentValidation.reason)
            is SplitPaymentValidationResult.Valid -> persistCompletedSale(request, totals, paymentValidation)
        }
    }

    private fun precheckRequest(request: CompleteSaleRequest): String? = when {
        request.shiftId.isBlank() -> "Open a shift before completing a sale"
        request.items.isEmpty() -> "Cart is empty"
        request.items.any { it.quantity <= 0.0 } -> "All cart item quantities must be positive"
        else -> null
    }

    private suspend fun persistCompletedSale(
        request: CompleteSaleRequest,
        totals: CartTotalsResult,
        paymentResult: SplitPaymentValidationResult.Valid
    ): AppResult<Sale> {
        val now = timeProvider.nowMillis()
        val saleId = UuidV7.generate(now)
        val lineCalcByKey = totals.lines.associateBy { it.key }
        var savedSale: SaleEntity? = null

        transactionRunner.runInTransaction {
            val invoiceNumber = generateInvoiceNumberUseCase.nextInActiveTransaction(
                branchId = request.branchId,
                branchCode = request.branchCode,
                deviceCode = request.deviceCode,
                nowMillis = now
            )
            val saleEntity = buildSaleEntity(saleId, invoiceNumber, request, totals, paymentResult, now)
            salesDao.upsertSale(saleEntity)

            val itemEntities = request.items.mapIndexed { idx, spec ->
                val calc = requireNotNull(lineCalcByKey[spec.key])
                val batchId = if (spec.trackStock && spec.trackBatchExpiry) {
                    deductBatchesFefo(request.branchId, spec, now)
                } else {
                    null
                }
                SaleItemEntity(
                    id = UuidV7.generate(now + idx + 1),
                    saleId = saleId,
                    businessId = request.businessId,
                    branchId = request.branchId,
                    productId = spec.productId,
                    variantId = spec.variantId,
                    batchId = batchId,
                    productName = spec.productName,
                    quantity = spec.quantity,
                    unitPriceMinor = spec.unitPrice.minorUnits,
                    costPriceMinor = spec.costPrice.minorUnits,
                    discountMinor = calc.discount.minorUnits,
                    taxMinor = calc.tax.minorUnits,
                    lineTotalMinor = calc.lineTotal.minorUnits,
                    note = spec.note
                )
            }
            salesDao.insertSaleItems(itemEntities)

            val paymentEntities = paymentResult.settledPayments.mapIndexed { idx, line ->
                SalePaymentEntity(
                    id = UuidV7.generate(now + idx + 100),
                    saleId = saleId,
                    businessId = request.businessId,
                    branchId = request.branchId,
                    method = line.method,
                    amountMinor = line.amount.minorUnits,
                    transactionRef = line.transactionRef,
                    createdAt = now
                )
            }
            salesDao.insertSalePayments(paymentEntities)

            recordStockDeductions(request, saleId, now)
            recordDueLedgerIfNeeded(request, saleId, invoiceNumber, paymentResult.due, now)

            salesRepository.clearActiveCartSnapshot(request.branchId)
            request.resumedHeldCartId?.let { heldId ->
                salesRepository.deleteHeldCart(heldId)
            }
            outboxDao.enqueue(
                OutboxPayloadHelper.createOutboxEntry(
                    entityType = "sales",
                    entityId = saleId,
                    operation = OutboxOperation.CREATE,
                    nowMillis = now,
                    fields = mapOf(
                        "invoiceNumber" to invoiceNumber,
                        "grandTotalMinor" to saleEntity.grandTotalMinor.toString()
                    )
                )
            )
            savedSale = saleEntity
        }
        return AppResult.Success(requireNotNull(savedSale).toDomain())
    }

    private fun buildSaleEntity(
        saleId: String,
        invoiceNumber: String,
        request: CompleteSaleRequest,
        totals: CartTotalsResult,
        paymentResult: SplitPaymentValidationResult.Valid,
        now: Long
    ): SaleEntity = SaleEntity(
        id = saleId,
        businessId = request.businessId,
        branchId = request.branchId,
        invoiceNumber = invoiceNumber,
        shiftId = request.shiftId,
        customerId = request.customer?.id,
        subtotalMinor = totals.subtotal.minorUnits,
        itemDiscountMinor = totals.itemDiscountTotal.minorUnits,
        cartDiscountMinor = totals.cartDiscountTotal.minorUnits,
        taxMinor = totals.taxTotal.minorUnits,
        serviceChargeMinor = totals.serviceCharge.minorUnits,
        roundingMinor = totals.roundingDelta.minorUnits,
        grandTotalMinor = totals.grandTotal.minorUnits,
        paidMinor = paymentResult.totalPaid.minorUnits,
        changeMinor = paymentResult.change.minorUnits,
        dueMinor = paymentResult.due.minorUnits,
        note = request.note,
        createdAt = now,
        updatedAt = now,
        deviceId = request.deviceId,
        createdBy = request.userId,
        updatedBy = request.userId
    )

    private suspend fun recordStockDeductions(request: CompleteSaleRequest, saleId: String, now: Long) {
        request.items.filter { it.trackStock }.forEachIndexed { idx, spec ->
            val ts = now + idx + 200
            val moveId = UuidV7.generate(ts)
            stockLedgerDao.insertMovement(
                StockMovementEntity(
                    id = moveId,
                    businessId = request.businessId,
                    branchId = request.branchId,
                    productId = spec.productId,
                    variantId = spec.variantId,
                    type = StockMovementType.SALE,
                    quantityDelta = -spec.quantity,
                    unitCostMinor = spec.costPrice.minorUnits,
                    referenceId = saleId,
                    reason = "Sale",
                    createdAt = now,
                    updatedAt = now,
                    deviceId = request.deviceId,
                    createdBy = request.userId,
                    updatedBy = request.userId
                )
            )
            val updatedStock = stockLedgerDao.calculateStockFromLedger(
                branchId = request.branchId,
                productId = spec.productId,
                variantId = spec.variantId
            )
            stockLedgerDao.upsertSummary(
                StockSummaryEntity(
                    compositeKey = "${request.branchId}_${spec.productId}_${spec.variantId ?: "base"}",
                    businessId = request.businessId,
                    branchId = request.branchId,
                    productId = spec.productId,
                    variantId = spec.variantId,
                    currentStock = updatedStock,
                    updatedAt = now
                )
            )
            outboxDao.enqueue(
                OutboxPayloadHelper.createOutboxEntry(
                    entityType = "stockMovements",
                    entityId = moveId,
                    operation = OutboxOperation.CREATE,
                    nowMillis = now,
                    fields = mapOf("productId" to spec.productId, "quantityDelta" to (-spec.quantity).toString())
                )
            )
        }
    }

    private suspend fun deductBatchesFefo(branchId: String, spec: SaleCartLineSpec, now: Long): String? {
        val batches = stockLedgerDao.getAvailableBatchesFefo(branchId, spec.productId, spec.variantId)
        if (batches.isEmpty()) return null
        var remainingToDeduct = spec.quantity
        val updated = mutableListOf<BatchEntity>()
        batches.forEach { batch ->
            if (remainingToDeduct > 0.0) {
                val take = minOf(batch.quantityRemaining, remainingToDeduct)
                remainingToDeduct -= take
                updated += batch.copy(
                    quantityRemaining = (batch.quantityRemaining - take).coerceAtLeast(0.0),
                    updatedAt = now,
                    version = batch.version + 1L
                )
            }
        }
        if (updated.isNotEmpty()) {
            stockLedgerDao.upsertBatches(updated)
        }
        return batches.first().id
    }

    private suspend fun recordDueLedgerIfNeeded(
        request: CompleteSaleRequest,
        saleId: String,
        invoiceNumber: String,
        due: Money,
        now: Long
    ) {
        val customerId = request.customer?.id ?: return
        if (due.minorUnits <= 0L) return
        val entryId = UuidV7.generate(now + 400)
        customerDao.insertLedgerEntry(
            CustomerLedgerEntryEntity(
                id = entryId,
                customerId = customerId,
                businessId = request.businessId,
                branchId = request.branchId,
                entryType = "SALE_DUE",
                amountMinor = due.minorUnits,
                referenceId = saleId,
                note = "Due for $invoiceNumber",
                createdAt = now,
                updatedAt = now,
                deviceId = request.deviceId,
                createdBy = request.userId,
                updatedBy = request.userId
            )
        )
        outboxDao.enqueue(
            OutboxPayloadHelper.createOutboxEntry(
                entityType = "customerLedger",
                entityId = entryId,
                operation = OutboxOperation.CREATE,
                nowMillis = now,
                fields = mapOf("customerId" to customerId, "amountMinor" to due.minorUnits.toString())
            )
        )
    }
}
