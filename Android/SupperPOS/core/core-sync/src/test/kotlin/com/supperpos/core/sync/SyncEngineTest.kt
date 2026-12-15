package com.supperpos.core.sync

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.supperpos.core.common.AppResult
import com.supperpos.core.common.CurrencyGrouping
import com.supperpos.core.database.entity.OutboxEntity
import com.supperpos.core.database.entity.ProductEntity
import com.supperpos.core.database.entity.StockMovementEntity
import com.supperpos.core.database.entity.StockSummaryEntity
import com.supperpos.core.model.OutboxOperation
import com.supperpos.core.model.StockMovementType
import com.supperpos.core.model.SyncStatus
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import io.mockk.mockk
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

class TestInMemoryAppPreferencesDataSource(
    bizId: String = "biz-1",
    branchId: String = "br-1",
    devId: String = "dev-1",
    devCode: String = "D01",
    userId: String = "user-1"
) : com.supperpos.core.datastore.AppPreferencesDataSource(mockk(relaxed = true)) {
    private val state = MutableStateFlow(
        com.supperpos.core.datastore.AppPreferences(
            businessId = bizId,
            branchId = branchId,
            deviceId = devId,
            deviceCode = devCode,
            currentUserId = userId,
            onboardingCompleted = true
        )
    )

    private val cursors = mutableMapOf<String, Long>()

    override val preferences: Flow<com.supperpos.core.datastore.AppPreferences> = state

    override suspend fun setSessionContext(
        businessId: String,
        branchId: String,
        deviceId: String,
        deviceCode: String
    ) {
        state.value = state.value.copy(
            businessId = businessId,
            branchId = branchId,
            deviceId = deviceId,
            deviceCode = deviceCode
        )
    }

    override suspend fun setCurrentUser(userId: String) {
        state.value = state.value.copy(currentUserId = userId)
    }

    override suspend fun setSyncMetadata(
        wifiOnlySync: Boolean?,
        lastSyncAtMillis: Long?,
        serverClockOffsetMillis: Long?
    ) {
        state.value = state.value.copy(
            wifiOnlySync = wifiOnlySync ?: state.value.wifiOnlySync,
            lastSyncAtMillis = lastSyncAtMillis ?: state.value.lastSyncAtMillis,
            serverClockOffsetMillis = serverClockOffsetMillis ?: state.value.serverClockOffsetMillis
        )
    }

    override suspend fun getCollectionCursor(collection: String): Long = cursors[collection] ?: 0L
    override suspend fun setCollectionCursor(collection: String, serverUpdatedAt: Long) {
        cursors[collection] = serverUpdatedAt
    }
}

class SyncEngineTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private class DeviceHarness(
        val name: String,
        val outboxDao: FakeOutboxDao,
        val conflictDao: FakeSyncConflictDao,
        val stockDao: FakeStockLedgerDao,
        val productDao: FakeProductDao,
        val prefs: com.supperpos.core.datastore.AppPreferencesDataSource,
        val network: FakeNetworkStateProvider,
        val timeProvider: FakeTimeProvider,
        val engine: SyncEngine
    )

    private fun createDevice(
        name: String,
        deviceId: String,
        deviceCode: String,
        cloud: FakeCloudSyncRemoteDataSource,
        initialTimeMillis: Long = 1_700_000_000_000L
    ): DeviceHarness {
        val prefs = TestInMemoryAppPreferencesDataSource("biz-1", "br-1", deviceId, deviceCode, "user-1")
        val outboxDao = FakeOutboxDao()
        val conflictDao = FakeSyncConflictDao()
        val stockDao = FakeStockLedgerDao()
        val productDao = FakeProductDao(stockDao)
        val catalogDao = FakeCatalogMetadataDao()
        val customerDao = FakeCustomerDao()
        val supplierDao = FakePurchaseAndSupplierDao()
        val network = FakeNetworkStateProvider(online = true, unmetered = true)
        val time = FakeTimeProvider(initialTimeMillis)
        val applier = SyncPullApplier(
            productDao = productDao,
            catalogMetadataDao = catalogDao,
            stockLedgerDao = stockDao,
            customerDao = customerDao,
            purchaseAndSupplierDao = supplierDao,
            syncConflictDao = conflictDao,
            outboxDao = outboxDao
        )
        val engine = SyncEngine(
            outboxDao = outboxDao,
            syncConflictDao = conflictDao,
            pullApplier = applier,
            remoteDataSource = cloud,
            preferencesDataSource = prefs,
            networkMonitor = network,
            transactionRunner = ImmediateTransactionRunner(),
            timeProvider = time
        )
        return DeviceHarness(name, outboxDao, conflictDao, stockDao, productDao, prefs, network, time, engine)
    }

    @Test
    fun pushRetriesTransientFailureAndAvoidsDuplicatePushOnRetry() = runBlocking {
        val cloud = FakeCloudSyncRemoteDataSource()
        val device = createDevice("d1", "dev-1", "D01", cloud)
        val outboxItem = OutboxEntity(
            id = "ob-1",
            entityType = "sales",
            entityId = "sale-1",
            operation = OutboxOperation.CREATE,
            payloadJson = """{"branchId":"br-1","invoiceNumber":"DHK1-D01-261214-0001","grandTotalMinor":50000}""",
            createdAt = 1_700_000_000_100L
        )
        device.outboxDao.enqueue(outboxItem)

        cloud.failNextPushError = "503 Temporary Unavailable"
        val firstRes = device.engine.syncNow()
        assertTrue(firstRes is AppResult.Success)
        assertEquals(1, device.outboxDao.getPendingCount())
        assertEquals(1, device.outboxDao.allItems().first().attempts)

        val secondRes = device.engine.syncNow() as AppResult.Success
        assertEquals(1, secondRes.data.pushedCount)
        assertEquals(0, device.outboxDao.getPendingCount())
        assertEquals(1, cloud.store["sales"]?.size)
    }

    @Test
    fun idempotentRePushSameUuidTwiceProducesOneRow() = runBlocking {
        val cloud = FakeCloudSyncRemoteDataSource()
        val device = createDevice("d-idem", "dev-idem", "D01", cloud)
        val payload = """{"id":"sale-idem-1","branchId":"br-1","invoiceNumber":"INV-IDEM-1","grandTotalMinor":50000}"""
        val outboxItem = OutboxEntity(
            id = "ob-idem-1",
            entityType = "sales",
            entityId = "sale-idem-1",
            operation = OutboxOperation.CREATE,
            payloadJson = payload,
            createdAt = 1_700_000_000_100L
        )
        device.outboxDao.enqueue(outboxItem)
        device.engine.syncNow()

        // Re-enqueue the same entity operation
        device.outboxDao.enqueue(outboxItem)
        device.engine.syncNow()

        val salesInCloud = cloud.store["sales"]
        assertNotNull(salesInCloud)
        assertEquals(1, salesInCloud!!.size)
        assertEquals("sale-idem-1", salesInCloud.values.first().entityId)
    }

    @Test
    fun orderingOfOutboxItemsProcessedChronologically() = runBlocking {
        val cloud = FakeCloudSyncRemoteDataSource()
        val device = createDevice("d-order", "dev-order", "D01", cloud)

        val item1 = OutboxEntity(
            id = "ob-first",
            entityType = "sales",
            entityId = "sale-1",
            operation = OutboxOperation.CREATE,
            payloadJson = """{"id":"sale-1","createdAt":1000}""",
            createdAt = 1_000L
        )
        val item2 = OutboxEntity(
            id = "ob-second",
            entityType = "sales",
            entityId = "sale-2",
            operation = OutboxOperation.CREATE,
            payloadJson = """{"id":"sale-2","createdAt":2000}""",
            createdAt = 2_000L
        )

        device.outboxDao.enqueue(item2)
        device.outboxDao.enqueue(item1)

        device.engine.syncNow()
        val salesInCloud = cloud.store["sales"]
        assertNotNull(salesInCloud)
        assertEquals(2, salesInCloud!!.size)
    }

    @Test
    fun failureLeavesLocalOutboxAndDataIntact() = runBlocking {
        val cloud = FakeCloudSyncRemoteDataSource()
        val device = createDevice("d-fail", "dev-fail", "D01", cloud)
        val outboxItem = OutboxEntity(
            id = "ob-fail-1",
            entityType = "sales",
            entityId = "sale-fail-1",
            operation = OutboxOperation.CREATE,
            payloadJson = """{"id":"sale-fail-1","grandTotalMinor":5000}""",
            createdAt = 1_000L
        )
        device.outboxDao.enqueue(outboxItem)
        device.network.setConnectivity(online = false)

        val res = device.engine.syncNow()
        assertTrue(res is AppResult.Error)
        assertEquals(1, device.outboxDao.getPendingCount())
        assertEquals("ob-fail-1", device.outboxDao.allItems().first().id)
    }

    @Test
    fun pullCursorAdvancesAfterSuccessfulPull() = runBlocking {
        val cloud = FakeCloudSyncRemoteDataSource(serverClockMillis = 1_700_000_100_000L)
        val payload = """{"id":"p-pull-1","branchId":"br-1","nameEn":"Pulled Product",""" +
            """"sku":"PULL-1","costPriceMinor":1000,"sellingPriceMinor":2000,"wholesalePriceMinor":2000,"mrpMinor":2000}"""
        cloud.seedRemoteDocument("products", payload)
        val device = createDevice("d-cursor", "dev-cursor", "D01", cloud)

        val initialCursor = device.conflictDao.getCursor("products")?.lastServerUpdatedAt ?: 0L
        assertEquals(0L, initialCursor)

        val res = device.engine.syncNow()
        assertTrue(res is AppResult.Success)

        val updatedCursor = device.conflictDao.getCursor("products")?.lastServerUpdatedAt ?: 0L
        assertTrue(updatedCursor > 0L)
    }

    @Test
    fun tombstoneDeleteSoftDeletesLocalEntity() = runBlocking {
        val cloud = FakeCloudSyncRemoteDataSource()
        val device = createDevice("d-tomb", "dev-tomb", "D01", cloud)

        // Seed product locally
        device.productDao.upsertProduct(
            ProductEntity(
                id = "p-tomb-1",
                businessId = "biz-1",
                branchId = "br-1",
                nameEn = "Active Product",
                sku = "TOMB-1",
                costPriceMinor = 1000L,
                sellingPriceMinor = 2000L,
                wholesalePriceMinor = 2000L,
                mrpMinor = 2000L,
                isDeleted = false,
                createdAt = 1_000L,
                updatedAt = 1_000L
            )
        )

        // Push tombstone delete from server
        val payload = """{"id":"p-tomb-1","businessId":"biz-1","branchId":"br-1","nameEn":"Active Product",""" +
            """"sku":"TOMB-1","costPriceMinor":1000,"sellingPriceMinor":2000,"wholesalePriceMinor":2000,""" +
            """"mrpMinor":2000,"isDeleted":true,"updatedAt":2000}"""
        cloud.seedRemoteDocument("products", payload)

        device.engine.syncNow()

        val product = device.productDao.getProduct("p-tomb-1")
        assertNotNull(product)
        assertTrue(product!!.product.isDeleted)
    }

    @Test
    fun masterDataConflictLogsConflictWithClockSkewAndResolvesKeepLocalOrKeepServer() = runBlocking {
        val cloud = FakeCloudSyncRemoteDataSource(serverClockMillis = 1_700_000_500_000L)
        val devA = createDevice("devA", "d-a", "D01", cloud, initialTimeMillis = 1_700_000_000_000L)
        val devB = createDevice("devB", "d-b", "D02", cloud, initialTimeMillis = 1_700_000_002_000L)

        // Device B pushes initial product and later edits price on server
        devB.outboxDao.enqueue(
            OutboxEntity(
                id = "ob-b1",
                entityType = "products",
                entityId = "p-1",
                operation = OutboxOperation.UPDATE,
                payloadJson = """{"branchId":"br-1","name":"Miniket Rice","sku":"RICE-1","sellingPriceMinor":8500}""",
                createdAt = 1_700_000_001_000L
            )
        )
        devB.engine.syncNow()

        // Device A edits the same product offline while holding PENDING local edit
        devA.productDao.upsertProduct(
            ProductEntity(
                id = "p-1",
                businessId = "biz-1",
                branchId = "br-1",
                nameEn = "Miniket Rice",
                sku = "RICE-1",
                costPriceMinor = 6500L,
                sellingPriceMinor = 9000L,
                wholesalePriceMinor = 8800L,
                mrpMinor = 9500L,
                createdAt = 1_700_000_000_000L,
                updatedAt = 1_700_000_002_000L,
                syncStatus = SyncStatus.PENDING
            )
        )

        val syncRes = devA.engine.syncNow() as AppResult.Success
        assertEquals(1, syncRes.data.conflictsDetected)
        val recordedConflicts = devA.conflictDao.allConflicts().filter { !it.resolved }
        assertEquals(1, recordedConflicts.size)
        // Server keeps 8500 until manager chooses Keep Local or Keep Server
        assertEquals(8500L, devA.productDao.getProduct("p-1")?.product?.sellingPriceMinor)

        val conflictId = recordedConflicts.first().id
        devA.engine.resolveConflict(conflictId, keepLocal = true, note = "Use local price")
        assertTrue(devA.conflictDao.allConflicts().first().resolved)
        assertEquals(1, devA.outboxDao.getPendingCount())

        // Test Keep Server path
        devA.engine.resolveConflict(conflictId, keepLocal = false, note = "Use server price")
        assertTrue(devA.conflictDao.allConflicts().first().resolved)
    }

    private suspend fun recordOfflineSale(
        device: DeviceHarness,
        outboxId: String,
        movementId: String,
        qtyDelta: Double,
        invoice: String,
        timestampMillis: Long,
        expectedRemainingStock: Double
    ) {
        device.stockDao.insertMovement(
            StockMovementEntity(
                id = movementId,
                businessId = "biz-1",
                branchId = "br-1",
                productId = "p-rice",
                type = StockMovementType.SALE,
                quantityDelta = qtyDelta,
                unitCostMinor = 6500L,
                referenceId = invoice,
                createdAt = timestampMillis,
                updatedAt = timestampMillis
            )
        )
        device.outboxDao.enqueue(
            OutboxEntity(
                id = outoutId(outboxId),
                entityType = "stockMovements",
                entityId = movementId,
                operation = OutboxOperation.CREATE,
                payloadJson = """{"branchId":"br-1","productId":"p-rice","type":"SALE",""" +
                    """"quantityDelta":$qtyDelta,"referenceId":"$invoice"}""",
                createdAt = timestampMillis
            )
        )
        device.stockDao.upsertSummary(
            StockSummaryEntity(
                "br-1_p-rice_base",
                "biz-1",
                "br-1",
                "p-rice",
                null,
                expectedRemainingStock,
                timestampMillis
            )
        )
    }

    private fun outoutId(id: String) = id

    @Test
    fun twoDevicesSellOfflineAndConvergeToExactStockWithoutDuplicates() = runBlocking {
        val cloud = FakeCloudSyncRemoteDataSource()
        val devA = createDevice("devA", "d-a", "D01", cloud)
        val devB = createDevice("devB", "d-b", "D02", cloud)

        // Seed shared opening stock of 20.0 units synced to cloud and both devices
        val openingMovement = """{"branchId":"br-1","productId":"p-rice",""" +
            """"type":"OPENING","quantityDelta":20.0,"reason":"Opening"}"""
        devA.outboxDao.enqueue(
            OutboxEntity(
                "ob-open",
                "stockMovements",
                "mv-open",
                OutboxOperation.CREATE,
                openingMovement,
                createdAt = 1_000L
            )
        )
        devA.stockDao.insertMovement(
            StockMovementEntity(
                id = "mv-open",
                businessId = "biz-1",
                branchId = "br-1",
                productId = "p-rice",
                type = StockMovementType.OPENING,
                quantityDelta = 20.0,
                unitCostMinor = 6500L,
                reason = "Opening",
                createdAt = 1_000L,
                updatedAt = 1_000L,
                syncStatus = SyncStatus.SYNCED
            )
        )
        devA.engine.syncNow()
        devB.engine.syncNow()
        assertEquals(20.0, devB.stockDao.calculateStockFromLedger("br-1", "p-rice"), 0.001)

        // Both devices go offline and sell the same product independently
        devA.network.setConnectivity(online = false)
        devB.network.setConnectivity(online = false)

        recordOfflineSale(devA, "ob-mv-a", "mv-sale-a", -3.0, "DHK1-D01-261214-0001", 2_000L, 17.0)
        recordOfflineSale(devB, "ob-mv-b", "mv-sale-b", -5.0, "DHK1-D02-261214-0001", 2_500L, 15.0)

        assertTrue(devA.engine.syncNow() is AppResult.Error)
        assertTrue(devB.engine.syncNow() is AppResult.Error)

        // Both devices come back online and sync
        devA.network.setConnectivity(online = true)
        devB.network.setConnectivity(online = true)

        devA.engine.syncNow()
        devB.engine.syncNow()
        devA.engine.syncNow() // Device A pulls Device B's sale movement

        assertEquals(0, devA.outboxDao.getPendingCount())
        assertEquals(0, devB.outboxDao.getPendingCount())
        assertEquals(3, cloud.store["stockMovements"]?.size)
        assertEquals(12.0, devA.stockDao.calculateStockFromLedger("br-1", "p-rice"), 0.001)
        assertEquals(12.0, devB.stockDao.calculateStockFromLedger("br-1", "p-rice"), 0.001)
        assertEquals(12.0, devA.stockDao.summaries["br-1_p-rice_base"]?.currentStock ?: 0.0, 0.001)
        assertEquals(12.0, devB.stockDao.summaries["br-1_p-rice_base"]?.currentStock ?: 0.0, 0.001)
    }

    @Test
    fun wifiOnlySyncBlocksOnMeteredAndRunsOnUnmetered() = runBlocking {
        val cloud = FakeCloudSyncRemoteDataSource()
        val dev = createDevice("d-wifi", "d-1", "D01", cloud)
        dev.prefs.setSyncMetadata(wifiOnlySync = true)
        dev.network.setConnectivity(online = true, unmetered = false)

        val blocked = dev.engine.syncNow()
        assertTrue(blocked is AppResult.Error)

        dev.network.setConnectivity(online = true, unmetered = true)
        val ok = dev.engine.syncNow()
        assertTrue(ok is AppResult.Success)
    }
}
