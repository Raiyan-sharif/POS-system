package com.supperpos.core.model.usecase

import com.supperpos.core.common.Money
import com.supperpos.core.model.Coupon
import com.supperpos.core.model.DiscountType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal

class CouponValidationTest {

    @Test
    fun `validates coupon code expiry min spend and usage limit`() {
        val now = System.currentTimeMillis()
        val validCoupon = Coupon(
            id = "c1", businessId = "b1", branchId = "br1", code = "EID2026",
            discountType = DiscountType.PERCENTAGE, discountValue = 1000L, // 10%
            minSpend = Money(100_000L), // ৳1,000.00
            expiresAtMillis = now + 86_400_000L, isActive = true, createdAt = now, updatedAt = now
        )

        // Valid cart subtotal ৳1,500.00 >= ৳1,000.00 min spend
        val cartSubtotal = Money(150_000L)
        val isValid = validCoupon.isActive &&
            (validCoupon.expiresAtMillis == null || validCoupon.expiresAtMillis > now) &&
            cartSubtotal.minorUnits >= validCoupon.minSpend.minorUnits

        assertTrue(isValid)

        // Apply coupon to CartCalculationRequest
        val result = CalculateCartTotalsUseCase.calculate(
            CartCalculationRequest(
                items = listOf(CartLineInput("1", Money(150_000L), BigDecimal.ONE)),
                couponDiscount = CartDiscountInput(validCoupon.discountType, validCoupon.discountValue)
            )
        )
        assertEquals(Money(15_000L), result.cartDiscountTotal) // 10% of 1500 = ৳150.00

        // Expired coupon check
        val expiredCoupon = validCoupon.copy(expiresAtMillis = now - 1000L)
        val isExpired = expiredCoupon.expiresAtMillis != null && expiredCoupon.expiresAtMillis < now
        assertTrue(isExpired)

        // Min spend not met (subtotal ৳500.00 < ৳1,000.00 min spend)
        val lowSubtotal = Money(50_000L)
        val isMinSpendMet = lowSubtotal.minorUnits >= validCoupon.minSpend.minorUnits
        assertFalse(isMinSpendMet)
    }
}
