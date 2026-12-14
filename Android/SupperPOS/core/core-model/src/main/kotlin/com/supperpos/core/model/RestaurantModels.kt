package com.supperpos.core.model

import com.supperpos.core.common.Money
import kotlin.math.roundToLong

enum class DiningOrderType {
    DINE_IN,
    TAKEAWAY,
    DELIVERY
}

enum class RestaurantTableStatus {
    AVAILABLE,
    OCCUPIED,
    RESERVED
}

enum class RestaurantOrderStatus {
    OPEN,
    SETTLED,
    CANCELLED
}

data class RestaurantTable(
    val id: String,
    val businessId: String,
    val branchId: String,
    val name: String,
    val seats: Int = 4,
    val status: RestaurantTableStatus = RestaurantTableStatus.AVAILABLE,
    val activeOrderId: String? = null,
    val mergedIntoTableId: String? = null,
    val updatedAt: Long = 0L
)

data class MenuModifier(
    val id: String,
    val businessId: String,
    val branchId: String,
    val name: String,
    val priceDelta: Money,
    val isCombo: Boolean = false,
    val isActive: Boolean = true
)

data class RestaurantOrderItem(
    val id: String,
    val orderId: String,
    val productId: String,
    val productName: String,
    val quantity: Double,
    val unitPrice: Money,
    val modifiersSummary: String = "",
    val modifiersDeltaPerUnit: Money = Money.ZERO,
    val sentToKitchenQty: Double = 0.0,
    val note: String = ""
) {
    val effectiveUnitPrice: Money
        get() = unitPrice + modifiersDeltaPerUnit

    val lineTotal: Money
        get() = Money((effectiveUnitPrice.minorUnits.toDouble() * quantity).roundToLong())

    val pendingKotQty: Double
        get() = (quantity - sentToKitchenQty).coerceAtLeast(0.0)
}

data class RestaurantOrder(
    val id: String,
    val businessId: String,
    val branchId: String,
    val tableId: String? = null,
    val tableLabel: String = "",
    val orderType: DiningOrderType = DiningOrderType.DINE_IN,
    val guestCount: Int = 1,
    val serviceChargeRateBps: Int = 0,
    val status: RestaurantOrderStatus = RestaurantOrderStatus.OPEN,
    val items: List<RestaurantOrderItem> = emptyList(),
    val note: String = "",
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L
)
