package com.supperpos.core.sync

import com.supperpos.core.common.AppResult
import com.supperpos.core.common.TimeProvider
import com.supperpos.core.data.TransactionRunner
import com.supperpos.core.database.dao.CatalogMetadataDao
import com.supperpos.core.database.dao.CustomerDao
import com.supperpos.core.database.dao.CustomerWithDueRow
import com.supperpos.core.database.dao.ExpenseDao
import com.supperpos.core.database.dao.OutboxDao
import com.supperpos.core.database.dao.ProductDao
import com.supperpos.core.database.dao.ProductWithStockRow
import com.supperpos.core.database.dao.PurchaseAndSupplierDao
import com.supperpos.core.database.dao.StockLedgerDao
import com.supperpos.core.database.dao.SupplierWithBalanceRow
import com.supperpos.core.database.dao.SyncConflictDao
import com.supperpos.core.database.dao.VariantWithStockRow
import com.supperpos.core.database.entity.BatchEntity
import com.supperpos.core.database.entity.BrandEntity
import com.supperpos.core.database.entity.CategoryEntity
import com.supperpos.core.database.entity.CouponEntity
import com.supperpos.core.database.entity.CustomerEntity
import com.supperpos.core.database.entity.CustomerGroupEntity
import com.supperpos.core.database.entity.CustomerLedgerEntryEntity
import com.supperpos.core.database.entity.ExpenseCategoryEntity
import com.supperpos.core.database.entity.ExpenseEntity
import com.supperpos.core.database.entity.LoyaltyTransactionEntity
import com.supperpos.core.database.entity.OutboxEntity
import com.supperpos.core.database.entity.ProductBarcodeEntity
import com.supperpos.core.database.entity.ProductEntity
import com.supperpos.core.database.entity.ProductVariantEntity
import com.supperpos.core.database.entity.PurchaseEntity
import com.supperpos.core.database.entity.PurchaseItemEntity
import com.supperpos.core.database.entity.SettingEntity
import com.supperpos.core.database.entity.StockMovementEntity
import com.supperpos.core.database.entity.StockSummaryEntity
import com.supperpos.core.database.entity.SupplierEntity
import com.supperpos.core.database.entity.SupplierLedgerEntryEntity
import com.supperpos.core.database.entity.SupplierPaymentEntity
import com.supperpos.core.database.entity.SyncConflictEntity
import com.supperpos.core.database.entity.SyncCursorEntity
import com.supperpos.core.database.entity.TaxRateEntity
import com.supperpos.core.database.entity.UnitEntity
import com.supperpos.core.network.CloudBackupMeta
import com.supperpos.core.network.PullPageResult
import com.supperpos.core.network.PushResultItem
import com.supperpos.core.network.RemoteSyncDocument
import com.supperpos.core.network.SyncMutationDto
import com.supperpos.core.network.SyncRemoteDataSource
import java.io.File
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

class FakeTimeProvider(var currentMillis: Long = 1_700_000_000_000L) : TimeProvider {
    override fun nowMillis(): Long = currentMillis
}

class ImmediateTransactionRunner : TransactionRunner {
    override suspend fun <T> runInTransaction(block: suspend () -> T): T = block()
}

class FakeNetworkStateProvider(online: Boolean = true, unmetered: Boolean = true) : NetworkStateProvider {
    private val _isOnline = MutableStateFlow(online)
    private val _isUnmetered = MutableStateFlow(unmetered)
    private val listeners = mutableListOf<() -> Unit>()

    override val isOnline: StateFlow<Boolean> = _isOnline.asStateFlow()
    override val isUnmetered: StateFlow<Boolean> = _isUnmetered.asStateFlow()

    override fun addOnRegainedListener(listener: () -> Unit) {
        listeners += listener
    }

    fun setConnectivity(online: Boolean, unmetered: Boolean = true) {
        val regained = !_isOnline.value && online
        _isOnline.value = online
        _isUnmetered.value = unmetered
        if (regained) listeners.forEach { it() }
    }
}

class FakeOutboxDao : OutboxDao {
    private val items = linkedMapOf<String, OutboxEntity>()
    private val flow = MutableStateFlow<List<OutboxEntity>>(emptyList())

    private fun emit() {
        flow.value = items.values.sortedBy { it.createdAt }
    }

    override suspend fun enqueue(item: OutboxEntity) {
        items[item.id] = item
        emit()
    }

