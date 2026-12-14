package com.supperpos.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import com.supperpos.core.database.entity.BatchEntity
import com.supperpos.core.database.entity.StockMovementEntity
import com.supperpos.core.database.entity.StockSummaryEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface StockLedgerDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertMovement(movement: StockMovementEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertMovements(movements: List<StockMovementEntity>)

    @Query(
        """
        SELECT COALESCE(SUM(quantityDelta), 0.0)
        FROM stock_movements
        WHERE branchId = :branchId AND productId = :productId
          AND ((:variantId IS NULL AND variantId IS NULL) OR variantId = :variantId)
          AND isDeleted = 0
        """
    )
    suspend fun calculateStockFromLedger(branchId: String, productId: String, variantId: String? = null): Double

    @Query("SELECT * FROM stock_summaries WHERE branchId = :branchId")
    suspend fun getSummariesForBranch(branchId: String): List<StockSummaryEntity>

    @Upsert
    suspend fun upsertSummary(summary: StockSummaryEntity)

    @Upsert
    suspend fun upsertSummaries(summaries: List<StockSummaryEntity>)

    @Query(
        "SELECT * FROM stock_movements WHERE branchId = :branchId AND productId = :productId " +
            "AND isDeleted = 0 ORDER BY createdAt DESC"
    )
    fun observeMovementsForProduct(branchId: String, productId: String): Flow<List<StockMovementEntity>>

    @Query(
        """
        SELECT * FROM batches
        WHERE branchId = :branchId AND productId = :productId
          AND (:variantId IS NULL OR variantId = :variantId)
          AND quantityRemaining > 0 AND isDeleted = 0
        ORDER BY COALESCE(expiryDateMillis, 9223372036854775807) ASC, createdAt ASC
        """
    )
    suspend fun getAvailableBatchesFefo(
        branchId: String,
        productId: String,
        variantId: String? = null
    ): List<BatchEntity>

    @Upsert
    suspend fun upsertBatches(batches: List<BatchEntity>)

    @Query(
        "SELECT * FROM stock_movements WHERE branchId = :branchId AND isDeleted = 0 " +
            "ORDER BY createdAt DESC LIMIT :limit"
    )
    fun observeAllMovements(branchId: String, limit: Int = 200): Flow<List<StockMovementEntity>>

    @Query(
        """
        SELECT * FROM batches
        WHERE branchId = :branchId AND isDeleted = 0 AND quantityRemaining > 0
        ORDER BY COALESCE(expiryDateMillis, 9223372036854775807) ASC, createdAt ASC
        """
    )
    fun observeBatches(branchId: String): Flow<List<BatchEntity>>

    @Query(
        """
        SELECT * FROM batches
        WHERE branchId = :branchId AND productId = :productId AND batchNumber = :batchNumber AND isDeleted = 0
        LIMIT 1
        """
    )
    suspend fun findBatchByNumber(branchId: String, productId: String, batchNumber: String): BatchEntity?

    @Query(
        """
        SELECT * FROM stock_movements
        WHERE (:branchId IS NULL OR branchId = :branchId)
          AND isDeleted = 0
          AND createdAt BETWEEN :startMillis AND :endMillis
        ORDER BY createdAt DESC
        """
    )
    suspend fun getMovementsInRange(branchId: String?, startMillis: Long, endMillis: Long): List<StockMovementEntity>
}
