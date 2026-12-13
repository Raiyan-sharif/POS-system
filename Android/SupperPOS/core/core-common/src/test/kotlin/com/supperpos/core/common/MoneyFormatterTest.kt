package com.supperpos.core.common

import java.math.BigDecimal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MoneyFormatterTest {

    @Test
    fun `formats BDT with South Asian lakh and crore grouping`() {
        assertEquals("৳ 0.00", MoneyFormatter.format(Money.ZERO))
        assertEquals("৳ 999.50", MoneyFormatter.format(Money.fromMajor(BigDecimal("999.50"))))
        assertEquals("৳ 1,23,456.00", MoneyFormatter.format(Money.fromMajor(123456L)))
        assertEquals("৳ 1,23,45,678.90", MoneyFormatter.format(Money.fromMajor(BigDecimal("12345678.90"))))
    }

    @Test
    fun `formats international grouping when configured`() {
        val config = MoneyFormatConfig(currencySymbol = "$", grouping = CurrencyGrouping.INTERNATIONAL)
        assertEquals("$ 123,456.78", MoneyFormatter.format(Money.fromMajor(BigDecimal("123456.78")), config))
    }

    @Test
    fun `formats Bangla digits accurately`() {
        val config = MoneyFormatConfig(useBanglaDigits = true)
        assertEquals("৳ ১,২৩,৪৫৬.০০", MoneyFormatter.format(Money.fromMajor(123456L), config))
    }

    @Test
    fun `formats negative values with leading minus`() {
        assertEquals("-৳ 50.25", MoneyFormatter.format(Money(-5025L)))
    }
}

class UuidV7Test {

    @Test
    fun `generated UUIDs have version 7 and RFC variant and preserve time ordering`() {
        val first = UuidV7.generate(1_700_000_000_000L)
        val second = UuidV7.generate(1_700_000_005_000L)

        assertEquals('7', first[14])
        assertTrue(first[19] in setOf('8', '9', 'a', 'b'))
        assertTrue(first < second)
    }
}
