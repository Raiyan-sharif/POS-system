package com.supperpos.feature.restaurant

import com.supperpos.core.common.Money
import com.supperpos.core.common.MoneyFormatConfig
import com.supperpos.core.model.DiningOrderType
import com.supperpos.core.model.MenuModifier
import com.supperpos.core.model.Product
import com.supperpos.core.model.RestaurantOrder
import com.supperpos.core.model.RestaurantTable
import com.supperpos.core.model.usecase.RestaurantBillSummary
import com.supperpos.core.model.usecase.RestaurantCalculators

sealed interface RestaurantAction {
    data class OpenTable(val table: RestaurantTable) : RestaurantAction
    data class OpenCounterOrder(val orderType: DiningOrderType) : RestaurantAction
    data class SelectOpenOrder(val orderId: String) : RestaurantAction
    data class ToggleModifier(val modifierId: String) : RestaurantAction
    data class AddDishToOrder(val product: Product, val note: String = "") : RestaurantAction
    data class RemoveOrderItem(val itemId: String) : RestaurantAction
    data class SetServiceChargePercent(val percent: Int) : RestaurantAction
    data object SendKot : RestaurantAction
    data class MergeTables(val sourceTableId: String, val targetTableId: String) : RestaurantAction
    data class SplitEvenly(val ways: Int) : RestaurantAction
    data class ToggleSplitItem(val itemId: String) : RestaurantAction
    data object ConfirmSplitByItems : RestaurantAction
    data object SettleSelectedOrder : RestaurantAction
    data class CreateTable(val name: String, val seats: Int) : RestaurantAction
    data class CreateModifier(val name: String, val priceMinor: Long, val isCombo: Boolean) : RestaurantAction
}

data class RestaurantUiState(
    val isLoading: Boolean = true,
    val shopName: String = "SupperPOS",
    val branchName: String = "",
    val businessId: String = "",
    val branchId: String = "",
    val moneyConfig: MoneyFormatConfig = MoneyFormatConfig(),
    val tables: List<RestaurantTable> = emptyList(),
    val modifiers: List<MenuModifier> = emptyList(),
    val openOrders: List<RestaurantOrder> = emptyList(),
    val menuProducts: List<Product> = emptyList(),
    val selectedOrderId: String? = null,
    val selectedModifierIds: Set<String> = emptySet(),
    val selectedSplitItemIds: Set<String> = emptySet(),
    val serviceChargePercent: Int = 5,
    val evenSplitWays: Int = 2,
    val evenSplitAmounts: List<Money> = emptyList(),
    val showAddTableDialog: Boolean = false,
    val showAddModifierDialog: Boolean = false,
    val showMergeDialog: Boolean = false,
    val showSplitDialog: Boolean = false,
    val snackbarMessage: String? = null,
    val errorMessage: String? = null
) {
    val selectedOrder: RestaurantOrder?
        get() = openOrders.firstOrNull { it.id == selectedOrderId } ?: openOrders.firstOrNull()

    val billSummary: RestaurantBillSummary
        get() = RestaurantCalculators.calculateBill(
            items = selectedOrder?.items.orEmpty(),
            serviceChargeRateBps = selectedOrder?.serviceChargeRateBps ?: (serviceChargePercent * 100)
        )
}

data class RestaurantCallbacks(
    val onAction: (RestaurantAction) -> Unit = {},
    val onShowAddTable: (Boolean) -> Unit = {},
    val onShowAddModifier: (Boolean) -> Unit = {},
    val onShowMergeDialog: (Boolean) -> Unit = {},
    val onShowSplitDialog: (Boolean) -> Unit = {},
    val onClearMessages: () -> Unit = {}
)
