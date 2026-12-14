package com.supperpos.core.database.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Fts4
import androidx.room.Index
import androidx.room.PrimaryKey
import com.supperpos.core.model.SyncStatus

@Entity(
    tableName = "categories",
    indices = [
        Index(value = ["branchId"]),
        Index(value = ["updatedAt"]),
        Index(value = ["syncStatus"])
    ]
)
data class CategoryEntity(
    @PrimaryKey val id: String,
    val businessId: String,
    val branchId: String,
    val nameEn: String,
    val nameBn: String = "",
    val sortOrder: Int = 0,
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
    tableName = "brands",
    indices = [
        Index(value = ["branchId"]),
        Index(value = ["updatedAt"]),
        Index(value = ["syncStatus"])
    ]
)
data class BrandEntity(
    @PrimaryKey val id: String,
    val businessId: String,
    val branchId: String,
    val name: String,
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
    tableName = "units",
    indices = [
        Index(value = ["branchId"]),
        Index(value = ["updatedAt"]),
        Index(value = ["syncStatus"])
    ]
)
data class UnitEntity(
    @PrimaryKey val id: String,
    val businessId: String,
    val branchId: String,
    val name: String,
    val shortName: String,
    val allowDecimal: Boolean = false,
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
    tableName = "tax_rates",
    indices = [
        Index(value = ["branchId"]),
        Index(value = ["updatedAt"]),
        Index(value = ["syncStatus"])
    ]
)
data class TaxRateEntity(
    @PrimaryKey val id: String,
    val businessId: String,
    val branchId: String,
    val name: String,
    val rateBasisPoints: Int,
    val isDefault: Boolean = false,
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
    tableName = "products",
    indices = [
        Index(value = ["branchId"]),
        Index(value = ["categoryId"]),
        Index(value = ["sku"]),
        Index(value = ["primaryBarcode"]),
        Index(value = ["updatedAt"]),
        Index(value = ["syncStatus"]),
        Index(value = ["createdAt"])
    ]
)
data class ProductEntity(
    @PrimaryKey val id: String,
    val businessId: String,
    val branchId: String,
    val nameEn: String,
    val nameBn: String = "",
    val sku: String,
    val primaryBarcode: String = "",
    val categoryId: String? = null,
    val brandId: String? = null,
    val unitId: String? = null,
    val purchaseUnitId: String? = null,
    val purchaseUnitConversion: Double = 1.0,
    val taxRateId: String? = null,
    val costPriceMinor: Long,
    val sellingPriceMinor: Long,
    val wholesalePriceMinor: Long,
    val mrpMinor: Long,
    val trackStock: Boolean = true,
    val trackBatchExpiry: Boolean = false,
    val lowStockAlertLevel: Double = 5.0,
    val imageUri: String? = null,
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

@Fts4(contentEntity = ProductEntity::class)
@Entity(tableName = "products_fts")
data class ProductFtsEntity(val nameEn: String, val nameBn: String, val sku: String, val primaryBarcode: String)

@Entity(
    tableName = "product_variants",
    foreignKeys = [
        ForeignKey(
            entity = ProductEntity::class,
            parentColumns = ["id"],
            childColumns = ["productId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["productId"]),
        Index(value = ["branchId"]),
        Index(value = ["sku"]),
        Index(value = ["barcode"]),
        Index(value = ["updatedAt"]),
        Index(value = ["syncStatus"])
    ]
)
data class ProductVariantEntity(
    @PrimaryKey val id: String,
    val productId: String,
    val businessId: String,
    val branchId: String,
    val name: String,
    val sku: String,
    val barcode: String = "",
    val costPriceMinor: Long,
    val sellingPriceMinor: Long,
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
    tableName = "product_barcodes",
    foreignKeys = [
        ForeignKey(
            entity = ProductEntity::class,
            parentColumns = ["id"],
            childColumns = ["productId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["productId"]),
        Index(value = ["branchId"]),
        Index(value = ["barcode"]),
        Index(value = ["updatedAt"]),
        Index(value = ["syncStatus"])
    ]
)
data class ProductBarcodeEntity(
    @PrimaryKey val id: String,
    val productId: String,
    val variantId: String? = null,
    val businessId: String,
    val branchId: String,
    val barcode: String,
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
    tableName = "batches",
    foreignKeys = [
        ForeignKey(
            entity = ProductEntity::class,
            parentColumns = ["id"],
            childColumns = ["productId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index(value = ["productId"]),
        Index(value = ["branchId"]),
        Index(value = ["expiryDateMillis"]),
        Index(value = ["updatedAt"]),
        Index(value = ["syncStatus"])
    ]
)
data class BatchEntity(
    @PrimaryKey val id: String,
    val businessId: String,
    val branchId: String,
    val productId: String,
    val variantId: String? = null,
    val batchNumber: String,
    val expiryDateMillis: Long?,
    val quantityRemaining: Double,
    val costPriceMinor: Long,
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
    tableName = "price_lists",
    foreignKeys = [
        ForeignKey(
            entity = ProductEntity::class,
            parentColumns = ["id"],
            childColumns = ["productId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["productId"]),
        Index(value = ["branchId"]),
        Index(value = ["updatedAt"]),
        Index(value = ["syncStatus"])
    ]
)
data class PriceListEntity(
    @PrimaryKey val id: String,
    val businessId: String,
    val branchId: String,
    val productId: String,
    val variantId: String? = null,
    val sellingPriceMinor: Long,
    val wholesalePriceMinor: Long,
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
