package com.supperpos.core.model.usecase

import com.supperpos.core.common.Money
import com.supperpos.core.model.Customer
import com.supperpos.core.model.PaymentMethod
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SplitPaymentValidatorTest {

    private val customer = Customer(
        id = "cust-1",
        businessId = "biz-1",
        branchId = "br-1",
        name = "Rahim",
        phone = "01711111111",
        creditLimit = Money.fromMajor(1000),
        currentDue = Money.fromMajor(400),
        createdAt = 1L,
        updatedAt = 1L
    )

    @Test
    fun `validates split payment with cash change and partial Baki due`() {
        val cashAndBkash = SplitPaymentValidator.validate(
            grandTotal = Money.fromMajor(850),
            payments = listOf(
                PaymentLineInput(PaymentMethod.BKASH, Money.fromMajor(350), "BK999"),
                PaymentLineInput(PaymentMethod.CASH, Money.fromMajor(600))
            ),
            customer = null
        )
        assertTrue(cashAndBkash is SplitPaymentValidationResult.Valid)
        val valid = cashAndBkash as SplitPaymentValidationResult.Valid
        assertEquals(Money.fromMajor(950), valid.totalPaid)
        assertEquals(Money.fromMajor(100), valid.change)
        assertEquals(Money.ZERO, valid.due)

        val partialToDue = SplitPaymentValidator.validate(
            grandTotal = Money.fromMajor(500),
            payments = listOf(PaymentLineInput(PaymentMethod.CASH, Money.fromMajor(200))),
            customer = customer,
            allowPartialAsDue = true
        )
        assertTrue(partialToDue is SplitPaymentValidationResult.Valid)
        assertEquals(Money.fromMajor(300), (partialToDue as SplitPaymentValidationResult.Valid).due)
    }

    @Test
    fun `validates mobile money providers bKash Nagad Rocket Upay with transaction refs`() {
        val mobileMoneyMethods = listOf(
            PaymentMethod.BKASH,
            PaymentMethod.NAGAD,
            PaymentMethod.ROCKET,
            PaymentMethod.UPAY
        )
        val total = Money.fromMajor(400)

        mobileMoneyMethods.forEachIndexed { idx, method ->
            val res = SplitPaymentValidator.validate(
                grandTotal = total,
                payments = listOf(PaymentLineInput(method, total, "TXN-$idx")),
                customer = null
            )
            assertTrue(res is SplitPaymentValidationResult.Valid)
            val valid = res as SplitPaymentValidationResult.Valid
            assertEquals(method, valid.settledPayments.first().method)
            assertEquals("TXN-$idx", valid.settledPayments.first().transactionRef)
        }
    }

    @Test
    fun `rejects due without customer, credit limit exceeded, and overpaid card`() {
        val noCust = SplitPaymentValidator.validate(
            grandTotal = Money.fromMajor(500),
            payments = listOf(PaymentLineInput(PaymentMethod.DUE, Money.fromMajor(500))),
            customer = null
        )
        assertTrue(noCust is SplitPaymentValidationResult.Invalid)

        val overLimit = SplitPaymentValidator.validate(
            grandTotal = Money.fromMajor(700),
            payments = listOf(PaymentLineInput(PaymentMethod.DUE, Money.fromMajor(700))),
            customer = customer // 400 + 700 > 1000 limit
        )
        assertTrue(overLimit is SplitPaymentValidationResult.Invalid)

        val overCard = SplitPaymentValidator.validate(
            grandTotal = Money.fromMajor(500),
            payments = listOf(PaymentLineInput(PaymentMethod.CARD, Money.fromMajor(600))),
            customer = customer
        )
        assertTrue(overCard is SplitPaymentValidationResult.Invalid)
    }
}
