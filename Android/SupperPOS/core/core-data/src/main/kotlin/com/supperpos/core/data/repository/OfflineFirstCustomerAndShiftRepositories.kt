package com.supperpos.core.data.repository

import com.supperpos.core.common.Money
import com.supperpos.core.common.TimeProvider
import com.supperpos.core.common.UuidV7
import com.supperpos.core.data.TransactionRunner
import com.supperpos.core.data.mapper.toDomain
import com.supperpos.core.data.mapper.toEntity
import com.supperpos.core.database.dao.CustomerDao
import com.supperpos.core.database.dao.OutboxDao
import com.supperpos.core.database.dao.SalesDao
import com.supperpos.core.database.dao.ShiftDao
import com.supperpos.core.database.entity.CashMovementEntity
import com.supperpos.core.database.entity.CustomerGroupEntity
import com.supperpos.core.database.entity.CustomerLedgerEntryEntity
import com.supperpos.core.database.entity.LoyaltyTransactionEntity
import com.supperpos.core.database.entity.ShiftEntity
import com.supperpos.core.model.CashMovement
import com.supperpos.core.model.Coupon
import com.supperpos.core.model.Customer
import com.supperpos.core.model.CustomerGroup
import com.supperpos.core.model.CustomerLedgerEntry
import com.supperpos.core.model.LoyaltyTransaction
import com.supperpos.core.model.OutboxOperation
import com.supperpos.core.model.PaymentMethod
import com.supperpos.core.model.Shift
import com.supperpos.core.model.SyncStatus
import com.supperpos.core.model.usecase.ShiftCloseCalculator
import com.supperpos.core.model.usecase.ShiftSummaryReport
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

interface CustomerRepository {
    fun observeCustomers(branchId: String): Flow<List<Customer>>
    fun observeCustomerGroups(branchId: String): Flow<List<CustomerGroup>>
    fun observeLedger(customerId: String): Flow<List<CustomerLedgerEntry>>
    fun observeLoyaltyTransactions(customerId: String): Flow<List<LoyaltyTransaction>>
    suspend fun getCustomer(customerId: String): Customer?
    suspend fun saveCustomer(customer: Customer, deviceId: String, userId: String)
    suspend fun saveCustomerGroup(group: CustomerGroup, deviceId: String, userId: String)
    suspend fun recordPayment(
        customerId: String,
        businessId: String,
        branchId: String,
        amount: Money,
        method: PaymentMethod,
        note: String,
        deviceId: String,
        userId: String
    )
    suspend fun adjustLoyaltyPoints(
        customerId: String,
        businessId: String,
        branchId: String,
        pointsDelta: Long,
        referenceSaleId: String? = null,
        note: String,
        deviceId: String,
        userId: String
    )
    suspend fun findValidCoupon(branchId: String, code: String, nowMillis: Long): Coupon?
}

interface ShiftRepository {
    fun observeActiveShift(branchId: String): Flow<Shift?>
    fun observeShifts(branchId: String): Flow<List<Shift>>
    fun observeCashMovements(shiftId: String): Flow<List<CashMovement>>
    suspend fun openShift(
        businessId: String,
        branchId: String,
        userId: String,
        deviceId: String,
        openingCash: Money,
        note: String = ""
    ): Shift
    suspend fun recordCashMovement(
        businessId: String,
        branchId: String,
        shiftId: String,
        isCashIn: Boolean,
        amount: Money,
        reason: String,
        deviceId: String,
        userId: String
    )
    suspend fun getShiftSummary(shiftId: String, countedCash: Money? = null): ShiftSummaryReport?
    suspend fun closeShift(
        shiftId: String,
        countedCash: Money,
        note: String,
        deviceId: String,
        userId: String
    ): ShiftSummaryReport?
}

