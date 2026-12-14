package com.supperpos.core.database.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.supperpos.core.database.entity.StockCountEntity
import com.supperpos.core.database.entity.StockCountItemEntity
import com.supperpos.core.database.entity.StockTransferEntity
import com.supperpos.core.database.entity.StockTransferItemEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface InventoryOpsDao {

    @Upsert
    suspend fun upsertStockCount(count: StockCountEntity)

    @Upsert
    suspend fun upsertStockCountItems(items: List<StockCountItemEntity>)

    @Query("SELECT * FROM stock_counts WHERE branchId = :branchId AND isDeleted = 0 ORDER BY createdAt DESC")
    fun observeStockCounts(branchId: String): Flow<List<StockCountEntity>>

    @Query("SELECT * FROM stock_counts WHERE id = :stockCountId")
    suspend fun getStockCount(stockCountId: String): StockCountEntity?

    @Query("SELECT * FROM stock_count_items WHERE stockCountId = :stockCountId")
    suspend fun getStockCountItems(stockCountId: String): List<StockCountItemEntity>

    @Upsert
    suspend fun upsertStockTransfer(transfer: StockTransferEntity)

    @Upsert
    suspend fun upsertStockTransferItems(items: List<StockTransferItemEntity>)

    @Query(
        """
        SELECT * FROM stock_transfers
        WHERE (fromBranchId = :branchId OR toBranchId = :branchId) AND isDeleted = 0
        ORDER BY createdAt DESC
        """
    )
    fun observeTransfers(branchId: String): Flow<List<StockTransferEntity>>

    @Query("SELECT * FROM stock_transfers WHERE id = :transferId")
    suspend fun getStockTransfer(transferId: String): StockTransferEntity?

    @Query("SELECT * FROM stock_transfer_items WHERE stockTransferId = :transferId")
    suspend fun getStockTransferItems(transferId: String): List<StockTransferItemEntity>
}
