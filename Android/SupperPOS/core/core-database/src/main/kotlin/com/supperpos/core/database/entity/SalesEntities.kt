package com.supperpos.core.database.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.supperpos.core.model.PaymentMethod
import com.supperpos.core.model.SyncStatus

@Entity(
    tableName = "shifts",
    indices = [
        Index(value = ["branchId"]),
        Index(value = ["userId"]),
        Index(value = ["openedAt"]),
        Index(value = ["updatedAt"]),
        Index(value = ["syncStatus"])
    ]
)
data class ShiftEntity(
    @PrimaryKey val id: String,
    val businessId: String,
    val branchId: String,
    val userId: String,
    val openingCashMinor: Long,
    val expectedCashMinor: Long = 0L,
    val countedCashMinor: Long? = null,
    val openedAt: Long,
    val closedAt: Long? = null,
    val isClosed: Boolean = false,
    val note: String = "",
    val createdAt: Long,
    val updatedAt: Long,
    val serverUpdatedAt: Long? = null,
    val version: Long = 1L,
    val isDeleted: Boolean = false,
    val syncStatus: SyncStatus = SyncStatus.PENDING,
    val deviceId: String = "",
    val createdBy: String = "",
    val updatedBy: String = ""
)

@Entity(
    tableName = "cash_movements",
    foreignKeys = [
        ForeignKey(
            entity = ShiftEntity::class,
            parentColumns = ["id"],
            childColumns = ["shiftId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index(value = ["shiftId"]),
        Index(value = ["branchId"]),
        Index(value = ["createdAt"]),
        Index(value = ["syncStatus"])
    ]
)
data class CashMovementEntity(
    @PrimaryKey val id: String,
    val businessId: String,
    val branchId: String,
    val shiftId: String,
    val isCashIn: Boolean,
    val amountMinor: Long,
    val reason: String,
    val createdAt: Long,
    val updatedAt: Long,
    val serverUpdatedAt: Long? = null,
    val version: Long = 1L,
    val isDeleted: Boolean = false,
    val syncStatus: SyncStatus = SyncStatus.PENDING,
    val deviceId: String = "",
    val createdBy: String = "",
    val updatedBy: String = ""
)

@Entity(
    tableName = "sales",
    indices = [
        Index(value = ["branchId"]),
        Index(value = ["invoiceNumber"], unique = true),
        Index(value = ["shiftId"]),
        Index(value = ["customerId"]),
        Index(value = ["createdAt"]),
        Index(value = ["updatedAt"]),
        Index(value = ["syncStatus"])
    ]
)
data class SaleEntity(
    @PrimaryKey val id: String,
    val businessId: String,
    val branchId: String,
    val invoiceNumber: String,
    val shiftId: String,
    val customerId: String? = null,
    val subtotalMinor: Long,
    val itemDiscountMinor: Long,
    val cartDiscountMinor: Long,
    val taxMinor: Long,
    val serviceChargeMinor: Long,
    val roundingMinor: Long,
    val grandTotalMinor: Long,
    val paidMinor: Long,
    val changeMinor: Long,
    val dueMinor: Long,
    val isVoided: Boolean = false,
    val voidReason: String? = null,
    val note: String = "",
    val createdAt: Long,
    val updatedAt: Long,
    val serverUpdatedAt: Long? = null,
    val version: Long = 1L,
    val isDeleted: Boolean = false,
    val syncStatus: SyncStatus = SyncStatus.PENDING,
    val deviceId: String = "",
    val createdBy: String = "",
    val updatedBy: String = ""
)

@Entity(
    tableName = "sale_items",
    foreignKeys = [
        ForeignKey(
            entity = SaleEntity::class,
            parentColumns = ["id"],
            childColumns = ["saleId"],
            onDelete = ForeignKey.RESTRICT
        ),
        ForeignKey(
            entity = ProductEntity::class,
            parentColumns = ["id"],
            childColumns = ["productId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index(value = ["saleId"]),
        Index(value = ["productId"]),
        Index(value = ["branchId"])
    ]
)
data class SaleItemEntity(
    @PrimaryKey val id: String,
    val saleId: String,
    val businessId: String,
    val branchId: String,
    val productId: String,
    val variantId: String? = null,
    val batchId: String? = null,
    val productName: String,
    val quantity: Double,
    val unitPriceMinor: Long,
    val costPriceMinor: Long,
    val discountMinor: Long,
    val taxMinor: Long,
    val lineTotalMinor: Long,
    val note: String = ""
)

@Entity(
    tableName = "sale_payments",
    foreignKeys = [
        ForeignKey(
            entity = SaleEntity::class,
            parentColumns = ["id"],
            childColumns = ["saleId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index(value = ["saleId"]),
        Index(value = ["branchId"]),
        Index(value = ["createdAt"])
    ]
)
data class SalePaymentEntity(
    @PrimaryKey val id: String,
    val saleId: String,
    val businessId: String,
    val branchId: String,
    val method: PaymentMethod,
    val amountMinor: Long,
    val transactionRef: String = "",
    val createdAt: Long
)

@Entity(
    tableName = "held_carts",
    indices = [
        Index(value = ["branchId"]),
        Index(value = ["createdAt"])
    ]
)
data class HeldCartEntity(
    @PrimaryKey val id: String,
    val businessId: String,
    val branchId: String,
    val customerId: String? = null,
    val label: String,
    val note: String = "",
    val createdAt: Long,
    val updatedAt: Long
)

@Entity(
    tableName = "held_cart_items",
    foreignKeys = [
        ForeignKey(
            entity = HeldCartEntity::class,
            parentColumns = ["id"],
            childColumns = ["heldCartId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["heldCartId"])
    ]
)
data class HeldCartItemEntity(
    @PrimaryKey val id: String,
    val heldCartId: String,
    val productId: String,
    val variantId: String? = null,
    val quantity: Double,
    val overridePriceMinor: Long? = null,
    val discountMinor: Long = 0L,
    val note: String = ""
)

@Entity(
    tableName = "sale_returns",
    foreignKeys = [
        ForeignKey(
            entity = SaleEntity::class,
            parentColumns = ["id"],
            childColumns = ["saleId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index(value = ["saleId"]),
        Index(value = ["branchId"]),
        Index(value = ["createdAt"]),
        Index(value = ["syncStatus"])
    ]
)
data class SaleReturnEntity(
    @PrimaryKey val id: String,
    val saleId: String,
    val businessId: String,
    val branchId: String,
    val returnNumber: String,
    val refundTotalMinor: Long,
    val refundMethod: PaymentMethod,
    val reason: String,
    val approvedByUserId: String? = null,
    val createdAt: Long,
    val updatedAt: Long,
    val serverUpdatedAt: Long? = null,
    val version: Long = 1L,
    val isDeleted: Boolean = false,
    val syncStatus: SyncStatus = SyncStatus.PENDING,
    val deviceId: String = "",
    val createdBy: String = "",
    val updatedBy: String = ""
)

@Entity(
    tableName = "sale_return_items",
    foreignKeys = [
        ForeignKey(
            entity = SaleReturnEntity::class,
            parentColumns = ["id"],
            childColumns = ["saleReturnId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index(value = ["saleReturnId"]),
        Index(value = ["saleItemId"])
    ]
)
data class SaleReturnItemEntity(
    @PrimaryKey val id: String,
    val saleReturnId: String,
    val saleItemId: String,
    val productId: String,
    val variantId: String? = null,
    val quantityReturned: Double,
    val refundAmountMinor: Long,
    val restocked: Boolean = true
)

@Entity(tableName = "invoice_sequences")
data class InvoiceSequenceEntity(
    @PrimaryKey val compositeKey: String,
    val branchId: String,
    val deviceCode: String,
    val dateKey: String,
    val lastSequence: Int
)