class OfflineFirstCustomerRepository @Inject constructor(
    private val customerDao: CustomerDao,
    private val outboxDao: OutboxDao,
    private val transactionRunner: TransactionRunner,
    private val timeProvider: TimeProvider
) : CustomerRepository {

    override fun observeCustomers(branchId: String): Flow<List<Customer>> =
        customerDao.observeCustomersWithDue(branchId).map { rows -> rows.map { it.toDomain() } }

    override fun observeCustomerGroups(branchId: String): Flow<List<CustomerGroup>> =
        customerDao.observeCustomerGroups(branchId).map { list -> list.map { it.toDomain() } }

    override fun observeLedger(customerId: String): Flow<List<CustomerLedgerEntry>> =
        customerDao.observeLedger(customerId).map { list -> list.map { it.toDomain() } }

    override fun observeLoyaltyTransactions(customerId: String): Flow<List<LoyaltyTransaction>> =
        customerDao.observeLoyaltyTransactions(customerId).map { list -> list.map { it.toDomain() } }

    override suspend fun getCustomer(customerId: String): Customer? =
        customerDao.getCustomerWithDue(customerId)?.toDomain()

    override suspend fun saveCustomer(customer: Customer, deviceId: String, userId: String) {
        val now = timeProvider.nowMillis()
        transactionRunner.runInTransaction {
            val existing = customerDao.getCustomerWithDue(customer.id)
            val op = if (existing == null) OutboxOperation.CREATE else OutboxOperation.UPDATE
            val entity = customer.copy(updatedAt = now, syncStatus = SyncStatus.PENDING)
                .toEntity(deviceId, userId)
            customerDao.upsertCustomer(entity)
            outboxDao.enqueue(
                OutboxPayloadHelper.createOutboxEntry(
                    entityType = "customers",
                    entityId = entity.id,
                    operation = op,
                    nowMillis = now,
                    fields = mapOf("name" to entity.name, "phone" to entity.phone)
                )
            )
        }
    }

    override suspend fun recordPayment(
        customerId: String,
        businessId: String,
        branchId: String,
        amount: Money,
        method: PaymentMethod,
        note: String,
        deviceId: String,
        userId: String
    ) {
        val now = timeProvider.nowMillis()
        transactionRunner.runInTransaction {
            val id = UuidV7.generate(now)
            val entry = CustomerLedgerEntryEntity(
                id = id,
                customerId = customerId,
                businessId = businessId,
                branchId = branchId,
                entryType = "PAYMENT",
                amountMinor = -kotlin.math.abs(amount.minorUnits),
                method = method,
                referenceId = id,
                note = note,
                createdAt = now,
                updatedAt = now,
                deviceId = deviceId,
                createdBy = userId,
                updatedBy = userId
            )
            customerDao.insertLedgerEntry(entry)
            outboxDao.enqueue(
                OutboxPayloadHelper.createOutboxEntry(
                    entityType = "customerLedger",
                    entityId = id,
                    operation = OutboxOperation.CREATE,
                    nowMillis = now,
                    fields = mapOf("customerId" to customerId, "amountMinor" to entry.amountMinor.toString())
                )
            )
        }
    }

    override suspend fun saveCustomerGroup(group: CustomerGroup, deviceId: String, userId: String) {
        val now = timeProvider.nowMillis()
        transactionRunner.runInTransaction {
            val entity = CustomerGroupEntity(
                id = group.id,
                businessId = group.businessId,
                branchId = group.branchId,
                name = group.name.trim(),
                createdAt = group.createdAt,
                updatedAt = now,
                deviceId = deviceId,
                createdBy = userId,
                updatedBy = userId
            )
            customerDao.upsertCustomerGroup(entity)
            outboxDao.enqueue(
                OutboxPayloadHelper.createOutboxEntry(
                    entityType = "customerGroups",
                    entityId = entity.id,
                    operation = OutboxOperation.CREATE,
                    nowMillis = now,
                    fields = mapOf("name" to entity.name)
                )
            )
        }
    }

    override suspend fun adjustLoyaltyPoints(
        customerId: String,
        businessId: String,
        branchId: String,
        pointsDelta: Long,
        referenceSaleId: String?,
        note: String,
        deviceId: String,
        userId: String
    ) {
        val now = timeProvider.nowMillis()
        transactionRunner.runInTransaction {
            val tx = LoyaltyTransactionEntity(
                id = UuidV7.generate(now),
                customerId = customerId,
                businessId = businessId,
                branchId = branchId,
                pointsDelta = pointsDelta,
                referenceSaleId = referenceSaleId,
                note = note.trim(),
                createdAt = now,
                updatedAt = now,
                deviceId = deviceId,
                createdBy = userId,
                updatedBy = userId
            )
            customerDao.insertLoyaltyTransaction(tx)
            customerDao.adjustCustomerLoyaltyPoints(customerId, pointsDelta, now)
            outboxDao.enqueue(
                OutboxPayloadHelper.createOutboxEntry(
                    entityType = "loyaltyTransactions",
                    entityId = tx.id,
                    operation = OutboxOperation.CREATE,
                    nowMillis = now,
                    fields = mapOf("customerId" to customerId, "pointsDelta" to pointsDelta.toString())
                )
            )
        }
    }

    override suspend fun findValidCoupon(branchId: String, code: String, nowMillis: Long): Coupon? {
        val entity = customerDao.findCouponByCode(branchId, code.trim()) ?: return null
        val expiresAt = entity.expiresAtMillis
        val expired = expiresAt != null && expiresAt < nowMillis
        return if (expired) null else entity.toDomain()
    }
}

