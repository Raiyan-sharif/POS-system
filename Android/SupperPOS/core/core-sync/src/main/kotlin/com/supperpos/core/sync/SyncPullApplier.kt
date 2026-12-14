package com.supperpos.core.sync

import com.supperpos.core.common.UuidV7
import com.supperpos.core.database.dao.CatalogMetadataDao
import com.supperpos.core.database.dao.CustomerDao
import com.supperpos.core.database.dao.OutboxDao
import com.supperpos.core.database.dao.ProductDao
import com.supperpos.core.database.dao.PurchaseAndSupplierDao
import com.supperpos.core.database.dao.StockLedgerDao
import com.supperpos.core.database.dao.SyncConflictDao
import com.supperpos.core.database.entity.CategoryEntity
import com.supperpos.core.database.entity.CustomerEntity
import com.supperpos.core.database.entity.CustomerLedgerEntryEntity
import com.supperpos.core.database.entity.OutboxEntity
import com.supperpos.core.database.entity.ProductEntity
import com.supperpos.core.database.entity.SettingEntity
import com.supperpos.core.database.entity.StockMovementEntity
import com.supperpos.core.database.entity.StockSummaryEntity
import com.supperpos.core.database.entity.SupplierEntity
import com.supperpos.core.database.entity.SyncConflictEntity
import com.supperpos.core.model.OutboxOperation
import com.supperpos.core.model.PaymentMethod
import com.supperpos.core.model.StockMovementType
import com.supperpos.core.model.SyncStatus
import com.supperpos.core.network.RemoteSyncDocument
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

