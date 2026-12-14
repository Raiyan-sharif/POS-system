package com.supperpos.core.data.mapper

import com.supperpos.core.common.Money
import com.supperpos.core.database.dao.CustomerWithDueRow
import com.supperpos.core.database.entity.CashMovementEntity
import com.supperpos.core.database.entity.CouponEntity
import com.supperpos.core.database.entity.CustomerEntity
import com.supperpos.core.database.entity.CustomerLedgerEntryEntity
import com.supperpos.core.database.entity.HeldCartEntity
import com.supperpos.core.database.entity.HeldCartItemEntity
import com.supperpos.core.database.entity.SaleEntity
import com.supperpos.core.database.entity.SaleItemEntity
import com.supperpos.core.database.entity.SalePaymentEntity
import com.supperpos.core.database.entity.SaleReturnEntity
import com.supperpos.core.database.entity.ShiftEntity
import com.supperpos.core.model.CashMovement
import com.supperpos.core.model.Coupon
import com.supperpos.core.model.Customer
import com.supperpos.core.model.CustomerLedgerEntry
import com.supperpos.core.model.HeldCart
import com.supperpos.core.model.HeldCartItem
import com.supperpos.core.model.Sale
import com.supperpos.core.model.SaleItem
import com.supperpos.core.model.SalePayment
import com.supperpos.core.model.SaleReturn
import com.supperpos.core.model.Shift

fun CustomerWithDueRow.toDomain(): Customer = Customer(
    id = customer.id,
    businessId = customer.businessId,
    branchId = customer.branchId,
    name = customer.name,
    phone = customer.phone,
    address = customer.address,
    groupId = customer.groupId,
    creditLimit = Money(customer.creditLimitMinor),
    openingDue = Money(customer.openingDueMinor),
    currentDue = Money(currentDueMinor),
    loyaltyPoints = customer.loyaltyPoints,
    createdAt = customer.createdAt,
    updatedAt = customer.updatedAt,
    syncStatus = customer.syncStatus
)

fun Customer.toEntity(deviceId: String, userId: String): CustomerEntity = CustomerEntity(
    id = id,
    businessId = businessId,
    branchId = branchId,
    name = name,
    phone = phone,
    address = address,
    groupId = groupId,
    creditLimitMinor = creditLimit.minorUnits,
    openingDueMinor = openingDue.minorUnits,
    loyaltyPoints = loyaltyPoints,
    createdAt = createdAt,
    updatedAt = updatedAt,
    syncStatus = syncStatus,
    deviceId = deviceId,
    createdBy = userId,
    updatedBy = userId
)

fun CustomerLedgerEntryEntity.toDomain(): CustomerLedgerEntry = CustomerLedgerEntry(
    id = id,
    customerId = customerId,
    businessId = businessId,
    branchId = branchId,
    entryType = entryType,
    amount = Money(amountMinor),
    method = method,
    referenceId = referenceId,
    note = note,
    createdAt = createdAt,
    updatedAt = updatedAt
)

fun CouponEntity.toDomain(): Coupon = Coupon(
    id = id,
    businessId = businessId,
    branchId = branchId,
    code = code,
    discountType = discountType,
    discountValue = discountValue,
    minSpend = Money(minSpendMinor),
    expiresAtMillis = expiresAtMillis,
    isActive = isActive,
    createdAt = createdAt,
    updatedAt = updatedAt
)

fun ShiftEntity.toDomain(): Shift = Shift(
    id = id,
    businessId = businessId,
    branchId = branchId,
    userId = userId,
    openingCash = Money(openingCashMinor),
    expectedCash = Money(expectedCashMinor),
    countedCash = countedCashMinor?.let(::Money),
    openedAt = openedAt,
    closedAt = closedAt,
    isClosed = isClosed,
    note = note,
    createdAt = createdAt,
    updatedAt = updatedAt
)

fun CashMovementEntity.toDomain(): CashMovement = CashMovement(
    id = id,
    businessId = businessId,
    branchId = branchId,
    shiftId = shiftId,
    isCashIn = isCashIn,
    amount = Money(amountMinor),
    reason = reason,
    createdAt = createdAt,
    updatedAt = updatedAt
)

fun SaleEntity.toDomain(): Sale = Sale(
    id = id,
    businessId = businessId,
    branchId = branchId,
    invoiceNumber = invoiceNumber,
    shiftId = shiftId,
    customerId = customerId,
    subtotal = Money(subtotalMinor),
    itemDiscount = Money(itemDiscountMinor),
    cartDiscount = Money(cartDiscountMinor),
    tax = Money(taxMinor),
    serviceCharge = Money(serviceChargeMinor),
    rounding = Money(roundingMinor),
    grandTotal = Money(grandTotalMinor),
    paid = Money(paidMinor),
    change = Money(changeMinor),
    due = Money(dueMinor),
    isVoided = isVoided,
    voidReason = voidReason,
    note = note,
    createdAt = createdAt,
    updatedAt = updatedAt,
    createdBy = createdBy,
    syncStatus = syncStatus
)

fun SaleItemEntity.toDomain(): SaleItem = SaleItem(
    id = id,
    saleId = saleId,
    businessId = businessId,
    branchId = branchId,
    productId = productId,
    variantId = variantId,
    batchId = batchId,
    productName = productName,
    quantity = quantity,
    unitPrice = Money(unitPriceMinor),
    costPrice = Money(costPriceMinor),
    discount = Money(discountMinor),
    tax = Money(taxMinor),
    lineTotal = Money(lineTotalMinor),
    note = note
)

fun SalePaymentEntity.toDomain(): SalePayment = SalePayment(
    id = id,
    saleId = saleId,
    businessId = businessId,
    branchId = branchId,
    method = method,
    amount = Money(amountMinor),
    transactionRef = transactionRef,
    createdAt = createdAt
)

fun SaleReturnEntity.toDomain(): SaleReturn = SaleReturn(
    id = id,
    saleId = saleId,
    businessId = businessId,
    branchId = branchId,
    returnNumber = returnNumber,
    refundTotal = Money(refundTotalMinor),
    refundMethod = refundMethod,
    reason = reason,
    approvedByUserId = approvedByUserId,
    createdAt = createdAt,
    updatedAt = updatedAt
)

fun HeldCartEntity.toDomain(items: List<HeldCartItemEntity>): HeldCart = HeldCart(
    id = id,
    businessId = businessId,
    branchId = branchId,
    customerId = customerId,
    label = label,
    note = note,
    items = items.map { item ->
        HeldCartItem(
            id = item.id,
            heldCartId = item.heldCartId,
            productId = item.productId,
            variantId = item.variantId,
            quantity = item.quantity,
            overridePrice = item.overridePriceMinor?.let(::Money),
            discount = Money(item.discountMinor),
            note = item.note
        )
    },
    createdAt = createdAt,
    updatedAt = updatedAt
)