    override suspend fun enqueueAll(items: List<OutboxEntity>) {
        items.forEach { this.items[it.id] = it }
        emit()
    }

    override suspend fun getPendingBatch(limit: Int): List<OutboxEntity> = flow.value.take(limit)

    override suspend fun deleteByIds(ids: List<String>) {
        ids.forEach { items.remove(it) }
        emit()
    }

    override suspend fun recordFailure(id: String, error: String) {
        items[id]?.let { existing ->
            items[id] = existing.copy(attempts = existing.attempts + 1, lastError = error)
            emit()
        }
    }

    override fun observePendingCount(): Flow<Int> = flow.map { it.size }
    override suspend fun getPendingCount(): Int = items.size
    fun allItems(): List<OutboxEntity> = flow.value
}

class FakeSyncConflictDao : SyncConflictDao {
    private val conflicts = linkedMapOf<String, SyncConflictEntity>()
    private val cursors = linkedMapOf<String, SyncCursorEntity>()
    private val flow = MutableStateFlow<List<SyncConflictEntity>>(emptyList())

    override suspend fun insert(conflict: SyncConflictEntity) {
        conflicts[conflict.id] = conflict
        flow.value = conflicts.values.filter { !it.resolved }
    }

    override fun observeUnresolved(): Flow<List<SyncConflictEntity>> = flow.asStateFlow()
    override suspend fun getConflict(id: String): SyncConflictEntity? = conflicts[id]
    override suspend fun markResolved(id: String, note: String) {
        conflicts[id]?.let {
            conflicts[id] = it.copy(resolved = true, resolutionNote = note)
            flow.value = conflicts.values.filter { c -> !c.resolved }
        }
    }

    override suspend fun getCursor(collectionName: String): SyncCursorEntity? = cursors[collectionName]
    override suspend fun upsertCursor(cursor: SyncCursorEntity) {
        cursors[cursor.collectionName] = cursor
    }

    fun allConflicts(): List<SyncConflictEntity> = conflicts.values.toList()
}

class FakeStockLedgerDao : StockLedgerDao {
    val movements = linkedMapOf<String, StockMovementEntity>()
    val summaries = linkedMapOf<String, StockSummaryEntity>()
    private val batches = linkedMapOf<String, BatchEntity>()

    override suspend fun insertMovement(movement: StockMovementEntity) {
        if (!movements.containsKey(movement.id)) movements[movement.id] = movement
    }

    override suspend fun insertMovements(movements: List<StockMovementEntity>) {
        movements.forEach { insertMovement(it) }
    }

    override suspend fun calculateStockFromLedger(branchId: String, productId: String, variantId: String?): Double =
        movements.values
            .filter {
                it.branchId == branchId && it.productId == productId && it.variantId == variantId && !it.isDeleted
            }
            .sumOf { it.quantityDelta }

    override suspend fun getSummariesForBranch(branchId: String): List<StockSummaryEntity> =
        summaries.values.filter { it.branchId == branchId }

    override suspend fun upsertSummary(summary: StockSummaryEntity) {
        summaries[summary.compositeKey] = summary
    }

    override suspend fun upsertSummaries(summaries: List<StockSummaryEntity>) {
        summaries.forEach { upsertSummary(it) }
    }

    override fun observeMovementsForProduct(branchId: String, productId: String): Flow<List<StockMovementEntity>> =
        MutableStateFlow(movements.values.filter { it.branchId == branchId && it.productId == productId })

    override suspend fun getAvailableBatchesFefo(
        branchId: String,
        productId: String,
        variantId: String?
    ): List<BatchEntity> =
        batches.values.filter { it.branchId == branchId && it.productId == productId && !it.isDeleted }

    override suspend fun upsertBatches(batches: List<BatchEntity>) {
        batches.forEach { this.batches[it.id] = it }
    }

    override fun observeAllMovements(branchId: String, limit: Int): Flow<List<StockMovementEntity>> =
        MutableStateFlow(movements.values.filter { it.branchId == branchId }.take(limit))

    override fun observeBatches(branchId: String): Flow<List<BatchEntity>> = MutableStateFlow(batches.values.toList())
    override suspend fun findBatchByNumber(branchId: String, productId: String, batchNumber: String): BatchEntity? =
        null

