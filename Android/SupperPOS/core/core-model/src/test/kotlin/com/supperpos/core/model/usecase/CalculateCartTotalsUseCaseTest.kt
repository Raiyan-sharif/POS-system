package com.supperpos.core.model.usecase

import com.supperpos.core.common.Money
import com.supperpos.core.model.DiscountType
import com.supperpos.core.model.RoundingModeOption
import com.supperpos.core.model.TaxMode
import java.math.BigDecimal
import org.junit.Assert.assertEquals
import org.junit.Test

class CalculateCartTotalsUseCaseTest {

    @Test
    fun `calculates decimal quantity, item discount, exclusive VAT, service charge, and 0_5 rounding`() {
        val result = CalculateCartTotalsUseCase.calculate(
            CartCalculationRequest(
                items = listOf(
                    CartLineInput(
                        key = "1",
                        unitPrice = Money.fromMajor(100),
                        quantity = BigDecimal("1.50"),
                        discountType = DiscountType.PERCENTAGE,
                        discountValue = 1000L, // 10%
                        taxRateBasisPoints = 500 // 5%
                    ),
                    CartLineInput(
                        key = "2",
                        unitPrice = Money.fromMajor(50),
                        quantity = BigDecimal.ONE,
                        discountType = DiscountType.FIXED_AMOUNT,
                        discountValue = 0L,
                        taxRateBasisPoints = 500
                    )
                ),
                cartDiscount = CartDiscountInput(DiscountType.FIXED_AMOUNT, Money.fromMajor(10).minorUnits),
                taxMode = TaxMode.EXCLUSIVE,
                serviceChargeRateBasisPoints = 200, // 2%
                roundingMode = RoundingModeOption.NEAREST_HALF_TAKA
            )
        )

        assertEquals(Money.fromMajor(200), result.subtotal)
        assertEquals(Money.fromMajor(15), result.itemDiscountTotal)
        assertEquals(Money.fromMajor(10), result.cartDiscountTotal)
        assertEquals(Money(876L), result.taxTotal)
        assertEquals(Money(350L), result.serviceCharge)
        assertEquals(Money(24L), result.roundingDelta)
        assertEquals(Money(18750L), result.grandTotal)
    }

    @Test
    fun `handles inclusive VAT and 100 percent discount and zero price cleanly`() {
        val inclusive = CalculateCartTotalsUseCase.calculate(
            CartCalculationRequest(
                items = listOf(
                    CartLineInput(
                        key = "1",
                        unitPrice = Money(11500L), // 115.00 incl 15% VAT
                        quantity = BigDecimal.ONE,
                        taxRateBasisPoints = 1500
                    ),
                    CartLineInput(
                        key = "free",
                        unitPrice = Money.ZERO,
                        quantity = BigDecimal.ONE
                    )
                ),
                taxMode = TaxMode.INCLUSIVE
            )
        )
        assertEquals(Money(1500L), inclusive.taxTotal)
        assertEquals(Money(11500L), inclusive.grandTotal)

        val fullDiscount = CalculateCartTotalsUseCase.calculate(
            CartCalculationRequest(
                items = listOf(
                    CartLineInput("1", Money.fromMajor(100), BigDecimal.ONE, taxRateBasisPoints = 1500)
                ),
                cartDiscount = CartDiscountInput(DiscountType.PERCENTAGE, 10_000L),
                taxMode = TaxMode.EXCLUSIVE
            )
        )
        assertEquals(Money.ZERO, fullDiscount.taxTotal)
        assertEquals(Money.ZERO, fullDiscount.grandTotal)
    }

    @Test
    fun `rounding to nearest one taka rounds up at 50 paisa boundary`() {
        val res = CalculateCartTotalsUseCase.calculate(
            CartCalculationRequest(
                items = listOf(CartLineInput("1", Money(1050L), BigDecimal.ONE)),
                roundingMode = RoundingModeOption.NEAREST_ONE_TAKA
            )
        )
        assertEquals(Money(50L), res.roundingDelta)
        assertEquals(Money(1100L), res.grandTotal)
    }

    @Test
    fun `handles NONE rounding mode and percentage cart discounts`() {
        val noRounding = CalculateCartTotalsUseCase.calculate(
            CartCalculationRequest(
                items = listOf(CartLineInput("1", Money(1025L), BigDecimal.ONE)),
                cartDiscount = CartDiscountInput(DiscountType.PERCENTAGE, 1000L), // 10%
                roundingMode = RoundingModeOption.NONE
            )
        )
        assertEquals(Money.ZERO, noRounding.roundingDelta)
        assertEquals(Money(922L), noRounding.grandTotal) // 1025 - 103 (10% half up) = 922
    }
}
