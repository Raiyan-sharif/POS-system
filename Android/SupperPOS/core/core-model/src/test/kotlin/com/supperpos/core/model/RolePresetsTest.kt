package com.supperpos.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RolePresetsTest {

    @Test
    fun `owner has all permissions and manager excludes data reset`() {
        val ownerPerms = RolePresets.permissionsFor(UserRole.OWNER)
        val managerPerms = RolePresets.permissionsFor(UserRole.MANAGER)

        assertEquals(Permission.entries.toSet(), ownerPerms)
        assertFalse(managerPerms.contains(Permission.DATA_RESET))
        assertTrue(managerPerms.contains(Permission.SALE_REFUND))
    }

    @Test
    fun `cashier cannot view profit reports or edit products`() {
        val cashierPerms = RolePresets.permissionsFor(UserRole.CASHIER)

        assertTrue(cashierPerms.contains(Permission.SALE_CREATE))
        assertFalse(cashierPerms.contains(Permission.REPORT_VIEW_PROFIT))
        assertFalse(cashierPerms.contains(Permission.PRODUCT_EDIT))
        assertEquals(10, RolePresets.defaultDiscountLimit(UserRole.CASHIER))
    }

    @Test
    fun `stock keeper manages stock and purchases without sales reports`() {
        val stockPerms = RolePresets.permissionsFor(UserRole.STOCK_KEEPER)

        assertTrue(stockPerms.contains(Permission.STOCK_ADJUST))
        assertTrue(stockPerms.contains(Permission.PURCHASE_MANAGE))
        assertFalse(stockPerms.contains(Permission.REPORT_VIEW_SALES))
    }
}
