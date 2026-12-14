package com.supperpos.core.data.mapper

import com.supperpos.core.common.Money
import com.supperpos.core.database.dao.SupplierWithBalanceRow
import com.supperpos.core.database.entity.BatchEntity
import com.supperpos.core.database.entity.CustomerGroupEntity
import com.supperpos.core.database.entity.ExpenseCategoryEntity
import com.supperpos.core.database.entity.ExpenseEntity
import com.supperpos.core.database.entity.LoyaltyTransactionEntity
import com.supperpos.core.database.entity.PurchaseEntity
import com.supperpos.core.database.entity.PurchaseItemEntity
import com.supperpos.core.database.entity.StockCountEntity
import com.supperpos.core.database.entity.StockCountItemEntity
import com.supperpos.core.database.entity.StockMovementEntity
import com.supperpos.core.database.entity.StockTransferEntity
import com.supperpos.core.database.entity.StockTransferItemEntity
import com.supperpos.core.database.entity.SupplierEntity
import com.supperpos.core.database.entity.SupplierLedgerEntryEntity
import com.supperpos.core.database.entity.SupplierPaymentEntity
import com.supperpos.core.model.CustomerGroup
import com.supperpos.core.model.Expense
import com.supperpos.core.model.ExpenseCategory
import com.supperpos.core.model.LoyaltyTransaction
import com.supperpos.core.model.ProductBatch
import com.supperpos.core.model.Purchase
import com.supperpos.core.model.PurchaseItem
import com.supperpos.core.model.PurchaseStatus
import com.supperpos.core.model.StockCount
import com.supperpos.core.model.StockCountItem
import com.supperpos.core.model.StockCountStatus
import com.supperpos.core.model.StockMovement
import com.supperpos.core.model.StockTransfer
import com.supperpos.core.model.StockTransferItem
import com.supperpos.core.model.StockTransferStatus
import com.supperpos.core.model.Supplier
import com.supperpos.core.model.SupplierLedgerEntry
import com.supperpos.core.model.SupplierPayment

fun BatchEntity.toDomain(): ProductBatch = ProductBatch(
    id = id,
    businessId = businessId,
    branchId = branchId,
    productId = productId,
    variantId = variantId,
    batchNumber = batchNumber,
    expiryDateMillis = expiryDateMillis,
    quantityRemaining = quantityRemaining,
    costPrice = Money(costPriceMinor),
    createdAt = createdAt,
    updatedAt = updatedAt
)

fun StockMovementEntity.toDomain(): StockMovement = StockMovement(
    id = id,
    businessId = businessId,
    branchId = branchId,
    productId = productId,
    variantId = variantId,
    batchId = batchId,
    type = type,
    quantityDelta = quantityDelta,
    unitCost = Money(unitCostMinor),
    referenceId = referenceId,
    reason = reason,
    createdAt = createdAt
)

fun StockCountEntity.toDomain(
    items: List<StockCountItemEntity> = emptyList(),
    productNames: Map<String, String> = emptyMap()
): StockCount = StockCount(
    id = id,
    businessId = businessId,
    branchId = branchId,
    status = runCatching { StockCountStatus.valueOf(status) }.getOrDefault(StockCountStatus.POSTED),
    note = note,
    items = items.map { item ->
        StockCountItem(
            id = item.id,
            stockCountId = item.stockCountId,
            productId = item.productId,
            productName = productNames[item.productId].orEmpty(),
            variantId = item.variantId,
            systemQuantity = item.systemQuantity,
            countedQuantity = item.countedQuantity
        )
    },
    createdAt = createdAt,
    updatedAt = updatedAt
)

fun StockTransferEntity.toDomain(
    items: List<StockTransferItemEntity> = emptyList(),
    productNames: Map<String, String> = emptyMap()
): StockTransfer = StockTransfer(
    id = id,
    businessId = businessId,
    fromBranchId = fromBranchId,
    toBranchId = toBranchId,
    status = runCatching { StockTransferStatus.valueOf(status) }.getOrDefault(StockTransferStatus.IN_TRANSIT),
    note = note,
    items = items.map { item ->
        StockTransferItem(
            id = item.id,
            stockTransferId = item.stockTransferId,
            productId = item.productId,
            productName = productNames[item.productId].orEmpty(),
            variantId = item.variantId,
            quantity = item.quantity
        )
    },
    createdAt = createdAt,
    updatedAt = updatedAt
)

