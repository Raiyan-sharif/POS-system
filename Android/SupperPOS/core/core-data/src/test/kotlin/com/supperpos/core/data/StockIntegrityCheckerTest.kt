package com.supperpos.core.data

import com.supperpos.core.data.inventory.StockIntegrityChecker
import com.supperpos.core.database.dao.StockLedgerDao
import com.supperpos.core.database.entity.BatchEntity
import com.supperpos.core.database.entity.StockMovementEntity
import com.supperpos.core.database.entity.StockSummaryEntity
import com.supperpos.core.model.StockMovementType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StockIntegrityCheckerTest {

    private class LocalTestStockLedgerDao : StockLedgerDao {
        val movements = mutableListOf<StockMovementEntity>()
        val summaries = mutableMapOf<String, StockSummaryEntity>()

        override suspend fun insertMovement(movement: StockMovementEntity) {
            movements.add(movement)
        }

        override suspend fun insertMovements(movements: List<StockMovementEntity>) {
            this.movements.addAll(movements)
        }

        override suspend fun calculateStockFromLedger(
            branchId: String,
            productId: String,
            variantId: String?
        ): Double = movements.filter {
            it.branchId == branchId && it.productId == productId && it.variantId == variantId && !it.isDeleted
        }.sumOf { it.quantityDelta }

        override suspend fun getSummariesForBranch(branchId: String): List<StockSummaryEntity> =
            summaries.values.filter { it.branchId == branchId }

        override suspend fun upsertSummary(summary: StockSummaryEntity) {
            summaries[summary.compositeKey] = summary
        }

        override suspend fun upsertSummaries(summaries: List<StockSummaryEntity>) {
            summaries.forEach { upsertSummary(it) }
        }

        override fun observeMovementsForProduct(
            branchId: String,
            productId: String
        ): Flow<List<StockMovementEntity>> = emptyFlow()

        override suspend fun getAvailableBatchesFefo(
            branchId: String,
            productId: String,
            variantId: String?
        ): List<BatchEntity> = emptyList()

        override suspend fun upsertBatches(batches: List<BatchEntity>) {
            // No-op for unit test
        }

        override fun observeAllMovements(
            branchId: String,
            limit: Int
        ): Flow<List<StockMovementEntity>> = emptyFlow()

        override fun observeBatches(branchId: String): Flow<List<BatchEntity>> = emptyFlow()

        override suspend fun findBatchByNumber(
            branchId: String,
            productId: String,
            batchNumber: String
        ): BatchEntity? = null

        override suspend fun getMovementsInRange(
            branchId: String?,
            startMillis: Long,
            endMillis: Long
        ): List<StockMovementEntity> = emptyList()
    }

    @Test
    fun `detects discrepancies between stock summaries and ledger movements`() = runBlocking {
        val dao = LocalTestStockLedgerDao()
        val checker = StockIntegrityChecker(dao)

        val now = System.currentTimeMillis()
        dao.insertMovement(
            StockMovementEntity(
                id = "m1",
                businessId = "b1",
                branchId = "br1",
                productId = "p1",
                variantId = null,
                batchId = null,
                type = StockMovementType.OPENING,
                quantityDelta = 10.0,
                unitCostMinor = 5000L,
                referenceId = "",
                reason = "",
                createdAt = now,
                updatedAt = now
            )
        )
        dao.upsertSummary(
            StockSummaryEntity("br1_p1_base", "b1", "br1", "p1", null, 10.0, now)
        )
        val noIssues = checker.checkBranchStockIntegrity("br1")
        assertTrue(noIssues.isEmpty())

        dao.upsertSummary(
            StockSummaryEntity("br1_p1_base", "b1", "br1", "p1", null, 8.0, now)
        )
        val issues = checker.checkBranchStockIntegrity("br1")
        assertEquals(1, issues.size)
        assertEquals("p1", issues.first().productId)
        assertEquals(-2.0, issues.first().discrepancy, 0.001)
    }
}
