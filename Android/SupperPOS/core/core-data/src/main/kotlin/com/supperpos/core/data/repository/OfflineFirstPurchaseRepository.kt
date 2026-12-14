package com.supperpos.core.data.repository

import com.supperpos.core.common.AppResult
import com.supperpos.core.common.Money
import com.supperpos.core.common.TimeProvider
import com.supperpos.core.common.UuidV7
import com.supperpos.core.data.TransactionRunner
import com.supperpos.core.data.mapper.toDomain
import com.supperpos.core.data.mapper.toEntity
import com.supperpos.core.database.dao.OutboxDao
import com.supperpos.core.database.dao.ProductDao
import com.supperpos.core.database.dao.PurchaseAndSupplierDao
import com.supperpos.core.database.dao.StockLedgerDao
import com.supperpos.core.database.entity.BatchEntity
import com.supperpos.core.database.entity.PurchaseEntity
import com.supperpos.core.database.entity.PurchaseItemEntity
import com.supperpos.core.database.entity.StockMovementEntity
import com.supperpos.core.database.entity.StockSummaryEntity
import com.supperpos.core.database.entity.SupplierLedgerEntryEntity
import com.supperpos.core.database.entity.SupplierPaymentEntity
import com.supperpos.core.model.CostingMethod
import com.supperpos.core.model.OutboxOperation
import com.supperpos.core.model.PaymentMethod
import com.supperpos.core.model.Purchase
import com.supperpos.core.model.PurchaseStatus
import com.supperpos.core.model.StockMovementType
import com.supperpos.core.model.Supplier
import com.supperpos.core.model.SupplierLedgerEntry
import com.supperpos.core.model.SupplierPayment
import com.supperpos.core.model.SyncStatus
import com.supperpos.core.model.usecase.WeightedAverageCostUseCase
import java.math.BigDecimal
import java.math.RoundingMode
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

data class PurchaseLineSpec(
    val productId: String,
    val variantId: String? = null,
    val quantity: Double,
    val unitCost: Money,
    val batchNumber: String? = null,
    val expiryDateMillis: Long? = null
)

data class CreatePurchaseRequest(
    val businessId: String,
    val branchId: String,
    val supplierId: String,
    val referenceNumber: String,
    val items: List<PurchaseLineSpec>,
    val receiveImmediately: Boolean = true,
    val paidAmount: Money = Money.ZERO,
    val paymentMethod: PaymentMethod = PaymentMethod.CASH,
    val costingMethod: CostingMethod = CostingMethod.WEIGHTED_AVERAGE,
    val note: String = "",
    val deviceId: String,
    val userId: String
)

data class SupplierPaymentRequest(
    val supplierId: String,
    val purchaseId: String? = null,
    val businessId: String,
    val branchId: String,
    val method: PaymentMethod,
    val amount: Money,
    val note: String = "",
    val deviceId: String,
    val userId: String
)

data class PurchaseReturnLineSpec(val purchaseItemId: String, val quantity: Double)

data class PurchaseReturnRequest(
    val purchaseId: String,
    val items: List<PurchaseReturnLineSpec>,
    val note: String,
    val deviceId: String,
    val userId: String
)

interface PurchaseRepository {
    fun observeSuppliers(branchId: String): Flow<List<Supplier>>
    fun observeSupplierLedger(supplierId: String): Flow<List<SupplierLedgerEntry>>
    fun observePurchases(branchId: String): Flow<List<Purchase>>
    fun observeSupplierPayments(branchId: String): Flow<List<SupplierPayment>>
    suspend fun getSupplier(supplierId: String): Supplier?
    suspend fun getPurchase(purchaseId: String): Purchase?
    suspend fun saveSupplier(supplier: Supplier, deviceId: String, userId: String)
    suspend fun createOrReceivePurchase(request: CreatePurchaseRequest): AppResult<Purchase>
    suspend fun receiveOrderedPurchase(
        purchaseId: String,
        paidAmount: Money,
        method: PaymentMethod,
        costingMethod: CostingMethod,
        deviceId: String,
        userId: String
    ): AppResult<Purchase>
    suspend fun recordSupplierPayment(request: SupplierPaymentRequest): AppResult<SupplierPayment>
    suspend fun recordPurchaseReturn(request: PurchaseReturnRequest): AppResult<Purchase>
}

