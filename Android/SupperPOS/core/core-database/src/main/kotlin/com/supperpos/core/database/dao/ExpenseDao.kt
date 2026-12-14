package com.supperpos.core.database.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.supperpos.core.database.entity.ExpenseCategoryEntity
import com.supperpos.core.database.entity.ExpenseEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ExpenseDao {

    @Upsert
    suspend fun upsertCategory(category: ExpenseCategoryEntity)

    @Upsert
    suspend fun upsertCategories(categories: List<ExpenseCategoryEntity>)

    @Query("SELECT * FROM expense_categories WHERE branchId = :branchId AND isDeleted = 0 ORDER BY name ASC")
    fun observeCategories(branchId: String): Flow<List<ExpenseCategoryEntity>>

    @Upsert
    suspend fun upsertExpense(expense: ExpenseEntity)

    @Query("SELECT * FROM expenses WHERE branchId = :branchId AND isDeleted = 0 ORDER BY createdAt DESC")
    fun observeExpenses(branchId: String): Flow<List<ExpenseEntity>>

    @Query("SELECT * FROM expenses WHERE id = :expenseId")
    suspend fun getExpense(expenseId: String): ExpenseEntity?

    @Query(
        """
        SELECT * FROM expenses
        WHERE branchId = :branchId AND isDeleted = 0 AND createdAt BETWEEN :startMillis AND :endMillis
        ORDER BY createdAt DESC
        """
    )
    fun observeExpensesByRange(branchId: String, startMillis: Long, endMillis: Long): Flow<List<ExpenseEntity>>
}
