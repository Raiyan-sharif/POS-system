package com.supperpos.core.database.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.supperpos.core.model.BusinessType
import com.supperpos.core.model.CostingMethod
import com.supperpos.core.model.Permission
import com.supperpos.core.model.SyncStatus
import com.supperpos.core.model.TaxMode
import com.supperpos.core.model.UserRole

@Entity(
    tableName = "businesses",
    indices = [
        Index(value = ["updatedAt"]),
        Index(value = ["syncStatus"])
    ]
)
data class BusinessEntity(
    @PrimaryKey val id: String,
    val name: String,
    val ownerName: String,
    val phone: String,
    val email: String = "",
    val businessType: BusinessType = BusinessType.GENERAL,
    val currencySymbol: String = "৳",
    val currencyCode: String = "BDT",
    val taxMode: TaxMode = TaxMode.EXCLUSIVE,
    val costingMethod: CostingMethod = CostingMethod.WEIGHTED_AVERAGE,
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
    tableName = "branches",
    foreignKeys = [
        ForeignKey(
            entity = BusinessEntity::class,
            parentColumns = ["id"],
            childColumns = ["businessId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index(value = ["businessId"]),
        Index(value = ["updatedAt"]),
        Index(value = ["syncStatus"])
    ]
)
data class BranchEntity(
    @PrimaryKey val id: String,
    val businessId: String,
    val name: String,
    val code: String,
    val address: String = "",
    val phone: String = "",
    val receiptHeader: String = "",
    val receiptFooter: String = "Thank you for shopping with us!",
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
    tableName = "devices",
    foreignKeys = [
        ForeignKey(
            entity = BranchEntity::class,
            parentColumns = ["id"],
            childColumns = ["branchId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index(value = ["branchId"]),
        Index(value = ["updatedAt"]),
        Index(value = ["syncStatus"])
    ]
)
data class DeviceEntity(
    @PrimaryKey val id: String,
    val businessId: String,
    val branchId: String,
    val name: String,
    val deviceCode: String,
    val registeredAt: Long,
    val lastSeenAt: Long,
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
    tableName = "roles",
    foreignKeys = [
        ForeignKey(
            entity = BusinessEntity::class,
            parentColumns = ["id"],
            childColumns = ["businessId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index(value = ["businessId"]),
        Index(value = ["updatedAt"]),
        Index(value = ["syncStatus"])
    ]
)
data class RoleEntity(
    @PrimaryKey val id: String,
    val businessId: String,
    val branchId: String,
    val name: String,
    val baseRole: UserRole,
    val permissions: Set<Permission>,
    val maxDiscountPercent: Int = 100,
    val isSystem: Boolean = true,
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
    tableName = "users",
    foreignKeys = [
        ForeignKey(
            entity = BranchEntity::class,
            parentColumns = ["id"],
            childColumns = ["branchId"],
            onDelete = ForeignKey.RESTRICT
        ),
        ForeignKey(
            entity = RoleEntity::class,
            parentColumns = ["id"],
            childColumns = ["roleId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index(value = ["branchId"]),
        Index(value = ["roleId"]),
        Index(value = ["phone"]),
        Index(value = ["updatedAt"]),
        Index(value = ["syncStatus"])
    ]
)
data class UserEntity(
    @PrimaryKey val id: String,
    val businessId: String,
    val branchId: String,
    val name: String,
    val phone: String = "",
    val roleId: String,
    val roleType: UserRole,
    val pinHash: String,
    val pinSalt: String,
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
