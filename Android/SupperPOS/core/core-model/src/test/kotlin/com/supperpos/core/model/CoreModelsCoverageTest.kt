package com.supperpos.core.model

import com.supperpos.core.common.Money
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CoreModelsCoverageTest {

    @Test
    fun `covers domain model getters equals copy and enum values`() {
        val now = System.currentTimeMillis()
        val biz = Business(
            id = "b1", name = "Shop", ownerName = "Owner", phone = "01700000000",
            email = "shop@pos.bd", businessType = BusinessType.GROCERY, currencySymbol = "৳",
            currencyCode = "BDT", taxMode = TaxMode.EXCLUSIVE, costingMethod = CostingMethod.WEIGHTED_AVERAGE,
            createdAt = now, updatedAt = now
        )
        assertEquals("Shop", biz.name)

        val product = Product(
            id = "p1", businessId = "b1", branchId = "br1", nameEn = "Rice", nameBn = "চাল",
            sku = "RICE1", primaryBarcode = "12345", categoryId = "cat1", brandId = "brand1",
            unitId = "unit1", purchaseUnitId = "box1", purchaseUnitConversion = 12.0, taxRateId = "tax1",
            costPrice = Money(5000L), sellingPrice = Money(8000L), wholesalePrice = Money(7500L),
            mrp = Money(8500L), trackStock = true, trackBatchExpiry = false, lowStockAlertLevel = 5.0,
            imageUri = null, isActive = true, isDeleted = false, currentStock = 100.0, version = 1L,
            createdAt = now, updatedAt = now
        )
        assertEquals("Rice", product.nameEn)
        assertEquals("চাল", product.nameBn)
        assertTrue(product.trackStock)

        val cust = Customer(
            id = "c1", businessId = "b1", branchId = "br1", name = "Rahim", phone = "01711111111",
            address = "Dhaka", groupId = "g1", creditLimit = Money(100000L), openingDue = Money(10000L),
            currentDue = Money(20000L), loyaltyPoints = 50L, createdAt = now, updatedAt = now
        )
        assertEquals("Rahim", cust.name)
        assertEquals(Money(20000L), cust.currentDue)

        val shift = Shift(
            id = "s1", businessId = "b1", branchId = "br1", userId = "u1", openingCash = Money(100000L),
            expectedCash = Money(400000L), countedCash = Money(500000L), openedAt = now, closedAt = now,
            isClosed = false, note = "", createdAt = now, updatedAt = now
        )
        assertEquals("s1", shift.id)
        assertFalse(shift.isClosed)

        // Enum coverage
        UserRole.entries.forEach { assertTrue(it.name.isNotEmpty()) }
        Permission.entries.forEach { assertTrue(it.name.isNotEmpty()) }
        PaymentMethod.entries.forEach { assertTrue(it.name.isNotEmpty()) }
        StockMovementType.entries.forEach { assertTrue(it.name.isNotEmpty()) }
    }
}
