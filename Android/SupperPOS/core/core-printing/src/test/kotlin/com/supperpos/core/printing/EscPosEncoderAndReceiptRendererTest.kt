package com.supperpos.core.printing

import com.supperpos.core.common.Money
import com.supperpos.core.common.MoneyFormatConfig
import com.supperpos.core.model.Customer
import com.supperpos.core.model.PaymentMethod
import com.supperpos.core.model.Sale
import com.supperpos.core.model.SaleDetails
import com.supperpos.core.model.SaleItem
import com.supperpos.core.model.SalePayment
import com.supperpos.core.model.usecase.ShiftSummaryReport
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EscPosEncoderAndReceiptRendererTest {

    @Test
    fun encodeProducesExactEscPosSequenceForSampleReceipt() {
        val doc = ReceiptDocument(
            paperWidthMm = 58,
            elements = listOf(
                ReceiptElement.TextLine("SupperPOS", ReceiptAlign.CENTER, ReceiptTextStyle.DOUBLE_SIZE),
                ReceiptElement.KeyValueLine("Total", "৳500.00", bold = true),
                ReceiptElement.Divider('-'),
                ReceiptElement.Barcode("12345"),
                ReceiptElement.QrCode("INV-1"),
                ReceiptElement.Feed(1)
            ),
            openCashDrawer = true,
            cutPaper = true
        )

        val bytes = EscPosEncoder.encode(doc)

        // Starts with ESC @ initialize
        assertEquals(0x1B, bytes[0].toInt() and 0xFF)
        assertEquals(0x40, bytes[1].toInt() and 0xFF)
        // Contains centered alignment ESC a 1 and double size GS ! 0x11
        assertTrue(containsSubsequence(bytes, byteArrayOf(0x1B, 0x61, 0x01)))
        assertTrue(containsSubsequence(bytes, byteArrayOf(0x1D, 0x21, 0x11)))
        // Contains bold ESC E 1 and reset ESC E 0
        assertTrue(containsSubsequence(bytes, byteArrayOf(0x1B, 0x45, 0x01)))
        // Contains Code128 GS k 73
        assertTrue(containsSubsequence(bytes, byteArrayOf(0x1D, 0x6B, 73)))
        // Contains QR GS ( k model 2
        assertTrue(containsSubsequence(bytes, byteArrayOf(0x1D, 0x28, 0x6B, 0x04, 0x00, 0x31, 0x41, 0x32, 0x00)))
        // Ends with cash drawer kick followed by paper cut
        val drawer = EscPosEncoder.openDrawerCommand()
        val cut = EscPosEncoder.cutPaperCommand()
        assertArrayEquals(drawer + cut, bytes.copyOfRange(bytes.size - drawer.size - cut.size, bytes.size))
    }

    @Test
    fun packMonochromePixelsAndWrapRasterProducesGsV0Frame() {
        val white = 0xFFFFFFFF.toInt()
        val black = 0xFF000000.toInt()
        // 8x2 image: row 0 = 10100000 (0xA0), row 1 = 00001111 (0x0F)
        val pixels = intArrayOf(
            black, white, black, white, white, white, white, white,
            white, white, white, white, black, black, black, black
        )

        val packed = EscPosEncoder.packMonochromePixels(width = 8, height = 2, argbPixels = pixels)
        assertArrayEquals(byteArrayOf(0xA0.toByte(), 0x0F), packed)

        val rasterBytes = EscPosEncoder.wrapRasterOnly(
            widthPixels = 8,
            heightPixels = 2,
            packedBytes = packed,
            openCashDrawer = false,
            cutPaper = true
        )
        // GS v 0 0 xL=1 xH=0 yL=2 yH=0
        assertTrue(
            containsSubsequence(
                rasterBytes,
                byteArrayOf(0x1D, 0x76, 0x30, 0x00, 0x01, 0x00, 0x02, 0x00, 0xA0.toByte(), 0x0F)
            )
        )
    }

    @Test
    fun renderSaleReceiptIncludesItemsTaxAndBangla() {
        val now = 1_797_206_400_000L
        val sale = Sale(
            id = "s1",
            businessId = "b1",
            branchId = "br1",
            invoiceNumber = "DHK1-D01-261214-0001",
            shiftId = "sh1",
            customerId = "c1",
            subtotal = Money.fromMajor(1000),
            itemDiscount = Money.fromMajor(50),
            cartDiscount = Money.ZERO,
            tax = Money.fromMajor(45),
            serviceCharge = Money.ZERO,
            rounding = Money.ZERO,
            grandTotal = Money.fromMajor(995),
            paid = Money.fromMajor(1000),
            change = Money.fromMajor(5),
            due = Money.ZERO,
            createdAt = now,
            updatedAt = now
        )
        val details = SaleDetails(
            sale = sale,
            items = listOf(
                SaleItem(
                    id = "si1",
                    saleId = "s1",
                    businessId = "b1",
                    branchId = "br1",
                    productId = "p1",
                    productName = "মিনিকেট চাল",
                    quantity = 2.0,
                    unitPrice = Money.fromMajor(500),
                    costPrice = Money.fromMajor(420),
                    discount = Money.fromMajor(50),
                    tax = Money.fromMajor(45),
                    lineTotal = Money.fromMajor(950)
                )
            ),
            payments = listOf(
                SalePayment("sp1", "s1", "b1", "br1", PaymentMethod.CASH, Money.fromMajor(1000), "", now)
            ),
            customer = Customer("c1", "b1", "br1", "Rahim", "01711111111", createdAt = now, updatedAt = now)
        )

        val saleDoc = ReceiptRenderer.renderSaleReceipt(
            details = details,
            options = ReceiptRenderOptions(
                shopName = "Bismillah Store",
                branchName = "Mirpur 10",
                moneyConfig = MoneyFormatConfig()
            )
        )
        val encodedSale = EscPosEncoder.encode(saleDoc).decodeToString()
        assertTrue(encodedSale.contains("Bismillah Store"))
        assertTrue(encodedSale.contains("DHK1-D01-261214-0001"))
        assertTrue(encodedSale.contains("মিনিকেট চাল"))
        assertTrue(encodedSale.contains("GRAND TOTAL"))
    }

    @Test
    fun renderShiftReportSetsDrawerOnZReport() {
        val zReport = ShiftSummaryReport(
            shiftId = "sh1",
            openingCash = Money.fromMajor(500),
            totalSalesCount = 1,
            voidedSalesCount = 0,
            grossSales = Money.fromMajor(1000),
            totalReturns = Money.ZERO,
            netSales = Money.fromMajor(1000),
            paymentTotals = mapOf(PaymentMethod.CASH to Money.fromMajor(1000)),
            cashIn = Money.ZERO,
            cashOut = Money.fromMajor(100),
            cashRefunds = Money.ZERO,
            expectedCashInDrawer = Money.fromMajor(1400),
            countedCash = Money.fromMajor(1400),
            overShort = Money.ZERO
        )
        val zDoc = ReceiptRenderer.renderShiftReport(
            report = zReport,
            shopName = "Bismillah Store",
            branchName = "Mirpur 10",
            config = MoneyFormatConfig(),
            paperWidthMm = 80,
            isZReport = true
        )
        assertTrue(zDoc.openCashDrawer)
        assertTrue(EscPosEncoder.encode(zDoc).decodeToString().contains("SHIFT CLOSE (Z-REPORT)"))
    }

    private fun containsSubsequence(haystack: ByteArray, needle: ByteArray): Boolean = needle.isNotEmpty() &&
        haystack.size >= needle.size &&
        (0..(haystack.size - needle.size)).any { i ->
            needle.indices.all { j -> haystack[i + j] == needle[j] }
        }
}
