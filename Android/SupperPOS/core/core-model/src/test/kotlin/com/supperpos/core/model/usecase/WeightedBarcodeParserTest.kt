package com.supperpos.core.model.usecase

import com.supperpos.core.common.Money
import java.math.BigDecimal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class WeightedBarcodeParserTest {

    @Test
    fun `parses valid weight and price embedded EAN13 barcodes`() {
        val weightBody = "20" + "00123" + "01250" // 1.250 kg for PLU 00123
        val weightBarcode = weightBody + WeightedBarcodeParser.computeEan13CheckDigit(weightBody)
        val parsedWeight = WeightedBarcodeParser.parse(weightBarcode)
        assertNotNull(parsedWeight)
        assertEquals("00123", parsedWeight?.itemCode)
        assertEquals(BigDecimal("1.250"), parsedWeight?.weightKg)

        val priceBody = "25" + "00456" + "15000" // ৳ 150.00 (15000 minor) for PLU 00456
        val priceBarcode = priceBody + WeightedBarcodeParser.computeEan13CheckDigit(priceBody)
        val parsedPrice = WeightedBarcodeParser.parse(priceBarcode)
        assertNotNull(parsedPrice)
        assertEquals("00456", parsedPrice?.itemCode)
        assertEquals(Money(15000L), parsedPrice?.embeddedPrice)
    }

    @Test
    fun `rejects invalid check digits and standard non-weighted prefixes`() {
        val validBody = "200012301250"
        val check = WeightedBarcodeParser.computeEan13CheckDigit(validBody)
        val wrongCheck = if (check == '0') '1' else '0'
        assertNull(WeightedBarcodeParser.parse(validBody + wrongCheck))

        val normalEanBody = "890123456789"
        val normalBarcode = normalEanBody + WeightedBarcodeParser.computeEan13CheckDigit(normalEanBody)
        assertNull(WeightedBarcodeParser.parse(normalBarcode))
    }
}
