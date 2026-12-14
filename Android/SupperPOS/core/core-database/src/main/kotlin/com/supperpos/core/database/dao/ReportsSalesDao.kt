package com.supperpos.core.database.dao

import androidx.room.Dao
import androidx.room.Query
import com.supperpos.core.database.entity.SaleEntity
import com.supperpos.core.database.entity.SaleItemEntity
import com.supperpos.core.database.entity.SalePaymentEntity
import com.supperpos.core.database.entity.SaleReturnEntity
import com.supperpos.core.database.entity.SaleReturnItemEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ReportsSalesDao {

    @Query(
        """
        SELECT * FROM sales
        WHERE (:branchId IS NULL OR branchId = :branchId)
          AND isDeleted = 0
          AND createdAt BETWEEN :startMillis AND :endMillis
        ORDER BY createdAt DESC
        """
    )
    suspend fun getSalesInRange(branchId: String?, startMillis: Long, endMillis: Long): List<SaleEntity>

    @Query(
        """
        SELECT si.* FROM sale_items si
        INNER JOIN sales s ON s.id = si.saleId
        WHERE (:branchId IS NULL OR s.branchId = :branchId)
          AND s.isDeleted = 0
          AND s.createdAt BETWEEN :startMillis AND :endMillis
        """
    )
    suspend fun getSaleItemsInRange(branchId: String?, startMillis: Long, endMillis: Long): List<SaleItemEntity>

    @Query(
        """
        SELECT sp.* FROM sale_payments sp
        INNER JOIN sales s ON s.id = sp.saleId
        WHERE (:branchId IS NULL OR s.branchId = :branchId)
          AND s.isDeleted = 0
          AND s.createdAt BETWEEN :startMillis AND :endMillis
        """
    )
    suspend fun getSalePaymentsInRange(branchId: String?, startMillis: Long, endMillis: Long): List<SalePaymentEntity>

    @Query(
        """
        SELECT * FROM sale_returns
        WHERE (:branchId IS NULL OR branchId = :branchId)
          AND isDeleted = 0
          AND createdAt BETWEEN :startMillis AND :endMillis
        ORDER BY createdAt DESC
        """
    )
    suspend fun getReturnsInRange(branchId: String?, startMillis: Long, endMillis: Long): List<SaleReturnEntity>

    @Query(
        """
        SELECT ri.* FROM sale_return_items ri
        INNER JOIN sale_returns r ON r.id = ri.saleReturnId
        WHERE (:branchId IS NULL OR r.branchId = :branchId)
          AND r.isDeleted = 0
          AND r.createdAt BETWEEN :startMillis AND :endMillis
        """
    )
    suspend fun getReturnItemsInRange(branchId: String?, startMillis: Long, endMillis: Long): List<SaleReturnItemEntity>

    @Query(
        """
        SELECT * FROM sales
        WHERE branchId = :branchId AND isDeleted = 0 AND createdAt >= :sinceMillis
        ORDER BY createdAt ASC
        """
    )
    fun observeSalesSince(branchId: String, sinceMillis: Long): Flow<List<SaleEntity>>
}
