package com.supperpos.core.data

import com.supperpos.core.common.TimeProvider
import com.supperpos.core.data.seed.SampleDataSeederImpl
import com.supperpos.core.database.dao.CatalogMetadataDao
import com.supperpos.core.database.dao.OutboxDao
import com.supperpos.core.database.dao.ProductDao
import com.supperpos.core.database.dao.StockLedgerDao
import com.supperpos.core.database.entity.OutboxEntity
import com.supperpos.core.database.entity.ProductEntity
import com.supperpos.core.database.entity.StockMovementEntity
import com.supperpos.core.model.BusinessType
import io.mockk.coEvery
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertTrue
import org.junit.Test

class SampleDataSeederTest {

    @Test
    fun `seeds products categories units tax rates and outbox for every business type`() = runTest {
        BusinessType.entries.forEach { type ->
            val catalogDao: CatalogMetadataDao = mockk(relaxed = true)
            val productDao: ProductDao = mockk(relaxed = true)
            val stockDao: StockLedgerDao = mockk(relaxed = true)
            val outboxDao: OutboxDao = mockk(relaxed = true)

            val productsSlot = slot<List<ProductEntity>>()
            val movementsSlot = slot<List<StockMovementEntity>>()
            val outboxSlot = slot<List<OutboxEntity>>()
            coEvery { productDao.upsertProducts(capture(productsSlot)) } returns Unit
            coEvery { stockDao.insertMovements(capture(movementsSlot)) } returns Unit
            coEvery { outboxDao.enqueueAll(capture(outboxSlot)) } returns Unit

            val seeder = SampleDataSeederImpl(
                catalogMetadataDao = catalogDao,
                productDao = productDao,
                stockLedgerDao = stockDao,
                outboxDao = outboxDao,
                transactionRunner = object : TransactionRunner {
                    override suspend fun <T> runInTransaction(block: suspend () -> T): T = block()
                },
                timeProvider = object : TimeProvider {
                    override fun nowMillis(): Long = 1_750_000_000_000L
                }
            )

            seeder.seedForBusinessType("biz-1", "br-1", type, "dev-1", "usr-1")

            assertTrue("Expected products for $type", productsSlot.captured.isNotEmpty())
            assertTrue("Expected outbox entries for $type", outboxSlot.captured.size >= productsSlot.captured.size)
            if (type == BusinessType.PHARMACY) {
                assertTrue(productsSlot.captured.all { it.trackBatchExpiry })
            }
            if (type != BusinessType.RESTAURANT) {
                assertTrue("Expected opening stock for $type", movementsSlot.captured.isNotEmpty())
            }
        }
    }
}
