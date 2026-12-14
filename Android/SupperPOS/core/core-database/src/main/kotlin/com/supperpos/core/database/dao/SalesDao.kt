package com.supperpos.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import com.supperpos.core.database.entity.InvoiceSequenceEntity
import com.supperpos.core.database.entity.SaleEntity
import com.supperpos.core.database.entity.SaleItemEntity
import com.supperpos.core.database.entity.SalePaymentEntity
import com.supperpos.core.database.entity.SaleReturnEntity
import com.supperpos.core.database.entity.SaleReturnItemEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface SalesDao {

    @Query("SELECT * FROM invoice_sequences WHERE compositeKey = :compositeKey LIMIT 1")
    suspend fun getInvoiceSequence(compositeKey: String): InvoiceSequenceEntity?

    @Upsert
    suspend fun upsertInvoiceSequence(sequence: InvoiceSequenceEntity)

    @Upsert
    suspend fun upsertSale(sale: SaleEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertSaleItems(items: List<SaleItemEntity>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertSalePayments(payments: List<SalePaymentEntity>)

    @Query("SELECT * FROM sales WHERE branchId = :branchId AND isDeleted = 0 ORDER BY createdAt DESC LIMIT :limit")
    fun observeSales(branchId: String, limit: Int = 200): Flow<List<SaleEntity>>

    @Query("SELECT * FROM sales WHERE id = :saleId AND isDeleted = 0 LIMIT 1")
    suspend fun getSale(saleId: String): SaleEntity?

    @Query(
        "SELECT * FROM sales WHERE branchId = :branchId AND invoiceNumber = :invoiceNumber AND isDeleted = 0 LIMIT 1"
    )
    suspend fun findSaleByInvoice(branchId: String, invoiceNumber: String): SaleEntity?

    @Query("SELECT * FROM sale_items WHERE saleId = :saleId")
    suspend fun getSaleItems(saleId: String): List<SaleItemEntity>

    @Query("SELECT * FROM sale_payments WHERE saleId = :saleId ORDER BY createdAt ASC")
    suspend fun getSalePayments(saleId: String): List<SalePaymentEntity>

    @Query("SELECT * FROM sales WHERE shiftId = :shiftId AND isDeleted = 0 ORDER BY createdAt ASC")
    suspend fun getSalesForShift(shiftId: String): List<SaleEntity>

    @Query(
        """
        SELECT p.* FROM sale_payments p
        INNER JOIN sales s ON s.id = p.saleId
        WHERE s.shiftId = :shiftId AND s.isDeleted = 0
        """
    )
    suspend fun getPaymentsForShift(shiftId: String): List<SalePaymentEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertReturn(saleReturn: SaleReturnEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertReturnItems(items: List<SaleReturnItemEntity>)

    @Query("SELECT * FROM sale_returns WHERE saleId = :saleId AND isDeleted = 0 ORDER BY createdAt DESC")
    suspend fun getReturnsForSale(saleId: String): List<SaleReturnEntity>

    @Query(
        """
        SELECT ri.* FROM sale_return_items ri
        INNER JOIN sale_returns r ON r.id = ri.saleReturnId
        WHERE r.saleId = :saleId AND r.isDeleted = 0
        """
    )
    suspend fun getReturnItemsForSale(saleId: String): List<SaleReturnItemEntity>

    @Query(
        """
        SELECT r.* FROM sale_returns r
        INNER JOIN sales s ON s.id = r.saleId
        WHERE s.shiftId = :shiftId AND r.isDeleted = 0
        """
    )
    suspend fun getReturnsForShift(shiftId: String): List<SaleReturnEntity>
}
