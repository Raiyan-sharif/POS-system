package com.supperpos.core.data.mapper

import com.supperpos.core.common.Money
import com.supperpos.core.database.dao.ProductWithStockRow
import com.supperpos.core.database.dao.VariantWithStockRow
import com.supperpos.core.database.entity.BrandEntity
import com.supperpos.core.database.entity.CategoryEntity
import com.supperpos.core.database.entity.ProductBarcodeEntity
import com.supperpos.core.database.entity.ProductEntity
import com.supperpos.core.database.entity.ProductVariantEntity
import com.supperpos.core.database.entity.SettingEntity
import com.supperpos.core.database.entity.TaxRateEntity
import com.supperpos.core.database.entity.UnitEntity
import com.supperpos.core.model.Brand
import com.supperpos.core.model.Category
import com.supperpos.core.model.Product
import com.supperpos.core.model.ProductBarcode
import com.supperpos.core.model.ProductVariant
import com.supperpos.core.model.StoreSetting
import com.supperpos.core.model.TaxRate
import com.supperpos.core.model.UnitOfMeasure

fun CategoryEntity.toDomain(): Category = Category(
    id = id,
    businessId = businessId,
    branchId = branchId,
    nameEn = nameEn,
    nameBn = nameBn,
    sortOrder = sortOrder,
    isActive = isActive,
    createdAt = createdAt,
    updatedAt = updatedAt,
    syncStatus = syncStatus
)

fun Category.toEntity(deviceId: String, userId: String): CategoryEntity = CategoryEntity(
    id = id,
    businessId = businessId,
    branchId = branchId,
    nameEn = nameEn,
    nameBn = nameBn,
    sortOrder = sortOrder,
    isActive = isActive,
    createdAt = createdAt,
    updatedAt = updatedAt,
    syncStatus = syncStatus,
    deviceId = deviceId,
    createdBy = userId,
    updatedBy = userId
)

fun BrandEntity.toDomain(): Brand = Brand(
    id = id,
    businessId = businessId,
    branchId = branchId,
    name = name,
    isActive = isActive,
    createdAt = createdAt,
    updatedAt = updatedAt,
    syncStatus = syncStatus
)

fun Brand.toEntity(branchId: String, deviceId: String, userId: String): BrandEntity = BrandEntity(
    id = id,
    businessId = businessId,
    branchId = branchId.ifBlank { this.branchId },
    name = name,
    isActive = isActive,
    createdAt = createdAt,
    updatedAt = updatedAt,
    syncStatus = syncStatus,
    deviceId = deviceId,
    createdBy = userId,
    updatedBy = userId
)

fun UnitEntity.toDomain(): UnitOfMeasure = UnitOfMeasure(
    id = id,
    businessId = businessId,
    name = name,
    shortName = shortName,
    allowDecimal = allowDecimal,
    createdAt = createdAt,
    updatedAt = updatedAt
)

fun UnitOfMeasure.toEntity(branchId: String, deviceId: String, userId: String): UnitEntity = UnitEntity(
    id = id,
    businessId = businessId,
    branchId = branchId,
    name = name,
    shortName = shortName,
    allowDecimal = allowDecimal,
    createdAt = createdAt,
    updatedAt = updatedAt,
    deviceId = deviceId,
    createdBy = userId,
    updatedBy = userId
)

fun TaxRateEntity.toDomain(): TaxRate = TaxRate(
    id = id,
    businessId = businessId,
    name = name,
    rateBasisPoints = rateBasisPoints,
    isDefault = isDefault,
    isActive = isActive,
    createdAt = createdAt,
    updatedAt = updatedAt
)

fun TaxRate.toEntity(branchId: String, deviceId: String, userId: String): TaxRateEntity = TaxRateEntity(
    id = id,
    businessId = businessId,
    branchId = branchId,
    name = name,
    rateBasisPoints = rateBasisPoints,
    isDefault = isDefault,
    isActive = isActive,
    createdAt = createdAt,
    updatedAt = updatedAt,
    deviceId = deviceId,
    createdBy = userId,
    updatedBy = userId
)

