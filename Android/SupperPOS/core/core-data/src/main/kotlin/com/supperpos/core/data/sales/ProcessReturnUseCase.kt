package com.supperpos.core.data.sales

import com.supperpos.core.common.AppResult
import com.supperpos.core.common.TimeProvider
import com.supperpos.core.common.UuidV7
import com.supperpos.core.data.TransactionRunner
import com.supperpos.core.data.mapper.toDomain
import com.supperpos.core.data.repository.AuditLogRepository
import com.supperpos.core.data.repository.OutboxPayloadHelper
import com.supperpos.core.data.repository.SalesRepository
import com.supperpos.core.database.dao.CustomerDao
import com.supperpos.core.database.dao.OutboxDao
import com.supperpos.core.database.dao.SalesDao
import com.supperpos.core.database.dao.StockLedgerDao
import com.supperpos.core.database.entity.CustomerLedgerEntryEntity
import com.supperpos.core.database.entity.SaleReturnEntity
import com.supperpos.core.database.entity.SaleReturnItemEntity
import com.supperpos.core.database.entity.StockMovementEntity
import com.supperpos.core.database.entity.StockSummaryEntity
import com.supperpos.core.model.AuditLog
import com.supperpos.core.model.OutboxOperation
import com.supperpos.core.model.PaymentMethod
import com.supperpos.core.model.SaleReturn
import com.supperpos.core.model.StockMovementType
import com.supperpos.core.model.usecase.ComputedReturnLine
import com.supperpos.core.model.usecase.ReturnEligibilityCalculator
import com.supperpos.core.model.usecase.ReturnLineRequest
import com.supperpos.core.model.usecase.ReturnValidationResult
import javax.inject.Inject

data class ProcessReturnRequest(
    val saleId: String,
    val lines: List<ReturnLineRequest>,
    val refundMethod: PaymentMethod,
    val reason: String,
    val deviceId: String,
    val userId: String,
    val approvedByUserId: String? = null
)

