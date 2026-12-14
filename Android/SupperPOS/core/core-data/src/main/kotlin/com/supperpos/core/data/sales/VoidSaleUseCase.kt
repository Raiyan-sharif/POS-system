package com.supperpos.core.data.sales

import com.supperpos.core.common.AppResult
import com.supperpos.core.common.TimeProvider
import com.supperpos.core.common.UuidV7
import com.supperpos.core.data.TransactionRunner
import com.supperpos.core.data.mapper.toDomain
import com.supperpos.core.data.repository.AuditLogRepository
import com.supperpos.core.data.repository.OutboxPayloadHelper
import com.supperpos.core.database.dao.CustomerDao
import com.supperpos.core.database.dao.OutboxDao
import com.supperpos.core.database.dao.SalesDao
import com.supperpos.core.database.dao.StockLedgerDao
import com.supperpos.core.database.entity.CustomerLedgerEntryEntity
import com.supperpos.core.database.entity.StockMovementEntity
import com.supperpos.core.database.entity.StockSummaryEntity
import com.supperpos.core.model.AuditLog
import com.supperpos.core.model.OutboxOperation
import com.supperpos.core.model.Sale
import com.supperpos.core.model.StockMovementType
import com.supperpos.core.model.SyncStatus
import java.time.Instant
import java.time.ZoneId
import javax.inject.Inject

class VoidSaleUseCase @Inject constructor(
    private val salesDao: SalesDao,
    private val stockLedgerDao: StockLedgerDao,
    private val customerDao: CustomerDao,
    private val outboxDao: OutboxDao,
    private val auditLogRepository: AuditLogRepository,
    private val transactionRunner: TransactionRunner,
    private val timeProvider: TimeProvider
) {

    suspend operator fun invoke(
        saleId: String,
        reason: String,
        deviceId: String,
        userId: String,
        approvedByUserId: String?
    ): AppResult<Sale> {
        val now = timeProvider.nowMillis()
        val saleEntity = salesDao.getSale(saleId)
        val error = if (saleEntity == null) {
            "Sale not found"
        } else {
            val existingReturns = salesDao.getReturnsForSale(saleId)
            validateVoid(saleEntity, existingReturns.isNotEmpty(), reason, now)
        }
        return if (error != null || saleEntity == null) {
            AppResult.Error(error ?: "Sale not found")
        } else {
            executeVoid(saleEntity, reason, deviceId, userId, approvedByUserId, now)
        }
    }

    private suspend fun executeVoid(
        saleEntity: com.supperpos.core.database.entity.SaleEntity,
        reason: String,
        deviceId: String,
        userId: String,
        approvedByUserId: String?,
        now: Long
    ): AppResult<Sale> {
        val saleItems = salesDao.getSaleItems(saleEntity.id)
        val voided = saleEntity.copy(
            isVoided = true,
            voidReason = reason.trim(),
            version = saleEntity.version + 1L,
            updatedAt = now,
            syncStatus = SyncStatus.PENDING,
            deviceId = deviceId,
            updatedBy = userId
        )

        transactionRunner.runInTransaction {
            salesDao.upsertSale(voided)
            reverseStockForVoid(saleEntity, saleItems, deviceId, userId, now)
            reverseDueForVoid(saleEntity, deviceId, userId, now)
            outboxDao.enqueue(
                OutboxPayloadHelper.createOutboxEntry(
                    entityType = "sales",
                    entityId = saleEntity.id,
                    operation = OutboxOperation.UPDATE,
                    nowMillis = now,
                    fields = mapOf("isVoided" to "true", "voidReason" to reason.trim())
                )
            )
        }

        auditLogRepository.record(
            AuditLog(
                id = UuidV7.generate(now + 400),
                businessId = saleEntity.businessId,
                branchId = saleEntity.branchId,
                userId = userId,
                deviceId = deviceId,
                action = "SALE_VOID",
                entityType = "sales",
                entityId = saleEntity.id,
                approvedByUserId = approvedByUserId,
                createdAt = now
            )
        )
        return AppResult.Success(voided.toDomain())
    }

    private suspend fun reverseStockForVoid(
        saleEntity: com.supperpos.core.database.entity.SaleEntity,
        saleItems: List<com.supperpos.core.database.entity.SaleItemEntity>,
        deviceId: String,
        userId: String,
        now: Long
    ) {
        saleItems.forEachIndexed { idx, item ->
            val ts = now + idx + 1
            val moveId = UuidV7.generate(ts)
            stockLedgerDao.insertMovement(
                StockMovementEntity(
                    id = moveId,
                    businessId = saleEntity.businessId,
                    branchId = saleEntity.branchId,
                    productId = item.productId,
                    variantId = item.variantId,
                    type = StockMovementType.RETURN,
                    quantityDelta = item.quantity,
                    unitCostMinor = item.costPriceMinor,
                    referenceId = saleEntity.id,
                    reason = "Void ${saleEntity.invoiceNumber}",
                    createdAt = now,
                    updatedAt = now,
                    deviceId = deviceId,
                    createdBy = userId,
                    updatedBy = userId
                )
            )
            val updatedStock = stockLedgerDao.calculateStockFromLedger(
                saleEntity.branchId,
                item.productId,
                item.variantId
            )
            stockLedgerDao.upsertSummary(
                StockSummaryEntity(
                    compositeKey = "${saleEntity.branchId}_${item.productId}_${item.variantId ?: "base"}",
                    businessId = saleEntity.businessId,
                    branchId = saleEntity.branchId,
                    productId = item.productId,
                    variantId = item.variantId,
                    currentStock = updatedStock,
                    updatedAt = now
                )
            )
            outboxDao.enqueue(
                OutboxPayloadHelper.createOutboxEntry(
                    entityType = "stockMovements",
                    entityId = moveId,
                    operation = OutboxOperation.CREATE,
                    nowMillis = now,
                    fields = mapOf("productId" to item.productId, "quantityDelta" to item.quantity.toString())
                )
            )
        }
    }

    private suspend fun reverseDueForVoid(
        saleEntity: com.supperpos.core.database.entity.SaleEntity,
        deviceId: String,
        userId: String,
        now: Long
    ) {
        val customerId = saleEntity.customerId
        if (saleEntity.dueMinor <= 0L || customerId == null) return
        val entryId = UuidV7.generate(now + 300)
        customerDao.insertLedgerEntry(
            CustomerLedgerEntryEntity(
                id = entryId,
                customerId = customerId,
                businessId = saleEntity.businessId,
                branchId = saleEntity.branchId,
                entryType = "VOID_DUE",
                amountMinor = -saleEntity.dueMinor,
                referenceId = saleEntity.id,
                note = "Void due ${saleEntity.invoiceNumber}",
                createdAt = now,
                updatedAt = now,
                deviceId = deviceId,
                createdBy = userId,
                updatedBy = userId
            )
        )
    }

    private fun validateVoid(
        saleEntity: com.supperpos.core.database.entity.SaleEntity,
        hasReturns: Boolean,
        reason: String,
        nowMillis: Long
    ): String? {
        val zone = ZoneId.systemDefault()
        val saleDate = Instant.ofEpochMilli(saleEntity.createdAt).atZone(zone).toLocalDate()
        val today = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate()
        return when {
            saleEntity.isVoided -> "Sale is already voided"
            hasReturns -> "Cannot void a sale with existing returns"
            saleDate != today -> "Only same-day sales can be voided; use Return instead"
            reason.isBlank() -> "Void reason is required"
            else -> null
        }
    }
}