fun ProductWithStockRow.toDomain(): Product = Product(
    id = product.id,
    businessId = product.businessId,
    branchId = product.branchId,
    nameEn = product.nameEn,
    nameBn = product.nameBn,
    sku = product.sku,
    primaryBarcode = product.primaryBarcode,
    categoryId = product.categoryId,
    brandId = product.brandId,
    unitId = product.unitId,
    purchaseUnitId = product.purchaseUnitId,
    purchaseUnitConversion = product.purchaseUnitConversion,
    taxRateId = product.taxRateId,
    costPrice = Money(product.costPriceMinor),
    sellingPrice = Money(product.sellingPriceMinor),
    wholesalePrice = Money(product.wholesalePriceMinor),
    mrp = Money(product.mrpMinor),
    trackStock = product.trackStock,
    trackBatchExpiry = product.trackBatchExpiry,
    lowStockAlertLevel = product.lowStockAlertLevel,
    imageUri = product.imageUri,
    isActive = product.isActive,
    isDeleted = product.isDeleted,
    currentStock = currentStock ?: 0.0,
    version = product.version,
    createdAt = product.createdAt,
    updatedAt = product.updatedAt,
    syncStatus = product.syncStatus
)

fun Product.toEntity(deviceId: String, userId: String): ProductEntity = ProductEntity(
    id = id,
    businessId = businessId,
    branchId = branchId,
    nameEn = nameEn,
    nameBn = nameBn,
    sku = sku,
    primaryBarcode = primaryBarcode,
    categoryId = categoryId,
    brandId = brandId,
    unitId = unitId,
    purchaseUnitId = purchaseUnitId,
    purchaseUnitConversion = purchaseUnitConversion,
    taxRateId = taxRateId,
    costPriceMinor = costPrice.minorUnits,
    sellingPriceMinor = sellingPrice.minorUnits,
    wholesalePriceMinor = wholesalePrice.minorUnits,
    mrpMinor = mrp.minorUnits,
    trackStock = trackStock,
    trackBatchExpiry = trackBatchExpiry,
    lowStockAlertLevel = lowStockAlertLevel,
    imageUri = imageUri,
    isActive = isActive,
    isDeleted = isDeleted,
    version = version,
    createdAt = createdAt,
    updatedAt = updatedAt,
    syncStatus = syncStatus,
    deviceId = deviceId,
    createdBy = userId,
    updatedBy = userId
)

fun VariantWithStockRow.toDomain(): ProductVariant = ProductVariant(
    id = variant.id,
    productId = variant.productId,
    businessId = variant.businessId,
    branchId = variant.branchId,
    name = variant.name,
    sku = variant.sku,
    barcode = variant.barcode,
    costPrice = Money(variant.costPriceMinor),
    sellingPrice = Money(variant.sellingPriceMinor),
    isActive = variant.isActive,
    currentStock = currentStock ?: 0.0,
    createdAt = variant.createdAt,
    updatedAt = variant.updatedAt
)

fun ProductVariant.toEntity(deviceId: String, userId: String): ProductVariantEntity = ProductVariantEntity(
    id = id,
    productId = productId,
    businessId = businessId,
    branchId = branchId,
    name = name,
    sku = sku,
    barcode = barcode,
    costPriceMinor = costPrice.minorUnits,
    sellingPriceMinor = sellingPrice.minorUnits,
    isActive = isActive,
    createdAt = createdAt,
    updatedAt = updatedAt,
    deviceId = deviceId,
    createdBy = userId,
    updatedBy = userId
)

fun ProductBarcodeEntity.toDomain(): ProductBarcode = ProductBarcode(
    id = id,
    productId = productId,
    variantId = variantId,
    businessId = businessId,
    barcode = barcode,
    createdAt = createdAt
)

fun ProductBarcode.toEntity(branchId: String, deviceId: String, userId: String, nowMillis: Long): ProductBarcodeEntity =
    ProductBarcodeEntity(
        id = id,
        productId = productId,
        variantId = variantId,
        businessId = businessId,
        branchId = branchId,
        barcode = barcode,
        createdAt = createdAt,
        updatedAt = nowMillis,
        deviceId = deviceId,
        createdBy = userId,
        updatedBy = userId
    )

fun SettingEntity.toDomain(): StoreSetting = StoreSetting(
    key = key,
    businessId = businessId,
    branchId = branchId,
    value = value,
    updatedAt = updatedAt,
    syncStatus = syncStatus
)

fun StoreSetting.toEntity(deviceId: String, userId: String): SettingEntity = SettingEntity(
    compositeKey = "${branchId}_$key",
    key = key,
    businessId = businessId,
    branchId = branchId,
    value = value,
    createdAt = updatedAt,
    updatedAt = updatedAt,
    syncStatus = syncStatus,
    deviceId = deviceId,
    createdBy = userId,
    updatedBy = userId
)