class OfflineFirstShiftRepository @Inject constructor(
    private val shiftDao: ShiftDao,
    private val salesDao: SalesDao,
    private val outboxDao: OutboxDao,
    private val transactionRunner: TransactionRunner,
    private val timeProvider: TimeProvider
) : ShiftRepository {

    override fun observeActiveShift(branchId: String): Flow<Shift?> =
        shiftDao.observeActiveShift(branchId).map { it?.toDomain() }

    override fun observeShifts(branchId: String): Flow<List<Shift>> =
        shiftDao.observeShifts(branchId).map { list -> list.map { it.toDomain() } }

    override fun observeCashMovements(shiftId: String): Flow<List<CashMovement>> =
        shiftDao.observeCashMovements(shiftId).map { list -> list.map { it.toDomain() } }

    override suspend fun openShift(
        businessId: String,
        branchId: String,
        userId: String,
        deviceId: String,
        openingCash: Money,
        note: String
    ): Shift {
        val now = timeProvider.nowMillis()
        val id = UuidV7.generate(now)
        val entity = ShiftEntity(
            id = id,
            businessId = businessId,
            branchId = branchId,
            userId = userId,
            openingCashMinor = openingCash.minorUnits,
            expectedCashMinor = openingCash.minorUnits,
            openedAt = now,
            note = note,
            createdAt = now,
            updatedAt = now,
            deviceId = deviceId,
            createdBy = userId,
            updatedBy = userId
        )
        transactionRunner.runInTransaction {
            shiftDao.upsertShift(entity)
            outboxDao.enqueue(
                OutboxPayloadHelper.createOutboxEntry(
                    entityType = "shifts",
                    entityId = id,
                    operation = OutboxOperation.CREATE,
                    nowMillis = now,
                    fields = mapOf("openingCashMinor" to openingCash.minorUnits.toString())
                )
            )
        }
        return entity.toDomain()
    }

    override suspend fun recordCashMovement(
        businessId: String,
        branchId: String,
        shiftId: String,
        isCashIn: Boolean,
        amount: Money,
        reason: String,
        deviceId: String,
        userId: String
    ) {
        val now = timeProvider.nowMillis()
        val id = UuidV7.generate(now)
        val entity = CashMovementEntity(
            id = id,
            businessId = businessId,
            branchId = branchId,
            shiftId = shiftId,
            isCashIn = isCashIn,
            amountMinor = amount.minorUnits,
            reason = reason.trim(),
            createdAt = now,
            updatedAt = now,
            deviceId = deviceId,
            createdBy = userId,
            updatedBy = userId
        )
        transactionRunner.runInTransaction {
            shiftDao.insertCashMovement(entity)
            outboxDao.enqueue(
                OutboxPayloadHelper.createOutboxEntry(
                    entityType = "cashMovements",
                    entityId = id,
                    operation = OutboxOperation.CREATE,
                    nowMillis = now,
                    fields = mapOf("shiftId" to shiftId, "isCashIn" to isCashIn.toString())
                )
            )
        }
    }

    override suspend fun getShiftSummary(shiftId: String, countedCash: Money?): ShiftSummaryReport? {
        val shift = shiftDao.getShift(shiftId)?.toDomain() ?: return null
        val sales = salesDao.getSalesForShift(shiftId).map { it.toDomain() }
        val payments = salesDao.getPaymentsForShift(shiftId).map { it.toDomain() }
        val returns = salesDao.getReturnsForShift(shiftId).map { it.toDomain() }
        val movements = shiftDao.getCashMovementsForShift(shiftId).map { it.toDomain() }
        return ShiftCloseCalculator.calculate(shift, sales, payments, returns, movements, countedCash)
    }

    override suspend fun closeShift(
        shiftId: String,
        countedCash: Money,
        note: String,
        deviceId: String,
        userId: String
    ): ShiftSummaryReport? {
        val summary = getShiftSummary(shiftId, countedCash) ?: return null
        val now = timeProvider.nowMillis()
        transactionRunner.runInTransaction {
            val existing = shiftDao.getShift(shiftId) ?: return@runInTransaction
            val closed = existing.copy(
                expectedCashMinor = summary.expectedCashInDrawer.minorUnits,
                countedCashMinor = countedCash.minorUnits,
                closedAt = now,
                isClosed = true,
                note = if (note.isNotBlank()) note.trim() else existing.note,
                version = existing.version + 1L,
                updatedAt = now,
                syncStatus = SyncStatus.PENDING,
                deviceId = deviceId,
                updatedBy = userId
            )
            shiftDao.upsertShift(closed)
            outboxDao.enqueue(
                OutboxPayloadHelper.createOutboxEntry(
                    entityType = "shifts",
                    entityId = shiftId,
                    operation = OutboxOperation.UPDATE,
                    nowMillis = now,
                    fields = mapOf("isClosed" to "true", "countedCashMinor" to countedCash.minorUnits.toString())
                )
            )
        }
        return summary
    }
}
