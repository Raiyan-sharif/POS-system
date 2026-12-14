package com.supperpos.core.model

import com.supperpos.core.common.Money

enum class StockCountStatus {
    DRAFT,
    POSTED
}

enum class StockTransferStatus {
    IN_TRANSIT,
    RECEIVED,
    CANCELLED
}

enum class PurchaseStatus {
    ORDERED,
    RECEIVED,
    RETURNED
}

data class ProductBatch(
    val id: String,
    val businessId: String,
    val branchId: String,
    val productId: String,
    val variantId: String? = null,
    val batchNumber: String,
    val expiryDateMillis: Long? = null,
    val quantityRemaining: Double,
    val costPrice: Money,
    val createdAt: Long,
    val updatedAt: Long
)

data class StockMovement(
    val id: String,
    val businessId: String,
    val branchId: String,
    val productId: String,
    val variantId: String? = null,
    val batchId: String? = null,
    val type: StockMovementType,
    val quantityDelta: Double,
    val unitCost: Money,
    val referenceId: String = "",
    val reason: String = "",
    val createdAt: Long
)

data class StockCountItem(
    val id: String,
    val stockCountId: String,
    val productId: String,
    val productName: String = "",
    val variantId: String? = null,
    val systemQuantity: Double,
    val countedQuantity: Double
)

data class StockCount(
    val id: String,
    val businessId: String,
    val branchId: String,
    val status: StockCountStatus,
    val note: String = "",
    val items: List<StockCountItem> = emptyList(),
    val createdAt: Long,
    val updatedAt: Long
)

data class StockTransferItem(
    val id: String,
    val stockTransferId: String,
    val productId: String,
    val productName: String = "",
    val variantId: String? = null,
    val quantity: Double
)

data class StockTransfer(
    val id: String,
    val businessId: String,
    val fromBranchId: String,
    val toBranchId: String,
    val status: StockTransferStatus,
    val note: String = "",
    val items: List<StockTransferItem> = emptyList(),
    val createdAt: Long,
    val updatedAt: Long
)

data class Supplier(
    val id: String,
    val businessId: String,
    val branchId: String,
    val name: String,
    val phone: String = "",
    val address: String = "",
    val openingBalance: Money = Money.ZERO,
    val payableBalance: Money = Money.ZERO,
    val createdAt: Long,
    val updatedAt: Long,
    val syncStatus: SyncStatus = SyncStatus.PENDING
)

data class SupplierLedgerEntry(
    val id: String,
    val supplierId: String,
    val businessId: String,
    val branchId: String,
    val entryType: String,
    val amount: Money,
    val referenceId: String = "",
    val note: String = "",
    val createdAt: Long
)

data class PurchaseItem(
    val id: String,
    val purchaseId: String,
    val productId: String,
    val productName: String = "",
    val variantId: String? = null,
    val quantity: Double,
    val unitCost: Money,
    val lineTotal: Money,
    val batchNumber: String? = null,
    val expiryDateMillis: Long? = null
)

data class Purchase(
    val id: String,
    val businessId: String,
    val branchId: String,
    val supplierId: String,
    val supplierName: String = "",
    val referenceNumber: String,
    val status: PurchaseStatus,
    val totalAmount: Money,
    val paidAmount: Money,
    val note: String = "",
    val items: List<PurchaseItem> = emptyList(),
    val createdAt: Long,
    val updatedAt: Long,
    val syncStatus: SyncStatus = SyncStatus.PENDING
)

data class SupplierPayment(
    val id: String,
    val supplierId: String,
    val purchaseId: String? = null,
    val businessId: String,
    val branchId: String,
    val method: PaymentMethod,
    val amount: Money,
    val note: String = "",
    val createdAt: Long
)

data class CustomerGroup(
    val id: String,
    val businessId: String,
    val branchId: String,
    val name: String,
    val createdAt: Long,
    val updatedAt: Long
)

data class LoyaltyTransaction(
    val id: String,
    val customerId: String,
    val businessId: String,
    val branchId: String,
    val pointsDelta: Long,
    val referenceSaleId: String? = null,
    val note: String = "",
    val createdAt: Long
)

data class ExpenseCategory(
    val id: String,
    val businessId: String,
    val branchId: String,
    val name: String,
    val createdAt: Long,
    val updatedAt: Long
)

data class Expense(
    val id: String,
    val businessId: String,
    val branchId: String,
    val categoryId: String,
    val categoryName: String = "",
    val amount: Money,
    val method: PaymentMethod,
    val note: String = "",
    val receiptImageUri: String? = null,
    val createdAt: Long,
    val updatedAt: Long,
    val syncStatus: SyncStatus = SyncStatus.PENDING
)
