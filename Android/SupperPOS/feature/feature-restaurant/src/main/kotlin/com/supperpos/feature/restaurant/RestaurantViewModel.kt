package com.supperpos.feature.restaurant

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.supperpos.core.common.AppResult
import com.supperpos.core.common.Money
import com.supperpos.core.common.TimeProvider
import com.supperpos.core.data.repository.BusinessRepository
import com.supperpos.core.data.repository.CatalogRepository
import com.supperpos.core.data.repository.PrinterRepository
import com.supperpos.core.data.restaurant.RestaurantRepository
import com.supperpos.core.datastore.AppPreferencesDataSource
import com.supperpos.core.model.DiningOrderType
import com.supperpos.core.model.RestaurantOrder
import com.supperpos.core.model.usecase.RestaurantCalculators
import com.supperpos.core.printing.EscPosEncoder
import com.supperpos.core.printing.PrintQueueManager
import com.supperpos.core.printing.ReceiptBitmapRenderer
import com.supperpos.core.printing.ReceiptRenderer
import dagger.hilt.android.lifecycle.HiltViewModel
import java.util.Locale
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@HiltViewModel
class RestaurantViewModel @Inject constructor(
    private val preferencesDataSource: AppPreferencesDataSource,
    private val businessRepository: BusinessRepository,
    private val catalogRepository: CatalogRepository,
    private val printerRepository: PrinterRepository,
    private val restaurantRepository: RestaurantRepository,
    private val printQueueManager: PrintQueueManager,
    private val timeProvider: TimeProvider
) : ViewModel() {

    private val _uiState = MutableStateFlow(RestaurantUiState())
    val uiState: StateFlow<RestaurantUiState> = _uiState.asStateFlow()

    private var branchJob: Job? = null

    init {
        observeAppContext()
    }

    private fun observeAppContext() {
        viewModelScope.launch {
            combine(
                preferencesDataSource.preferences,
                businessRepository.observePrimaryBusiness()
            ) { prefs, business ->
                prefs to (business?.name ?: "SupperPOS")
            }.collect { (prefs, shopName) ->
                val branchId = prefs.branchId.ifBlank { "default-branch" }
                val businessId = prefs.businessId.ifBlank { "default-business" }
                val branch = businessRepository.getBranch(branchId)
                _uiState.update {
                    it.copy(
                        shopName = shopName,
                        branchName = branch?.name.orEmpty(),
                        businessId = businessId,
                        branchId = branchId,
                        moneyConfig = prefs.toMoneyFormatConfig()
                    )
                }
                restaurantRepository.seedDefaultsIfEmpty(businessId, branchId)
                observeBranchData(branchId)
            }
        }
    }

    private fun observeBranchData(branchId: String) {
        branchJob?.cancel()
        branchJob = viewModelScope.launch {
            combine(
                restaurantRepository.observeTables(branchId),
                restaurantRepository.observeModifiers(branchId),
                restaurantRepository.observeOpenOrders(branchId),
                catalogRepository.observeProducts(branchId)
            ) { tables, mods, orders, products ->
                BranchRestaurantData(tables, mods, orders, products)
            }.collect { data ->
                _uiState.update { current ->
                    val keptOrderId = current.selectedOrderId?.takeIf { id -> data.orders.any { it.id == id } }
                        ?: data.orders.firstOrNull()?.id
                    current.copy(
                        isLoading = false,
                        tables = data.tables,
                        modifiers = data.modifiers,
                        openOrders = data.orders,
                        menuProducts = data.products,
                        selectedOrderId = keptOrderId
                    )
                }
            }
        }
    }

    fun onAction(action: RestaurantAction) {
        viewModelScope.launch {
            if (!dispatchOrderEntryAction(action)) {
                dispatchTableAndSetupAction(action)
            }
        }
    }

    private suspend fun dispatchOrderEntryAction(action: RestaurantAction): Boolean {
        when (action) {
            is RestaurantAction.OpenTable -> openTableOrOrder(
                action.table.id,
                DiningOrderType.DINE_IN,
                action.table.seats
            )
            is RestaurantAction.OpenCounterOrder -> openTableOrOrder(null, action.orderType, 1)
            is RestaurantAction.SelectOpenOrder -> _uiState.update { it.copy(selectedOrderId = action.orderId) }
            is RestaurantAction.ToggleModifier -> _uiState.update { s ->
                s.copy(selectedModifierIds = toggleSelection(s.selectedModifierIds, action.modifierId))
            }
            is RestaurantAction.AddDishToOrder -> addDish(action)
            is RestaurantAction.RemoveOrderItem -> _uiState.value.selectedOrder?.let { order ->
                restaurantRepository.removeOrderItem(order.id, action.itemId)
            }
            is RestaurantAction.SetServiceChargePercent -> _uiState.update {
                it.copy(serviceChargePercent = action.percent.coerceIn(0, 25))
            }
            else -> return false
        }
        return true
    }

    private suspend fun dispatchTableAndSetupAction(action: RestaurantAction) {
        when (action) {
            RestaurantAction.SendKot -> sendKotForSelectedOrder()
            is RestaurantAction.MergeTables -> handleMergeTables(action.sourceTableId, action.targetTableId)
            is RestaurantAction.SplitEvenly -> calculateEvenSplit(action.ways)
            is RestaurantAction.ToggleSplitItem -> _uiState.update { s ->
                s.copy(selectedSplitItemIds = toggleSelection(s.selectedSplitItemIds, action.itemId))
            }
            RestaurantAction.ConfirmSplitByItems -> confirmSplitByItems()
            RestaurantAction.SettleSelectedOrder -> settleSelectedOrder()
            is RestaurantAction.CreateTable -> createTable(action.name, action.seats)
            is RestaurantAction.CreateModifier -> createModifier(action.name, action.priceMinor, action.isCombo)
            else -> Unit
        }
    }

    private fun toggleSelection(current: Set<String>, id: String): Set<String> =
        if (id in current) current - id else current + id

    fun setDialogVisibility(
        addTable: Boolean? = null,
        addModifier: Boolean? = null,
        merge: Boolean? = null,
        split: Boolean? = null
    ) {
        _uiState.update {
            it.copy(
                showAddTableDialog = addTable ?: it.showAddTableDialog,
                showAddModifierDialog = addModifier ?: it.showAddModifierDialog,
                showMergeDialog = merge ?: it.showMergeDialog,
                showSplitDialog = split ?: it.showSplitDialog
            )
        }
    }

    fun clearMessages() {
        _uiState.update { it.copy(snackbarMessage = null, errorMessage = null) }
    }

    private suspend fun openTableOrOrder(tableId: String?, orderType: DiningOrderType, guests: Int) {
        val s = _uiState.value
        val res = restaurantRepository.openOrder(
            businessId = s.businessId.ifBlank { "default-business" },
            branchId = s.branchId.ifBlank { "default-branch" },
            tableId = tableId,
            orderType = orderType,
            guestCount = guests,
            serviceChargeRateBps = s.serviceChargePercent * 100
        )
        when (res) {
            is AppResult.Success -> _uiState.update { it.copy(selectedOrderId = res.data.id) }
            is AppResult.Error -> _uiState.update { it.copy(errorMessage = res.message) }
        }
    }

    private suspend fun addDish(action: RestaurantAction.AddDishToOrder) {
        val s = _uiState.value
        val order = s.selectedOrder ?: run {
            val opened = restaurantRepository.openOrder(
                businessId = s.businessId.ifBlank { "default-business" },
                branchId = s.branchId.ifBlank { "default-branch" },
                tableId = null,
                orderType = DiningOrderType.TAKEAWAY,
                guestCount = 1,
                serviceChargeRateBps = s.serviceChargePercent * 100
            )
            if (opened is AppResult.Success) opened.data else return
        }
        val mods = s.modifiers.filter { it.id in s.selectedModifierIds }
        val res = restaurantRepository.addOrderItem(
            orderId = order.id,
            productId = action.product.id,
            productName = action.product.nameEn,
            quantity = 1.0,
            unitPrice = action.product.sellingPrice,
            selectedModifiers = mods,
            note = action.note
        )
        when (res) {
            is AppResult.Success -> _uiState.update {
                it.copy(
                    selectedOrderId = order.id,
                    selectedModifierIds = emptySet(),
                    snackbarMessage = "Added ${action.product.nameEn}"
                )
            }
            is AppResult.Error -> _uiState.update { it.copy(errorMessage = res.message) }
        }
    }

    private suspend fun sendKotForSelectedOrder() {
        val s = _uiState.value
        val order: RestaurantOrder = s.selectedOrder ?: run {
            _uiState.update { it.copy(errorMessage = "Select or open an order first") }
            return
        }
        val pending = restaurantRepository.markItemsSentToKitchen(order.id)
        if (pending.isEmpty()) {
            _uiState.update { it.copy(snackbarMessage = "All items already sent to kitchen") }
            return
        }
        val printer = printerRepository.getKitchenPrinter(s.branchId)
        val ticketLines = pending.map { item ->
            val qtyStr = String.format(Locale.US, "%.0f", item.pendingKotQty)
            val detail = listOfNotNull(
                item.modifiersSummary.ifBlank { null },
                item.note.ifBlank { null }
            ).joinToString(" · ")
            "${qtyStr}x ${item.productName}" to detail
        }
        if (printer != null) {
            val doc = ReceiptRenderer.renderKitchenOrderTicket(
                shopName = s.shopName,
                branchName = s.branchName,
                tableLabel = order.tableLabel,
                orderTypeLabel = order.orderType.name,
                guestCount = order.guestCount,
                ticketNumber = "KOT-${order.id.takeLast(4).uppercase()}",
                items = ticketLines,
                timestampMillis = timeProvider.nowMillis(),
                paperWidthMm = printer.paperWidthMm
            )
            val bytes = if (printer.printAsImage) {
                ReceiptBitmapRenderer.encodeAsEscPosRaster(doc)
            } else {
                EscPosEncoder.encode(doc)
            }
            printQueueManager.enqueue(title = "KOT ${order.tableLabel}", printer = printer, bytes = bytes)
            _uiState.update { it.copy(snackbarMessage = "KOT queued for ${printer.name} (${pending.size} items)") }
        } else {
            _uiState.update {
                it.copy(
                    snackbarMessage = "KOT marked sent (${pending.size} items). Configure printer for paper ticket."
                )
            }
        }
    }

    private suspend fun handleMergeTables(sourceId: String, targetId: String) {
        when (val res = restaurantRepository.mergeTables(sourceId, targetId)) {
            is AppResult.Success -> _uiState.update {
                it.copy(
                    selectedOrderId = res.data.id,
                    showMergeDialog = false,
                    snackbarMessage = "Tables merged into ${res.data.tableLabel}"
                )
            }
            is AppResult.Error -> _uiState.update { it.copy(errorMessage = res.message) }
        }
    }

    private fun calculateEvenSplit(ways: Int) {
        val total = _uiState.value.billSummary.grandTotal
        val splits = RestaurantCalculators.splitEvenly(total, ways)
        _uiState.update {
            it.copy(evenSplitWays = ways.coerceAtLeast(1), evenSplitAmounts = splits)
        }
    }

    private suspend fun confirmSplitByItems() {
        val s = _uiState.value
        val order = s.selectedOrder ?: return
        when (val res = restaurantRepository.splitOrderByItems(order.id, s.selectedSplitItemIds)) {
            is AppResult.Success -> _uiState.update {
                it.copy(
                    selectedOrderId = res.data.id,
                    selectedSplitItemIds = emptySet(),
                    showSplitDialog = false,
                    snackbarMessage = "Split bill created: ${res.data.tableLabel}"
                )
            }
            is AppResult.Error -> _uiState.update { it.copy(errorMessage = res.message) }
        }
    }

    private suspend fun settleSelectedOrder() {
        val order = _uiState.value.selectedOrder ?: return
        when (val res = restaurantRepository.settleOrder(order.id)) {
            is AppResult.Success -> _uiState.update {
                it.copy(
                    selectedOrderId = null,
                    snackbarMessage = "Order ${order.tableLabel} settled & table freed"
                )
            }
            is AppResult.Error -> _uiState.update { it.copy(errorMessage = res.message) }
        }
    }

    private suspend fun createTable(name: String, seats: Int) {
        val s = _uiState.value
        when (
            val res = restaurantRepository.createTable(
                s.businessId.ifBlank { "default-business" },
                s.branchId.ifBlank { "default-branch" },
                name,
                seats
            )
        ) {
            is AppResult.Success -> _uiState.update {
                it.copy(showAddTableDialog = false, snackbarMessage = "Table ${res.data.name} added")
            }
            is AppResult.Error -> _uiState.update { it.copy(errorMessage = res.message) }
        }
    }

    private suspend fun createModifier(name: String, priceMinor: Long, isCombo: Boolean) {
        val s = _uiState.value
        when (
            val res = restaurantRepository.createModifier(
                s.businessId.ifBlank { "default-business" },
                s.branchId.ifBlank { "default-branch" },
                name,
                Money(priceMinor),
                isCombo
            )
        ) {
            is AppResult.Success -> _uiState.update {
                it.copy(showAddModifierDialog = false, snackbarMessage = "Modifier ${res.data.name} added")
            }
            is AppResult.Error -> _uiState.update { it.copy(errorMessage = res.message) }
        }
    }

    private data class BranchRestaurantData(
        val tables: List<com.supperpos.core.model.RestaurantTable>,
        val modifiers: List<com.supperpos.core.model.MenuModifier>,
        val orders: List<RestaurantOrder>,
        val products: List<com.supperpos.core.model.Product>
    )
}
