package com.supperpos.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PermissionCheckerTest {

    private val cashierRole = Role(
        id = "role-cashier",
        businessId = "biz-1",
        name = "Cashier",
        baseRole = UserRole.CASHIER,
        permissions = RolePresets.permissionsFor(UserRole.CASHIER),
        maxDiscountPercent = RolePresets.defaultDiscountLimit(UserRole.CASHIER),
        createdAt = 1L,
        updatedAt = 1L
    )

    private val managerRole = Role(
        id = "role-manager",
        businessId = "biz-1",
        name = "Manager",
        baseRole = UserRole.MANAGER,
        permissions = RolePresets.permissionsFor(UserRole.MANAGER),
        maxDiscountPercent = RolePresets.defaultDiscountLimit(UserRole.MANAGER),
        createdAt = 1L,
        updatedAt = 1L
    )

    @Test
    fun `cashier can sell but requires manager override for refund`() {
        assertEquals(
            PermissionCheckResult.Granted,
            PermissionChecker.checkAction(cashierRole, Permission.SALE_CREATE)
        )
        val refundResult = PermissionChecker.checkAction(cashierRole, Permission.SALE_REFUND)
        assertTrue(refundResult is PermissionCheckResult.RequiresManagerOverride)
        assertEquals(
            Permission.SALE_REFUND,
            (refundResult as PermissionCheckResult.RequiresManagerOverride).requiredPermission
        )
    }

    @Test
    fun `cashier discount over limit requires manager override`() {
        assertEquals(PermissionCheckResult.Granted, PermissionChecker.checkDiscount(cashierRole, 10))
        val overLimit = PermissionChecker.checkDiscount(cashierRole, 50)
        assertTrue(overLimit is PermissionCheckResult.RequiresManagerOverride)
        assertEquals(
            Permission.DISCOUNT_OVER_LIMIT,
            (overLimit as PermissionCheckResult.RequiresManagerOverride).requiredPermission
        )
    }

    @Test
    fun `manager passes refund and 50 percent discount but not data reset`() {
        assertEquals(PermissionCheckResult.Granted, PermissionChecker.checkAction(managerRole, Permission.SALE_REFUND))
        assertEquals(PermissionCheckResult.Granted, PermissionChecker.checkDiscount(managerRole, 50))
        assertFalse(PermissionChecker.hasPermission(managerRole, Permission.DATA_RESET))
    }
}
