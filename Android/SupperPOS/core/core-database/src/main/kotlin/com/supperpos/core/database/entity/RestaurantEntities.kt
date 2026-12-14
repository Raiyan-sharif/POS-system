package com.supperpos.core.database.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.supperpos.core.model.SyncStatus

@Entity(
    tableName = "restaurant_tables",
    indices = [
        Index(value = ["branchId"]),
        Index(value = ["status"])
    ]
)
data class RestaurantTableEntity(
    @PrimaryKey val id: String,
    val businessId: String,
    val branchId: String,
    val name: String,
    val seats: Int = 4,
    val status: String = "AVAILABLE",
    val activeOrderId: String? = null,
    val mergedIntoTableId: String? = null,
    val updatedAt: Long,
    val isDeleted: Boolean = false,
    val syncStatus: SyncStatus = SyncStatus.PENDING
)

@Entity(
    tableName = "restaurant_modifiers",
    indices = [
        Index(value = ["branchId"])
    ]
)
data class MenuModifierEntity(
    @PrimaryKey val id: String,
    val businessId: String,
    val branchId: String,
    val name: String,
    val priceDeltaMinor: Long,
    val isCombo: Boolean = false,
    val isActive: Boolean = true,
    val updatedAt: Long,
    val isDeleted: Boolean = false
)

@Entity(
    tableName = "restaurant_orders",
    indices = [
        Index(value = ["branchId"]),
        Index(value = ["tableId"]),
        Index(value = ["status"])
    ]
)
data class RestaurantOrderEntity(
    @PrimaryKey val id: String,
    val businessId: String,
    val branchId: String,
    val tableId: String? = null,
    val tableLabel: String = "",
    val orderType: String = "DINE_IN",
    val guestCount: Int = 1,
    val serviceChargeRateBps: Int = 0,
    val status: String = "OPEN",
    val note: String = "",
    val createdAt: Long,
    val updatedAt: Long,
    val isDeleted: Boolean = false,
    val syncStatus: SyncStatus = SyncStatus.PENDING
)

@Entity(
    tableName = "restaurant_order_items",
    foreignKeys = [
        ForeignKey(
            entity = RestaurantOrderEntity::class,
            parentColumns = ["id"],
            childColumns = ["orderId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["orderId"])
    ]
)
data class RestaurantOrderItemEntity(
    @PrimaryKey val id: String,
    val orderId: String,
    val productId: String,
    val productName: String,
    val quantity: Double,
    val unitPriceMinor: Long,
    val modifiersSummary: String = "",
    val modifiersDeltaPerUnitMinor: Long = 0L,
    val sentToKitchenQty: Double = 0.0,
    val note: String = ""
)
