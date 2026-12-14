package com.supperpos.feature.customers

import com.supperpos.core.common.CurrencyGrouping
import com.supperpos.core.common.Money
import com.supperpos.core.common.MoneyFormatConfig
import com.supperpos.core.model.Customer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CustomerStatementHelperTest {

    @Test
    fun `builds due reminder text in English and Bangla with correct BDT amount formatting`() {
        val now = System.currentTimeMillis()
        val customer = Customer(
            id = "c1",
            businessId = "b1",
            branchId = "br1",
            name = "Rahim Ahmed",
            phone = "01711111111",
            creditLimit = Money(500_000L), // ৳5,000.00
            openingDue = Money(100_000L), // ৳1,000.00
            currentDue = Money(250_000L), // ৳2,500.00
            createdAt = now,
            updatedAt = now
        )
        val configEn = MoneyFormatConfig(
            currencySymbol = "৳",
            grouping = CurrencyGrouping.SOUTH_ASIAN,
            useBanglaDigits = false
        )
        val reminderEn = CustomerStatementHelper.buildDueReminderText("SupperStore", customer, configEn)

        assertTrue(reminderEn.contains("Dear Rahim Ahmed"))
        assertTrue(reminderEn.contains("SupperStore"))
        assertTrue(reminderEn.contains("৳ 2,500.00"))

        val configBn = MoneyFormatConfig(
            currencySymbol = "৳",
            grouping = CurrencyGrouping.SOUTH_ASIAN,
            useBanglaDigits = true
        )
        val reminderBn = CustomerStatementHelper.buildDueReminderText("SupperStore", customer, configBn)

        assertTrue(reminderBn.contains("প্রিয় Rahim Ahmed"))
        assertTrue(reminderBn.contains("৳ ২,৫০০.০০"))
    }

    @Test
    fun `builds customer due statement receipt document with opening and current due`() {
        val now = System.currentTimeMillis()
        val customer = Customer(
            id = "c1",
            businessId = "b1",
            branchId = "br1",
            name = "Karim Soft",
            phone = "01800000000",
            openingDue = Money(50_000L),
            currentDue = Money(150_000L),
            createdAt = now,
            updatedAt = now
        )
        val config = MoneyFormatConfig(currencySymbol = "৳")
        val doc = CustomerStatementHelper.buildStatementDocument(
            shopName = "SupperStore",
            customer = customer,
            entries = emptyList(),
            moneyConfig = config
        )

        assertNotNull(doc)
        assertEquals(80, doc.paperWidthMm)
        assertTrue(doc.elements.isNotEmpty())
    }
}