class OfflineFirstPurchaseRepository @Inject constructor(
    private val dao: PurchaseAndSupplierDao,
    private val productDao: ProductDao,
    private val stockLedgerDao: StockLedgerDao,
    private val outboxDao: OutboxDao,
    private val transactionRunner: TransactionRunner,
    private val timeProvider: TimeProvider
) : PurchaseRepository {

    override fun observeSuppliers(branchId: String): Flow<List<Supplier>> =
        dao.observeSuppliersWithBalance(branchId).map { rows -> rows.map { it.toDomain() } }

    override fun observeSupplierLedger(supplierId: String): Flow<List<SupplierLedgerEntry>> =
        dao.observeSupplierLedger(supplierId).map { list -> list.map { it.toDomain() } }

    override fun observePurchases(branchId: String): Flow<List<Purchase>> =
        dao.observePurchases(branchId).map { list -> list.map { it.toDomain() } }

    override fun observeSupplierPayments(branchId: String): Flow<List<SupplierPayment>> =
        dao.observeSupplierPayments(branchId).map { list -> list.map { it.toDomain() } }

    override suspend fun getSupplier(supplierId: String): Supplier? = dao.getSupplierWithBalance(supplierId)?.toDomain()

    override suspend fun getPurchase(purchaseId: String): Purchase? {
        val purchase = dao.getPurchase(purchaseId) ?: return null
        val supplier = dao.getSupplierWithBalance(purchase.supplierId)?.supplier
        val items = dao.getPurchaseItems(purchaseId)
        val names = items.associate { it.productId to (productDao.getProduct(it.productId)?.product?.nameEn ?: "") }
        return purchase.toDomain(supplierName = supplier?.name.orEmpty(), items = items, productNames = names)
    }

    override suspend fun saveSupplier(supplier: Supplier, deviceId: String, userId: String) {
        val now = timeProvider.nowMillis()
        transactionRunner.runInTransaction {
            val existing = dao.getSupplierWithBalance(supplier.id)
            val op = if (existing == null) OutboxOperation.CREATE else OutboxOperation.UPDATE
            val entity = supplier.copy(updatedAt = now, syncStatus = SyncStatus.PENDING).toEntity(deviceId, userId)
            dao.upsertSupplier(entity)
            outboxDao.enqueue(
                OutboxPayloadHelper.createOutboxEntry(
                    entityType = "suppliers",
                    entityId = entity.id,
                    operation = op,
                    nowMillis = now,
                    fields = mapOf("name" to entity.name, "phone" to entity.phone)
                )
            )
        }
    }

    override suspend fun createOrReceivePurchase(request: CreatePurchaseRequest): AppResult<Purchase> {
        if (request.items.isEmpty() || request.items.any { it.quantity <= 0.0 }) {
            return AppResult.Error("Add at least one item with positive quantity")
        }
        val now = timeProvider.nowMillis()
        val purchaseId = UuidV7.generate(now)
        val lineEntities = request.items.mapIndexed { idx, spec ->
            val lineTotalMinor = BigDecimal.valueOf(spec.quantity)
                .multiply(BigDecimal.valueOf(spec.unitCost.minorUnits))
                .setScale(0, RoundingMode.HALF_UP)
                .longValueExact()
            PurchaseItemEntity(
                id = UuidV7.generate(now + idx + 1),
                purchaseId = purchaseId,
                productId = spec.productId,
                variantId = spec.variantId,
                quantity = spec.quantity,
                unitCostMinor = spec.unitCost.minorUnits,
                lineTotalMinor = lineTotalMinor,
                batchNumber = spec.batchNumber?.trim()?.ifBlank { null },
                expiryDateMillis = spec.expiryDateMillis
            )
        }
        val totalMinor = lineEntities.sumOf { it.lineTotalMinor }
        val status = if (request.receiveImmediately) PurchaseStatus.RECEIVED else PurchaseStatus.ORDERED
        val purchaseEntity = PurchaseEntity(
            id = purchaseId,
            businessId = request.businessId,
            branchId = request.branchId,
            supplierId = request.supplierId,
            referenceNumber = request.referenceNumber.ifBlank { "PO-${now % 100000}" },
            status = status.name,
            totalMinor = totalMinor,
            paidMinor = if (request.receiveImmediately) request.paidAmount.minorUnits else 0L,
            note = request.note.trim(),
            createdAt = now,
            updatedAt = now,
            deviceId = request.deviceId,
            createdBy = request.userId,
            updatedBy = request.userId
        )

        transactionRunner.runInTransaction {
            dao.upsertPurchase(purchaseEntity)
            dao.upsertPurchaseItems(lineEntities)
            if (request.receiveImmediately) {
                applyGrnEffects(
                    purchase = purchaseEntity,
                    items = lineEntities,
                    paidAmount = request.paidAmount,
                    method = request.paymentMethod,
                    costingMethod = request.costingMethod,
                    deviceId = request.deviceId,
                    userId = request.userId,
                    now = now
                )
            }
            outboxDao.enqueue(
                OutboxPayloadHelper.createOutboxEntry(
                    entityType = "purchases",
                    entityId = purchaseId,
                    operation = OutboxOperation.CREATE,
                    nowMillis = now,
                    fields = mapOf("status" to status.name, "totalMinor" to totalMinor.toString())
                )
            )
        }
        return AppResult.Success(purchaseEntity.toDomain(items = lineEntities))
    }

    override suspend fun receiveOrderedPurchase(
        purchaseId: String,
        paidAmount: Money,
        method: PaymentMethod,
        costingMethod: CostingMethod,
        deviceId: String,
        userId: String
    ): AppResult<Purchase> {
        val existing = dao.getPurchase(purchaseId)
        return when {
            existing == null -> AppResult.Error("Purchase not found")
            existing.status == PurchaseStatus.RECEIVED.name -> AppResult.Error("Purchase goods already received")
            else -> {
                val items = dao.getPurchaseItems(purchaseId)
                val now = timeProvider.nowMillis()
                val updated = existing.copy(
                    status = PurchaseStatus.RECEIVED.name,
                    paidMinor = paidAmount.minorUnits,
                    updatedAt = now,
                    version = existing.version + 1L,
                    updatedBy = userId
                )
                transactionRunner.runInTransaction {
                    dao.upsertPurchase(updated)
                    applyGrnEffects(updated, items, paidAmount, method, costingMethod, deviceId, userId, now)
                    outboxDao.enqueue(
                        OutboxPayloadHelper.createOutboxEntry(
                            entityType = "purchases",
                            entityId = purchaseId,
                            operation = OutboxOperation.UPDATE,
                            nowMillis = now,
                            fields = mapOf("status" to PurchaseStatus.RECEIVED.name)
                        )
                    )
                }
                AppResult.Success(updated.toDomain(items = items))
            }
        }
    }

    override suspend fun recordSupplierPayment(request: SupplierPaymentRequest): AppResult<SupplierPayment> {
        if (request.amount.minorUnits <= 0L) return AppResult.Error("Payment amount must be positive")
        val now = timeProvider.nowMillis()
        val payment = insertSupplierPaymentInternal(
            supplierId = request.supplierId,
            purchaseId = request.purchaseId,
            businessId = request.businessId,
            branchId = request.branchId,
            method = request.method,
            amount = request.amount,
            note = request.note,
            deviceId = request.deviceId,
            userId = request.userId,
            now = now
        )
        transactionRunner.runInTransaction {
            dao.insertSupplierPayment(payment)
            dao.insertSupplierLedgerEntry(
                SupplierLedgerEntryEntity(
                    id = UuidV7.generate(now + 1),
                    supplierId = request.supplierId,
                    businessId = request.businessId,
                    branchId = request.branchId,
                    entryType = "PAYMENT",
                    amountMinor = -payment.amountMinor,
                    referenceId = payment.id,
                    note = request.note.ifBlank { "Supplier payment" },
                    createdAt = now,
                    updatedAt = now,
                    deviceId = request.deviceId,
                    createdBy = request.userId,
                    updatedBy = request.userId
                )
            )
            outboxDao.enqueue(
                OutboxPayloadHelper.createOutboxEntry(
                    entityType = "supplierPayments",
                    entityId = payment.id,
                    operation = OutboxOperation.CREATE,
                    nowMillis = now,
                    fields = mapOf("supplierId" to request.supplierId, "amountMinor" to payment.amountMinor.toString())
                )
            )
        }
        return AppResult.Success(payment.toDomain())
    }

    override suspend fun recordPurchaseReturn(request: PurchaseReturnRequest): AppResult<Purchase> {
        val purchase = dao.getPurchase(request.purchaseId) ?: return AppResult.Error("Purchase not found")
        val items = dao.getPurchaseItems(request.purchaseId)
        val itemMap = items.associateBy { it.id }
        val validLines = request.items.filter { line ->
            val src = itemMap[line.purchaseItemId]
            src != null && line.quantity > 0.0 && line.quantity <= src.quantity
        }
        return if (validLines.isEmpty()) {
            AppResult.Error("Select valid return quantities")
        } else {
            val now = timeProvider.nowMillis()
            val totalReturnMinor = validLines.sumOf { line ->
                val src = itemMap.getValue(line.purchaseItemId)
                BigDecimal.valueOf(line.quantity)
                    .multiply(BigDecimal.valueOf(src.unitCostMinor))
                    .setScale(0, RoundingMode.HALF_UP)
                    .longValueExact()
            }
            val updated = purchase.copy(
                status = PurchaseStatus.RETURNED.name,
                updatedAt = now,
                version = purchase.version + 1L,
                updatedBy = request.userId
            )
            transactionRunner.runInTransaction {
                applyPurchaseReturnTx(purchase, updated, validLines, itemMap, totalReturnMinor, request, now)
            }
            AppResult.Success(updated.toDomain(items = items))
        }
    }

    private suspend fun applyPurchaseReturnTx(
        purchase: PurchaseEntity,
        updated: PurchaseEntity,
        validLines: List<PurchaseReturnLineSpec>,
        itemMap: Map<String, PurchaseItemEntity>,
        totalReturnMinor: Long,
        request: PurchaseReturnRequest,
        now: Long
    ) {
        dao.upsertPurchase(updated)
        validLines.forEachIndexed { idx, line ->
            val src = itemMap.getValue(line.purchaseItemId)
            val move = StockMovementEntity(
                id = UuidV7.generate(now + idx + 1),
                businessId = purchase.businessId,
                branchId = purchase.branchId,
                productId = src.productId,
                variantId = src.variantId,
                type = StockMovementType.ADJUSTMENT_OUT,
                quantityDelta = -line.quantity,
                unitCostMinor = src.unitCostMinor,
                referenceId = purchase.id,
                reason = request.note.ifBlank { "Purchase return ${purchase.referenceNumber}" },
                createdAt = now,
                updatedAt = now,
                deviceId = request.deviceId,
                createdBy = request.userId,
                updatedBy = request.userId
            )
            stockLedgerDao.insertMovement(move)
            refreshStockSummary(purchase.businessId, purchase.branchId, src.productId, src.variantId, now)
        }
        dao.insertSupplierLedgerEntry(
            SupplierLedgerEntryEntity(
                id = UuidV7.generate(now + 400),
                supplierId = purchase.supplierId,
                businessId = purchase.businessId,
                branchId = purchase.branchId,
                entryType = "PURCHASE_RETURN",
                amountMinor = -totalReturnMinor,
                referenceId = purchase.id,
                note = request.note.ifBlank { "Return ${purchase.referenceNumber}" },
                createdAt = now,
                updatedAt = now,
                deviceId = request.deviceId,
                createdBy = request.userId,
                updatedBy = request.userId
            )
        )
        outboxDao.enqueue(
            OutboxPayloadHelper.createOutboxEntry(
                entityType = "purchases",
                entityId = purchase.id,
                operation = OutboxOperation.UPDATE,
                nowMillis = now,
                fields = mapOf("status" to PurchaseStatus.RETURNED.name)
            )
        )
    }

    private suspend fun applyGrnEffects(
        purchase: PurchaseEntity,
        items: List<PurchaseItemEntity>,
        paidAmount: Money,
        method: PaymentMethod,
        costingMethod: CostingMethod,
        deviceId: String,
        userId: String,
        now: Long
    ) {
        items.forEachIndexed { idx, item ->
            val currentStock = stockLedgerDao.calculateStockFromLedger(
                purchase.branchId,
                item.productId,
                item.variantId
            )
            updateProductCost(item, currentStock, costingMethod, userId, now)
            val batchId = upsertPurchaseBatchIfNeeded(purchase, item, deviceId, userId, now + idx + 50)
            val moveId = UuidV7.generate(now + idx + 200)
            stockLedgerDao.insertMovement(
                StockMovementEntity(
                    id = moveId,
                    businessId = purchase.businessId,
                    branchId = purchase.branchId,
                    productId = item.productId,
                    variantId = item.variantId,
                    batchId = batchId,
                    type = StockMovementType.PURCHASE,
                    quantityDelta = item.quantity,
                    unitCostMinor = item.unitCostMinor,
                    referenceId = purchase.id,
                    reason = "GRN ${purchase.referenceNumber}",
                    createdAt = now,
                    updatedAt = now,
                    deviceId = deviceId,
                    createdBy = userId,
                    updatedBy = userId
                )
            )
            refreshStockSummary(purchase.businessId, purchase.branchId, item.productId, item.variantId, now)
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
        dao.insertSupplierLedgerEntry(
            SupplierLedgerEntryEntity(
                id = UuidV7.generate(now + 500),
                supplierId = purchase.supplierId,
                businessId = purchase.businessId,
                branchId = purchase.branchId,
                entryType = "PURCHASE",
                amountMinor = purchase.totalMinor,
                referenceId = purchase.id,
                note = "GRN ${purchase.referenceNumber}",
                createdAt = now,
                updatedAt = now,
                deviceId = deviceId,
                createdBy = userId,
                updatedBy = userId
            )
        )
        recordGrnInitialPayment(purchase, paidAmount, method, deviceId, userId, now)
    }

    private suspend fun recordGrnInitialPayment(
        purchase: PurchaseEntity,
        paidAmount: Money,
        method: PaymentMethod,
        deviceId: String,
        userId: String,
        now: Long
    ) {
        if (paidAmount.minorUnits > 0L) {
            val pay = insertSupplierPaymentInternal(
                supplierId = purchase.supplierId,
                purchaseId = purchase.id,
                businessId = purchase.businessId,
                branchId = purchase.branchId,
                method = method,
                amount = paidAmount,
                note = "Paid on GRN ${purchase.referenceNumber}",
                deviceId = deviceId,
                userId = userId,
                now = now + 550
            )
            dao.insertSupplierPayment(pay)
            dao.insertSupplierLedgerEntry(
                SupplierLedgerEntryEntity(
                    id = UuidV7.generate(now + 600),
                    supplierId = purchase.supplierId,
                    businessId = purchase.businessId,
                    branchId = purchase.branchId,
                    entryType = "PAYMENT",
                    amountMinor = -paidAmount.minorUnits,
                    referenceId = pay.id,
                    note = pay.note,
                    createdAt = now,
                    updatedAt = now,
                    deviceId = deviceId,
                    createdBy = userId,
                    updatedBy = userId
                )
            )
        }
    }

    private suspend fun updateProductCost(
        item: PurchaseItemEntity,
        existingStock: Double,
        costingMethod: CostingMethod,
        userId: String,
        now: Long
    ) {
        val productRow = productDao.getProduct(item.productId) ?: return
        val existingCost = Money(productRow.product.costPriceMinor)
        val newCost = WeightedAverageCostUseCase.calculateNewUnitCost(
            existingStock = existingStock,
            existingUnitCost = existingCost,
            incomingQuantity = item.quantity,
            incomingUnitCost = Money(item.unitCostMinor),
            method = costingMethod
        )
        productDao.upsertProduct(
            productRow.product.copy(
                costPriceMinor = newCost.minorUnits,
                updatedAt = now,
                version = productRow.product.version + 1L,
                syncStatus = SyncStatus.PENDING,
                updatedBy = userId
            )
        )
    }

    private suspend fun upsertPurchaseBatchIfNeeded(
        purchase: PurchaseEntity,
        item: PurchaseItemEntity,
        deviceId: String,
        userId: String,
        now: Long
    ): String? {
        val batchNo = item.batchNumber
        if (batchNo.isNullOrBlank() && item.expiryDateMillis == null) return null
        val resolvedNo = batchNo ?: "B-${now % 100000}"
        val existing = stockLedgerDao.findBatchByNumber(purchase.branchId, item.productId, resolvedNo)
        val batch = if (existing != null) {
            existing.copy(
                quantityRemaining = existing.quantityRemaining + item.quantity,
                costPriceMinor = item.unitCostMinor,
                expiryDateMillis = item.expiryDateMillis ?: existing.expiryDateMillis,
                updatedAt = now,
                version = existing.version + 1L,
                syncStatus = SyncStatus.PENDING,
                updatedBy = userId
            )
        } else {
            BatchEntity(
                id = UuidV7.generate(now),
                businessId = purchase.businessId,
                branchId = purchase.branchId,
                productId = item.productId,
                variantId = item.variantId,
                batchNumber = resolvedNo,
                expiryDateMillis = item.expiryDateMillis,
                quantityRemaining = item.quantity,
                costPriceMinor = item.unitCostMinor,
                createdAt = now,
                updatedAt = now,
                deviceId = deviceId,
                createdBy = userId,
                updatedBy = userId
            )
        }
        stockLedgerDao.upsertBatches(listOf(batch))
        return batch.id
    }

    private suspend fun refreshStockSummary(
        businessId: String,
        branchId: String,
        productId: String,
        variantId: String?,
        now: Long
    ) {
        val stock = stockLedgerDao.calculateStockFromLedger(branchId, productId, variantId)
        stockLedgerDao.upsertSummary(
            StockSummaryEntity(
                compositeKey = "${branchId}_${productId}_${variantId ?: "base"}",
                businessId = businessId,
                branchId = branchId,
                productId = productId,
                variantId = variantId,
                currentStock = stock,
                updatedAt = now
            )
        )
    }

    private fun insertSupplierPaymentInternal(
        supplierId: String,
        purchaseId: String?,
        businessId: String,
        branchId: String,
        method: PaymentMethod,
        amount: Money,
        note: String,
        deviceId: String,
        userId: String,
        now: Long
    ): SupplierPaymentEntity = SupplierPaymentEntity(
        id = UuidV7.generate(now),
        supplierId = supplierId,
        purchaseId = purchaseId,
        businessId = businessId,
        branchId = branchId,
        method = method,
        amountMinor = kotlin.math.abs(amount.minorUnits),
        note = note.trim(),
        createdAt = now,
        updatedAt = now,
        deviceId = deviceId,
        createdBy = userId,
        updatedBy = userId
    )
}