class ProcessReturnUseCase @Inject constructor(
    private val salesRepository: SalesRepository,
    private val salesDao: SalesDao,
    private val stockLedgerDao: StockLedgerDao,
    private val customerDao: CustomerDao,
    private val outboxDao: OutboxDao,
    private val auditLogRepository: AuditLogRepository,
    private val transactionRunner: TransactionRunner,
    private val timeProvider: TimeProvider
) {

    suspend operator fun invoke(request: ProcessReturnRequest): AppResult<SaleReturn> {
        val details = salesRepository.getSaleDetails(request.saleId)
            ?: return AppResult.Error("Original sale not found")
        val validation = ReturnEligibilityCalculator.validateAndCalculate(details, request.lines)
        return when (validation) {
            is ReturnValidationResult.Invalid -> AppResult.Error(validation.reason)
            is ReturnValidationResult.Valid -> persistReturn(details.sale, validation, request)
        }
    }

    private suspend fun persistReturn(
        sale: com.supperpos.core.model.Sale,
        validation: ReturnValidationResult.Valid,
        request: ProcessReturnRequest
    ): AppResult<SaleReturn> {
        val now = timeProvider.nowMillis()
        val returnId = UuidV7.generate(now)
        val returnNumber = "RET-${sale.invoiceNumber.takeLast(8)}-${now % 10_000}"
        val returnEntity = SaleReturnEntity(
            id = returnId,
            saleId = sale.id,
            businessId = sale.businessId,
            branchId = sale.branchId,
            returnNumber = returnNumber,
            refundTotalMinor = validation.totalRefund.minorUnits,
            refundMethod = request.refundMethod,
            reason = request.reason.ifBlank { "Customer return" },
            approvedByUserId = request.approvedByUserId,
            createdAt = now,
            updatedAt = now,
            deviceId = request.deviceId,
            createdBy = request.userId,
            updatedBy = request.userId
        )

        transactionRunner.runInTransaction {
            salesDao.insertReturn(returnEntity)
            salesDao.insertReturnItems(
                validation.lines.mapIndexed { idx, line ->
                    SaleReturnItemEntity(
                        id = UuidV7.generate(now + idx + 1),
                        saleReturnId = returnId,
                        saleItemId = line.saleItemId,
                        productId = line.productId,
                        variantId = line.variantId,
                        quantityReturned = line.quantity,
                        refundAmountMinor = line.refundAmount.minorUnits,
                        restocked = line.restock
                    )
                }
            )
            recordReturnStockMovements(sale, returnId, validation.lines, request, now)
            recordReturnCustomerCredit(sale, returnId, returnNumber, validation.totalRefund.minorUnits, request, now)
            outboxDao.enqueue(
                OutboxPayloadHelper.createOutboxEntry(
                    entityType = "returns",
                    entityId = returnId,
                    operation = OutboxOperation.CREATE,
                    nowMillis = now,
                    fields = mapOf(
                        "saleId" to sale.id,
                        "refundTotalMinor" to validation.totalRefund.minorUnits.toString()
                    )
                )
            )
        }

        auditLogRepository.record(
            AuditLog(
                id = UuidV7.generate(now + 500),
                businessId = sale.businessId,
                branchId = sale.branchId,
                userId = request.userId,
                deviceId = request.deviceId,
                action = "SALE_RETURN",
                entityType = "returns",
                entityId = returnId,
                approvedByUserId = request.approvedByUserId,
                createdAt = now
            )
        )
        return AppResult.Success(returnEntity.toDomain())
    }

    private suspend fun recordReturnStockMovements(
        sale: com.supperpos.core.model.Sale,
        returnId: String,
        lines: List<ComputedReturnLine>,
        request: ProcessReturnRequest,
        now: Long
    ) {
        lines.forEachIndexed { idx, line ->
            val ts = now + idx + 100
            if (line.restock) {
                insertStockAdjustment(
                    sale = sale,
                    productId = line.productId,
                    variantId = line.variantId,
                    type = StockMovementType.RETURN,
                    delta = line.quantity,
                    unitCostMinor = line.unitCost.minorUnits,
                    refId = returnId,
                    reason = "Return restocked",
                    request = request,
                    ts = ts
                )
            } else {
                insertStockAdjustment(
                    sale = sale,
                    productId = line.productId,
                    variantId = line.variantId,
                    type = StockMovementType.DAMAGE,
                    delta = 0.0,
                    unitCostMinor = line.unitCost.minorUnits,
                    refId = returnId,
                    reason = "Returned damaged (not restocked)",
                    request = request,
                    ts = ts
                )
            }
        }
    }

    private suspend fun insertStockAdjustment(
        sale: com.supperpos.core.model.Sale,
        productId: String,
        variantId: String?,
        type: StockMovementType,
        delta: Double,
        unitCostMinor: Long,
        refId: String,
        reason: String,
        request: ProcessReturnRequest,
        ts: Long
    ) {
        val moveId = UuidV7.generate(ts)
        stockLedgerDao.insertMovement(
            StockMovementEntity(
                id = moveId,
                businessId = sale.businessId,
                branchId = sale.branchId,
                productId = productId,
                variantId = variantId,
                type = type,
                quantityDelta = delta,
                unitCostMinor = unitCostMinor,
                referenceId = refId,
                reason = reason,
                createdAt = ts,
                updatedAt = ts,
                deviceId = request.deviceId,
                createdBy = request.userId,
                updatedBy = request.userId
            )
        )
        val updatedStock = stockLedgerDao.calculateStockFromLedger(sale.branchId, productId, variantId)
        stockLedgerDao.upsertSummary(
            StockSummaryEntity(
                compositeKey = "${sale.branchId}_${productId}_${variantId ?: "base"}",
                businessId = sale.businessId,
                branchId = sale.branchId,
                productId = productId,
                variantId = variantId,
                currentStock = updatedStock,
                updatedAt = ts
            )
        )
        outboxDao.enqueue(
            OutboxPayloadHelper.createOutboxEntry(
                entityType = "stockMovements",
                entityId = moveId,
                operation = OutboxOperation.CREATE,
                nowMillis = ts,
                fields = mapOf("productId" to productId, "quantityDelta" to delta.toString())
            )
        )
    }

    private suspend fun recordReturnCustomerCredit(
        sale: com.supperpos.core.model.Sale,
        returnId: String,
        returnNumber: String,
        refundMinor: Long,
        request: ProcessReturnRequest,
        now: Long
    ) {
        val customerId = sale.customerId ?: return
        val reducesDue = request.refundMethod == PaymentMethod.DUE ||
            request.refundMethod == PaymentMethod.STORE_CREDIT
        if (!reducesDue || refundMinor <= 0L) return

        val entryId = UuidV7.generate(now + 400)
        customerDao.insertLedgerEntry(
            CustomerLedgerEntryEntity(
                id = entryId,
                customerId = customerId,
                businessId = sale.businessId,
                branchId = sale.branchId,
                entryType = "RETURN_CREDIT",
                amountMinor = -refundMinor,
                method = request.refundMethod,
                referenceId = returnId,
                note = "Credit for $returnNumber",
                createdAt = now,
                updatedAt = now,
                deviceId = request.deviceId,
                createdBy = request.userId,
                updatedBy = request.userId
            )
        )
        outboxDao.enqueue(
            OutboxPayloadHelper.createOutboxEntry(
                entityType = "customerLedger",
                entityId = entryId,
                operation = OutboxOperation.CREATE,
                nowMillis = now,
                fields = mapOf("customerId" to customerId, "amountMinor" to (-refundMinor).toString())
            )
        )
    }
}
