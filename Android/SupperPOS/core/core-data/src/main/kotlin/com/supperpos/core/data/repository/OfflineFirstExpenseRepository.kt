package com.supperpos.core.data.repository

import com.supperpos.core.common.TimeProvider
import com.supperpos.core.common.UuidV7
import com.supperpos.core.data.TransactionRunner
import com.supperpos.core.data.mapper.toDomain
import com.supperpos.core.database.dao.AuditLogDao
import com.supperpos.core.database.dao.ExpenseDao
import com.supperpos.core.database.dao.OutboxDao
import com.supperpos.core.database.entity.AuditLogEntity
import com.supperpos.core.database.entity.ExpenseCategoryEntity
import com.supperpos.core.database.entity.ExpenseEntity
import com.supperpos.core.model.Expense
import com.supperpos.core.model.ExpenseCategory
import com.supperpos.core.model.OutboxOperation
import com.supperpos.core.model.SyncStatus
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

interface ExpenseRepository {
    fun observeCategories(branchId: String): Flow<List<ExpenseCategory>>
    fun observeExpenses(branchId: String): Flow<List<Expense>>
    suspend fun ensureDefaultCategories(businessId: String, branchId: String, deviceId: String, userId: String)
    suspend fun saveCategory(category: ExpenseCategory, deviceId: String, userId: String)
    suspend fun saveExpense(expense: Expense, deviceId: String, userId: String)
    suspend fun softDeleteExpense(expenseId: String, deviceId: String, userId: String)
}

class OfflineFirstExpenseRepository @Inject constructor(
    private val expenseDao: ExpenseDao,
    private val outboxDao: OutboxDao,
    private val auditLogDao: AuditLogDao,
    private val transactionRunner: TransactionRunner,
    private val timeProvider: TimeProvider
) : ExpenseRepository {

    override fun observeCategories(branchId: String): Flow<List<ExpenseCategory>> =
        expenseDao.observeCategories(branchId).map { list -> list.map { it.toDomain() } }

    override fun observeExpenses(branchId: String): Flow<List<Expense>> = combine(
        expenseDao.observeExpenses(branchId),
        expenseDao.observeCategories(branchId)
    ) { expenses, categories ->
        val catNames = categories.associate { it.id to it.name }
        expenses.map { it.toDomain(categoryName = catNames[it.categoryId].orEmpty()) }
    }

    override suspend fun ensureDefaultCategories(
        businessId: String,
        branchId: String,
        deviceId: String,
        userId: String
    ) {
        val existing = expenseDao.observeCategories(branchId).first()
        if (existing.isNotEmpty()) return
        val now = timeProvider.nowMillis()
        val defaults = listOf("Rent", "Salary", "Electricity", "Transport", "Others").mapIndexed { idx, name ->
            ExpenseCategoryEntity(
                id = UuidV7.generate(now + idx),
                businessId = businessId,
                branchId = branchId,
                name = name,
                createdAt = now,
                updatedAt = now,
                deviceId = deviceId,
                createdBy = userId,
                updatedBy = userId
            )
        }
        transactionRunner.runInTransaction {
            expenseDao.upsertCategories(defaults)
        }
    }

    override suspend fun saveCategory(category: ExpenseCategory, deviceId: String, userId: String) {
        val now = timeProvider.nowMillis()
        transactionRunner.runInTransaction {
            val entity = ExpenseCategoryEntity(
                id = category.id,
                businessId = category.businessId,
                branchId = category.branchId,
                name = category.name.trim(),
                createdAt = category.createdAt,
                updatedAt = now,
                deviceId = deviceId,
                createdBy = userId,
                updatedBy = userId
            )
            expenseDao.upsertCategory(entity)
            outboxDao.enqueue(
                OutboxPayloadHelper.createOutboxEntry(
                    entityType = "expenseCategories",
                    entityId = entity.id,
                    operation = OutboxOperation.CREATE,
                    nowMillis = now,
                    fields = mapOf("name" to entity.name)
                )
            )
        }
    }

    override suspend fun saveExpense(expense: Expense, deviceId: String, userId: String) {
        val now = timeProvider.nowMillis()
        transactionRunner.runInTransaction {
            val existing = expenseDao.getExpense(expense.id)
            val op = if (existing == null) OutboxOperation.CREATE else OutboxOperation.UPDATE
            val entity = ExpenseEntity(
                id = expense.id,
                businessId = expense.businessId,
                branchId = expense.branchId,
                categoryId = expense.categoryId,
                amountMinor = expense.amount.minorUnits,
                method = expense.method,
                note = expense.note.trim(),
                receiptImageUri = expense.receiptImageUri,
                createdAt = expense.createdAt,
                updatedAt = now,
                version = (existing?.version ?: 0L) + 1L,
                syncStatus = SyncStatus.PENDING,
                deviceId = deviceId,
                createdBy = existing?.createdBy ?: userId,
                updatedBy = userId
            )
            expenseDao.upsertExpense(entity)
            outboxDao.enqueue(
                OutboxPayloadHelper.createOutboxEntry(
                    entityType = "expenses",
                    entityId = entity.id,
                    operation = op,
                    nowMillis = now,
                    fields = mapOf(
                        "categoryId" to entity.categoryId,
                        "amountMinor" to entity.amountMinor.toString()
                    )
                )
            )
        }
    }

    override suspend fun softDeleteExpense(expenseId: String, deviceId: String, userId: String) {
        val existing = expenseDao.getExpense(expenseId) ?: return
        val now = timeProvider.nowMillis()
        transactionRunner.runInTransaction {
            expenseDao.upsertExpense(
                existing.copy(
                    isDeleted = true,
                    updatedAt = now,
                    version = existing.version + 1L,
                    syncStatus = SyncStatus.PENDING,
                    updatedBy = userId
                )
            )
            outboxDao.enqueue(
                OutboxPayloadHelper.createOutboxEntry(
                    entityType = "expenses",
                    entityId = expenseId,
                    operation = OutboxOperation.DELETE,
                    nowMillis = now,
                    fields = emptyMap()
                )
            )
            auditLogDao.insert(
                AuditLogEntity(
                    id = UuidV7.generate(now),
                    businessId = existing.businessId,
                    branchId = existing.branchId,
                    userId = userId,
                    deviceId = deviceId,
                    action = "EXPENSE_DELETE",
                    entityType = "expenses",
                    entityId = expenseId,
                    createdAt = now
                )
            )
        }
    }
}
