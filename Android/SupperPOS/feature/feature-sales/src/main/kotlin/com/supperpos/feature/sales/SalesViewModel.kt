package com.supperpos.feature.sales

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.supperpos.core.common.AppResult
import com.supperpos.core.common.Money
import com.supperpos.core.common.TimeProvider
import com.supperpos.core.data.repository.BusinessRepository
import com.supperpos.core.data.repository.CatalogRepository
import com.supperpos.core.data.repository.CustomerRepository
import com.supperpos.core.data.repository.SalesRepository
import com.supperpos.core.data.repository.ShiftRepository
import com.supperpos.core.data.repository.StaffRepository
import com.supperpos.core.datastore.AppPreferences
import com.supperpos.core.datastore.AppPreferencesDataSource
import com.supperpos.core.model.PaymentMethod
import com.supperpos.core.model.Permission
import com.supperpos.core.model.PermissionCheckResult
import com.supperpos.core.model.PermissionChecker
import com.supperpos.core.model.Product
import com.supperpos.core.model.Role
import com.supperpos.core.model.usecase.PaymentLineInput
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@HiltViewModel
class SalesViewModel @Inject constructor(
    private val businessRepository: BusinessRepository,
    private val catalogRepository: CatalogRepository,
    private val customerRepository: CustomerRepository,
    private val shiftRepository: ShiftRepository,
    private val salesRepository: SalesRepository,
    private val staffRepository: StaffRepository,
    private val appPreferencesDataSource: AppPreferencesDataSource,
    private val coordinator: SalesActionCoordinator,
    private val timeProvider: TimeProvider
) : ViewModel() {

    private val _uiState = MutableStateFlow(SalesUiState())
    val uiState: StateFlow<SalesUiState> = _uiState.asStateFlow()

    private var branchJob: Job? = null
    private var rolesSnapshot: List<Role> = emptyList()
    private var currentRoleId: String = ""
    private var activeCartRestoredForBranch: String? = null

    init {
        observePreferences()
    }

    fun onEvent(event: SalesUiEvent) {
        val simple = coordinator.reduceSimpleUiEvent(_uiState.value, event)
        if (simple != null) {
            _uiState.value = simple
            return
        }
        when (event) {
            is SalesUiEvent.TapProduct,
            is SalesUiEvent.IncrementLine,
            is SalesUiEvent.UpdateCartLine,
            is SalesUiEvent.RemoveCartLine,
            is SalesUiEvent.ClearCart,
            is SalesUiEvent.SubmitBarcode -> handleCartMutationEvent(event)
            is SalesUiEvent.UpdateCartDiscount,
            is SalesUiEvent.ApplyCouponCode,
            is SalesUiEvent.UpdateServiceCharge,
            is SalesUiEvent.UpdateRounding,
            is SalesUiEvent.AttachCustomer,
            is SalesUiEvent.QuickCreateCustomer -> handleOrderTermsEvent(event)
            is SalesUiEvent.HoldCurrentCart,
            is SalesUiEvent.ResumeHeldCart,
            is SalesUiEvent.DeleteHeldCart,
            is SalesUiEvent.OpenPaymentDialog,
            is SalesUiEvent.CompleteSale -> handleCheckoutEvent(event)
            is SalesUiEvent.OpenSaleDetails,
            is SalesUiEvent.FindSaleByInvoice,
            is SalesUiEvent.SubmitReturn,
            is SalesUiEvent.SubmitVoid -> handleHistoryEvent(event)
            is SalesUiEvent.PrintSaleThermal,
            is SalesUiEvent.ExportSalePdf,
            is SalesUiEvent.PrintShiftReport,
            is SalesUiEvent.KickCashDrawer -> handlePrintingEvent(event)
            else -> handleShiftEvent(event)
        }
    }

    private fun observePreferences() {
        viewModelScope.launch {
            appPreferencesDataSource.preferences.collect { prefs ->
                val branchId = prefs.branchId.ifBlank { return@collect }
                currentRoleId = prefs.currentUserId
                    .takeIf { it.isNotBlank() }
                    ?.let { staffRepository.getUser(it)?.roleId.orEmpty() }
                    .orEmpty()
                val branch = businessRepository.getBranch(branchId)
                val business = businessRepository.observePrimaryBusiness()
                _uiState.update {
                    it.copy(
                        businessId = prefs.businessId,
                        branchId = branchId,
                        branchName = branch?.name.orEmpty(),
                        branchCode = branch?.code ?: "BR1",
                        deviceId = prefs.deviceId,
                        deviceCode = prefs.deviceCode,
                        currentUserId = prefs.currentUserId,
                        currencySymbol = prefs.currencySymbol,
                        useBanglaDigits = prefs.useBanglaDigits
                    )
                }
                bindBranchStreams(prefs)
                launch {
                    business.collect { biz ->
                        if (biz != null) _uiState.update { s -> s.copy(shopName = biz.name, taxMode = biz.taxMode) }
                    }
                }
            }
        }
    }

    private fun bindBranchStreams(prefs: AppPreferences) {
        branchJob?.cancel()
        branchJob = viewModelScope.launch {
            val branchId = prefs.branchId
            combine(
                catalogRepository.observeProducts(branchId),
                catalogRepository.observeCategories(branchId),
                catalogRepository.observeTaxRates(branchId),
                customerRepository.observeCustomers(branchId),
                shiftRepository.observeActiveShift(branchId),
                salesRepository.observeHeldCarts(branchId),
                salesRepository.observeSales(branchId),
                staffRepository.observeRoles(prefs.businessId)
            ) { values ->
                @Suppress("UNCHECKED_CAST")
                SalesStreamSnapshot(
                    products = values[0] as List<Product>,
                    categories = values[1] as List<com.supperpos.core.model.Category>,
                    taxRates = values[2] as List<com.supperpos.core.model.TaxRate>,
                    customers = values[3] as List<com.supperpos.core.model.Customer>,
                    activeShift = values[4] as com.supperpos.core.model.Shift?,
                    heldCarts = values[5] as List<com.supperpos.core.model.HeldCart>,
                    sales = values[6] as List<com.supperpos.core.model.Sale>,
                    roles = values[7] as List<Role>
                )
            }.collect { snap ->
                rolesSnapshot = snap.roles
                val shiftReport = snap.activeShift?.let { shiftRepository.getShiftSummary(it.id) }
                _uiState.update { cur ->
                    cur.copy(
                        isLoading = false,
                        allProducts = snap.products,
                        filteredProducts = SalesCartLogic.filterProducts(
                            snap.products,
                            cur.searchQuery,
                            cur.selectedCategoryId
                        ),
                        categories = snap.categories,
                        taxRates = snap.taxRates,
                        customers = snap.customers,
                        activeShift = snap.activeShift,
                        shiftSummary = shiftReport,
                        heldCarts = snap.heldCarts,
                        salesHistory = snap.sales
                    )
                }
                restoreActiveCartOnce(branchId, snap.products, snap.taxRates, snap.customers)
            }
        }
    }

    private suspend fun restoreActiveCartOnce(
        branchId: String,
        products: List<Product>,
        taxRates: List<com.supperpos.core.model.TaxRate>,
        customers: List<com.supperpos.core.model.Customer>
    ) {
        if (activeCartRestoredForBranch == branchId) return
        activeCartRestoredForBranch = branchId
        val snapshot = salesRepository.loadActiveCartSnapshot(branchId)
        if (snapshot != null && (snapshot.items.isNotEmpty() || snapshot.customerId != null)) {
            val restoredLines = coordinator.resumeHeldCart(snapshot, products, taxRates)
            val customer = customers.firstOrNull { it.id == snapshot.customerId }
            _uiState.update { cur ->
                val next = cur.copy(cartLines = restoredLines, attachedCustomer = customer)
                next.copy(cartTotals = SalesCartLogic.recalculate(next))
            }
        }
    }

    private fun handleCartMutationEvent(event: SalesUiEvent) {
        when (event) {
            is SalesUiEvent.TapProduct -> applyCartLinesUpdate { cur ->
                SalesCartLogic.addOrIncrementProduct(cur.cartLines, event.product, cur.taxRates)
            }
            is SalesUiEvent.IncrementLine -> applyCartLinesUpdate { cur ->
                SalesCartLogic.incrementLine(cur.cartLines, event.key, event.delta)
            }
            is SalesUiEvent.RemoveCartLine -> applyCartLinesUpdate { cur ->
                cur.cartLines.filterNot { it.key == event.key }
            }
            is SalesUiEvent.ClearCart -> {
                _uiState.update { cur ->
                    val cleared = cur.copy(
                        cartLines = emptyList(),
                        attachedCustomer = null,
                        cartDiscountText = "",
                        appliedCoupon = null,
                        resumedHeldCartId = null
                    )
                    cleared.copy(cartTotals = SalesCartLogic.recalculate(cleared))
                }
                persistActiveCart()
            }
            is SalesUiEvent.UpdateCartLine -> updateSingleCartLine(event)
            is SalesUiEvent.SubmitBarcode -> scanAndAddBarcode(event.barcode)
            else -> Unit
        }
    }

    private fun updateSingleCartLine(event: SalesUiEvent.UpdateCartLine) {
        val state = _uiState.value
        val prep = coordinator.buildUpdatedCartLines(state, event)
        if (prep == null) {
            _uiState.update { it.copy(errorMessage = "Enter valid quantity and price") }
            return
        }
        val commitUpdate: () -> Unit = {
            applyCartLinesUpdate { _ -> prep.previewLines }
            _uiState.update { it.copy(editingCartLineKey = null) }
        }
        if (prep.priceOverridden) {
            executeWithPermission(
                permission = Permission.PRICE_OVERRIDE,
                title = "Override item price",
                reason = "Price override requires manager PIN",
                entityId = prep.productId
            ) { _ -> commitUpdate() }
        } else {
            val pct = SalesCartLogic.computeEffectiveDiscountPercent(
                prep.previewLines,
                state.cartDiscountText,
                state.cartDiscountType
            )
            checkDiscountAndApply(pct, commitUpdate)
        }
    }

    private fun scanAndAddBarcode(rawBarcode: String) {
        val state = _uiState.value
        if (rawBarcode.isBlank() || state.branchId.isBlank()) return
        viewModelScope.launch {
            val outcome = coordinator.lookupBarcode(
                branchId = state.branchId,
                rawCode = rawBarcode,
                allProducts = state.allProducts,
                findDirect = catalogRepository::findProductByBarcode
            )
            when (outcome) {
                is BarcodeLookupOutcome.Matched -> {
                    applyCartLinesUpdate { cur ->
                        SalesCartLogic.addOrIncrementProduct(
                            lines = cur.cartLines,
                            product = outcome.product,
                            taxRates = cur.taxRates,
                            quantityToAdd = outcome.qty,
                            overrideUnitPrice = outcome.overridePrice,
                            allowDecimal = outcome.qty != 1.0
                        )
                    }
                    _uiState.update {
                        it.copy(
                            showScannerSheet = false,
                            unknownBarcodePrompt = null,
                            scanFeedbackTrigger = it.scanFeedbackTrigger + 1
                        )
                    }
                }
                is BarcodeLookupOutcome.NotFound -> _uiState.update {
                    it.copy(
                        unknownBarcodePrompt = outcome.barcode,
                        scanErrorTrigger = it.scanErrorTrigger + 1
                    )
                }
            }
        }
    }

    private fun handleOrderTermsEvent(event: SalesUiEvent) {
        when (event) {
            is SalesUiEvent.UpdateCartDiscount -> {
                val cur = _uiState.value
                val pct = SalesCartLogic.computeEffectiveDiscountPercent(cur.cartLines, event.text, event.type)
                checkDiscountAndApply(pct) {
                    _uiState.update { s ->
                        val next = s.copy(cartDiscountType = event.type, cartDiscountText = event.text)
                        next.copy(cartTotals = SalesCartLogic.recalculate(next))
                    }
                }
            }
            is SalesUiEvent.ApplyCouponCode -> viewModelScope.launch {
                val coupon = customerRepository.findValidCoupon(
                    _uiState.value.branchId,
                    event.code,
                    timeProvider.nowMillis()
                )
                if (coupon == null) {
                    _uiState.update { it.copy(errorMessage = "Coupon not found or expired") }
                } else {
                    _uiState.update { s ->
                        val next = s.copy(
                            couponCodeInput = event.code,
                            appliedCoupon = coupon,
                            snackbarMessage = "Applied coupon ${coupon.code}"
                        )
                        next.copy(cartTotals = SalesCartLogic.recalculate(next))
                    }
                }
            }
            is SalesUiEvent.UpdateServiceCharge -> _uiState.update { s ->
                val next = s.copy(serviceChargeText = event.text)
                next.copy(cartTotals = SalesCartLogic.recalculate(next))
            }
            is SalesUiEvent.UpdateRounding -> _uiState.update { s ->
                val next = s.copy(roundingOption = event.mode)
                next.copy(cartTotals = SalesCartLogic.recalculate(next))
            }
            is SalesUiEvent.AttachCustomer -> {
                _uiState.update { it.copy(attachedCustomer = event.customer, showCustomerPicker = false) }
                persistActiveCart()
            }
            is SalesUiEvent.QuickCreateCustomer -> viewModelScope.launch {
                val limit = Money.parseMajorOrNull(event.creditLimitText) ?: Money.ZERO
                if (event.name.isBlank()) {
                    _uiState.update { it.copy(errorMessage = "Customer name is required") }
                } else {
                    val created = coordinator.quickCreateCustomer(_uiState.value, event.name, event.phone, limit)
                    _uiState.update {
                        it.copy(
                            attachedCustomer = created,
                            showCustomerPicker = false,
                            snackbarMessage = "Added customer ${created.name}"
                        )
                    }
                    persistActiveCart()
                }
            }
            else -> Unit
        }
    }

    private fun handleCheckoutEvent(event: SalesUiEvent) {
        when (event) {
            is SalesUiEvent.HoldCurrentCart -> viewModelScope.launch {
                val state = _uiState.value
                if (state.cartLines.isEmpty()) return@launch
                coordinator.holdCart(state, event.label, event.note)
                _uiState.update { cur ->
                    val reset = cur.copy(
                        cartLines = emptyList(),
                        attachedCustomer = null,
                        cartDiscountText = "",
                        appliedCoupon = null,
                        showHoldCartDialog = false,
                        resumedHeldCartId = null,
                        snackbarMessage = "Cart parked"
                    )
                    reset.copy(cartTotals = SalesCartLogic.recalculate(reset))
                }
            }
            is SalesUiEvent.ResumeHeldCart -> viewModelScope.launch {
                val state = _uiState.value
                val lines = coordinator.resumeHeldCart(event.cart, state.allProducts, state.taxRates)
                val customer = state.customers.firstOrNull { it.id == event.cart.customerId }
                _uiState.update { cur ->
                    val next = cur.copy(
                        selectedTab = SalesTab.SELL,
                        cartLines = lines,
                        attachedCustomer = customer,
                        resumedHeldCartId = event.cart.id,
                        snackbarMessage = "Resumed ${event.cart.label}"
                    )
                    next.copy(cartTotals = SalesCartLogic.recalculate(next))
                }
                persistActiveCart()
            }
            is SalesUiEvent.DeleteHeldCart -> viewModelScope.launch {
                salesRepository.deleteHeldCart(event.heldCartId)
            }
            is SalesUiEvent.OpenPaymentDialog -> {
                val state = _uiState.value
                when {
                    state.activeShift == null ->
                        _uiState.update { it.copy(showOpenShiftDialog = true, errorMessage = "Open a shift first") }
                    state.cartLines.isNotEmpty() -> {
                        val defaultPayment = listOf(PaymentLineInput(PaymentMethod.CASH, state.cartTotals.grandTotal))
                        _uiState.update { it.copy(showPaymentDialog = true, paymentLines = defaultPayment) }
                    }
                }
            }
            is SalesUiEvent.CompleteSale -> viewModelScope.launch {
                val state = _uiState.value
                when (val res = coordinator.completeSale(state, state.paymentLines)) {
                    is AppResult.Success -> {
                        val updated = coordinator.printing.applyCompletedSaleAndAutoPrint(state, res.data)
                        _uiState.value = updated
                    }
                    is AppResult.Error -> _uiState.update { it.copy(errorMessage = res.message) }
                }
            }
            else -> Unit
        }
    }

    private fun handleHistoryEvent(event: SalesUiEvent) {
        when (event) {
            is SalesUiEvent.OpenSaleDetails -> viewModelScope.launch {
                salesRepository.getSaleDetails(event.saleId)?.let { details ->
                    _uiState.update { it.copy(selectedSaleDetails = details) }
                }
            }
            is SalesUiEvent.FindSaleByInvoice -> viewModelScope.launch {
                val found = salesRepository.findSaleByInvoice(_uiState.value.branchId, event.invoice)
                if (found == null) {
                    _uiState.update { it.copy(errorMessage = "Invoice not found: ${event.invoice}") }
                } else {
                    _uiState.update { it.copy(selectedSaleDetails = found) }
                }
            }
            is SalesUiEvent.SubmitReturn -> {
                val saleId = _uiState.value.selectedSaleDetails?.sale?.id ?: return
                executeWithPermission(
                    permission = Permission.SALE_REFUND,
                    title = "Approve sales return",
                    reason = "Processing refunds requires manager approval",
                    entityId = saleId
                ) { approverId ->
                    when (val res = coordinator.processReturn(_uiState.value, saleId, event, approverId)) {
                        is AppResult.Success -> {
                            val refreshed = salesRepository.getSaleDetails(saleId)
                            _uiState.update {
                                it.copy(
                                    showReturnDialog = false,
                                    selectedSaleDetails = refreshed,
                                    snackbarMessage = "Return ${res.data.returnNumber} recorded"
                                )
                            }
                        }
                        is AppResult.Error -> _uiState.update { it.copy(errorMessage = res.message) }
                    }
                }
            }
            is SalesUiEvent.SubmitVoid -> {
                val saleId = _uiState.value.selectedSaleDetails?.sale?.id ?: return
                executeWithPermission(
                    permission = Permission.SALE_VOID,
                    title = "Approve void sale",
                    reason = "Voiding a completed sale requires manager approval",
                    entityId = saleId
                ) { approverId ->
                    when (val res = coordinator.voidSale(_uiState.value, saleId, event.reason, approverId)) {
                        is AppResult.Success -> {
                            val refreshed = salesRepository.getSaleDetails(saleId)
                            _uiState.update {
                                it.copy(
                                    showVoidDialog = false,
                                    selectedSaleDetails = refreshed,
                                    snackbarMessage = "Invoice ${res.data.invoiceNumber} voided"
                                )
                            }
                        }
                        is AppResult.Error -> _uiState.update { it.copy(errorMessage = res.message) }
                    }
                }
            }
            else -> Unit
        }
    }

    private fun handleShiftEvent(event: SalesUiEvent) {
        when (event) {
            is SalesUiEvent.OpenShift -> viewModelScope.launch {
                val cash = Money.parseMajorOrNull(event.openingCashText) ?: Money.ZERO
                coordinator.openShift(_uiState.value, cash, event.note)
                _uiState.update { it.copy(showOpenShiftDialog = false, snackbarMessage = "Shift opened") }
            }
            is SalesUiEvent.CloseShift -> viewModelScope.launch {
                val state = _uiState.value
                val shiftId = state.activeShift?.id ?: return@launch
                val counted = Money.parseMajorOrNull(event.countedCashText)
                if (counted == null) {
                    _uiState.update { it.copy(errorMessage = "Enter counted cash amount") }
                } else {
                    coordinator.closeShift(state, shiftId, counted, event.note)
                    _uiState.update {
                        it.copy(showCloseShiftDialog = false, snackbarMessage = "Shift closed (Z-Report saved)")
                    }
                }
            }
            is SalesUiEvent.SubmitCashMovement -> {
                val state = _uiState.value
                val shiftId = state.activeShift?.id ?: return
                val amount = Money.parseMajorOrNull(event.amountText)
                if (amount == null || amount.minorUnits <= 0L || event.reason.isBlank()) {
                    _uiState.update { it.copy(errorMessage = "Enter positive amount and reason") }
                } else {
                    executeWithPermission(
                        permission = Permission.CASH_IN_OUT,
                        title = if (event.isCashIn) "Cash In" else "Cash Out",
                        reason = "Petty cash entry requires manager approval",
                        entityId = shiftId
                    ) { approverId ->
                        coordinator.recordCashMovement(state, shiftId, event, amount, approverId)
                        val refreshed = shiftRepository.getShiftSummary(shiftId)
                        _uiState.update {
                            it.copy(
                                showCashMovementDialog = false,
                                shiftSummary = refreshed,
                                snackbarMessage = "Cash movement recorded"
                            )
                        }
                    }
                }
            }
            is SalesUiEvent.SubmitManagerOverride -> submitManagerOverride(event.pin)
            else -> Unit
        }
    }

    private fun handlePrintingEvent(event: SalesUiEvent) {
        if (event is SalesUiEvent.KickCashDrawer) {
            val branchId = _uiState.value.branchId
            executeWithPermission(
                permission = Permission.DRAWER_OPEN,
                title = "Open cash drawer",
                reason = "Opening cash drawer without sale requires permission",
                entityId = branchId
            ) { _ ->
                val res = coordinator.printing.kickCashDrawer(branchId)
                _uiState.update { cur ->
                    when (res) {
                        is AppResult.Success -> cur.copy(snackbarMessage = res.data)
                        is AppResult.Error -> cur.copy(errorMessage = res.message)
                    }
                }
            }
        } else {
            viewModelScope.launch {
                coordinator.printing.executePrintUiEvent(_uiState.value, event)?.let { updated ->
                    _uiState.value = updated
                }
            }
        }
    }

    private fun submitManagerOverride(pin: String) {
        val state = _uiState.value
        val pending = state.pendingOverride ?: return
        viewModelScope.launch {
            when (val res = coordinator.verifyManagerOverride(state, pending, pin)) {
                is AppResult.Success -> {
                    _uiState.update { it.copy(pendingOverride = null) }
                    pending.onApproved(res.data.id)
                }
                is AppResult.Error -> _uiState.update {
                    it.copy(pendingOverride = pending.copy(errorMessage = res.message))
                }
            }
        }
    }

    private fun checkDiscountAndApply(percent: Int, onGranted: () -> Unit) {
        val role = rolesSnapshot.firstOrNull { it.id == currentRoleId }
        val res = role?.let { PermissionChecker.checkDiscount(it, percent) } ?: PermissionCheckResult.Granted
        when (res) {
            is PermissionCheckResult.Granted -> onGranted()
            is PermissionCheckResult.RequiresManagerOverride -> _uiState.update {
                it.copy(
                    pendingOverride = PendingSalesOverride(
                        permission = Permission.DISCOUNT_OVER_LIMIT,
                        title = "Approve discount ($percent%)",
                        reason = res.reason,
                        entityId = "cart",
                        onApproved = { _ -> onGranted() }
                    )
                )
            }
        }
    }

    private fun executeWithPermission(
        permission: Permission,
        title: String,
        reason: String,
        entityId: String,
        block: suspend (approverId: String?) -> Unit
    ) {
        val role = rolesSnapshot.firstOrNull { it.id == currentRoleId }
        val res = role?.let { PermissionChecker.checkAction(it, permission) } ?: PermissionCheckResult.Granted
        when (res) {
            is PermissionCheckResult.Granted -> viewModelScope.launch { block(null) }
            is PermissionCheckResult.RequiresManagerOverride -> _uiState.update {
                it.copy(
                    pendingOverride = PendingSalesOverride(
                        permission = permission,
                        title = title,
                        reason = reason,
                        entityId = entityId,
                        onApproved = { approverId -> block(approverId) }
                    )
                )
            }
        }
    }

    private fun applyCartLinesUpdate(transform: (SalesUiState) -> List<SalesCartLine>) {
        _uiState.update { cur ->
            val next = cur.copy(cartLines = transform(cur))
            next.copy(cartTotals = SalesCartLogic.recalculate(next))
        }
        persistActiveCart()
    }

    private fun persistActiveCart() {
        val s = _uiState.value
        if (s.branchId.isBlank()) return
        val items = SalesCartLogic.toHeldCartItems(s.cartLines, "active_cart_${s.branchId}")
        viewModelScope.launch {
            salesRepository.saveActiveCartSnapshot(s.businessId, s.branchId, s.attachedCustomer?.id, items)
        }
    }
}

private data class SalesStreamSnapshot(
    val products: List<Product>,
    val categories: List<com.supperpos.core.model.Category>,
    val taxRates: List<com.supperpos.core.model.TaxRate>,
    val customers: List<com.supperpos.core.model.Customer>,
    val activeShift: com.supperpos.core.model.Shift?,
    val heldCarts: List<com.supperpos.core.model.HeldCart>,
    val sales: List<com.supperpos.core.model.Sale>,
    val roles: List<Role>
)