    override suspend fun getMovementsInRange(
        branchId: String?,
        startMillis: Long,
        endMillis: Long
    ): List<StockMovementEntity> = movements.values.filter {
        (branchId == null || it.branchId == branchId) && it.createdAt in startMillis..endMillis
    }
}

class FakeProductDao(private val stockDao: FakeStockLedgerDao) : ProductDao {
    val products = linkedMapOf<String, ProductEntity>()
    private val variants = linkedMapOf<String, ProductVariantEntity>()
    private val barcodes = linkedMapOf<String, ProductBarcodeEntity>()
    private val flow = MutableStateFlow<List<ProductEntity>>(emptyList())

    override suspend fun upsertProduct(product: ProductEntity) {
        products[product.id] = product
        flow.value = products.values.filter { !it.isDeleted }
    }

    override suspend fun upsertProducts(products: List<ProductEntity>) {
        products.forEach { upsertProduct(it) }
    }

    override fun observeProducts(branchId: String): Flow<List<ProductWithStockRow>> = flow.map { list ->
        list.filter { it.branchId == branchId }.map { p ->
            val stock = stockDao.summaries["${p.branchId}_${p.id}_base"]?.currentStock
            ProductWithStockRow(p, stock)
        }
    }

    override suspend fun searchProductsFts(branchId: String, ftsQuery: String, limit: Int): List<ProductWithStockRow> =
        emptyList()
    override suspend fun getProduct(productId: String): ProductWithStockRow? = products[productId]?.let { p ->
        ProductWithStockRow(p, stockDao.summaries["${p.branchId}_${p.id}_base"]?.currentStock)
    }

    override suspend fun findByBarcode(branchId: String, barcode: String): ProductWithStockRow? = null
    override suspend fun upsertVariant(variant: ProductVariantEntity) {
        variants[variant.id] = variant
    }
    override suspend fun upsertVariants(variants: List<ProductVariantEntity>) {
        variants.forEach {
            this.variants[it.id] =
                it
        }
    }
    override fun observeVariants(productId: String): Flow<List<ProductVariantEntity>> = MutableStateFlow(emptyList())
    override fun observeVariantsWithStock(productId: String): Flow<List<VariantWithStockRow>> =
        MutableStateFlow(emptyList())
    override suspend fun getVariant(variantId: String): VariantWithStockRow? = null
    override suspend fun getVariantsForProduct(productId: String): List<ProductVariantEntity> = emptyList()
    override suspend fun upsertBarcode(barcode: ProductBarcodeEntity) {
        barcodes[barcode.id] = barcode
    }
    override suspend fun upsertBarcodes(barcodes: List<ProductBarcodeEntity>) {
        barcodes.forEach {
            this.barcodes[it.id] =
                it
        }
    }
    override fun observeBarcodes(productId: String): Flow<List<ProductBarcodeEntity>> = MutableStateFlow(emptyList())
    override suspend fun getBarcodesForProduct(productId: String): List<ProductBarcodeEntity> = emptyList()
    override suspend fun getBarcode(id: String): ProductBarcodeEntity? = barcodes[id]
    override suspend fun countActiveProducts(branchId: String): Int = products.values.count {
        it.branchId == branchId &&
            !it.isDeleted
    }
    fun clearAll() {
        products.clear()
        flow.value = emptyList()
    }
}

class FakeCatalogMetadataDao : CatalogMetadataDao {
    val categories = linkedMapOf<String, CategoryEntity>()
    val settings = linkedMapOf<String, SettingEntity>()

    override suspend fun upsertCategory(category: CategoryEntity) {
        categories[category.id] = category
    }
    override suspend fun upsertCategories(categories: List<CategoryEntity>) {
        categories.forEach { upsertCategory(it) }
    }
    override fun observeCategories(branchId: String): Flow<List<CategoryEntity>> =
        MutableStateFlow(categories.values.filter { it.branchId == branchId && !it.isDeleted })

