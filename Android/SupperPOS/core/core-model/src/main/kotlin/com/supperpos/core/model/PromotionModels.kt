package com.supperpos.core.model

import com.supperpos.core.common.Money

enum class PromotionRuleType {
    CATEGORY_PERCENT,
    BOGO,
    VOLUME_TIER,
    COMBO_BUNDLE,
    HAPPY_HOUR,
    CUSTOMER_GROUP,
    MIN_CART_AMOUNT,
    COUPON_CODE
}

data class PromotionRule(
    val id: String,
    val businessId: String,
    val branchId: String,
    val name: String,
    val ruleType: PromotionRuleType,
    val categoryId: String? = null,
    val productId: String? = null,
    val customerGroupId: String? = null,
    val minQty: Double? = null,
    val buyQty: Int? = null,
    val getFreeQty: Int? = null,
    val discountPercentBasisPoints: Long? = null,
    val fixedDiscountMinor: Long? = null,
    val specialPriceMinor: Long? = null,
    val minCartSpendMinor: Long? = null,
    val code: String? = null,
    val startHourOfDay: Int? = null,
    val endHourOfDay: Int? = null,
    val expiresAtMillis: Long? = null,
    val usageLimit: Int? = null,
    val usedCount: Int = 0,
    val allowStacking: Boolean = false,
    val isActive: Boolean = true
)

data class EvaluatedPromotionDiscount(
    val promotionId: String,
    val promotionName: String,
    val lineKey: String?,
    val discountAmount: Money,
    val isCartLevel: Boolean
)
