package com.supperpos.core.data.repository

import com.supperpos.core.common.AppResult
import com.supperpos.core.common.Money
import com.supperpos.core.common.TimeProvider
import com.supperpos.core.common.UuidV7
import com.supperpos.core.data.TransactionRunner
import com.supperpos.core.data.mapper.toDomain
import com.supperpos.core.database.dao.AuditLogDao
import com.supperpos.core.database.dao.InventoryOpsDao
import com.supperpos.core.database.dao.OutboxDao
import com.supperpos.core.database.dao.ProductDao
import com.supperpos.core.database.dao.StockLedgerDao
import com.supperpos.core.database.entity.AuditLogEntity
import com.supperpos.core.database.entity.StockCountEntity
import com.supperpos.core.database.entity.StockCountItemEntity
import com.supperpos.core.database.entity.StockMovementEntity
import com.supperpos.core.database.entity.StockSummaryEntity
import com.supperpos.core.database.entity.StockTransferEntity
import com.supperpos.core.database.entity.StockTransferItemEntity
import com.supperpos.core.model.OutboxOperation
import com.supperpos.core.model.ProductBatch
import com.supperpos.core.model.StockCount
import com.supperpos.core.model.StockCountStatus
import com.supperpos.core.model.StockMovement
import com.supperpos.core.model.StockMovementType
import com.supperpos.core.model.StockTransfer
import com.supperpos.core.model.StockTransferStatus
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

data class AdjustStockRequest(
    val businessId: String,
    val branchId: String,
    val productId: String,
    val variantId: String? = null,
    val type: StockMovementType,
    val quantity: Double,
    val unitCost: Money,
    val reason: String,
    val deviceId: String,
    val userId: String,
    val approvedByUserId: String? = null
)

data class StockCountLineInput(val productId: String, val variantId: String? = null, val countedQuantity: Double)

data class PostStockCountRequest(
    val businessId: String,
    val branchId: String,
    val note: String,
    val items: List<StockCountLineInput>,
    val deviceId: String,
    val userId: String
)

data class TransferLineInput(
    val productId: String,
    val variantId: String? = null,
    val quantity: Double,
    val unitCost: Money = Money.ZERO
)

data class SendTransferRequest(
    val businessId: String,
    val fromBranchId: String,
    val toBranchId: String,
    val note: String,
    val items: List<TransferLineInput>,
    val deviceId: String,
    val userId: String
)

interface InventoryRepository {
    fun observeMovements(branchId: String, limit: Int = 200): Flow<List<StockMovement>>
    fun observeBatches(branchId: String): Flow<List<ProductBatch>>
    fun observeStockCounts(branchId: String): Flow<List<StockCount>>
    fun observeTransfers(branchId: String): Flow<List<StockTransfer>>
    suspend fun getStockCountDetails(stockCountId: String): StockCount?
    suspend fun getTransferDetails(transferId: String): StockTransfer?
    suspend fun recordAdjustment(request: AdjustStockRequest): AppResult<StockMovement>
    suspend fun postStockCount(request: PostStockCountRequest): AppResult<StockCount>
    suspend fun sendStockTransfer(request: SendTransferRequest): AppResult<StockTransfer>
    suspend fun receiveStockTransfer(transferId: String, deviceId: String, userId: String): AppResult<StockTransfer>
}

