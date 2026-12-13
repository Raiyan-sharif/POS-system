package com.supperpos.core.data

import com.supperpos.core.common.Money
import com.supperpos.core.common.TimeProvider
import com.supperpos.core.data.repository.OfflineFirstCatalogRepository
import com.supperpos.core.data.repository.OutboxPayloadHelper
import com.supperpos.core.database.dao.CatalogMetadataDao
import com.supperpos.core.database.dao.OutboxDao
import com.supperpos.core.database.dao.ProductDao
import com.supperpos.core.database.dao.ProductWithStockRow
import com.supperpos.core.database.dao.StockLedgerDao
import com.supperpos.core.database.entity.OutboxEntity
import com.supperpos.core.database.entity.ProductEntity
import com.supperpos.core.database.entity.StockMovementEntity
import com.supperpos.core.database.entity.StockSummaryEntity
import com.supperpos.core.model.OutboxOperation
import com.supperpos.core.model.Product
import com.supperpos.core.model.StockMovementType
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

private class DirectTransactionRunner : TransactionRunner {
    override suspend fun <T> runInTransaction(block: suspend () -> T): T = block()
}

private class FixedTimeProvider(private val now: Long) : TimeProvider {
    override fun nowMillis(): Long = now
}

class OfflineFirstCatalogRepositoryTest {

    private val catalogMetadataDao: CatalogMetadataDao = mockk(relaxed = true)
    private val productDao: ProductDao = mockk(relaxed = true)
    private val stockLedgerDao: StockLedgerDao = mockk(relaxed = true)
    private val outboxDao: OutboxDao = mockk(relaxed = true)

    private val repository = OfflineFirstCatalogRepository(
        catalogMetadataDao = catalogMetadataDao,
        productDao = productDao,
        stockLedgerDao = stockLedgerDao,
        outboxDao = outboxDao,
        transactionRunner = DirectTransactionRunner(),
        timeProvider = FixedTimeProvider(1_750_000_000_000L)
    )

    @Test
    fun `creating new product with opening stock writes product movement summary and outbox`() = runTest {
        coEvery { productDao.getProduct("prod-1") } returns null
        val movementSlot = slot<StockMovementEntity>()
        val summarySlot = slot<StockSummaryEntity>()
        val outboxList = mutableListOf<OutboxEntity>()
        coEvery { stockLedgerDao.insertMovement(capture(movementSlot)) } returns Unit
        coEvery { stockLedgerDao.upsertSummary(capture(summarySlot)) } returns Unit
        coEvery { outboxDao.enqueue(capture(outboxList)) } returns Unit

        val product = Product(
            id = "prod-1",
            businessId = "biz-1",
            branchId = "br-1",
            nameEn = "Miniket Rice",
            nameBn = "মিনিকেট চাল",
            sku = "RICE-1",
            primaryBarcode = "8901234567890",
            costPrice = Money.fromMajor(68L),
            sellingPrice = Money.fromMajor(75L),
            createdAt = 1_750_000_000_000L,
            updatedAt = 1_750_000_000_000L
        )

        repository.saveProduct(
            product = product,
            initialStock = 50.0,
            deviceId = "dev-1",
            userId = "usr-1"
        )

        coVerify(exactly = 1) { productDao.upsertProduct(any()) }
        assertEquals(StockMovementType.OPENING, movementSlot.captured.type)
        assertEquals(50.0, movementSlot.captured.quantityDelta, 0.001)
        assertEquals(50.0, summarySlot.captured.currentStock, 0.001)
        assertEquals(2, outboxList.size)
        assertEquals("stockMovements", outboxList[0].entityType)
        assertEquals("products", outboxList[1].entityType)
        assertEquals(OutboxOperation.CREATE, outboxList[1].operation)
    }

    @Test
    fun `updating existing product increments version and enqueues UPDATE outbox`() = runTest {
        val existingEntity = ProductEntity(
            id = "prod-1",
            businessId = "biz-1",
            branchId = "br-1",
            nameEn = "Miniket Rice",
            sku = "RICE-1",
            costPriceMinor = 6800L,
            sellingPriceMinor = 7500L,
            wholesalePriceMinor = 7200L,
            mrpMinor = 7500L,
            version = 2L,
            createdAt = 1_700_000_000_000L,
            updatedAt = 1_700_000_000_000L
        )
        coEvery { productDao.getProduct("prod-1") } returns ProductWithStockRow(existingEntity, 10.0)
        val savedSlot = slot<ProductEntity>()
        val outboxSlot = slot<OutboxEntity>()
        coEvery { productDao.upsertProduct(capture(savedSlot)) } returns Unit
        coEvery { outboxDao.enqueue(capture(outboxSlot)) } returns Unit

        repository.saveProduct(
            product = Product(
                id = "prod-1",
                businessId = "biz-1",
                branchId = "br-1",
                nameEn = "Miniket Rice Premium",
                sku = "RICE-1",
                costPrice = Money.fromMajor(70L),
                sellingPrice = Money.fromMajor(80L),
                createdAt = 1_700_000_000_000L,
                updatedAt = 1_700_000_000_000L
            ),
            initialStock = 100.0,
            deviceId = "dev-1",
            userId = "usr-1"
        )

        assertEquals(3L, savedSlot.captured.version)
        assertEquals(OutboxOperation.UPDATE, outboxSlot.captured.operation)
        coVerify(exactly = 0) { stockLedgerDao.insertMovement(any()) }
    }

    @Test
    fun `softDeleteProduct sets tombstone and enqueues DELETE outbox`() = runTest {
        val existingEntity = ProductEntity(
            id = "prod-9",
            businessId = "biz-1",
            branchId = "br-1",
            nameEn = "Old Soap",
            sku = "SP-9",
            costPriceMinor = 2000L,
            sellingPriceMinor = 3000L,
            wholesalePriceMinor = 2800L,
            mrpMinor = 3000L,
            version = 1L,
            createdAt = 1_700_000_000_000L,
            updatedAt = 1_700_000_000_000L
        )
        coEvery { productDao.getProduct("prod-9") } returns ProductWithStockRow(existingEntity, 0.0)
        val savedSlot = slot<ProductEntity>()
        val outboxSlot = slot<OutboxEntity>()
        coEvery { productDao.upsertProduct(capture(savedSlot)) } returns Unit
        coEvery { outboxDao.enqueue(capture(outboxSlot)) } returns Unit

        repository.softDeleteProduct("prod-9", "br-1", "dev-1", "usr-1")

        assertTrue(savedSlot.captured.isDeleted)
        assertEquals(2L, savedSlot.captured.version)
        assertEquals(OutboxOperation.DELETE, outboxSlot.captured.operation)
    }

    @Test
    fun `fts prefix query strips unsafe characters and adds wildcard`() {
        assertEquals("Miniket* Rice*", OutboxPayloadHelper.buildFtsPrefixQuery("  Miniket: \"Rice\"* "))
        assertEquals("", OutboxPayloadHelper.buildFtsPrefixQuery("   "))
    }
}
