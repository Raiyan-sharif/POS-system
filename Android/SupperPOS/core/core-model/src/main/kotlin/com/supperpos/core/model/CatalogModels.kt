package com.supperpos.core.model

import com.supperpos.core.common.Money

data class Category(
    val id: String,
    val businessId: String,
    val branchId: String,
    val nameEn: String,
    val nameBn: String = "",
    val sortOrder: Int = 0,
    val isActive: Boolean = true,
    val createdAt: Long,
    val updatedAt: Long,
    val syncStatus: SyncStatus = SyncStatus.PENDING
)

data class Brand(
    val id: String,
    val businessId: String,
    val branchId: String = "",
    val name: String,
    val isActive: Boolean = true,
    val createdAt: Long,
    val updatedAt: Long,
    val syncStatus: SyncStatus = SyncStatus.PENDING
)

data class UnitOfMeasure(
    val id: String,
    val businessId: String,
    val name: String,
    val shortName: String,
    val allowDecimal: Boolean = false,
    val createdAt: Long,
    val updatedAt: Long
)

data class TaxRate(
    val id: String,
    val businessId: String,
    val name: String,
    val rateBasisPoints: Int,
    val isDefault: Boolean = false,
    val isActive: Boolean = true,
    val createdAt: Long,
    val updatedAt: Long
)

data class Product(
    val id: String,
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
    val costPrice: Money,
    val sellingPrice: Money,
    val wholesalePrice: Money = sellingPrice,
    val mrp: Money = sellingPrice,
    val trackStock: Boolean = true,
    val trackBatchExpiry: Boolean = false,
    val lowStockAlertLevel: Double = 5.0,
    val imageUri: String? = null,
    val isActive: Boolean = true,
    val isDeleted: Boolean = false,
    val currentStock: Double = 0.0,
    val version: Long = 1L,
    val createdAt: Long,
    val updatedAt: Long,
    val syncStatus: SyncStatus = SyncStatus.PENDING
)

data class ProductVariant(
    val id: String,
    val productId: String,
    val businessId: String,
    val branchId: String,
    val name: String,
    val sku: String,
    val barcode: String = "",
    val costPrice: Money,
    val sellingPrice: Money,
    val isActive: Boolean = true,
    val currentStock: Double = 0.0,
    val createdAt: Long,
    val updatedAt: Long
)

data class ProductBarcode(
    val id: String,
    val productId: String,
    val variantId: String? = null,
    val businessId: String,
    val barcode: String,
    val createdAt: Long
)

data class StoreSetting(
    val key: String,
    val businessId: String,
    val branchId: String,
    val value: String,
    val updatedAt: Long,
    val syncStatus: SyncStatus = SyncStatus.PENDING
)
