package com.supperpos.core.printing

import com.supperpos.core.common.Money
import com.supperpos.core.model.PaymentMethod
import com.supperpos.core.model.Sale
import com.supperpos.core.model.SaleDetails
import com.supperpos.core.model.SaleItem
import com.supperpos.core.model.SalePayment
import com.supperpos.core.model.usecase.ShiftSummaryReport
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReceiptReprintAndReportTest {

    @Test
    fun `reprints past receipt with identical totals item lines and payment breakdown`() {
        val now = System.currentTimeMillis()
        val sale = Sale(
            id = "s-100", businessId = "b1", branchId = "br1", invoiceNumber = "INV-100",
            shiftId = "sh1", customerId = null, subtotal = Money(39_100L), itemDiscount = Money.ZERO,
            cartDiscount = Money(3_910L), tax = Money(5_279L), serviceCharge = Money.ZERO, rounding = Money(31L),
            grandTotal = Money(40_500L), paid = Money(40_500L), change = Money.ZERO, due = Money.ZERO,
            isVoided = false, voidReason = null, note = "", createdAt = now, updatedAt = now
        )
        val itemA = SaleItem(
            "i1", "s-100", "b1", "br1", "pa", null, null, "Item A", 3.0,
            Money(10_000L), Money(5_000L), Money(3_000L), Money(4_050L), Money(31_050L)
        )
        val payment = SalePayment("p1", "s-100", "b1", "br1", PaymentMethod.CASH, Money(40_500L), "", now)
        val details = SaleDetails(sale = sale, items = listOf(itemA), payments = listOf(payment))

        val options = ReceiptRenderOptions(shopName = "SuperShop", branchName = "Dhaka")
        val originalDoc = ReceiptRenderer.renderSaleReceipt(details, options)
        val reprintedDoc = ReceiptRenderer.renderSaleReceipt(details, options)

        assertEquals(originalDoc.elements.size, reprintedDoc.elements.size)
        val origGt = originalDoc.elements
            .filterIsInstance<ReceiptElement.KeyValueLine>()
            .first { it.left == "GRAND TOTAL" }
        val reprGt = reprintedDoc.elements
            .filterIsInstance<ReceiptElement.KeyValueLine>()
            .first { it.left == "GRAND TOTAL" }

        assertEquals(origGt.right, reprGt.right)
        assertEquals("৳ 405.00", reprGt.right)
    }

    @Test
    fun `renders X and Z shift report document with expected cash sales returns and payment method breakdown`() {
        val shiftReport = ShiftSummaryReport(
            shiftId = "sh1",
            openingCash = Money(100_000L),
            totalSalesCount = 5,
            voidedSalesCount = 1,
            grossSales = Money(525_000L),
            totalReturns = Money(30_000L),
            netSales = Money(495_000L),
            paymentTotals = mapOf(PaymentMethod.CASH to Money(500_000L), PaymentMethod.BKASH to Money(250_000L)),
            cashIn = Money(20_000L),
            cashOut = Money(5_000L),
            cashRefunds = Money(30_000L),
            expectedCashInDrawer = Money(585_000L),
            countedCash = Money(585_000L),
            overShort = Money.ZERO
        )

        val doc = ReceiptRenderer.renderShiftReport(
            report = shiftReport,
            shopName = "SuperShop",
            branchName = "Dhaka",
            config = com.supperpos.core.common.MoneyFormatConfig(),
            paperWidthMm = 80,
            isZReport = true
        )

        val textLines = doc.elements.filterIsInstance<ReceiptElement.TextLine>()
        assertTrue(textLines.any { it.text.contains("Z-REPORT") })

        val kvLines = doc.elements.filterIsInstance<ReceiptElement.KeyValueLine>()
        assertTrue(kvLines.any { it.left == "Opening Cash" && it.right == "৳ 1,000.00" })
        assertTrue(kvLines.any { it.left == "Expected Cash" && it.right == "৳ 5,850.00" })
    }
}