    override suspend fun getCategory(id: String): CategoryEntity? = categories[id]
    override suspend fun upsertBrand(brand: BrandEntity) = Unit
    override fun observeBrands(branchId: String): Flow<List<BrandEntity>> = MutableStateFlow(emptyList())
    override suspend fun getBrand(id: String): BrandEntity? = null
    override suspend fun upsertUnit(unit: UnitEntity) = Unit
    override suspend fun upsertUnits(units: List<UnitEntity>) = Unit
    override fun observeUnits(branchId: String): Flow<List<UnitEntity>> = MutableStateFlow(emptyList())
    override suspend fun getUnit(id: String): UnitEntity? = null
    override suspend fun upsertTaxRate(taxRate: TaxRateEntity) = Unit
    override suspend fun upsertTaxRates(taxRates: List<TaxRateEntity>) = Unit
    override fun observeTaxRates(branchId: String): Flow<List<TaxRateEntity>> = MutableStateFlow(emptyList())
    override suspend fun getTaxRate(id: String): TaxRateEntity? = null
    override suspend fun upsertSetting(setting: SettingEntity) {
        settings[setting.compositeKey] = setting
    }
    override fun observeSettings(branchId: String): Flow<List<SettingEntity>> =
        MutableStateFlow(settings.values.filter { it.branchId == branchId && !it.isDeleted })

    override suspend fun getSetting(branchId: String, key: String): SettingEntity? = settings["${branchId}_$key"]
}

class FakeCustomerDao : CustomerDao {
    val customers = linkedMapOf<String, CustomerEntity>()
    val ledger = linkedMapOf<String, CustomerLedgerEntryEntity>()

    override suspend fun upsertCustomer(customer: CustomerEntity) {
        customers[customer.id] = customer
    }
    override fun observeCustomersWithDue(branchId: String): Flow<List<CustomerWithDueRow>> = MutableStateFlow(
        customers.values.filter {
            it.branchId == branchId && !it.isDeleted
        }.map { CustomerWithDueRow(it, it.openingDueMinor) }
    )

    override suspend fun getCustomerWithDue(customerId: String): CustomerWithDueRow? =
        customers[customerId]?.let { CustomerWithDueRow(it, it.openingDueMinor) }

    override suspend fun insertLedgerEntry(entry: CustomerLedgerEntryEntity) {
        ledger[entry.id] = entry
    }
    override fun observeLedger(customerId: String): Flow<List<CustomerLedgerEntryEntity>> =
        MutableStateFlow(emptyList())
    override suspend fun findCouponByCode(branchId: String, code: String): CouponEntity? = null
    override suspend fun upsertCoupon(coupon: CouponEntity) = Unit
    override suspend fun upsertCustomerGroup(group: CustomerGroupEntity) = Unit
    override fun observeCustomerGroups(branchId: String): Flow<List<CustomerGroupEntity>> =
        MutableStateFlow(emptyList())
    override suspend fun insertLoyaltyTransaction(tx: LoyaltyTransactionEntity) = Unit
    override fun observeLoyaltyTransactions(customerId: String): Flow<List<LoyaltyTransactionEntity>> =
        MutableStateFlow(emptyList())
    override suspend fun adjustCustomerLoyaltyPoints(customerId: String, pointsDelta: Long, updatedAt: Long) = Unit

    override suspend fun getLedgerEntriesInRange(
        branchId: String?,
        startMillis: Long,
        endMillis: Long
    ): List<CustomerLedgerEntryEntity> = ledger.values.filter {
        (branchId == null || it.branchId == branchId) && it.createdAt in startMillis..endMillis
    }
}

class FakePurchaseAndSupplierDao : PurchaseAndSupplierDao {
    val suppliers = linkedMapOf<String, SupplierEntity>()

    override suspend fun upsertSupplier(supplier: SupplierEntity) {
        suppliers[supplier.id] = supplier
    }
    override fun observeSuppliersWithBalance(branchId: String): Flow<List<SupplierWithBalanceRow>> = MutableStateFlow(
        suppliers.values.filter {
            it.branchId == branchId
        }.map { SupplierWithBalanceRow(it, it.openingBalanceMinor) }
    )

    override suspend fun getSupplierWithBalance(supplierId: String): SupplierWithBalanceRow? =
        suppliers[supplierId]?.let { SupplierWithBalanceRow(it, it.openingBalanceMinor) }

    override suspend fun insertSupplierLedgerEntry(entry: SupplierLedgerEntryEntity) = Unit
    override fun observeSupplierLedger(supplierId: String): Flow<List<SupplierLedgerEntryEntity>> =
        MutableStateFlow(emptyList())
    override suspend fun upsertPurchase(purchase: PurchaseEntity) = Unit
    override suspend fun upsertPurchaseItems(items: List<PurchaseItemEntity>) = Unit
    override fun observePurchases(branchId: String): Flow<List<PurchaseEntity>> = MutableStateFlow(emptyList())
    override suspend fun getPurchase(purchaseId: String): PurchaseEntity? = null
    override suspend fun getPurchaseItems(purchaseId: String): List<PurchaseItemEntity> = emptyList()
    override suspend fun insertSupplierPayment(payment: SupplierPaymentEntity) = Unit
    override fun observeSupplierPayments(branchId: String): Flow<List<SupplierPaymentEntity>> =
        MutableStateFlow(emptyList())