@Singleton
class SyncPullApplier @Inject constructor(
    private val productDao: ProductDao,
    private val catalogMetadataDao: CatalogMetadataDao,
    private val stockLedgerDao: StockLedgerDao,
    private val customerDao: CustomerDao,
    private val purchaseAndSupplierDao: PurchaseAndSupplierDao,
    private val syncConflictDao: SyncConflictDao,
    private val outboxDao: OutboxDao
) {

    private val json = Json { ignoreUnknownKeys = true }

    /**
     * Applies a page of remote documents to local Room tables. Returns the number of
     * local conflicts newly recorded (for master data with pending local edits).
     */
    suspend fun applyDocuments(
        businessId: String,
        defaultBranchId: String,
        documents: List<RemoteSyncDocument>,
        clockOffsetMillis: Long,
        nowMillis: Long
    ): Int {
        var conflicts = 0
        val affectedStockPairs = linkedSetOf<Triple<String, String, String?>>()
        documents.forEach { doc ->
            conflicts += applySingleDocument(
                businessId = businessId,
                defaultBranchId = defaultBranchId,
                doc = doc,
                clockOffsetMillis = clockOffsetMillis,
                nowMillis = nowMillis,
                affectedStockPairs = affectedStockPairs
            )
        }
        rebuildStockSummaries(businessId, affectedStockPairs, nowMillis)
        return conflicts
    }

    private suspend fun applySingleDocument(
        businessId: String,
        defaultBranchId: String,
        doc: RemoteSyncDocument,
        clockOffsetMillis: Long,
        nowMillis: Long,
        affectedStockPairs: MutableSet<Triple<String, String, String?>>
    ): Int {
        val obj = runCatching { json.parseToJsonElement(doc.payloadJson).jsonObject }.getOrNull() ?: return 0
        val branchId = obj.str("branchId").ifBlank { doc.branchId.ifBlank { defaultBranchId } }
        var conflicts = 0
        when (doc.entityType) {
            "products" -> if (applyProduct(businessId, branchId, doc, obj, clockOffsetMillis, nowMillis)) {
                conflicts = 1
            }
            "categories" -> applyCategory(businessId, branchId, doc, obj)
            "customers" -> if (applyCustomer(businessId, branchId, doc, obj, clockOffsetMillis, nowMillis)) {
                conflicts = 1
            }
            "suppliers" -> applySupplier(businessId, branchId, doc, obj)
            "settings" -> applySetting(businessId, branchId, doc, obj)
            "stockMovements" -> applyStockMovement(businessId, branchId, doc, obj)?.let { affectedStockPairs += it }
            "customerLedger" -> applyCustomerLedger(businessId, branchId, doc, obj)
        }
        return conflicts
    }

    private suspend fun rebuildStockSummaries(
        businessId: String,
        affectedStockPairs: Set<Triple<String, String, String?>>,
        nowMillis: Long
    ) {
        affectedStockPairs.forEach { (branchId, productId, variantId) ->
            val stock = stockLedgerDao.calculateStockFromLedger(branchId, productId, variantId)
            stockLedgerDao.upsertSummary(
                StockSummaryEntity(
                    compositeKey = "${branchId}_${productId}_${variantId ?: "base"}",
                    businessId = businessId,
                    branchId = branchId,
                    productId = productId,
                    variantId = variantId,
                    currentStock = stock,
                    updatedAt = nowMillis
                )
            )
        }
    }

    suspend fun resolveConflict(conflict: SyncConflictEntity, keepLocal: Boolean, note: String, nowMillis: Long) {
        if (keepLocal) {
            outboxDao.enqueue(
                OutboxEntity(
                    id = UuidV7.generate(nowMillis),
                    entityType = conflict.entityType,
                    entityId = conflict.entityId,
                    operation = OutboxOperation.UPDATE,
                    payloadJson = conflict.localPayloadJson,
                    createdAt = nowMillis
                )
            )
        }
        val tag = if (keepLocal) "KEEP_LOCAL" else "KEEP_SERVER"
        val resolvedNote = if (note.isBlank()) tag else "$tag: $note"
        syncConflictDao.markResolved(conflict.id, resolvedNote)
    }

    private suspend fun applyProduct(
        businessId: String,
        branchId: String,
        doc: RemoteSyncDocument,
        obj: JsonObject,
        clockOffsetMillis: Long,
        nowMillis: Long
    ): Boolean {
        val existing = productDao.getProduct(doc.entityId)?.product
        val conflictRecorded = recordProductConflictIfNeeded(existing, doc, clockOffsetMillis, nowMillis)
        val merged = buildMergedProductEntity(businessId, branchId, doc, obj, existing)
        productDao.upsertProduct(merged)
        return conflictRecorded
    }

    private suspend fun recordProductConflictIfNeeded(
        existing: ProductEntity?,
        doc: RemoteSyncDocument,
        clockOffsetMillis: Long,
        nowMillis: Long
    ): Boolean {
        val localAdjusted = existing?.updatedAt?.plus(clockOffsetMillis)
        val hasConflict = existing != null &&
            existing.syncStatus == SyncStatus.PENDING &&
            localAdjusted != doc.serverUpdatedAt
        if (hasConflict) {
            syncConflictDao.insert(
                SyncConflictEntity(
                    id = UuidV7.generate(nowMillis),
                    entityType = "products",
                    entityId = doc.entityId,
                    localPayloadJson = buildProductLocalJson(existing!!, localAdjusted!! > doc.serverUpdatedAt),
                    serverPayloadJson = doc.payloadJson,
                    localUpdatedAt = existing.updatedAt,
                    serverUpdatedAt = doc.serverUpdatedAt,
                    createdAt = nowMillis
                )
            )
        }
        return hasConflict
    }

    private fun buildMergedProductEntity(
        businessId: String,
        branchId: String,
        doc: RemoteSyncDocument,
        obj: JsonObject,
        existing: ProductEntity?
    ): ProductEntity {
        val resolvedName = obj.str("name").ifBlank { obj.str("nameEn") }
        val resolvedSelling = obj.longVal("sellingPriceMinor") ?: existing?.sellingPriceMinor ?: 0L
        val resolvedCost = obj.longVal("costPriceMinor") ?: existing?.costPriceMinor ?: 0L
        val base = existing ?: ProductEntity(
            id = doc.entityId,
            businessId = businessId,
            branchId = branchId,
            nameEn = resolvedName.ifBlank { "Product" },
            sku = obj.str("sku").ifBlank { doc.entityId.take(8) },
            costPriceMinor = resolvedCost,
            sellingPriceMinor = resolvedSelling,
            wholesalePriceMinor = obj.longVal("wholesalePriceMinor") ?: resolvedSelling,
            mrpMinor = obj.longVal("mrpMinor") ?: resolvedSelling,
            createdAt = doc.clientUpdatedAt,
            updatedAt = doc.clientUpdatedAt
        )
        return base.copy(
            nameEn = resolvedName.ifBlank { base.nameEn },
            nameBn = obj.str("nameBn").ifBlank { base.nameBn },
            sku = obj.str("sku").ifBlank { base.sku },
            sellingPriceMinor = resolvedSelling,
            costPriceMinor = resolvedCost,
            lowStockAlertLevel = obj.doubleVal("lowStockAlertLevel") ?: base.lowStockAlertLevel,
            isDeleted = doc.isDeleted || (obj.boolVal("isDeleted") ?: false),
            updatedAt = doc.clientUpdatedAt,
            serverUpdatedAt = doc.serverUpdatedAt,
            version = doc.version,
            syncStatus = SyncStatus.SYNCED
        )
    }

    private suspend fun applyCustomer(
        businessId: String,
        branchId: String,
        doc: RemoteSyncDocument,
        obj: JsonObject,
        clockOffsetMillis: Long,
        nowMillis: Long
    ): Boolean {
        val existing = customerDao.getCustomerWithDue(doc.entityId)?.customer
        var conflictRecorded = false
        if (existing != null && existing.syncStatus == SyncStatus.PENDING) {
            val localAdjusted = existing.updatedAt + clockOffsetMillis
            if (localAdjusted != doc.serverUpdatedAt) {
                conflictRecorded = true
                syncConflictDao.insert(
                    SyncConflictEntity(
                        id = UuidV7.generate(nowMillis),
                        entityType = "customers",
                        entityId = doc.entityId,
                        localPayloadJson = """{"id":"${existing.id}",""" +
                            """"name":"${existing.name}","phone":"${existing.phone}"}""",
                        serverPayloadJson = doc.payloadJson,
                        localUpdatedAt = existing.updatedAt,
                        serverUpdatedAt = doc.serverUpdatedAt,
                        createdAt = nowMillis
                    )
                )
            }
        }
        val merged = (
            existing ?: CustomerEntity(
                id = doc.entityId,
                businessId = businessId,
                branchId = branchId,
                name = obj.str("name"),
                phone = obj.str("phone"),
                createdAt = doc.clientUpdatedAt,
                updatedAt = doc.clientUpdatedAt
            )
            ).copy(
            name = obj.str("name").ifBlank { existing?.name ?: "Customer" },
            phone = obj.str("phone").ifBlank { existing?.phone.orEmpty() },
            address = obj.str("address").ifBlank { existing?.address.orEmpty() },
            creditLimitMinor = obj.longVal("creditLimitMinor") ?: (existing?.creditLimitMinor ?: 0L),
            isDeleted = doc.isDeleted,
            updatedAt = doc.clientUpdatedAt,
            serverUpdatedAt = doc.serverUpdatedAt,
            version = doc.version,
            syncStatus = SyncStatus.SYNCED
        )
        customerDao.upsertCustomer(merged)
        return conflictRecorded
    }

    private suspend fun applyCategory(businessId: String, branchId: String, doc: RemoteSyncDocument, obj: JsonObject) {
        val name = obj.str("name").ifBlank { obj.str("nameEn").ifBlank { "Category" } }
        catalogMetadataDao.upsertCategory(
            CategoryEntity(
                id = doc.entityId,
                businessId = businessId,
                branchId = branchId,
                nameEn = name,
                isDeleted = doc.isDeleted,
                createdAt = doc.clientUpdatedAt,
                updatedAt = doc.clientUpdatedAt,
                serverUpdatedAt = doc.serverUpdatedAt,
                version = doc.version,
                syncStatus = SyncStatus.SYNCED
            )
        )
    }

    private suspend fun applySupplier(businessId: String, branchId: String, doc: RemoteSyncDocument, obj: JsonObject) {
        val existing = purchaseAndSupplierDao.getSupplierWithBalance(doc.entityId)?.supplier
        purchaseAndSupplierDao.upsertSupplier(
            (
                existing ?: SupplierEntity(
                    id = doc.entityId,
                    businessId = businessId,
                    branchId = branchId,
                    name = obj.str("name"),
                    phone = obj.str("phone"),
                    createdAt = doc.clientUpdatedAt,
                    updatedAt = doc.clientUpdatedAt
                )
                ).copy(
                name = obj.str("name").ifBlank { existing?.name ?: "Supplier" },
                phone = obj.str("phone").ifBlank { existing?.phone.orEmpty() },
                isDeleted = doc.isDeleted,
                updatedAt = doc.clientUpdatedAt,
                serverUpdatedAt = doc.serverUpdatedAt,
                version = doc.version,
                syncStatus = SyncStatus.SYNCED
            )
        )
    }

    private suspend fun applySetting(businessId: String, branchId: String, doc: RemoteSyncDocument, obj: JsonObject) {
        val key = obj.str("key").ifBlank { doc.entityId }
        val value = obj.str("value")
        catalogMetadataDao.upsertSetting(
            SettingEntity(
                compositeKey = "${branchId}_$key",
                key = key,
                businessId = businessId,
                branchId = branchId,
                value = value,
                createdAt = doc.clientUpdatedAt,
                updatedAt = doc.clientUpdatedAt,
                serverUpdatedAt = doc.serverUpdatedAt,
                version = doc.version,
                syncStatus = SyncStatus.SYNCED
            )
        )
    }

    private suspend fun applyStockMovement(
        businessId: String,
        branchId: String,
        doc: RemoteSyncDocument,
        obj: JsonObject
    ): Triple<String, String, String?>? {
        val productId = obj.str("productId")
        val delta = obj.doubleVal("quantityDelta")
        if (productId.isBlank() || delta == null) return null
        val variantId = obj.str("variantId").ifBlank { null }
        val type = runCatching { StockMovementType.valueOf(obj.str("type")) }
            .getOrDefault(if (delta >= 0.0) StockMovementType.ADJUSTMENT_IN else StockMovementType.SALE)
        stockLedgerDao.insertMovement(
            StockMovementEntity(
                id = doc.entityId,
                businessId = businessId,
                branchId = branchId,
                productId = productId,
                variantId = variantId,
                type = type,
                quantityDelta = delta,
                unitCostMinor = obj.longVal("unitCostMinor") ?: 0L,
                referenceId = obj.str("referenceId"),
                reason = obj.str("reason").ifBlank { "Synced movement" },
                createdAt = doc.clientUpdatedAt,
                updatedAt = doc.clientUpdatedAt,
                serverUpdatedAt = doc.serverUpdatedAt,
                version = doc.version,
                syncStatus = SyncStatus.SYNCED
            )
        )
        return Triple(branchId, productId, variantId)
    }

    private suspend fun applyCustomerLedger(
        businessId: String,
        branchId: String,
        doc: RemoteSyncDocument,
        obj: JsonObject
    ) {
        val customerId = obj.str("customerId").ifBlank { return }
        val amountMinor = obj.longVal("amountMinor") ?: return
        val method = obj.str("method").let { m ->
            if (m.isBlank()) null else runCatching { PaymentMethod.valueOf(m) }.getOrNull()
        }
        customerDao.insertLedgerEntry(
            CustomerLedgerEntryEntity(
                id = doc.entityId,
                customerId = customerId,
                businessId = businessId,
                branchId = branchId,
                entryType = obj.str("entryType").ifBlank { "SYNC" },
                amountMinor = amountMinor,
                method = method,
                referenceId = obj.str("referenceId"),
                note = obj.str("note"),
                createdAt = doc.clientUpdatedAt,
                updatedAt = doc.clientUpdatedAt,
                serverUpdatedAt = doc.serverUpdatedAt,
                version = doc.version,
                syncStatus = SyncStatus.SYNCED
            )
        )
    }

    private fun buildProductLocalJson(entity: ProductEntity, localWasNewer: Boolean): String =
        """{"id":"${entity.id}","nameEn":"${entity.nameEn}",""" +
            """"sellingPriceMinor":${entity.sellingPriceMinor},"localNewer":$localWasNewer}"""

    private fun JsonObject.str(key: String): String =
        runCatching { this[key]?.jsonPrimitive?.content.orEmpty() }.getOrDefault("")

    private fun JsonObject.longVal(key: String): Long? =
        runCatching { this[key]?.jsonPrimitive?.longOrNull ?: this[key]?.jsonPrimitive?.content?.toLongOrNull() }
            .getOrNull()

    private fun JsonObject.doubleVal(key: String): Double? =
        runCatching { this[key]?.jsonPrimitive?.doubleOrNull ?: this[key]?.jsonPrimitive?.content?.toDoubleOrNull() }
            .getOrNull()

    private fun JsonObject.boolVal(key: String): Boolean? =
        runCatching { this[key]?.jsonPrimitive?.booleanOrNull }.getOrNull()
}
