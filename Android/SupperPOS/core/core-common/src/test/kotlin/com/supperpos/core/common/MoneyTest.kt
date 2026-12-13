package com.supperpos.core.common

import java.math.BigDecimal
import org.junit.Assert.assertEquals
import org.junit.Test

class MoneyTest {

    @Test
    fun `fromMajor converts taka to paisa accurately`() {
        val money = Money.fromMajor(BigDecimal("125.50"))
        assertEquals(12550L, money.minorUnits)
    }

    @Test
    fun `arithmetic operations preserve exact minor units`() {
        val a = Money.fromMajor(100L)
        val b = Money.fromMajor(BigDecimal("49.75"))

        assertEquals(14975L, (a + b).minorUnits)
        assertEquals(5025L, (a - b).minorUnits)
        assertEquals(30000L, (a * 3).minorUnits)
    }

    @Test
    fun `decimal quantity multiplication rounds half up`() {
        val unitPrice = Money.fromMajor(150L) // 150.00 BDT per kg
        val weightKg = BigDecimal("1.255")

        val total = unitPrice * weightKg
        assertEquals(18825L, total.minorUnits)
    }

    @Test
    fun `percentageOf calculates basis points accurately`() {
        val subtotal = Money.fromMajor(1000L)
        val vat5Percent = subtotal.percentageOf(500) // 5.00% = 500 bps
        assertEquals(5000L, vat5Percent.minorUnits)
    }
}
