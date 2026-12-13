package com.supperpos.core.database.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.supperpos.core.model.DiscountType
import com.supperpos.core.model.PaymentMethod
import com.supperpos.core.model.SyncStatus

@Entity(
    tableName = "customer_groups",
    indices = [
        Index(value = ["branchId"]),
        Index(value = ["updatedAt"]),
        Index(value = ["syncStatus"])
    ]
)
data class CustomerGroupEntity(
    @PrimaryKey val id: String,
    val businessId: String,
    val branchId: String,
    val name: String,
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
    tableName = "customers",
    indices = [
        Index(value = ["branchId"]),
        Index(value = ["phone"]),
        Index(value = ["updatedAt"]),
        Index(value = ["syncStatus"])
    ]
)
data class CustomerEntity(
    @PrimaryKey val id: String,
    val businessId: String,
    val branchId: String,
    val name: String,
    val phone: String = "",
    val address: String = "",
    val groupId: String? = null,
    val creditLimitMinor: Long = 0L,
    val openingDueMinor: Long = 0L,
    val loyaltyPoints: Long = 0L,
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
    tableName = "customer_ledger_entries",
    foreignKeys = [
        ForeignKey(
            entity = CustomerEntity::class,
            parentColumns = ["id"],
            childColumns = ["customerId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index(value = ["customerId"]),
        Index(value = ["branchId"]),
        Index(value = ["createdAt"]),
        Index(value = ["syncStatus"])
    ]
)
data class CustomerLedgerEntryEntity(
    @PrimaryKey val id: String,
    val customerId: String,
    val businessId: String,
    val branchId: String,
    val entryType: String,
    val amountMinor: Long,
    val method: PaymentMethod? = null,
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
    tableName = "loyalty_transactions",
    foreignKeys = [
        ForeignKey(
            entity = CustomerEntity::class,
            parentColumns = ["id"],
            childColumns = ["customerId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index(value = ["customerId"]),
        Index(value = ["branchId"]),
        Index(value = ["createdAt"]),
        Index(value = ["syncStatus"])
    ]
)
data class LoyaltyTransactionEntity(
    @PrimaryKey val id: String,
    val customerId: String,
    val businessId: String,
    val branchId: String,
    val pointsDelta: Long,
    val referenceSaleId: String? = null,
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
    tableName = "expense_categories",
    indices = [
        Index(value = ["branchId"]),
        Index(value = ["updatedAt"]),
        Index(value = ["syncStatus"])
    ]
)
data class ExpenseCategoryEntity(
    @PrimaryKey val id: String,
    val businessId: String,
    val branchId: String,
    val name: String,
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
    tableName = "expenses",
    indices = [
        Index(value = ["branchId"]),
        Index(value = ["categoryId"]),
        Index(value = ["createdAt"]),
        Index(value = ["updatedAt"]),
        Index(value = ["syncStatus"])
    ]
)
data class ExpenseEntity(
    @PrimaryKey val id: String,
    val businessId: String,
    val branchId: String,
    val categoryId: String,
    val amountMinor: Long,
    val method: PaymentMethod,
    val note: String = "",
    val receiptImageUri: String? = null,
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
    tableName = "coupons",
    indices = [
        Index(value = ["branchId"]),
        Index(value = ["code"]),
        Index(value = ["updatedAt"]),
        Index(value = ["syncStatus"])
    ]
)
data class CouponEntity(
    @PrimaryKey val id: String,
    val businessId: String,
    val branchId: String,
    val code: String,
    val discountType: DiscountType,
    val discountValue: Long,
    val minSpendMinor: Long = 0L,
    val expiresAtMillis: Long? = null,
    val isActive: Boolean = true,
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
    tableName = "printers",
    indices = [
        Index(value = ["branchId"])
    ]
)
data class PrinterEntity(
    @PrimaryKey val id: String,
    val businessId: String,
    val branchId: String,
    val name: String,
    val transportType: String,
    val address: String,
    val paperWidthMm: Int = 80,
    val printAsImage: Boolean = false,
    val isDefaultReceipt: Boolean = false,
    val isKitchenPrinter: Boolean = false,
    val createdAt: Long,
    val updatedAt: Long
)

@Entity(
    tableName = "settings",
    indices = [
        Index(value = ["branchId"]),
        Index(value = ["updatedAt"]),
        Index(value = ["syncStatus"])
    ]
)
data class SettingEntity(
    @PrimaryKey val compositeKey: String,
    val key: String,
    val businessId: String,
    val branchId: String,
    val value: String,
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
