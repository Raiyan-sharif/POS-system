package com.supperpos.feature.products

import com.supperpos.core.common.Money
import com.supperpos.core.common.UuidV7
import com.supperpos.core.model.AuditLog
import com.supperpos.core.model.Product
import com.supperpos.core.model.ProductBarcode

internal object ProductCatalogHelper {

    fun filterAndSortProducts(
        allProducts: List<Product>,
        ftsMatchIds: Set<String>?,
        query: String,
        selectedCategoryId: String?,
        stockFilter: ProductStockFilter,
        sortOrder: ProductSortOrder
    ): List<Product> {
        val trimmed = query.trim().lowercase()
        val filtered = allProducts.filter { product ->
            matchesProduct(product, ftsMatchIds, trimmed, selectedCategoryId, stockFilter)
        }
        return when (sortOrder) {
            ProductSortOrder.NAME_ASC -> filtered.sortedBy { it.nameEn.lowercase() }
            ProductSortOrder.PRICE_DESC -> filtered.sortedByDescending { it.sellingPrice.minorUnits }
            ProductSortOrder.STOCK_ASC -> filtered.sortedBy { it.currentStock }
        }
    }

    private fun matchesProduct(
        product: Product,
        ftsMatchIds: Set<String>?,
        trimmedQuery: String,
        selectedCategoryId: String?,
        stockFilter: ProductStockFilter
    ): Boolean {
        val matchesQuery = if (trimmedQuery.isEmpty()) {
            true
        } else {
            val ftsHit = ftsMatchIds != null && product.id in ftsMatchIds
            val textHit = listOf(
                product.nameEn,
                product.nameBn,
                product.sku,
                product.primaryBarcode
            ).any { it.contains(trimmedQuery, ignoreCase = true) }
            ftsHit || textHit
        }
        val matchesCategory = selectedCategoryId == null || product.categoryId == selectedCategoryId
        val matchesStock = when (stockFilter) {
            ProductStockFilter.ALL -> true
            ProductStockFilter.LOW_STOCK ->
                product.trackStock && product.isActive && product.currentStock <= product.lowStockAlertLevel
            ProductStockFilter.INACTIVE -> !product.isActive
        }
        return matchesQuery && matchesCategory && matchesStock
    }

    fun validateDraft(draft: ProductEditorDraft): String? {
        val cost = Money.parseMajorOrNull(draft.costPriceText)
        val sell = Money.parseMajorOrNull(draft.sellingPriceText)
        val conversion = draft.purchaseUnitConversion.trim().toDoubleOrNull()
        val lowAlert = draft.lowStockAlertText.trim().toDoubleOrNull()
        return when {
            draft.nameEn.isBlank() -> "Product English name is required"
            draft.sku.isBlank() -> "SKU is required"
            cost == null || cost.minorUnits < 0L -> "Enter a valid non-negative cost price"
            sell == null || sell.minorUnits <= 0L -> "Selling price must be greater than zero"
            conversion == null || conversion <= 0.0 -> "Unit conversion factor must be > 0"
            lowAlert == null || lowAlert < 0.0 -> "Low stock alert level cannot be negative"
            else -> null
        }
    }

    fun buildProductFromDraft(
        draft: ProductEditorDraft,
        state: ProductsUiState,
        now: Long
    ): Triple<Product, List<ProductBarcode>, Double?> {
        val productId = draft.id ?: UuidV7.generate(now)
        val cost = Money.parseMajorOrNull(draft.costPriceText) ?: Money.ZERO
        val sell = Money.parseMajorOrNull(draft.sellingPriceText) ?: Money.ZERO
        val wholesale = Money.parseMajorOrNull(draft.wholesalePriceText) ?: sell
        val mrp = Money.parseMajorOrNull(draft.mrpText) ?: sell
        val conversion = draft.purchaseUnitConversion.trim().toDoubleOrNull()?.takeIf { it > 0.0 } ?: 1.0
        val lowAlert = draft.lowStockAlertText.trim().toDoubleOrNull()?.coerceAtLeast(0.0) ?: 5.0
        val openingStock = if (draft.id == null && draft.trackStock) {
            draft.openingStockText.trim().toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
        } else {
            null
        }
        val product = Product(
            id = productId,
            businessId = state.businessId,
            branchId = state.branchId,
            nameEn = draft.nameEn.trim(),
            nameBn = draft.nameBn.trim(),
            sku = draft.sku.trim(),
            primaryBarcode = draft.primaryBarcode.trim(),
            categoryId = draft.categoryId,
            brandId = draft.brandId,
            unitId = draft.unitId,
            purchaseUnitId = draft.purchaseUnitId,
            purchaseUnitConversion = conversion,
            taxRateId = draft.taxRateId,
            costPrice = cost,
            sellingPrice = sell,
            wholesalePrice = wholesale,
            mrp = mrp,
            trackStock = draft.trackStock,
            trackBatchExpiry = draft.trackBatchExpiry,
            lowStockAlertLevel = lowAlert,
            imageUri = draft.imageUri,
            isActive = draft.isActive,
            createdAt = draft.createdAt ?: now,
            updatedAt = now
        )
        val extraBarcodes = draft.additionalBarcodes
            .map { it.trim() }
            .filter { it.isNotEmpty() && it != product.primaryBarcode }
            .distinct()
            .mapIndexed { idx, code ->
                ProductBarcode(
                    id = UuidV7.generate(now + idx + 1),
                    productId = productId,
                    businessId = state.businessId,
                    barcode = code,
                    createdAt = now
                )
            }
        return Triple(product, extraBarcodes, openingStock)
    }

    fun toDraft(product: Product, barcodes: List<ProductBarcode>): ProductEditorDraft = ProductEditorDraft(
        id = product.id,
        nameEn = product.nameEn,
        nameBn = product.nameBn,
        sku = product.sku,
        primaryBarcode = product.primaryBarcode,
        additionalBarcodes = barcodes.map { it.barcode },
        categoryId = product.categoryId,
        brandId = product.brandId,
        unitId = product.unitId,
        purchaseUnitId = product.purchaseUnitId,
        purchaseUnitConversion = product.purchaseUnitConversion.toString(),
        taxRateId = product.taxRateId,
        costPriceText = product.costPrice.toMajorBigDecimal().toPlainString(),
        sellingPriceText = product.sellingPrice.toMajorBigDecimal().toPlainString(),
        wholesalePriceText = product.wholesalePrice.toMajorBigDecimal().toPlainString(),
        mrpText = product.mrp.toMajorBigDecimal().toPlainString(),
        openingStockText = product.currentStock.toString(),
        lowStockAlertText = product.lowStockAlertLevel.toString(),
        trackStock = product.trackStock,
        trackBatchExpiry = product.trackBatchExpiry,
        isActive = product.isActive,
        imageUri = product.imageUri,
        createdAt = product.createdAt
    )

    fun auditLog(
        state: ProductsUiState,
        now: Long,
        action: String,
        entityType: String,
        entityId: String,
        approverId: String?
    ): AuditLog = AuditLog(
        id = UuidV7.generate(now + 50),
        businessId = state.businessId,
        branchId = state.branchId,
        userId = state.currentUserId,
        deviceId = state.deviceId,
        action = action,
        entityType = entityType,
        entityId = entityId,
        approvedByUserId = approverId,
        createdAt = now
    )
}
