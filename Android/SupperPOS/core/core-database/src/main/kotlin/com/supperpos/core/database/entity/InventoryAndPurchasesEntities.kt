package com.supperpos.core.database.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.supperpos.core.model.PaymentMethod
import com.supperpos.core.model.StockMovementType
import com.supperpos.core.model.SyncStatus

@Entity(
    tableName = "stock_movements",
    indices = [
        Index(value = ["branchId"]),
        Index(value = ["productId"]),
        Index(value = ["createdAt"]),
        Index(value = ["updatedAt"]),
        Index(value = ["syncStatus"])
    ]
)
data class StockMovementEntity(
    @PrimaryKey val id: String,
    val businessId: String,
    val branchId: String,
    val productId: String,
    val variantId: String? = null,
    val batchId: String? = null,
    val type: StockMovementType,
    val quantityDelta: Double,
    val unitCostMinor: Long,
    val referenceId: String = "",
    val reason: String = "",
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
    tableName = "stock_summaries",
    indices = [
        Index(value = ["branchId"]),
        Index(value = ["productId"])
    ]
)
data class StockSummaryEntity(
    @PrimaryKey val compositeKey: String,
    val businessId: String,
    val branchId: String,
    val productId: String,
    val variantId: String? = null,
    val currentStock: Double,
    val updatedAt: Long
)

@Entity(
    tableName = "stock_counts",
    indices = [
        Index(value = ["branchId"]),
        Index(value = ["createdAt"]),
        Index(value = ["syncStatus"])
    ]
)
data class StockCountEntity(
    @PrimaryKey val id: String,
    val businessId: String,
    val branchId: String,
    val status: String,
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
    tableName = "stock_count_items",
    foreignKeys = [
        ForeignKey(
            entity = StockCountEntity::class,
            parentColumns = ["id"],
            childColumns = ["stockCountId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["stockCountId"]),
        Index(value = ["productId"])
    ]
)
data class StockCountItemEntity(
    @PrimaryKey val id: String,
    val stockCountId: String,
    val productId: String,
    val variantId: String? = null,
    val systemQuantity: Double,
    val countedQuantity: Double
)

@Entity(
    tableName = "stock_transfers",
    indices = [
        Index(value = ["fromBranchId"]),
        Index(value = ["toBranchId"]),
        Index(value = ["createdAt"]),
        Index(value = ["syncStatus"])
    ]
)
data class StockTransferEntity(
    @PrimaryKey val id: String,
    val businessId: String,
    val fromBranchId: String,
    val toBranchId: String,
    val status: String,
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
    tableName = "stock_transfer_items",
    foreignKeys = [
        ForeignKey(
            entity = StockTransferEntity::class,
            parentColumns = ["id"],
            childColumns = ["stockTransferId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["stockTransferId"]),
        Index(value = ["productId"])
    ]
)
data class StockTransferItemEntity(
    @PrimaryKey val id: String,
    val stockTransferId: String,
    val productId: String,
    val variantId: String? = null,
    val quantity: Double
)

@Entity(
    tableName = "suppliers",
    indices = [
        Index(value = ["branchId"]),
        Index(value = ["phone"]),
        Index(value = ["updatedAt"]),
        Index(value = ["syncStatus"])
    ]
)
data class SupplierEntity(
    @PrimaryKey val id: String,
    val businessId: String,
    val branchId: String,
    val name: String,
    val phone: String = "",
    val address: String = "",
    val openingBalanceMinor: Long = 0L,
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
    tableName = "supplier_ledger_entries",
    foreignKeys = [
        ForeignKey(
            entity = SupplierEntity::class,
            parentColumns = ["id"],
            childColumns = ["supplierId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index(value = ["supplierId"]),
        Index(value = ["branchId"]),
        Index(value = ["createdAt"]),
        Index(value = ["syncStatus"])
    ]
)
data class SupplierLedgerEntryEntity(
    @PrimaryKey val id: String,
    val supplierId: String,
    val businessId: String,
    val branchId: String,
    val entryType: String,
    val amountMinor: Long,
    val referenceId: String = "",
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
    tableName = "purchases",
    foreignKeys = [
        ForeignKey(
            entity = SupplierEntity::class,
            parentColumns = ["id"],
            childColumns = ["supplierId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index(value = ["supplierId"]),
        Index(value = ["branchId"]),
        Index(value = ["createdAt"]),
        Index(value = ["syncStatus"])
    ]
)
data class PurchaseEntity(
    @PrimaryKey val id: String,
    val businessId: String,
    val branchId: String,
    val supplierId: String,
    val referenceNumber: String,
    val status: String,
    val totalMinor: Long,
    val paidMinor: Long,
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
    tableName = "purchase_items",
    foreignKeys = [
        ForeignKey(
            entity = PurchaseEntity::class,
            parentColumns = ["id"],
            childColumns = ["purchaseId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index(value = ["purchaseId"]),
        Index(value = ["productId"])
    ]
)
data class PurchaseItemEntity(
    @PrimaryKey val id: String,
    val purchaseId: String,
    val productId: String,
    val variantId: String? = null,
    val quantity: Double,
    val unitCostMinor: Long,
    val lineTotalMinor: Long,
    val batchNumber: String? = null,
    val expiryDateMillis: Long? = null
)

@Entity(
    tableName = "supplier_payments",
    foreignKeys = [
        ForeignKey(
            entity = SupplierEntity::class,
            parentColumns = ["id"],
            childColumns = ["supplierId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index(value = ["supplierId"]),
        Index(value = ["branchId"]),
        Index(value = ["createdAt"]),
        Index(value = ["syncStatus"])
    ]
)
data class SupplierPaymentEntity(
    @PrimaryKey val id: String,
    val supplierId: String,
    val purchaseId: String? = null,
    val businessId: String,
    val branchId: String,
    val method: PaymentMethod,
    val amountMinor: Long,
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
