package com.supperpos.core.model

data class Business(
    val id: String,
    val name: String,
    val ownerName: String,
    val phone: String,
    val email: String = "",
    val businessType: BusinessType = BusinessType.GENERAL,
    val currencySymbol: String = "৳",
    val currencyCode: String = "BDT",
    val taxMode: TaxMode = TaxMode.EXCLUSIVE,
    val costingMethod: CostingMethod = CostingMethod.WEIGHTED_AVERAGE,
    val createdAt: Long,
    val updatedAt: Long,
    val syncStatus: SyncStatus = SyncStatus.PENDING
)

data class Branch(
    val id: String,
    val businessId: String,
    val name: String,
    val code: String,
    val address: String = "",
    val phone: String = "",
    val receiptHeader: String = "",
    val receiptFooter: String = "Thank you for shopping with us!",
    val isActive: Boolean = true,
    val createdAt: Long,
    val updatedAt: Long,
    val syncStatus: SyncStatus = SyncStatus.PENDING
)

data class Device(
    val id: String,
    val businessId: String,
    val branchId: String,
    val name: String,
    val deviceCode: String,
    val registeredAt: Long,
    val lastSeenAt: Long,
    val isActive: Boolean = true,
    val syncStatus: SyncStatus = SyncStatus.PENDING
)

data class Role(
    val id: String,
    val businessId: String,
    val name: String,
    val baseRole: UserRole,
    val permissions: Set<Permission>,
    val maxDiscountPercent: Int = 100,
    val isSystem: Boolean = true,
    val createdAt: Long,
    val updatedAt: Long
)

data class StaffUser(
    val id: String,
    val businessId: String,
    val branchId: String,
    val name: String,
    val phone: String = "",
    val roleId: String,
    val roleType: UserRole,
    val pinHash: String,
    val pinSalt: String,
    val isActive: Boolean = true,
    val createdAt: Long,
    val updatedAt: Long,
    val syncStatus: SyncStatus = SyncStatus.PENDING
)

object RolePresets {
    fun permissionsFor(role: UserRole): Set<Permission> = when (role) {
        UserRole.OWNER -> Permission.entries.toSet()
        UserRole.MANAGER -> Permission.entries.toSet() - setOf(Permission.DATA_RESET)
        UserRole.CASHIER -> setOf(
            Permission.SALE_CREATE,
            Permission.SALE_HOLD,
            Permission.DRAWER_OPEN,
            Permission.PRODUCT_VIEW,
            Permission.CUSTOMER_VIEW,
            Permission.CUSTOMER_EDIT,
            Permission.CUSTOMER_DUE_MANAGE,
            Permission.SHIFT_MANAGE
        )
        UserRole.STOCK_KEEPER -> setOf(
            Permission.PRODUCT_VIEW,
            Permission.PRODUCT_EDIT,
            Permission.STOCK_ADJUST,
            Permission.STOCK_COUNT,
            Permission.STOCK_TRANSFER,
            Permission.PURCHASE_MANAGE
        )
        UserRole.CUSTOM -> emptySet()
    }

    fun defaultDiscountLimit(role: UserRole): Int = when (role) {
        UserRole.OWNER, UserRole.MANAGER -> 100
        UserRole.CASHIER -> 10
        UserRole.STOCK_KEEPER, UserRole.CUSTOM -> 0
    }
}
