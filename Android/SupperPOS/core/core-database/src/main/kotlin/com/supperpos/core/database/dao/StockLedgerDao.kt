package com.supperpos.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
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

    @Upsert
    suspend fun upsertSummary(summary: StockSummaryEntity)

    @Upsert
    suspend fun upsertSummaries(summaries: List<StockSummaryEntity>)

    @Query(
        "SELECT * FROM stock_movements WHERE branchId = :branchId AND productId = :productId " +
            "AND isDeleted = 0 ORDER BY createdAt DESC"
    )
    fun observeMovementsForProduct(branchId: String, productId: String): Flow<List<StockMovementEntity>>
}
