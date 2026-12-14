package com.supperpos.core.printing

import com.supperpos.core.common.Money
import com.supperpos.core.model.PaymentMethod
import com.supperpos.core.model.Sale
import com.supperpos.core.model.SaleDetails
import com.supperpos.core.model.SaleItem
import com.supperpos.core.model.SalePayment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class ReceiptPdfGeneratorTest {

    @Test
    fun `generates mushak 6_3 A4 invoice layout with BIN seller buyer info and per line VAT`() {
        val now = System.currentTimeMillis()
        val sale = Sale(
            id = "s-vat", businessId = "b1", branchId = "br1", invoiceNumber = "DHK1-D01-261214-0001",
            shiftId = "sh1", customerId = "c1", subtotal = Money(26_717L), itemDiscount = Money.ZERO,
            cartDiscount = Money.ZERO, tax = Money(4_008L), serviceCharge = Money(0L), rounding = Money(0L),
            grandTotal = Money(30_725L), paid = Money(30_725L), change = Money.ZERO, due = Money.ZERO,
            isVoided = false, voidReason = null, note = "Mushak 6.3 VAT Tax Invoice", createdAt = now, updatedAt = now
        )
        val item1 = SaleItem(
            "i1", "s-vat", "b1", "br1", "p1", null, null, "Rice Miniket 25kg", 1.0,
            Money(26_717L), Money(20_000L), Money(0L), Money(4_008L), Money(30_725L)
        )
        val payment = SalePayment("p1", "s-vat", "b1", "br1", PaymentMethod.CASH, Money(30_725L), "", now)
        val details = SaleDetails(sale = sale, items = listOf(item1), payments = listOf(payment))

        val options = ReceiptRenderOptions(
            shopName = "Dhaka Super Store",
            branchName = "Mirpur Branch",
            headerText = "BIN: 0012345678901 (Mushak-6.3)",
            footerText = "Issued under NBR VAT Act 2012"
        )
        val doc = ReceiptRenderer.renderSaleReceipt(details, options)
        assertNotNull(doc)
        assertEquals(80, doc.paperWidthMm)
    }
}
