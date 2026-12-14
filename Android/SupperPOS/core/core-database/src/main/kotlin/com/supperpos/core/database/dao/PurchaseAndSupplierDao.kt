package com.supperpos.core.database.dao

import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import com.supperpos.core.database.entity.PurchaseEntity
import com.supperpos.core.database.entity.PurchaseItemEntity
import com.supperpos.core.database.entity.SupplierEntity
import com.supperpos.core.database.entity.SupplierLedgerEntryEntity
import com.supperpos.core.database.entity.SupplierPaymentEntity
import kotlinx.coroutines.flow.Flow

data class SupplierWithBalanceRow(@Embedded val supplier: SupplierEntity, val payableBalanceMinor: Long)

@Dao
interface PurchaseAndSupplierDao {

    @Upsert
    suspend fun upsertSupplier(supplier: SupplierEntity)

    @Query(
        """
        SELECT s.*,
               (s.openingBalanceMinor + COALESCE(SUM(
                   CASE WHEN e.isDeleted = 0 THEN e.amountMinor ELSE 0 END
               ), 0)) AS payableBalanceMinor
        FROM suppliers s
        LEFT JOIN supplier_ledger_entries e ON e.supplierId = s.id
        WHERE s.branchId = :branchId AND s.isDeleted = 0
        GROUP BY s.id
        ORDER BY s.name ASC
        """
    )
    fun observeSuppliersWithBalance(branchId: String): Flow<List<SupplierWithBalanceRow>>

    @Query(
        """
        SELECT s.*,
               (s.openingBalanceMinor + COALESCE(SUM(
                   CASE WHEN e.isDeleted = 0 THEN e.amountMinor ELSE 0 END
               ), 0)) AS payableBalanceMinor
        FROM suppliers s
        LEFT JOIN supplier_ledger_entries e ON e.supplierId = s.id
        WHERE s.id = :supplierId AND s.isDeleted = 0
        GROUP BY s.id
        """
    )
    suspend fun getSupplierWithBalance(supplierId: String): SupplierWithBalanceRow?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertSupplierLedgerEntry(entry: SupplierLedgerEntryEntity)

    @Query(
        """
        SELECT * FROM supplier_ledger_entries
        WHERE supplierId = :supplierId AND isDeleted = 0
        ORDER BY createdAt DESC
        """
    )
    fun observeSupplierLedger(supplierId: String): Flow<List<SupplierLedgerEntryEntity>>

    @Upsert
    suspend fun upsertPurchase(purchase: PurchaseEntity)

    @Upsert
    suspend fun upsertPurchaseItems(items: List<PurchaseItemEntity>)

    @Query("SELECT * FROM purchases WHERE branchId = :branchId AND isDeleted = 0 ORDER BY createdAt DESC")
    fun observePurchases(branchId: String): Flow<List<PurchaseEntity>>

    @Query("SELECT * FROM purchases WHERE id = :purchaseId AND isDeleted = 0")
    suspend fun getPurchase(purchaseId: String): PurchaseEntity?

    @Query("SELECT * FROM purchase_items WHERE purchaseId = :purchaseId")
    suspend fun getPurchaseItems(purchaseId: String): List<PurchaseItemEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertSupplierPayment(payment: SupplierPaymentEntity)

    @Query("SELECT * FROM supplier_payments WHERE branchId = :branchId AND isDeleted = 0 ORDER BY createdAt DESC")
    fun observeSupplierPayments(branchId: String): Flow<List<SupplierPaymentEntity>>

    @Query(
        """
        SELECT * FROM purchases
        WHERE (:branchId IS NULL OR branchId = :branchId)
          AND isDeleted = 0
          AND createdAt BETWEEN :startMillis AND :endMillis
        ORDER BY createdAt DESC
        """
    )
    suspend fun getPurchasesInRange(branchId: String?, startMillis: Long, endMillis: Long): List<PurchaseEntity>
}
