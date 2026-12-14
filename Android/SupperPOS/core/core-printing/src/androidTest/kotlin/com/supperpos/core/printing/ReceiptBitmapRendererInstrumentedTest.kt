package com.supperpos.core.printing

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.supperpos.core.common.Money
import com.supperpos.core.model.Sale
import com.supperpos.core.model.SaleDetails
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ReceiptBitmapRendererInstrumentedTest {

    @Test
    fun rendersBanglaUnicodeReceiptDocumentToNonEmptyBitmapOf384pxAnd576pxWidth() {
        val now = System.currentTimeMillis()
        val dummySale = Sale(
            id = "s1", businessId = "b1", branchId = "br1", invoiceNumber = "INV-BN-1",
            shiftId = "sh1", customerId = null, subtotal = Money(50_000L), itemDiscount = Money.ZERO,
            cartDiscount = Money.ZERO, tax = Money(7_500L), serviceCharge = Money.ZERO, rounding = Money.ZERO,
            grandTotal = Money(57_500L), paid = Money(57_500L), change = Money.ZERO, due = Money.ZERO,
            isVoided = false, voidReason = null, note = "", createdAt = now, updatedAt = now
        )
        val details = SaleDetails(sale = dummySale, items = emptyList(), payments = emptyList())
        val doc = ReceiptRenderer.renderSaleReceipt(
            details,
            ReceiptRenderOptions("আমার শপ", "মিরপুর শাখা", paperWidthMm = 58)
        )

        // 58 mm width -> 384 px
        val bitmap58 = ReceiptBitmapRenderer.renderBitmap(doc, 384)
        assertNotNull(bitmap58)
        assertEquals(384, bitmap58.width)
        assertTrue(bitmap58.height > 0)

        // 80 mm width -> 576 px
        val bitmap80 = ReceiptBitmapRenderer.renderBitmap(doc, 576)
        assertNotNull(bitmap80)
        assertEquals(576, bitmap80.width)
        assertTrue(bitmap80.height > 0)

        // ESC/POS raster byte array generation
        val rasterBytes = ReceiptBitmapRenderer.encodeAsEscPosRaster(doc)
        assertNotNull(rasterBytes)
        assertTrue(rasterBytes.isNotEmpty())
    }
}
