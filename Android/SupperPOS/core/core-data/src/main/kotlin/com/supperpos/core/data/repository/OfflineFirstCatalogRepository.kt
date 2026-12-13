package com.supperpos.core.data.repository

import com.supperpos.core.common.TimeProvider
import com.supperpos.core.common.UuidV7
import com.supperpos.core.data.TransactionRunner
import com.supperpos.core.data.mapper.toDomain
import com.supperpos.core.data.mapper.toEntity
import com.supperpos.core.database.dao.CatalogMetadataDao
import com.supperpos.core.database.dao.OutboxDao
import com.supperpos.core.database.dao.ProductDao
import com.supperpos.core.database.dao.StockLedgerDao
import com.supperpos.core.database.entity.StockMovementEntity
import com.supperpos.core.database.entity.StockSummaryEntity
import com.supperpos.core.model.Category
import com.supperpos.core.model.OutboxOperation
import com.supperpos.core.model.Product
import com.supperpos.core.model.ProductBarcode
import com.supperpos.core.model.ProductVariant
import com.supperpos.core.model.StockMovementType
import com.supperpos.core.model.SyncStatus
import com.supperpos.core.model.TaxRate
import com.supperpos.core.model.UnitOfMeasure
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

class OfflineFirstCatalogRepository @Inject constructor(
    private val catalogMetadataDao: CatalogMetadataDao,
    private val productDao: ProductDao,
    private val stockLedgerDao: StockLedgerDao,
    private val outboxDao: OutboxDao,
    private val transactionRunner: TransactionRunner,
    private val timeProvider: TimeProvider
) : CatalogRepository {

    override fun observeCategories(branchId: String): Flow<List<Category>> =
        catalogMetadataDao.observeCategories(branchId).map { list -> list.map { it.toDomain() } }

    override fun observeUnits(branchId: String): Flow<List<UnitOfMeasure>> =
        catalogMetadataDao.observeUnits(branchId).map { list -> list.map { it.toDomain() } }

    override fun observeTaxRates(branchId: String): Flow<List<TaxRate>> =
        catalogMetadataDao.observeTaxRates(branchId).map { list -> list.map { it.toDomain() } }

    override fun observeProducts(branchId: String): Flow<List<Product>> =
        productDao.observeProducts(branchId).map { list -> list.map { it.toDomain() } }

    override fun observeVariants(productId: String): Flow<List<ProductVariant>> =
        productDao.observeVariants(productId).map { list -> list.map { it.toDomain() } }

    override suspend fun searchProducts(branchId: String, query: String, limit: Int): List<Product> {
        val ftsQuery = OutboxPayloadHelper.buildFtsPrefixQuery(query)
        if (ftsQuery.isBlank()) {
            return productDao.observeProducts(branchId).first().take(limit).map { it.toDomain() }
        }
        return productDao.searchProductsFts(branchId, ftsQuery, limit).map { it.toDomain() }
    }

    override suspend fun findProductByBarcode(branchId: String, barcode: String): Product? =
        productDao.findByBarcode(branchId, barcode.trim())?.toDomain()

    override suspend fun getProduct(productId: String): Product? = productDao.getProduct(productId)?.toDomain()

    override suspend fun saveCategory(category: Category, deviceId: String, userId: String) {
        val now = timeProvider.nowMillis()
        transactionRunner.runInTransaction {
            val existing = catalogMetadataDao.getCategory(category.id)
            val operation = if (existing == null) OutboxOperation.CREATE else OutboxOperation.UPDATE
            val entity = category.copy(updatedAt = now, syncStatus = SyncStatus.PENDING)
                .toEntity(deviceId, userId)
            catalogMetadataDao.upsertCategory(entity)
            outboxDao.enqueue(
                OutboxPayloadHelper.createOutboxEntry(
                    entityType = "categories",
                    entityId = entity.id,
                    operation = operation,
                    nowMillis = now,
                    fields = mapOf("nameEn" to entity.nameEn, "nameBn" to entity.nameBn)
                )
            )
        }
    }

    override suspend fun saveUnit(unit: UnitOfMeasure, branchId: String, deviceId: String, userId: String) {
        val now = timeProvider.nowMillis()
        transactionRunner.runInTransaction {
            val entity = unit.copy(updatedAt = now).toEntity(branchId, deviceId, userId)
            catalogMetadataDao.upsertUnit(entity)
            outboxDao.enqueue(
                OutboxPayloadHelper.createOutboxEntry(
                    entityType = "units",
                    entityId = entity.id,
                    operation = OutboxOperation.CREATE,
                    nowMillis = now,
                    fields = mapOf("name" to entity.name, "shortName" to entity.shortName)
                )
            )
        }
    }

    override suspend fun saveTaxRate(taxRate: TaxRate, branchId: String, deviceId: String, userId: String) {
        val now = timeProvider.nowMillis()
        transactionRunner.runInTransaction {
            val existing = catalogMetadataDao.getTaxRate(taxRate.id)
            val operation = if (existing == null) OutboxOperation.CREATE else OutboxOperation.UPDATE
            val entity = taxRate.copy(updatedAt = now).toEntity(branchId, deviceId, userId)
            catalogMetadataDao.upsertTaxRate(entity)
            outboxDao.enqueue(
                OutboxPayloadHelper.createOutboxEntry(
                    entityType = "taxRates",
                    entityId = entity.id,
                    operation = operation,
                    nowMillis = now,
                    fields = mapOf("name" to entity.name, "rateBasisPoints" to entity.rateBasisPoints.toString())
                )
            )
        }
    }

    override suspend fun saveProduct(
        product: Product,
        additionalBarcodes: List<ProductBarcode>,
        initialStock: Double?,
        deviceId: String,
        userId: String
    ) {
        val now = timeProvider.nowMillis()
        transactionRunner.runInTransaction {
            val existing = productDao.getProduct(product.id)
            val operation = if (existing == null) OutboxOperation.CREATE else OutboxOperation.UPDATE
            val nextVersion = (existing?.product?.version ?: 0L) + 1L
            val entity = product.copy(
                updatedAt = now,
                version = nextVersion,
                syncStatus = SyncStatus.PENDING
            ).toEntity(deviceId, userId)
            productDao.upsertProduct(entity)

            if (additionalBarcodes.isNotEmpty()) {
                productDao.upsertBarcodes(
                    additionalBarcodes.map { it.toEntity(product.branchId, deviceId, userId, now) }
                )
            }

            if (shouldSeedOpeningStock(existing == null, initialStock, product)) {
                val stockQty = requireNotNull(initialStock)
                val movementId = UuidV7.generate(now)
                stockLedgerDao.insertMovement(
                    StockMovementEntity(
                        id = movementId,
                        businessId = product.businessId,
                        branchId = product.branchId,
                        productId = product.id,
                        type = StockMovementType.OPENING,
                        quantityDelta = stockQty,
                        unitCostMinor = product.costPrice.minorUnits,
                        referenceId = product.id,
                        reason = "Opening stock",
                        createdAt = now,
                        updatedAt = now,
                        deviceId = deviceId,
                        createdBy = userId,
                        updatedBy = userId
                    )
                )
                stockLedgerDao.upsertSummary(
                    StockSummaryEntity(
                        compositeKey = "${product.branchId}_${product.id}_base",
                        businessId = product.businessId,
                        branchId = product.branchId,
                        productId = product.id,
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
                        fields = mapOf("productId" to product.id, "quantityDelta" to stockQty.toString())
                    )
                )
            }

            outboxDao.enqueue(
                OutboxPayloadHelper.createOutboxEntry(
                    entityType = "products",
                    entityId = entity.id,
                    operation = operation,
                    nowMillis = now,
                    fields = mapOf(
                        "nameEn" to entity.nameEn,
                        "sku" to entity.sku,
                        "sellingPriceMinor" to entity.sellingPriceMinor.toString()
                    )
                )
            )
        }
    }

    override suspend fun softDeleteProduct(productId: String, branchId: String, deviceId: String, userId: String) {
        val now = timeProvider.nowMillis()
        transactionRunner.runInTransaction {
            val existing = productDao.getProduct(productId)?.product ?: return@runInTransaction
            val tombstoned = existing.copy(
                isDeleted = true,
                isActive = false,
                version = existing.version + 1L,
                updatedAt = now,
                syncStatus = SyncStatus.PENDING,
                updatedBy = userId,
                deviceId = deviceId
            )
            productDao.upsertProduct(tombstoned)
            outboxDao.enqueue(
                OutboxPayloadHelper.createOutboxEntry(
                    entityType = "products",
                    entityId = productId,
                    operation = OutboxOperation.DELETE,
                    nowMillis = now,
                    fields = mapOf("branchId" to branchId, "isDeleted" to "true")
                )
            )
        }
    }

    private fun shouldSeedOpeningStock(isNewProduct: Boolean, initialStock: Double?, product: Product): Boolean =
        isNewProduct && product.trackStock && (initialStock ?: 0.0) > 0.0
}
