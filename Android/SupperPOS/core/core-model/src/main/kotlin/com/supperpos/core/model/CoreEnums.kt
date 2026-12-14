package com.supperpos.core.model

enum class SyncStatus {
    PENDING,
    SYNCED,
    FAILED,
    CONFLICT
}

enum class SyncConnectionState {
    ONLINE,
    OFFLINE,
    SYNCING,
    ERROR
}

enum class UserRole {
    OWNER,
    MANAGER,
    CASHIER,
    STOCK_KEEPER,
    CUSTOM
}

enum class Permission {
    SALE_CREATE,
    SALE_HOLD,
    SALE_REFUND,
    SALE_VOID,
    DISCOUNT_OVER_LIMIT,
    PRICE_OVERRIDE,
    DRAWER_OPEN,
    CASH_IN_OUT,
    PRODUCT_VIEW,
    PRODUCT_EDIT,
    STOCK_ADJUST,
    STOCK_COUNT,
    STOCK_TRANSFER,
    PURCHASE_MANAGE,
    CUSTOMER_VIEW,
    CUSTOMER_EDIT,
    CUSTOMER_DUE_MANAGE,
    EXPENSE_MANAGE,
    REPORT_VIEW_SALES,
    REPORT_VIEW_PROFIT,
    SHIFT_MANAGE,
    STAFF_MANAGE,
    SETTINGS_EDIT,
    SYNC_CONFLICT_RESOLVE,
    DATA_RESET
}

enum class BusinessType {
    GROCERY,
    PHARMACY,
    CLOTHING,
    ELECTRONICS,
    RESTAURANT,
    GENERAL
}

enum class PaymentMethod {
    CASH,
    CARD,
    BKASH,
    NAGAD,
    ROCKET,
    UPAY,
    BANK_TRANSFER,
    DUE,
    STORE_CREDIT
}

enum class OutboxOperation {
    CREATE,
    UPDATE,
    DELETE
}

enum class TaxMode {
    EXCLUSIVE,
    INCLUSIVE
}

enum class DiscountType {
    PERCENTAGE,
    FIXED_AMOUNT
}

enum class StockMovementType {
    SALE,
    RETURN,
    PURCHASE,
    ADJUSTMENT_IN,
    ADJUSTMENT_OUT,
    TRANSFER_OUT,
    TRANSFER_IN,
    DAMAGE,
    OPENING
}

enum class CostingMethod {
    WEIGHTED_AVERAGE,
    LAST_COST
}
