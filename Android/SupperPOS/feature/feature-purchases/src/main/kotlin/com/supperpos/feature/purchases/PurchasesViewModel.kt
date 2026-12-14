package com.supperpos.feature.purchases

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.supperpos.core.common.AppResult
import com.supperpos.core.common.Money
import com.supperpos.core.common.TimeProvider
import com.supperpos.core.common.UuidV7
import com.supperpos.core.data.repository.BusinessRepository
import com.supperpos.core.data.repository.CatalogRepository
import com.supperpos.core.data.repository.CreatePurchaseRequest
import com.supperpos.core.data.repository.PurchaseLineSpec
import com.supperpos.core.data.repository.PurchaseRepository
import com.supperpos.core.data.repository.PurchaseReturnLineSpec
import com.supperpos.core.data.repository.PurchaseReturnRequest
import com.supperpos.core.data.repository.SupplierPaymentRequest
import com.supperpos.core.datastore.AppPreferencesDataSource
import com.supperpos.core.model.PaymentMethod
import com.supperpos.core.model.Purchase
import com.supperpos.core.model.Supplier
import dagger.hilt.android.lifecycle.HiltViewModel
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@HiltViewModel
class PurchasesViewModel @Inject constructor(
    private val appPreferencesDataSource: AppPreferencesDataSource,
    private val businessRepository: BusinessRepository,
    private val catalogRepository: CatalogRepository,
    private val purchaseRepository: PurchaseRepository,
    private val timeProvider: TimeProvider
) : ViewModel() {

    private val _uiState = MutableStateFlow(PurchasesUiState())
    val uiState: StateFlow<PurchasesUiState> = _uiState.asStateFlow()
    private var branchJob: Job? = null
    private var ledgerJob: Job? = null

    init {
        observePreferences()
    }

    private fun observePreferences() {
        viewModelScope.launch {
            combine(
                appPreferencesDataSource.preferences,
                businessRepository.observePrimaryBusiness()
            ) { prefs, biz -> prefs to biz }.collect { (prefs, biz) ->
                val branchId = prefs.branchId.ifBlank { return@collect }
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        businessId = prefs.businessId,
                        branchId = branchId,
                        deviceId = prefs.deviceId,
                        currentUserId = prefs.currentUserId,
                        currencySymbol = prefs.currencySymbol,
                        useBanglaDigits = prefs.useBanglaDigits,
                        costingMethod = biz?.costingMethod ?: it.costingMethod
                    )
                }
                observeBranchData(branchId)
            }
        }
    }

    private fun observeBranchData(branchId: String) {
        branchJob?.cancel()
        branchJob = viewModelScope.launch {
            combine(
                purchaseRepository.observeSuppliers(branchId),
                purchaseRepository.observePurchases(branchId),
                catalogRepository.observeProducts(branchId)
            ) { suppliers, purchases, products ->
                val supNames = suppliers.associate { it.id to it.name }
                Triple(
                    suppliers,
                    purchases.map { p -> p.copy(supplierName = supNames[p.supplierId].orEmpty()) },
                    products
                )
            }.collect { (suppliers, purchases, products) ->
                _uiState.update { it.copy(suppliers = suppliers, purchases = purchases, products = products) }
            }
        }
    }

    fun selectTab(tab: PurchasesTab) = _uiState.update { it.copy(selectedTab = tab) }

    fun openAddSupplier() = _uiState.update { it.copy(editingSupplier = SupplierEditorState()) }

    fun openEditSupplier(supplier: Supplier) {
        _uiState.update {
            it.copy(
                editingSupplier = SupplierEditorState(
                    id = supplier.id,
                    name = supplier.name,
                    phone = supplier.phone,
                    address = supplier.address,
                    openingBalanceText = supplier.openingBalance.toMajorBigDecimal().toPlainString()
                )
            )
        }
    }

    fun dismissSupplierDialog() = _uiState.update { it.copy(editingSupplier = null) }

    fun saveSupplier(editor: SupplierEditorState) {
        val name = editor.name.trim()
        val opening = Money.parseMajorOrNull(editor.openingBalanceText) ?: Money.ZERO
        if (name.isBlank()) {
            _uiState.update { it.copy(errorMessage = "Supplier name is required") }
            return
        }
        val s = _uiState.value
        val now = timeProvider.nowMillis()
        val existingCreated = editor.id?.let { id -> s.suppliers.firstOrNull { it.id == id }?.createdAt } ?: now
        val supplier = Supplier(
            id = editor.id ?: UuidV7.generate(now),
            businessId = s.businessId,
            branchId = s.branchId,
            name = name,
            phone = editor.phone.trim(),
            address = editor.address.trim(),
            openingBalance = opening,
            createdAt = existingCreated,
            updatedAt = now
        )
        viewModelScope.launch {
            purchaseRepository.saveSupplier(supplier, s.deviceId, s.currentUserId)
            _uiState.update { it.copy(editingSupplier = null, snackbarMessage = "Saved supplier $name") }
        }
    }

    fun openSupplierLedger(supplier: Supplier) {
        ledgerJob?.cancel()
        _uiState.update { it.copy(selectedSupplierLedgerOwner = supplier) }
        ledgerJob = viewModelScope.launch {
            purchaseRepository.observeSupplierLedger(supplier.id).collect { entries ->
                _uiState.update { it.copy(supplierLedger = entries) }
            }
        }
    }

    fun dismissSupplierLedger() {
        ledgerJob?.cancel()
        _uiState.update { it.copy(selectedSupplierLedgerOwner = null, supplierLedger = emptyList()) }
    }

    fun openPaySupplier(supplier: Supplier?) = _uiState.update { it.copy(payingSupplier = supplier) }

    fun submitSupplierPayment(supplier: Supplier, amountText: String, method: PaymentMethod, note: String) {
        val amount = Money.parseMajorOrNull(amountText)
        if (amount == null || amount.minorUnits <= 0L) {
            _uiState.update { it.copy(errorMessage = "Enter positive payment amount") }
            return
        }
        val s = _uiState.value
        viewModelScope.launch {
            val res = purchaseRepository.recordSupplierPayment(
                SupplierPaymentRequest(
                    supplierId = supplier.id,
                    businessId = s.businessId,
                    branchId = s.branchId,
                    method = method,
                    amount = amount,
                    note = note,
                    deviceId = s.deviceId,
                    userId = s.currentUserId
                )
            )
            _uiState.update { cur ->
                when (res) {
                    is AppResult.Success -> cur.copy(
                        payingSupplier = null,
                        snackbarMessage = "Supplier payment recorded"
                    )
                    is AppResult.Error -> cur.copy(errorMessage = res.message)
                }
            }
        }
    }

    fun setCreatePurchaseVisible(visible: Boolean) = _uiState.update { it.copy(showCreatePurchaseDialog = visible) }

    fun submitPurchase(form: PurchaseFormSubmit) {
        val now = timeProvider.nowMillis()
        val lines = form.lines.mapNotNull { draft ->
            val qty = draft.qtyText.trim().toDoubleOrNull()?.takeIf { it > 0.0 }
            val cost = Money.parseMajorOrNull(draft.unitCostText)
            if (qty == null || cost == null || cost.minorUnits < 0L) {
                null
            } else {
                val days = draft.expiryDaysText.trim().toLongOrNull()?.takeIf { it > 0L }
                PurchaseLineSpec(
                    productId = draft.productId,
                    quantity = qty,
                    unitCost = cost,
                    batchNumber = draft.batchNumber.ifBlank { null },
                    expiryDateMillis = days?.let { now + TimeUnit.DAYS.toMillis(it) }
                )
            }
        }
        val s = _uiState.value
        if (form.supplierId.isBlank() || lines.isEmpty()) {
            _uiState.update { it.copy(errorMessage = "Select supplier and at least one valid line") }
            return
        }
        val paid = Money.parseMajorOrNull(form.paidAmountText) ?: Money.ZERO
        viewModelScope.launch {
            val res = purchaseRepository.createOrReceivePurchase(
                CreatePurchaseRequest(
                    businessId = s.businessId,
                    branchId = s.branchId,
                    supplierId = form.supplierId,
                    referenceNumber = form.referenceNumber,
                    items = lines,
                    receiveImmediately = form.receiveImmediately,
                    paidAmount = paid,
                    paymentMethod = form.method,
                    costingMethod = s.costingMethod,
                    note = form.note,
                    deviceId = s.deviceId,
                    userId = s.currentUserId
                )
            )
            _uiState.update { cur ->
                when (res) {
                    is AppResult.Success -> cur.copy(
                        showCreatePurchaseDialog = false,
                        snackbarMessage = "Saved ${res.data.referenceNumber}"
                    )
                    is AppResult.Error -> cur.copy(errorMessage = res.message)
                }
            }
        }
    }

    fun openPurchaseDetails(purchaseId: String) {
        viewModelScope.launch {
            val details = purchaseRepository.getPurchase(purchaseId)
            _uiState.update { it.copy(selectedPurchaseDetails = details) }
        }
    }

    fun dismissPurchaseDetails() = _uiState.update { it.copy(selectedPurchaseDetails = null) }

    fun receivePurchase(purchase: Purchase, paidText: String, method: PaymentMethod) {
        val paid = Money.parseMajorOrNull(paidText) ?: Money.ZERO
        val s = _uiState.value
        viewModelScope.launch {
            val res = purchaseRepository.receiveOrderedPurchase(
                purchase.id,
                paid,
                method,
                s.costingMethod,
                s.deviceId,
                s.currentUserId
            )
            _uiState.update { cur ->
                when (res) {
                    is AppResult.Success -> cur.copy(
                        selectedPurchaseDetails = null,
                        snackbarMessage = "Goods received (${purchase.referenceNumber})"
                    )
                    is AppResult.Error -> cur.copy(errorMessage = res.message)
                }
            }
        }
    }

    fun returnPurchaseFull(purchase: Purchase, note: String) {
        val s = _uiState.value
        val lines = purchase.items.map { PurchaseReturnLineSpec(it.id, it.quantity) }
        viewModelScope.launch {
            val res = purchaseRepository.recordPurchaseReturn(
                PurchaseReturnRequest(purchase.id, lines, note, s.deviceId, s.currentUserId)
            )
            _uiState.update { cur ->
                when (res) {
                    is AppResult.Success -> cur.copy(
                        selectedPurchaseDetails = null,
                        snackbarMessage = "Purchase returned (${purchase.referenceNumber})"
                    )
                    is AppResult.Error -> cur.copy(errorMessage = res.message)
                }
            }
        }
    }

    fun clearMessages() = _uiState.update { it.copy(snackbarMessage = null, errorMessage = null) }
}
