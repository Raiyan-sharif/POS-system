package com.supperpos.core.model

import com.supperpos.core.common.Money

enum class RoundingModeOption {
    NONE,
    NEAREST_ONE_TAKA,
    NEAREST_HALF_TAKA
}

data class Customer(
    val id: String,
    val businessId: String,
    val branchId: String,
    val name: String,
    val phone: String = "",
    val address: String = "",
    val groupId: String? = null,
    val creditLimit: Money = Money.ZERO,
    val openingDue: Money = Money.ZERO,
    val currentDue: Money = Money.ZERO,
    val loyaltyPoints: Long = 0L,
    val createdAt: Long,
    val updatedAt: Long,
    val syncStatus: SyncStatus = SyncStatus.PENDING
)

data class CustomerLedgerEntry(
    val id: String,
    val customerId: String,
    val businessId: String,
    val branchId: String,
    val entryType: String,
    val amount: Money,
    val method: PaymentMethod? = null,
    val referenceId: String = "",
    val note: String = "",
    val createdAt: Long,
    val updatedAt: Long
)

data class Coupon(
    val id: String,
    val businessId: String,
    val branchId: String,
    val code: String,
    val discountType: DiscountType,
    val discountValue: Long,
    val minSpend: Money = Money.ZERO,
    val expiresAtMillis: Long? = null,
    val isActive: Boolean = true,
    val createdAt: Long,
    val updatedAt: Long
)

data class Shift(
    val id: String,
    val businessId: String,
    val branchId: String,
    val userId: String,
    val openingCash: Money,
    val expectedCash: Money = Money.ZERO,
    val countedCash: Money? = null,
    val openedAt: Long,
    val closedAt: Long? = null,
    val isClosed: Boolean = false,
    val note: String = "",
    val createdAt: Long,
    val updatedAt: Long
)

data class CashMovement(
    val id: String,
    val businessId: String,
    val branchId: String,
    val shiftId: String,
    val isCashIn: Boolean,
    val amount: Money,
    val reason: String,
    val createdAt: Long,
    val updatedAt: Long
)

data class Sale(
    val id: String,
    val businessId: String,
    val branchId: String,
    val invoiceNumber: String,
    val shiftId: String,
    val customerId: String? = null,
    val subtotal: Money,
    val itemDiscount: Money,
    val cartDiscount: Money,
    val tax: Money,
    val serviceCharge: Money,
    val rounding: Money,
    val grandTotal: Money,
    val paid: Money,
    val change: Money,
    val due: Money,
    val isVoided: Boolean = false,
    val voidReason: String? = null,
    val note: String = "",
    val createdAt: Long,
    val updatedAt: Long,
    val createdBy: String = "",
    val syncStatus: SyncStatus = SyncStatus.PENDING
)

data class SaleItem(
    val id: String,
    val saleId: String,
    val businessId: String,
    val branchId: String,
    val productId: String,
    val variantId: String? = null,
    val batchId: String? = null,
    val productName: String,
    val quantity: Double,
    val unitPrice: Money,
    val costPrice: Money,
    val discount: Money,
    val tax: Money,
    val lineTotal: Money,
    val note: String = ""
)

data class SalePayment(
    val id: String,
    val saleId: String,
    val businessId: String,
    val branchId: String,
    val method: PaymentMethod,
    val amount: Money,
    val transactionRef: String = "",
    val createdAt: Long
)

data class SaleReturn(
    val id: String,
    val saleId: String,
    val businessId: String,
    val branchId: String,
    val returnNumber: String,
    val refundTotal: Money,
    val refundMethod: PaymentMethod,
    val reason: String,
    val approvedByUserId: String? = null,
    val createdAt: Long,
    val updatedAt: Long
)

data class SaleReturnItem(
    val id: String,
    val saleReturnId: String,
    val saleItemId: String,
    val productId: String,
    val variantId: String? = null,
    val quantityReturned: Double,
    val refundAmount: Money,
    val restocked: Boolean = true
)

data class SaleDetails(
    val sale: Sale,
    val items: List<SaleItem>,
    val payments: List<SalePayment>,
    val returns: List<SaleReturn> = emptyList(),
    val returnedQtyBySaleItemId: Map<String, Double> = emptyMap(),
    val customer: Customer? = null
)

data class HeldCart(
    val id: String,
    val businessId: String,
    val branchId: String,
    val customerId: String? = null,
    val label: String,
    val note: String = "",
    val items: List<HeldCartItem> = emptyList(),
    val createdAt: Long,
    val updatedAt: Long
)

data class HeldCartItem(
    val id: String,
    val heldCartId: String,
    val productId: String,
    val variantId: String? = null,
    val quantity: Double,
    val overridePrice: Money? = null,
    val discount: Money = Money.ZERO,
    val note: String = ""
)