    override suspend fun getPurchasesInRange(
        branchId: String?,
        startMillis: Long,
        endMillis: Long
    ): List<PurchaseEntity> = emptyList()
}

class FakeExpenseDao : ExpenseDao {
    val expenses = linkedMapOf<String, ExpenseEntity>()
    override suspend fun upsertCategory(category: ExpenseCategoryEntity) = Unit
    override suspend fun upsertCategories(categories: List<ExpenseCategoryEntity>) = Unit
    override fun observeCategories(branchId: String): Flow<List<ExpenseCategoryEntity>> = MutableStateFlow(emptyList())
    override suspend fun upsertExpense(expense: ExpenseEntity) {
        expenses[expense.id] = expense
    }
    override fun observeExpenses(branchId: String): Flow<List<ExpenseEntity>> =
        MutableStateFlow(expenses.values.filter { it.branchId == branchId && !it.isDeleted })

    override suspend fun getExpense(expenseId: String): ExpenseEntity? = expenses[expenseId]
    override fun observeExpensesByRange(
        branchId: String,
        startMillis: Long,
        endMillis: Long
    ): Flow<List<ExpenseEntity>> = MutableStateFlow(emptyList())
}

class FakeCloudSyncRemoteDataSource(var serverClockMillis: Long = 1_700_000_010_000L) : SyncRemoteDataSource {
    private data class StoredDoc(val businessId: String, val doc: RemoteSyncDocument)
    private data class StoredBackup(val businessId: String, val meta: CloudBackupMeta, val payloadJson: String)

    private val json = Json { ignoreUnknownKeys = true }
    val store = linkedMapOf<String, LinkedHashMap<String, RemoteSyncDocument>>()
    private val storedByCollection = linkedMapOf<String, LinkedHashMap<String, StoredDoc>>()
    val processedOutboxIds = linkedSetOf<String>()
    private val backups = linkedMapOf<String, StoredBackup>()
    var failNextPushError: String? = null
    var conflictMasterUpdates: Boolean = true

    override suspend fun fetchServerTimeMillis(): AppResult<Long> = AppResult.Success(serverClockMillis)

    override suspend fun pushBatch(
        businessId: String,
        branchId: String,
        deviceId: String,
        mutations: List<SyncMutationDto>
    ): AppResult<List<PushResultItem>> {
        val err = failNextPushError
        if (err != null) {
            failNextPushError = null
            return AppResult.Error(err)
        }
        val results = mutations.map { mutation ->
            if (!processedOutboxIds.add(mutation.outboxId)) {
                return@map PushResultItem(
                    outboxId = mutation.outboxId,
                    entityId = mutation.entityId,
                    success = true,
                    serverUpdatedAt = serverClockMillis
                )
            }
            val collectionMap = storedByCollection.getOrPut(mutation.entityType) { linkedMapOf() }
            val existing = collectionMap[mutation.entityId]?.doc
            val parsedObj = runCatching { json.parseToJsonElement(mutation.payloadJson).jsonObject }.getOrNull()
            val expectedBaseServer = parsedObj?.get("baseServerUpdatedAt")?.jsonPrimitive?.longOrNull
            val appendOnlyTables = setOf(
                "sales", "sale_items", "sale_payments", "returns", "stock_movements", "customer_ledger_entries"
            )
            val isAppendOnly = mutation.entityType in appendOnlyTables
            if (isAppendOnly && existing != null) {
                // PostgREST Prefer: resolution=ignore-duplicates (on conflict (id) do nothing)
                return@map PushResultItem(
                    outboxId = mutation.outboxId,
                    entityId = mutation.entityId,
                    success = true,
                    serverUpdatedAt = existing.serverUpdatedAt
                )
            }
            if (isMasterConflict(mutation.entityType, existing, expectedBaseServer)) {
                PushResultItem(
                    outboxId = mutation.outboxId,
                    entityId = mutation.entityId,
                    success = false,
                    serverUpdatedAt = existing!!.serverUpdatedAt,
                    conflictDetected = true,
                    serverDocument = existing
                )
            } else {
                serverClockMillis += 10L
                val doc = RemoteSyncDocument(
                    entityType = mutation.entityType,
                    entityId = mutation.entityId,
                    branchId = branchId,
                    payloadJson = mutation.payloadJson,
                    isDeleted = mutation.operation == "DELETE",
                    serverUpdatedAt = serverClockMillis,
                    clientUpdatedAt = mutation.clientUpdatedAt,
                    version = (existing?.version ?: 0L) + 1L
                )
                collectionMap[mutation.entityId] = StoredDoc(businessId, doc)
                store.getOrPut(mutation.entityType) { linkedMapOf() }[mutation.entityId] = doc
                PushResultItem(
                    outboxId = mutation.outboxId,
                    entityId = mutation.entityId,
                    success = true,
                    serverUpdatedAt = doc.serverUpdatedAt
                )
            }
        }
        return AppResult.Success(results)
    }

