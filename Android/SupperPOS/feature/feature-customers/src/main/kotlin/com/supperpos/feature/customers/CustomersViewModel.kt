package com.supperpos.feature.customers

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.supperpos.core.common.Money
import com.supperpos.core.common.TimeProvider
import com.supperpos.core.common.UuidV7
import com.supperpos.core.data.repository.BusinessRepository
import com.supperpos.core.data.repository.CustomerRepository
import com.supperpos.core.datastore.AppPreferencesDataSource
import com.supperpos.core.model.Customer
import com.supperpos.core.model.CustomerGroup
import com.supperpos.core.model.PaymentMethod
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
class CustomersViewModel @Inject constructor(
    private val appPreferencesDataSource: AppPreferencesDataSource,
    private val businessRepository: BusinessRepository,
    private val customerRepository: CustomerRepository,
    private val timeProvider: TimeProvider
) : ViewModel() {

    private val _uiState = MutableStateFlow(CustomersUiState())
    val uiState: StateFlow<CustomersUiState> = _uiState.asStateFlow()
    private var branchJob: Job? = null
    private var detailJob: Job? = null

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
                        shopName = biz?.name ?: "SupperPOS",
                        currencySymbol = prefs.currencySymbol,
                        useBanglaDigits = prefs.useBanglaDigits
                    )
                }
                observeBranchCustomers(branchId)
            }
        }
    }

    private fun observeBranchCustomers(branchId: String) {
        branchJob?.cancel()
        branchJob = viewModelScope.launch {
            combine(
                customerRepository.observeCustomers(branchId),
                customerRepository.observeCustomerGroups(branchId)
            ) { customers, groups -> customers to groups }.collect { (customers, groups) ->
                _uiState.update { cur ->
                    val refreshedSelected = cur.selectedCustomer?.let { sel ->
                        customers.firstOrNull { it.id == sel.id } ?: sel
                    }
                    cur.copy(
                        customers = customers,
                        groups = groups,
                        selectedCustomer = refreshedSelected,
                        filteredCustomers = applyFilters(
                            customers,
                            cur.searchQuery,
                            cur.selectedGroupId,
                            cur.onlyWithDue
                        )
                    )
                }
            }
        }
    }

    fun updateSearch(query: String) = _uiState.update { cur ->
        cur.copy(
            searchQuery = query,
            filteredCustomers = applyFilters(cur.customers, query, cur.selectedGroupId, cur.onlyWithDue)
        )
    }

    fun selectGroup(groupId: String?) = _uiState.update { cur ->
        cur.copy(
            selectedGroupId = groupId,
            filteredCustomers = applyFilters(cur.customers, cur.searchQuery, groupId, cur.onlyWithDue)
        )
    }

    fun toggleDueOnly(only: Boolean) = _uiState.update { cur ->
        cur.copy(
            onlyWithDue = only,
            filteredCustomers = applyFilters(cur.customers, cur.searchQuery, cur.selectedGroupId, only)
        )
    }

    fun openAddCustomer() = _uiState.update { it.copy(editingCustomer = CustomerEditorState()) }

    fun openEditCustomer(c: Customer) = _uiState.update {
        it.copy(
            editingCustomer = CustomerEditorState(
                id = c.id,
                name = c.name,
                phone = c.phone,
                address = c.address,
                groupId = c.groupId,
                creditLimitText = c.creditLimit.toMajorBigDecimal().toPlainString(),
                openingDueText = c.openingDue.toMajorBigDecimal().toPlainString()
            )
        )
    }

    fun dismissCustomerDialog() = _uiState.update { it.copy(editingCustomer = null) }

    fun saveCustomer(editor: CustomerEditorState) {
        val name = editor.name.trim()
        if (name.isBlank()) {
            _uiState.update { it.copy(errorMessage = "Customer name is required") }
            return
        }
        val s = _uiState.value
        val now = timeProvider.nowMillis()
        val existing = editor.id?.let { id -> s.customers.firstOrNull { it.id == id } }
        val customer = Customer(
            id = editor.id ?: UuidV7.generate(now),
            businessId = s.businessId,
            branchId = s.branchId,
            name = name,
            phone = editor.phone.trim(),
            address = editor.address.trim(),
            groupId = editor.groupId,
            creditLimit = Money.parseMajorOrNull(editor.creditLimitText) ?: Money.ZERO,
            openingDue = Money.parseMajorOrNull(editor.openingDueText) ?: Money.ZERO,
            loyaltyPoints = existing?.loyaltyPoints ?: 0L,
            createdAt = existing?.createdAt ?: now,
            updatedAt = now
        )
        viewModelScope.launch {
            customerRepository.saveCustomer(customer, s.deviceId, s.currentUserId)
            _uiState.update { it.copy(editingCustomer = null, snackbarMessage = "Saved customer $name") }
        }
    }

    fun setAddGroupVisible(visible: Boolean) = _uiState.update { it.copy(showAddGroupDialog = visible) }

    fun saveGroup(name: String) {
        val clean = name.trim()
        if (clean.isBlank()) return
        val s = _uiState.value
        val now = timeProvider.nowMillis()
        viewModelScope.launch {
            customerRepository.saveCustomerGroup(
                CustomerGroup(UuidV7.generate(now), s.businessId, s.branchId, clean, now, now),
                s.deviceId,
                s.currentUserId
            )
            _uiState.update { it.copy(showAddGroupDialog = false, snackbarMessage = "Added group $clean") }
        }
    }

    fun openCustomerLedger(customer: Customer) {
        detailJob?.cancel()
        _uiState.update { it.copy(selectedCustomer = customer) }
        detailJob = viewModelScope.launch {
            combine(
                customerRepository.observeLedger(customer.id),
                customerRepository.observeLoyaltyTransactions(customer.id)
            ) { ledger, loyalty -> ledger to loyalty }.collect { (ledger, loyalty) ->
                _uiState.update { it.copy(ledgerEntries = ledger, loyaltyTransactions = loyalty) }
            }
        }
    }

    fun dismissCustomerLedger() {
        detailJob?.cancel()
        _uiState.update {
            it.copy(selectedCustomer = null, ledgerEntries = emptyList(), loyaltyTransactions = emptyList())
        }
    }

    fun openPayDue(customer: Customer?) = _uiState.update { it.copy(payingCustomer = customer) }

    fun submitDuePayment(customer: Customer, amountText: String, method: PaymentMethod, note: String) {
        val amt = Money.parseMajorOrNull(amountText)
        if (amt == null || amt.minorUnits <= 0L) {
            _uiState.update { it.copy(errorMessage = "Enter positive due payment amount") }
            return
        }
        val s = _uiState.value
        viewModelScope.launch {
            customerRepository.recordPayment(
                customerId = customer.id,
                businessId = s.businessId,
                branchId = s.branchId,
                amount = amt,
                method = method,
                note = note.ifBlank { "Due collection" },
                deviceId = s.deviceId,
                userId = s.currentUserId
            )
            _uiState.update { it.copy(payingCustomer = null, snackbarMessage = "Collected due payment") }
        }
    }

    fun openLoyalty(customer: Customer?) = _uiState.update { it.copy(loyaltyTargetCustomer = customer) }

    fun submitLoyalty(customer: Customer, delta: Long, note: String) {
        if (delta == 0L) return
        val s = _uiState.value
        viewModelScope.launch {
            customerRepository.adjustLoyaltyPoints(
                customerId = customer.id,
                businessId = s.businessId,
                branchId = s.branchId,
                pointsDelta = delta,
                note = note.ifBlank { if (delta > 0) "Points earned" else "Points redeemed" },
                deviceId = s.deviceId,
                userId = s.currentUserId
            )
            _uiState.update { it.copy(loyaltyTargetCustomer = null, snackbarMessage = "Loyalty points updated") }
        }
    }

    fun clearMessages() = _uiState.update { it.copy(snackbarMessage = null, errorMessage = null) }

    private fun applyFilters(
        customers: List<Customer>,
        query: String,
        groupId: String?,
        onlyWithDue: Boolean
    ): List<Customer> {
        val q = query.trim()
        return customers.filter { c ->
            val matchQuery = q.isBlank() || c.name.contains(q, ignoreCase = true) || c.phone.contains(q)
            val matchGroup = groupId == null || c.groupId == groupId
            val matchDue = !onlyWithDue || c.currentDue.minorUnits > 0L
            matchQuery && matchGroup && matchDue
        }
    }
}
