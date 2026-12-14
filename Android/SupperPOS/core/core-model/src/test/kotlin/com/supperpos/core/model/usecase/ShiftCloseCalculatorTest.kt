package com.supperpos.core.model.usecase

import com.supperpos.core.common.Money
import com.supperpos.core.model.CashMovement
import com.supperpos.core.model.PaymentMethod
import com.supperpos.core.model.Sale
import com.supperpos.core.model.SalePayment
import com.supperpos.core.model.SaleReturn
import com.supperpos.core.model.Shift
import org.junit.Assert.assertEquals
import org.junit.Test

class ShiftCloseCalculatorTest {

    @Test
    fun `calculates net cash drawer expectation, payment breakdown, void exclusion, and overShort`() {
        val shift = Shift(
            id = "sh-1",
            businessId = "b1",
            branchId = "br1",
            userId = "u1",
            openingCash = Money.fromMajor(1000),
            openedAt = 1L,
            createdAt = 1L,
            updatedAt = 1L
        )
        val payments = listOf(
            SalePayment("p1", "s1", "b1", "br1", PaymentMethod.BKASH, Money.fromMajor(350), "TX1", 2L),
            SalePayment("p2", "s1", "b1", "br1", PaymentMethod.CASH, Money.fromMajor(650), "", 2L),
            SalePayment("p3", "s2", "b1", "br1", PaymentMethod.CASH, Money.fromMajor(300), "", 3L)
        )
        val returns = listOf(
            SaleReturn(
                id = "r1",
                saleId = "s1",
                businessId = "b1",
                branchId = "br1",
                returnNumber = "RET-1",
                refundTotal = Money.fromMajor(100),
                refundMethod = PaymentMethod.CASH,
                reason = "Damaged",
                createdAt = 4L,
                updatedAt = 4L
            )
        )
        val cashMovements = listOf(
            CashMovement(
                id = "c1",
                businessId = "b1",
                branchId = "br1",
                shiftId = "sh-1",
                isCashIn = true,
                amount = Money.fromMajor(200),
                reason = "Float",
                createdAt = 2L,
                updatedAt = 2L
            ),
            CashMovement(
                id = "c2",
                businessId = "b1",
                branchId = "br1",
                shiftId = "sh-1",
                isCashIn = false,
                amount = Money.fromMajor(50),
                reason = "Tea",
                createdAt = 3L,
                updatedAt = 3L
            )
        )

        val report = ShiftCloseCalculator.calculate(
            shift = shift,
            sales = sampleSales(),
            payments = payments,
            returns = returns,
            cashMovements = cashMovements,
            countedCash = Money.fromMajor(1530)
        )

        // Net cash from s1 = 650 tendered - 150 change = 500
        // Expected cash = 1000 + 500 + 200 - 50 - 100 = 1550
        assertEquals(Money.fromMajor(500), report.paymentTotals[PaymentMethod.CASH])
        assertEquals(Money.fromMajor(350), report.paymentTotals[PaymentMethod.BKASH])
        assertEquals(1, report.totalSalesCount)
        assertEquals(1, report.voidedSalesCount)
        assertEquals(Money.fromMajor(1550), report.expectedCashInDrawer)
        assertEquals(Money(-2000L), report.overShort) // -৳20.00 short
    }

    private fun sampleSales(): List<Sale> = listOf(
        Sale(
            id = "s1",
            businessId = "b1",
            branchId = "br1",
            invoiceNumber = "INV-1",
            shiftId = "sh-1",
            subtotal = Money.fromMajor(850),
            itemDiscount = Money.ZERO,
            cartDiscount = Money.ZERO,
            tax = Money.ZERO,
            serviceCharge = Money.ZERO,
            rounding = Money.ZERO,
            grandTotal = Money.fromMajor(850),
            paid = Money.fromMajor(1000),
            change = Money.fromMajor(150),
            due = Money.ZERO,
            createdAt = 2L,
            updatedAt = 2L
        ),
        Sale(
            id = "s2",
            businessId = "b1",
            branchId = "br1",
            invoiceNumber = "INV-2",
            shiftId = "sh-1",
            subtotal = Money.fromMajor(300),
            itemDiscount = Money.ZERO,
            cartDiscount = Money.ZERO,
            tax = Money.ZERO,
            serviceCharge = Money.ZERO,
            rounding = Money.ZERO,
            grandTotal = Money.fromMajor(300),
            paid = Money.fromMajor(300),
            change = Money.ZERO,
            due = Money.ZERO,
            isVoided = true,
            createdAt = 3L,
            updatedAt = 3L
        )
    )
}
