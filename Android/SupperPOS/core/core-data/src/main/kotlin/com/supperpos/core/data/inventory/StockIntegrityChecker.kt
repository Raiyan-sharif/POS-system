package com.supperpos.core.data.inventory

import com.supperpos.core.database.dao.StockLedgerDao
import com.supperpos.core.database.entity.StockSummaryEntity
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs

data class StockIntegrityIssue(
    val branchId: String,
    val productId: String,
    val variantId: String?,
    val summaryStock: Double,
    val ledgerStock: Double,
    val discrepancy: Double
)

/**
 * Debug/Audit utility class that compares cached [StockSummaryEntity] values
 * against the exact sum of append-only stock movement ledger entries (`SUM(quantityDelta)`).
 */
@Singleton
class StockIntegrityChecker @Inject constructor(
    private val stockLedgerDao: StockLedgerDao
) {

    private companion object {
        private const val EPSILON = 0.0001
    }

    suspend fun checkBranchStockIntegrity(branchId: String): List<StockIntegrityIssue> {
        val summaries = stockLedgerDao.getSummariesForBranch(branchId)
        val issues = mutableListOf<StockIntegrityIssue>()

        for (summary in summaries) {
            val ledgerStock = stockLedgerDao.calculateStockFromLedger(
                branchId = branchId,
                productId = summary.productId,
                variantId = summary.variantId
            )
            val diff = abs(summary.currentStock - ledgerStock)
            if (diff > EPSILON) {
                issues += StockIntegrityIssue(
                    branchId = branchId,
                    productId = summary.productId,
                    variantId = summary.variantId,
                    summaryStock = summary.currentStock,
                    ledgerStock = ledgerStock,
                    discrepancy = summary.currentStock - ledgerStock
                )
            }
        }
        return issues
    }
}