class OfflineFirstInventoryRepository @Inject constructor(
    private val stockLedgerDao: StockLedgerDao,
    private val inventoryOpsDao: InventoryOpsDao,
    private val productDao: ProductDao,
    private val outboxDao: OutboxDao,
    private val auditLogDao: AuditLogDao,
    private val transactionRunner: TransactionRunner,
    private val timeProvider: TimeProvider
) : InventoryRepository {

    override fun observeMovements(branchId: String, limit: Int): Flow<List<StockMovement>> =
        stockLedgerDao.observeAllMovements(branchId, limit).map { list -> list.map { it.toDomain() } }

    override fun observeBatches(branchId: String): Flow<List<ProductBatch>> =
        stockLedgerDao.observeBatches(branchId).map { list -> list.map { it.toDomain() } }

    override fun observeStockCounts(branchId: String): Flow<List<StockCount>> =
        inventoryOpsDao.observeStockCounts(branchId).map { list -> list.map { it.toDomain() } }

    override fun observeTransfers(branchId: String): Flow<List<StockTransfer>> =
        inventoryOpsDao.observeTransfers(branchId).map { list -> list.map { it.toDomain() } }

    override suspend fun getStockCountDetails(stockCountId: String): StockCount? {
        val count = inventoryOpsDao.getStockCount(stockCountId) ?: return null
        val items = inventoryOpsDao.getStockCountItems(stockCountId)
        val names = items.associate { it.productId to (productDao.getProduct(it.productId)?.product?.nameEn ?: "") }
        return count.toDomain(items, names)
    }

    override suspend fun getTransferDetails(transferId: String): StockTransfer? {
        val entity = inventoryOpsDao.getStockTransfer(transferId) ?: return null
        val items = inventoryOpsDao.getStockTransferItems(transferId)
        val names = items.associate { it.productId to (productDao.getProduct(it.productId)?.product?.nameEn ?: "") }
        return entity.toDomain(items, names)
    }

    override suspend fun recordAdjustment(request: AdjustStockRequest): AppResult<StockMovement> {
        if (request.quantity <= 0.0 || request.reason.isBlank()) {
            return AppResult.Error("Quantity must be positive and reason is required")
        }
        val delta = when (request.type) {
            StockMovementType.ADJUSTMENT_IN,
            StockMovementType.OPENING,
            StockMovementType.RETURN,
            StockMovementType.PURCHASE,
            StockMovementType.TRANSFER_IN -> request.quantity
            StockMovementType.ADJUSTMENT_OUT,
            StockMovementType.DAMAGE,
            StockMovementType.SALE,
            StockMovementType.TRANSFER_OUT -> -request.quantity
        }
        val now = timeProvider.nowMillis()
        val move = StockMovementEntity(
            id = UuidV7.generate(now),
            businessId = request.businessId,
            branchId = request.branchId,
            productId = request.productId,
            variantId = request.variantId,
            type = request.type,
            quantityDelta = delta,
            unitCostMinor = request.unitCost.minorUnits,
            referenceId = "ADJ-$now",
            reason = request.reason.trim(),
            createdAt = now,
            updatedAt = now,
            deviceId = request.deviceId,
            createdBy = request.userId,
            updatedBy = request.userId
        )
        transactionRunner.runInTransaction {
            insertMovementAndRefreshSummary(move, request.deviceId, request.userId, now)
            auditLogDao.insert(
                AuditLogEntity(
                    id = UuidV7.generate(now + 1),
                    businessId = request.businessId,
                    branchId = request.branchId,
                    userId = request.userId,
                    deviceId = request.deviceId,
                    action = "STOCK_${request.type.name}",
                    entityType = "stockMovements",
                    entityId = move.id,
                    afterJson = """{"delta":$delta,"reason":"${request.reason}"}""",
                    approvedByUserId = request.approvedByUserId,
                    createdAt = now
                )
            )
        }
        return AppResult.Success(move.toDomain())
    }

    override suspend fun postStockCount(request: PostStockCountRequest): AppResult<StockCount> {
        if (request.items.isEmpty()) return AppResult.Error("Add at least one item to stock count")
        val now = timeProvider.nowMillis()
        val countId = UuidV7.generate(now)
        val countEntity = StockCountEntity(
            id = countId,
            businessId = request.businessId,
            branchId = request.branchId,
            status = StockCountStatus.POSTED.name,
            note = request.note.trim(),
            createdAt = now,
            updatedAt = now,
            deviceId = request.deviceId,
            createdBy = request.userId,
            updatedBy = request.userId
        )
        val itemEntities = mutableListOf<StockCountItemEntity>()
        transactionRunner.runInTransaction {
            inventoryOpsDao.upsertStockCount(countEntity)
            request.items.forEachIndexed { idx, line ->
                val systemQty = stockLedgerDao.calculateStockFromLedger(
                    request.branchId,
                    line.productId,
                    line.variantId
                )
                itemEntities += StockCountItemEntity(
                    id = UuidV7.generate(now + idx + 1),
                    stockCountId = countId,
                    productId = line.productId,
                    variantId = line.variantId,
                    systemQuantity = systemQty,
                    countedQuantity = line.countedQuantity
                )
                val diff = line.countedQuantity - systemQty
                if (kotlin.math.abs(diff) > 0.0001) {
                    val moveType = if (diff > 0.0) StockMovementType.ADJUSTMENT_IN else StockMovementType.ADJUSTMENT_OUT
                    val productCost = productDao.getProduct(line.productId)?.product?.costPriceMinor ?: 0L
                    val move = StockMovementEntity(
                        id = UuidV7.generate(now + idx + 200),
                        businessId = request.businessId,
                        branchId = request.branchId,
                        productId = line.productId,
                        variantId = line.variantId,
                        type = moveType,
                        quantityDelta = diff,
                        unitCostMinor = productCost,
                        referenceId = countId,
                        reason = "Stock Count",
                        createdAt = now,
                        updatedAt = now,
                        deviceId = request.deviceId,
                        createdBy = request.userId,
                        updatedBy = request.userId
                    )
                    insertMovementAndRefreshSummary(move, request.deviceId, request.userId, now)
                }
            }
            inventoryOpsDao.upsertStockCountItems(itemEntities)
            outboxDao.enqueue(
                OutboxPayloadHelper.createOutboxEntry(
                    entityType = "stockCounts",
                    entityId = countId,
                    operation = OutboxOperation.CREATE,
                    nowMillis = now,
                    fields = mapOf("itemCount" to itemEntities.size.toString())
                )
            )
        }
        return AppResult.Success(countEntity.toDomain(itemEntities))
    }

    override suspend fun sendStockTransfer(request: SendTransferRequest): AppResult<StockTransfer> {
        if (request.items.isEmpty() || request.toBranchId.isBlank() || request.fromBranchId == request.toBranchId) {
            return AppResult.Error("Select a different destination branch and at least one item")
        }
        val now = timeProvider.nowMillis()
        val transferId = UuidV7.generate(now)
        val entity = StockTransferEntity(
            id = transferId,
            businessId = request.businessId,
            fromBranchId = request.fromBranchId,
            toBranchId = request.toBranchId.trim(),
            status = StockTransferStatus.IN_TRANSIT.name,
            note = request.note.trim(),
            createdAt = now,
            updatedAt = now,
            deviceId = request.deviceId,
            createdBy = request.userId,
            updatedBy = request.userId
        )
        val itemEntities = request.items.mapIndexed { idx, line ->
            StockTransferItemEntity(
                id = UuidV7.generate(now + idx + 1),
                stockTransferId = transferId,
                productId = line.productId,
                variantId = line.variantId,
                quantity = line.quantity
            )
        }
        transactionRunner.runInTransaction {
            inventoryOpsDao.upsertStockTransfer(entity)
            inventoryOpsDao.upsertStockTransferItems(itemEntities)
            request.items.forEachIndexed { idx, line ->
                val move = StockMovementEntity(
                    id = UuidV7.generate(now + idx + 200),
                    businessId = request.businessId,
                    branchId = request.fromBranchId,
                    productId = line.productId,
                    variantId = line.variantId,
                    type = StockMovementType.TRANSFER_OUT,
                    quantityDelta = -line.quantity,
                    unitCostMinor = line.unitCost.minorUnits,
                    referenceId = transferId,
                    reason = "Transfer to ${entity.toBranchId}",
                    createdAt = now,
                    updatedAt = now,
                    deviceId = request.deviceId,
                    createdBy = request.userId,
                    updatedBy = request.userId
                )
                insertMovementAndRefreshSummary(move, request.deviceId, request.userId, now)
            }
            outboxDao.enqueue(
                OutboxPayloadHelper.createOutboxEntry(
                    entityType = "stockTransfers",
                    entityId = transferId,
                    operation = OutboxOperation.CREATE,
                    nowMillis = now,
                    fields = mapOf("status" to StockTransferStatus.IN_TRANSIT.name)
                )
            )
        }
        return AppResult.Success(entity.toDomain(itemEntities))
    }

    override suspend fun receiveStockTransfer(
        transferId: String,
        deviceId: String,
        userId: String
    ): AppResult<StockTransfer> {
        val transfer = inventoryOpsDao.getStockTransfer(transferId)
        return when {
            transfer == null -> AppResult.Error("Transfer not found")
            transfer.status == StockTransferStatus.RECEIVED.name -> AppResult.Error("Transfer already received")
            else -> {
                val items = inventoryOpsDao.getStockTransferItems(transferId)
                val now = timeProvider.nowMillis()
                val updatedTransfer = transfer.copy(
                    status = StockTransferStatus.RECEIVED.name,
                    updatedAt = now,
                    version = transfer.version + 1L,
                    updatedBy = userId
                )
                transactionRunner.runInTransaction {
                    inventoryOpsDao.upsertStockTransfer(updatedTransfer)
                    items.forEachIndexed { idx, line ->
                        val costMinor = productDao.getProduct(line.productId)?.product?.costPriceMinor ?: 0L
                        val move = StockMovementEntity(
                            id = UuidV7.generate(now + idx + 100),
                            businessId = transfer.businessId,
                            branchId = transfer.toBranchId,
                            productId = line.productId,
                            variantId = line.variantId,
                            type = StockMovementType.TRANSFER_IN,
                            quantityDelta = line.quantity,
                            unitCostMinor = costMinor,
                            referenceId = transferId,
                            reason = "Received from ${transfer.fromBranchId}",
                            createdAt = now,
                            updatedAt = now,
                            deviceId = deviceId,
                            createdBy = userId,
                            updatedBy = userId
                        )
                        insertMovementAndRefreshSummary(move, deviceId, userId, now)
                    }
                    outboxDao.enqueue(
                        OutboxPayloadHelper.createOutboxEntry(
                            entityType = "stockTransfers",
                            entityId = transferId,
                            operation = OutboxOperation.UPDATE,
                            nowMillis = now,
                            fields = mapOf("status" to StockTransferStatus.RECEIVED.name)
                        )
                    )
                }
                AppResult.Success(updatedTransfer.toDomain(items))
            }
        }
    }

    private suspend fun insertMovementAndRefreshSummary(
        move: StockMovementEntity,
        deviceId: String,
        userId: String,
        now: Long
    ) {
        stockLedgerDao.insertMovement(move.copy(deviceId = deviceId, updatedBy = userId))
        val updatedStock = stockLedgerDao.calculateStockFromLedger(
            branchId = move.branchId,
            productId = move.productId,
            variantId = move.variantId
        )
        stockLedgerDao.upsertSummary(
            StockSummaryEntity(
                compositeKey = "${move.branchId}_${move.productId}_${move.variantId ?: "base"}",
                businessId = move.businessId,
                branchId = move.branchId,
                productId = move.productId,
                variantId = move.variantId,
                currentStock = updatedStock,
                updatedAt = now
            )
        )
        outboxDao.enqueue(
            OutboxPayloadHelper.createOutboxEntry(
                entityType = "stockMovements",
                entityId = move.id,
                operation = OutboxOperation.CREATE,
                nowMillis = now,
                fields = mapOf(
                    "productId" to move.productId,
                    "type" to move.type.name,
                    "quantityDelta" to move.quantityDelta.toString()
                )
            )
        )
    }
}
