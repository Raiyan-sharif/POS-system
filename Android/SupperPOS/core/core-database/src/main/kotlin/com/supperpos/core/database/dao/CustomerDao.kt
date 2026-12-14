package com.supperpos.core.database.dao

import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import com.supperpos.core.database.entity.CouponEntity
import com.supperpos.core.database.entity.CustomerEntity
import com.supperpos.core.database.entity.CustomerGroupEntity
import com.supperpos.core.database.entity.CustomerLedgerEntryEntity
import com.supperpos.core.database.entity.LoyaltyTransactionEntity
import kotlinx.coroutines.flow.Flow

data class CustomerWithDueRow(@Embedded val customer: CustomerEntity, val currentDueMinor: Long)

@Dao
interface CustomerDao {

    @Upsert
    suspend fun upsertCustomer(customer: CustomerEntity)

    @Query(
        """
        SELECT c.*,
               (c.openingDueMinor + COALESCE(SUM(
                   CASE WHEN e.isDeleted = 0 THEN e.amountMinor ELSE 0 END
               ), 0)) AS currentDueMinor
        FROM customers c
        LEFT JOIN customer_ledger_entries e ON e.customerId = c.id
        WHERE c.branchId = :branchId AND c.isDeleted = 0
        GROUP BY c.id
        ORDER BY c.name ASC
        """
    )
    fun observeCustomersWithDue(branchId: String): Flow<List<CustomerWithDueRow>>

    @Query(
        """
        SELECT c.*,
               (c.openingDueMinor + COALESCE(SUM(
                   CASE WHEN e.isDeleted = 0 THEN e.amountMinor ELSE 0 END
               ), 0)) AS currentDueMinor
        FROM customers c
        LEFT JOIN customer_ledger_entries e ON e.customerId = c.id
        WHERE c.id = :customerId AND c.isDeleted = 0
        GROUP BY c.id
        """
    )
    suspend fun getCustomerWithDue(customerId: String): CustomerWithDueRow?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertLedgerEntry(entry: CustomerLedgerEntryEntity)

    @Query(
        """
        SELECT * FROM customer_ledger_entries
        WHERE customerId = :customerId AND isDeleted = 0
        ORDER BY createdAt DESC
        """
    )
    fun observeLedger(customerId: String): Flow<List<CustomerLedgerEntryEntity>>

    @Query(
        """
        SELECT * FROM coupons
        WHERE branchId = :branchId AND LOWER(code) = LOWER(:code)
          AND isActive = 1 AND isDeleted = 0
        LIMIT 1
        """
    )
    suspend fun findCouponByCode(branchId: String, code: String): CouponEntity?

    @Upsert
    suspend fun upsertCoupon(coupon: CouponEntity)

    @Upsert
    suspend fun upsertCustomerGroup(group: CustomerGroupEntity)

    @Query("SELECT * FROM customer_groups WHERE branchId = :branchId AND isDeleted = 0 ORDER BY name ASC")
    fun observeCustomerGroups(branchId: String): Flow<List<CustomerGroupEntity>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertLoyaltyTransaction(tx: LoyaltyTransactionEntity)

    @Query(
        """
        SELECT * FROM loyalty_transactions
        WHERE customerId = :customerId AND isDeleted = 0
        ORDER BY createdAt DESC
        """
    )
    fun observeLoyaltyTransactions(customerId: String): Flow<List<LoyaltyTransactionEntity>>

    @Query(
        """
        UPDATE customers
        SET loyaltyPoints = MAX(0, loyaltyPoints + :pointsDelta),
            updatedAt = :updatedAt,
            version = version + 1,
            syncStatus = 'PENDING'
        WHERE id = :customerId
        """
    )
    suspend fun adjustCustomerLoyaltyPoints(customerId: String, pointsDelta: Long, updatedAt: Long)

    @Query(
        """
        SELECT * FROM customer_ledger_entries
        WHERE (:branchId IS NULL OR branchId = :branchId)
          AND isDeleted = 0
          AND createdAt BETWEEN :startMillis AND :endMillis
        ORDER BY createdAt DESC
        """
    )
    suspend fun getLedgerEntriesInRange(
        branchId: String?,
        startMillis: Long,
        endMillis: Long
    ): List<CustomerLedgerEntryEntity>
}
