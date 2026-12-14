package com.supperpos.core.data.repository

import com.supperpos.core.common.TimeProvider
import com.supperpos.core.data.TransactionRunner
import com.supperpos.core.data.mapper.toDomain
import com.supperpos.core.data.mapper.toEntity
import com.supperpos.core.database.dao.CatalogMetadataDao
import com.supperpos.core.database.dao.OutboxDao
import com.supperpos.core.database.dao.ProductDao
import com.supperpos.core.database.dao.StockLedgerDao
import com.supperpos.core.model.Brand
import com.supperpos.core.model.Category
import com.supperpos.core.model.OutboxOperation
import com.supperpos.core.model.Product
import com.supperpos.core.model.ProductBarcode
import com.supperpos.core.model.ProductVariant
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

    override fun observeBrands(branchId: String): Flow<List<Brand>> =
        catalogMetadataDao.observeBrands(branchId).map { list -> list.map { it.toDomain() } }

    override fun observeUnits(branchId: String): Flow<List<UnitOfMeasure>> =
        catalogMetadataDao.observeUnits(branchId).map { list -> list.map { it.toDomain() } }

    override fun observeTaxRates(branchId: String): Flow<List<TaxRate>> =
        catalogMetadataDao.observeTaxRates(branchId).map { list -> list.map { it.toDomain() } }

    override fun observeProducts(branchId: String): Flow<List<Product>> =
        productDao.observeProducts(branchId).map { list -> list.map { it.toDomain() } }

    override fun observeVariants(productId: String): Flow<List<ProductVariant>> =
        productDao.observeVariantsWithStock(productId).map { list -> list.map { it.toDomain() } }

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

    override suspend fun getBarcodesForProduct(productId: String): List<ProductBarcode> =
        productDao.getBarcodesForProduct(productId).map { it.toDomain() }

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

    override suspend fun softDeleteCategory(categoryId: String, branchId: String, deviceId: String, userId: String) {
        val now = timeProvider.nowMillis()
        transactionRunner.runInTransaction {
            val existing = catalogMetadataDao.getCategory(categoryId) ?: return@runInTransaction
            val tombstoned = existing.copy(
                isDeleted = true,
                isActive = false,
                version = existing.version + 1L,
                updatedAt = now,
                syncStatus = SyncStatus.PENDING,
                updatedBy = userId,
                deviceId = deviceId
            )
            catalogMetadataDao.upsertCategory(tombstoned)
            outboxDao.enqueue(
                OutboxPayloadHelper.createOutboxEntry(
                    entityType = "categories",
                    entityId = categoryId,
                    operation = OutboxOperation.DELETE,
                    nowMillis = now,
                    fields = mapOf("branchId" to branchId, "isDeleted" to "true")
                )
            )
        }
    }

    override suspend fun saveBrand(brand: Brand, branchId: String, deviceId: String, userId: String) {
        val now = timeProvider.nowMillis()
        transactionRunner.runInTransaction {
            val existing = catalogMetadataDao.getBrand(brand.id)
            val operation = if (existing == null) OutboxOperation.CREATE else OutboxOperation.UPDATE
            val entity = brand.copy(updatedAt = now, syncStatus = SyncStatus.PENDING)
                .toEntity(branchId, deviceId, userId)
            catalogMetadataDao.upsertBrand(entity)
            outboxDao.enqueue(
                OutboxPayloadHelper.createOutboxEntry(
                    entityType = "brands",
                    entityId = entity.id,
                    operation = operation,
                    nowMillis = now,
                    fields = mapOf("name" to entity.name)
                )
            )
        }
    }

    override suspend fun saveUnit(unit: UnitOfMeasure, branchId: String, deviceId: String, userId: String) {
        val now = timeProvider.nowMillis()
        transactionRunner.runInTransaction {
            val existing = catalogMetadataDao.getUnit(unit.id)
            val operation = if (existing == null) OutboxOperation.CREATE else OutboxOperation.UPDATE
            val entity = unit.copy(updatedAt = now).toEntity(branchId, deviceId, userId)
            catalogMetadataDao.upsertUnit(entity)
            outboxDao.enqueue(
                OutboxPayloadHelper.createOutboxEntry(
                    entityType = "units",
                    entityId = entity.id,
                    operation = operation,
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
        userId: String,
        replaceAdditionalBarcodes: Boolean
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

            CatalogTransactionHelpers.syncBarcodesInTx(
                productDao = productDao,
                product = product,
                additionalBarcodes = additionalBarcodes,
                replaceAdditionalBarcodes = replaceAdditionalBarcodes,
                deviceId = deviceId,
                userId = userId,
                now = now
            )

            if (existing == null && product.trackStock && (initialStock ?: 0.0) > 0.0) {
                CatalogTransactionHelpers.seedOpeningStockInTx(
                    stockLedgerDao = stockLedgerDao,
                    outboxDao = outboxDao,
                    businessId = product.businessId,
                    branchId = product.branchId,
                    productId = product.id,
                    variantId = null,
                    stockQty = requireNotNull(initialStock),
                    unitCostMinor = product.costPrice.minorUnits,
                    reason = "Opening stock",
                    deviceId = deviceId,
                    userId = userId,
                    now = now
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

    override suspend fun saveVariant(variant: ProductVariant, initialStock: Double?, deviceId: String, userId: String) {
        val now = timeProvider.nowMillis()
        transactionRunner.runInTransaction {
            val existing = productDao.getVariant(variant.id)
            val operation = if (existing == null) OutboxOperation.CREATE else OutboxOperation.UPDATE
            val entity = variant.copy(updatedAt = now).toEntity(deviceId, userId).copy(
                version = (existing?.variant?.version ?: 0L) + 1L
            )
            productDao.upsertVariant(entity)

            if (existing == null && (initialStock ?: 0.0) > 0.0) {
                CatalogTransactionHelpers.seedOpeningStockInTx(
                    stockLedgerDao = stockLedgerDao,
                    outboxDao = outboxDao,
                    businessId = variant.businessId,
                    branchId = variant.branchId,
                    productId = variant.productId,
                    variantId = variant.id,
                    stockQty = requireNotNull(initialStock),
                    unitCostMinor = variant.costPrice.minorUnits,
                    reason = "Variant opening stock",
                    deviceId = deviceId,
                    userId = userId,
                    now = now
                )
            }

            outboxDao.enqueue(
                OutboxPayloadHelper.createOutboxEntry(
                    entityType = "productVariants",
                    entityId = entity.id,
                    operation = operation,
                    nowMillis = now,
                    fields = mapOf("productId" to entity.productId, "sku" to entity.sku)
                )
            )
        }
    }

    override suspend fun softDeleteVariant(variantId: String, branchId: String, deviceId: String, userId: String) {
        val now = timeProvider.nowMillis()
        transactionRunner.runInTransaction {
            val existing = productDao.getVariant(variantId)?.variant ?: return@runInTransaction
            val tombstoned = existing.copy(
                isDeleted = true,
                isActive = false,
                version = existing.version + 1L,
                updatedAt = now,
                syncStatus = SyncStatus.PENDING,
                updatedBy = userId,
                deviceId = deviceId
            )
            productDao.upsertVariant(tombstoned)
            outboxDao.enqueue(
                OutboxPayloadHelper.createOutboxEntry(
                    entityType = "productVariants",
                    entityId = variantId,
                    operation = OutboxOperation.DELETE,
                    nowMillis = now,
                    fields = mapOf("branchId" to branchId, "isDeleted" to "true")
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
}
