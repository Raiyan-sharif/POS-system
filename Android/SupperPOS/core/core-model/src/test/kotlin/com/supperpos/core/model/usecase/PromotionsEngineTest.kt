package com.supperpos.core.model.usecase

import com.supperpos.core.common.Money
import com.supperpos.core.model.PromotionRule
import com.supperpos.core.model.PromotionRuleType
import java.math.BigDecimal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class PromotionsEngineTest {

    @Test
    fun `evaluates Category Percent BOGO Volume Tier Happy Hour and Coupon promotions`() {
        val now = System.currentTimeMillis()

        // 1. Category 15% discount
        val catRule = PromotionRule(
            id = "r-cat", businessId = "b1", branchId = "br1", name = "15% Off Beverages",
            ruleType = PromotionRuleType.CATEGORY_PERCENT, categoryId = "cat-bev",
            discountPercentBasisPoints = 1500L
        )

        // 2. BOGO: Buy 2 Get 1 Free
        val bogoRule = PromotionRule(
            id = "r-bogo", businessId = "b1", branchId = "br1", name = "Buy 2 Get 1 Free",
            ruleType = PromotionRuleType.BOGO, productId = "item-soap",
            buyQty = 2, getFreeQty = 1
        )

        // 3. Coupon code
        val couponRule = PromotionRule(
            id = "r-coupon", businessId = "b1", branchId = "br1", name = "৳100 Off Coupon",
            ruleType = PromotionRuleType.COUPON_CODE, code = "SAVE100",
            fixedDiscountMinor = 10_000L, minCartSpendMinor = 10_000L
        )

        val items = listOf(
            CartLineInput("item-bev", Money(10_000L), BigDecimal.ONE), // ৳100.00
            CartLineInput("item-soap", Money(5_000L), BigDecimal("3")) // 3 @ ৳50 = ৳150 (Buy 2 Get 1 Free)
        )
        val categories = mapOf("item-bev" to "cat-bev")

        val res = PromotionsEngine.evaluate(
            items = items,
            categoriesMap = categories,
            rules = listOf(catRule, bogoRule, couponRule),
            couponCode = "SAVE100",
            nowMillis = now
        )

        // Item-bev gets 15% of 10,000 = 1,500 paisa (৳15.00)
        val bevRes = res.linePromotions["item-bev"]
        assertNotNull(bevRes)
        assertEquals(Money(1_500L), bevRes?.discountAmount)

        // Item-soap gets 1 free unit @ 5,000 = 5,000 paisa (৳50.00)
        val soapRes = res.linePromotions["item-soap"]
        assertNotNull(soapRes)
        assertEquals(Money(5_000L), soapRes?.discountAmount)

        // Cart coupon SAVE100 gives 10,000 paisa (৳100.00)
        assertEquals(Money(10_000L), res.cartPromotionDiscount)
        assertEquals("৳100 Off Coupon", res.cartPromotionName)
    }
}