fun SupplierWithBalanceRow.toDomain(): Supplier = Supplier(
    id = supplier.id,
    businessId = supplier.businessId,
    branchId = supplier.branchId,
    name = supplier.name,
    phone = supplier.phone,
    address = supplier.address,
    openingBalance = Money(supplier.openingBalanceMinor),
    payableBalance = Money(payableBalanceMinor),
    createdAt = supplier.createdAt,
    updatedAt = supplier.updatedAt,
    syncStatus = supplier.syncStatus
)

fun Supplier.toEntity(deviceId: String, userId: String): SupplierEntity = SupplierEntity(
    id = id,
    businessId = businessId,
    branchId = branchId,
    name = name,
    phone = phone,
    address = address,
    openingBalanceMinor = openingBalance.minorUnits,
    createdAt = createdAt,
    updatedAt = updatedAt,
    syncStatus = syncStatus,
    deviceId = deviceId,
    createdBy = userId,
    updatedBy = userId
)

fun SupplierLedgerEntryEntity.toDomain(): SupplierLedgerEntry = SupplierLedgerEntry(
    id = id,
    supplierId = supplierId,
    businessId = businessId,
    branchId = branchId,
    entryType = entryType,
    amount = Money(amountMinor),
    referenceId = referenceId,
    note = note,
    createdAt = createdAt
)

fun PurchaseEntity.toDomain(
    supplierName: String = "",
    items: List<PurchaseItemEntity> = emptyList(),
    productNames: Map<String, String> = emptyMap()
): Purchase = Purchase(
    id = id,
    businessId = businessId,
    branchId = branchId,
    supplierId = supplierId,
    supplierName = supplierName,
    referenceNumber = referenceNumber,
    status = runCatching { PurchaseStatus.valueOf(status) }.getOrDefault(PurchaseStatus.RECEIVED),
    totalAmount = Money(totalMinor),
    paidAmount = Money(paidMinor),
    note = note,
    items = items.map { it.toDomain(productNames[it.productId].orEmpty()) },
    createdAt = createdAt,
    updatedAt = updatedAt,
    syncStatus = syncStatus
)

fun PurchaseItemEntity.toDomain(productName: String = ""): PurchaseItem = PurchaseItem(
    id = id,
    purchaseId = purchaseId,
    productId = productId,
    productName = productName,
    variantId = variantId,
    quantity = quantity,
    unitCost = Money(unitCostMinor),
    lineTotal = Money(lineTotalMinor),
    batchNumber = batchNumber,
    expiryDateMillis = expiryDateMillis
)

fun SupplierPaymentEntity.toDomain(): SupplierPayment = SupplierPayment(
    id = id,
    supplierId = supplierId,
    purchaseId = purchaseId,
    businessId = businessId,
    branchId = branchId,
    method = method,
    amount = Money(amountMinor),
    note = note,
    createdAt = createdAt
)

fun CustomerGroupEntity.toDomain(): CustomerGroup = CustomerGroup(
    id = id,
    businessId = businessId,
    branchId = branchId,
    name = name,
    createdAt = createdAt,
    updatedAt = updatedAt
)

fun LoyaltyTransactionEntity.toDomain(): LoyaltyTransaction = LoyaltyTransaction(
    id = id,
    customerId = customerId,
    businessId = businessId,
    branchId = branchId,
    pointsDelta = pointsDelta,
    referenceSaleId = referenceSaleId,
    note = note,
    createdAt = createdAt
)

fun ExpenseCategoryEntity.toDomain(): ExpenseCategory = ExpenseCategory(
    id = id,
    businessId = businessId,
    branchId = branchId,
    name = name,
    createdAt = createdAt,
    updatedAt = updatedAt
)

fun ExpenseEntity.toDomain(categoryName: String = ""): Expense = Expense(
    id = id,
    businessId = businessId,
    branchId = branchId,
    categoryId = categoryId,
    categoryName = categoryName,
    amount = Money(amountMinor),
    method = method,
    note = note,
    receiptImageUri = receiptImageUri,
    createdAt = createdAt,
    updatedAt = updatedAt,
    syncStatus = syncStatus
)
