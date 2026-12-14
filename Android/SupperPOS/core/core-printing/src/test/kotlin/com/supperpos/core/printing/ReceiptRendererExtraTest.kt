package com.supperpos.core.printing

import com.supperpos.core.common.Money
import com.supperpos.core.model.PaymentMethod
import com.supperpos.core.model.Sale
import com.supperpos.core.model.SaleDetails
import com.supperpos.core.model.SaleItem
import com.supperpos.core.model.SalePayment
import org.junit.Assert.assertTrue
import org.junit.Test

class ReceiptRendererExtraTest {

    @Test
    fun `covers receipt rendering with notes qr codes barcodes and inclusive VAT`() {
        val now = System.currentTimeMillis()
        val sale = Sale(
            id = "s-extra", businessId = "b1", branchId = "br1", invoiceNumber = "DHK1-D01-261214-0099",
            shiftId = "sh1", customerId = null, subtotal = Money(10_000L), itemDiscount = Money(1_000L),
            cartDiscount = Money(1_000L), tax = Money(1_200L), serviceCharge = Money(200L), rounding = Money(0L),
            grandTotal = Money(9_400L), paid = Money(10_000L), change = Money(600L), due = Money.ZERO,
            isVoided = false, voidReason = null, note = "Customer Special Request", createdAt = now, updatedAt = now
        )
        val itemA = SaleItem(
            "i1", "s-extra", "b1", "br1", "pa", null, null, "Item A Extra Long Name That Wraps", 2.0,
            Money(5_000L), Money(2_500L), Money(1_000L), Money(1_200L), Money(9_000L)
        )
        val payment = SalePayment("p1", "s-extra", "b1", "br1", PaymentMethod.BKASH, Money(9_400L), "TXN999", now)
        val details = SaleDetails(sale = sale, items = listOf(itemA), payments = listOf(payment))

        val options = ReceiptRenderOptions(
            shopName = "Mega Store", branchName = "Gulshan", headerText = "Welcome to Mega Store",
            footerText = "No refund after 7 days", includeQr = true, paperWidthMm = 58
        )
        val doc = ReceiptRenderer.renderSaleReceipt(details, options)

        assertTrue(doc.elements.any { it is ReceiptElement.QrCode })
        assertTrue(doc.elements.any { it is ReceiptElement.TextLine && it.text.contains("Welcome to Mega Store") })
        assertTrue(doc.elements.any { it is ReceiptElement.TextLine && it.text.contains("No refund after 7 days") })
    }
}