    override suspend fun pullCollection(
        businessId: String,
        collection: String,
        afterServerUpdatedAt: Long,
        pageSize: Int
    ): AppResult<PullPageResult> {
        val docs = storedByCollection[collection]?.values
            .orEmpty()
            .filter { it.businessId == businessId && it.doc.serverUpdatedAt > afterServerUpdatedAt }
            .map { it.doc }
            .sortedBy { it.serverUpdatedAt }
            .take(pageSize)
        val nextCursor = docs.maxOfOrNull { it.serverUpdatedAt } ?: afterServerUpdatedAt
        val remaining = storedByCollection[collection]?.values
            ?.count { it.businessId == businessId && it.doc.serverUpdatedAt > nextCursor } ?: 0
        return AppResult.Success(
            PullPageResult(
                documents = docs,
                nextCursor = nextCursor,
                hasMore = remaining > 0,
                serverTimeMillis = serverClockMillis
            )
        )
    }

    override suspend fun uploadBackupSnapshot(
        businessId: String,
        branchId: String,
        backupJson: String
    ): AppResult<CloudBackupMeta> {
        val id = "cloud-${backups.size + 1}"
        val meta = CloudBackupMeta(id, branchId, serverClockMillis, backupJson.length.toLong())
        backups[id] = StoredBackup(businessId, meta, backupJson)
        return AppResult.Success(meta)
    }

    override suspend fun listCloudBackups(businessId: String): AppResult<List<CloudBackupMeta>> =
        AppResult.Success(backups.values.filter { it.businessId == businessId }.map { it.meta })

    override suspend fun downloadCloudBackup(businessId: String, backupId: String): AppResult<String> =
        backups[backupId]?.takeIf { it.businessId == businessId }?.payloadJson?.let { AppResult.Success(it) }
            ?: AppResult.Error("Backup not found")

    fun seedRemoteDocument(collection: String, payloadJson: String, isDeleted: Boolean = false) {
        val parsedObj = runCatching { json.parseToJsonElement(payloadJson).jsonObject }.getOrNull()
        val id = parsedObj?.get("id")?.jsonPrimitive?.content ?: "doc-${System.currentTimeMillis()}"
        val branchId = parsedObj?.get("branchId")?.jsonPrimitive?.content ?: "br-1"
        serverClockMillis += 10L
        val doc = RemoteSyncDocument(
            entityType = collection,
            entityId = id,
            branchId = branchId,
            payloadJson = payloadJson,
            isDeleted = isDeleted,
            serverUpdatedAt = serverClockMillis,
            clientUpdatedAt = serverClockMillis,
            version = 1L
        )
        storedByCollection.getOrPut(collection) { linkedMapOf() }[id] = StoredDoc("biz-1", doc)
        store.getOrPut(collection) { linkedMapOf() }[id] = doc
    }

    private fun isMasterConflict(
        entityType: String,
        existing: RemoteSyncDocument?,
        expectedBaseServer: Long?
    ): Boolean = conflictMasterUpdates &&
        existing != null &&
        entityType in MASTER_TYPES &&
        expectedBaseServer != null &&
        existing.serverUpdatedAt > expectedBaseServer

    companion object {
        private val MASTER_TYPES = setOf("products", "customers", "categories", "suppliers", "settings")
    }
}

class TempBackupStorageProvider(private val dir: File) : BackupStorageProvider {
    override fun getBackupsDirectory(): File = dir
}
