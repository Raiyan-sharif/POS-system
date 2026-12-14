package com.supperpos.core.data.repository

import com.supperpos.core.common.UuidV7
import com.supperpos.core.data.mapper.toEntity
import com.supperpos.core.database.dao.OutboxDao
import com.supperpos.core.database.dao.ProductDao
import com.supperpos.core.database.dao.StockLedgerDao
import com.supperpos.core.database.entity.StockMovementEntity
import com.supperpos.core.database.entity.StockSummaryEntity
import com.supperpos.core.model.OutboxOperation
import com.supperpos.core.model.Product
import com.supperpos.core.model.ProductBarcode
import com.supperpos.core.model.StockMovementType
import com.supperpos.core.model.SyncStatus

internal object CatalogTransactionHelpers {

    suspend fun syncBarcodesInTx(
        productDao: ProductDao,
        product: Product,
        additionalBarcodes: List<ProductBarcode>,
        replaceAdditionalBarcodes: Boolean,
        deviceId: String,
        userId: String,
        now: Long
    ) {
        if (replaceAdditionalBarcodes) {
            val existing = productDao.getBarcodesForProduct(product.id)
            val retainedIds = additionalBarcodes.map { it.id }.toSet()
            val deleted = existing.filterNot { it.id in retainedIds }.map {
                it.copy(
                    isDeleted = true,
                    version = it.version + 1L,
                    updatedAt = now,
                    syncStatus = SyncStatus.PENDING,
                    deviceId = deviceId,
                    updatedBy = userId
                )
            }
            if (deleted.isNotEmpty()) {
                productDao.upsertBarcodes(deleted)
            }
        }
        if (additionalBarcodes.isNotEmpty()) {
            productDao.upsertBarcodes(
                additionalBarcodes.map { it.toEntity(product.branchId, deviceId, userId, now) }
            )
        }
    }

    suspend fun seedOpeningStockInTx(
        stockLedgerDao: StockLedgerDao,
        outboxDao: OutboxDao,
        businessId: String,
        branchId: String,
        productId: String,
        variantId: String?,
        stockQty: Double,
        unitCostMinor: Long,
        reason: String,
        deviceId: String,
        userId: String,
        now: Long
    ) {
        val movementId = UuidV7.generate(now + if (variantId != null) 1 else 0)
        stockLedgerDao.insertMovement(
            StockMovementEntity(
                id = movementId,
                businessId = businessId,
                branchId = branchId,
                productId = productId,
                variantId = variantId,
                type = StockMovementType.OPENING,
                quantityDelta = stockQty,
                unitCostMinor = unitCostMinor,
                referenceId = variantId ?: productId,
                reason = reason,
                createdAt = now,
                updatedAt = now,
                deviceId = deviceId,
                createdBy = userId,
                updatedBy = userId
            )
        )
        stockLedgerDao.upsertSummary(
            StockSummaryEntity(
                compositeKey = "${branchId}_${productId}_${variantId ?: "base"}",
                businessId = businessId,
                branchId = branchId,
                productId = productId,
                variantId = variantId,
                currentStock = stockQty,
                updatedAt = now
            )
        )
        outboxDao.enqueue(
            OutboxPayloadHelper.createOutboxEntry(
                entityType = "stockMovements",
                entityId = movementId,
                operation = OutboxOperation.CREATE,
                nowMillis = now,
                fields = buildMap {
                    put("productId", productId)
                    put("quantityDelta", stockQty.toString())
                    if (variantId != null) put("variantId", variantId)
                }
            )
        )
    }
}
