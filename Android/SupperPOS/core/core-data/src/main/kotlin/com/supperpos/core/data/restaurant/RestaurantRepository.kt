package com.supperpos.core.data.restaurant

import com.supperpos.core.common.AppResult
import com.supperpos.core.common.Money
import com.supperpos.core.model.DiningOrderType
import com.supperpos.core.model.MenuModifier
import com.supperpos.core.model.RestaurantOrder
import com.supperpos.core.model.RestaurantOrderItem
import com.supperpos.core.model.RestaurantTable
import kotlinx.coroutines.flow.Flow

interface RestaurantRepository {
    fun observeTables(branchId: String): Flow<List<RestaurantTable>>
    fun observeModifiers(branchId: String): Flow<List<MenuModifier>>
    fun observeOpenOrders(branchId: String): Flow<List<RestaurantOrder>>

    suspend fun createTable(businessId: String, branchId: String, name: String, seats: Int): AppResult<RestaurantTable>
    suspend fun createModifier(
        businessId: String,
        branchId: String,
        name: String,
        priceDelta: Money,
        isCombo: Boolean
    ): AppResult<MenuModifier>

    suspend fun openOrder(
        businessId: String,
        branchId: String,
        tableId: String?,
        orderType: DiningOrderType,
        guestCount: Int,
        serviceChargeRateBps: Int
    ): AppResult<RestaurantOrder>

    suspend fun addOrderItem(
        orderId: String,
        productId: String,
        productName: String,
        quantity: Double,
        unitPrice: Money,
        selectedModifiers: List<MenuModifier>,
        note: String = ""
    ): AppResult<RestaurantOrderItem>

    suspend fun removeOrderItem(orderId: String, itemId: String)
    suspend fun markItemsSentToKitchen(orderId: String): List<RestaurantOrderItem>
    suspend fun mergeTables(sourceTableId: String, targetTableId: String): AppResult<RestaurantOrder>
    suspend fun splitOrderByItems(sourceOrderId: String, itemIdsToSplit: Set<String>): AppResult<RestaurantOrder>
    suspend fun settleOrder(orderId: String): AppResult<Unit>
    suspend fun seedDefaultsIfEmpty(businessId: String, branchId: String)
}
