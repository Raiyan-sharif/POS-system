package com.supperpos.core.model.usecase

import com.supperpos.core.common.Money
import com.supperpos.core.model.PromotionRule
import com.supperpos.core.model.PromotionRuleType
import java.math.BigDecimal
import java.math.RoundingMode
import java.util.Calendar
import java.util.Date

data class LinePromotionResult(
    val lineKey: String,
    val discountAmount: Money,
    val promotionId: String?,
    val promotionName: String?
)

data class CartPromotionsEvaluationResult(
    val linePromotions: Map<String, LinePromotionResult>,
    val cartPromotionDiscount: Money,
    val cartPromotionId: String?,
    val cartPromotionName: String?
)

object PromotionsEngine {

    fun evaluate(
        items: List<CartLineInput>,
        categoriesMap: Map<String, String>,
        rules: List<PromotionRule>,
        customerGroupId: String? = null,
        couponCode: String? = null,
        nowMillis: Long = System.currentTimeMillis()
    ): CartPromotionsEvaluationResult {
        val activeRules = rules.filter { isRuleActiveAndValid(it, couponCode, nowMillis) }
        val lineResults = evaluateLinePromotions(items, categoriesMap, activeRules, customerGroupId)
        val cartResult = evaluateCartPromotions(items, activeRules, lineResults)

        return CartPromotionsEvaluationResult(
            linePromotions = lineResults,
            cartPromotionDiscount = cartResult.first,
            cartPromotionId = cartResult.second?.id,
            cartPromotionName = cartResult.second?.name
        )
    }

    private fun evaluateLinePromotions(
        items: List<CartLineInput>,
        categoriesMap: Map<String, String>,
        activeRules: List<PromotionRule>,
        customerGroupId: String?
    ): Map<String, LinePromotionResult> {
        val lineResults = mutableMapOf<String, LinePromotionResult>()
        for (item in items) {
            val itemCatId = categoriesMap[item.key]
            val matchingRules = activeRules.filter { isRuleApplicableToLine(it, item, itemCatId, customerGroupId) }
            val bestRule = matchingRules.maxByOrNull { calculateLineDiscountAmount(it, item).minorUnits }
            if (bestRule != null) {
                val disc = calculateLineDiscountAmount(bestRule, item)
                if (disc.minorUnits > 0L) {
                    lineResults[item.key] = LinePromotionResult(item.key, disc, bestRule.id, bestRule.name)
                }
            }
        }
        return lineResults
    }

    private fun evaluateCartPromotions(
        items: List<CartLineInput>,
        activeRules: List<PromotionRule>,
        lineResults: Map<String, LinePromotionResult>
    ): Pair<Money, PromotionRule?> {
        val lineNetSum = items.sumOf { item ->
            val gross = (BigDecimal.valueOf(item.unitPrice.minorUnits) * item.quantity)
                .setScale(0, RoundingMode.HALF_UP).toLong()
            val lineDisc = if (item.discountType == com.supperpos.core.model.DiscountType.PERCENTAGE) {
                (gross * item.discountValue) / 10000L
            } else {
                item.discountValue
            }
            val promoDisc = lineResults[item.key]?.discountAmount?.minorUnits ?: 0L
            maxOf(0L, gross - lineDisc - promoDisc)
        }

        val cartRules = activeRules.filter {
            it.ruleType == PromotionRuleType.MIN_CART_AMOUNT || it.ruleType == PromotionRuleType.COUPON_CODE
        }

        var bestCartDisc = Money.ZERO
        var bestCartRule: PromotionRule? = null

        for (rule in cartRules) {
            if (rule.minCartSpendMinor != null && lineNetSum < rule.minCartSpendMinor) continue
            val discAmount = calculateCartRuleAmount(rule, lineNetSum)
            if (discAmount.minorUnits > bestCartDisc.minorUnits) {
                bestCartDisc = discAmount
                bestCartRule = rule
            }
        }
        return Pair(bestCartDisc, bestCartRule)
    }

    private fun calculateCartRuleAmount(rule: PromotionRule, lineNetSum: Long): Money = when {
        rule.discountPercentBasisPoints != null -> Money((lineNetSum * rule.discountPercentBasisPoints) / 10000L)
        rule.fixedDiscountMinor != null -> Money(minOf(lineNetSum, rule.fixedDiscountMinor))
        else -> Money.ZERO
    }

    private fun isRuleActiveAndValid(rule: PromotionRule, couponCode: String?, nowMillis: Long): Boolean {
        val notExpired = rule.expiresAtMillis == null || rule.expiresAtMillis >= nowMillis
        val withinLimit = rule.usageLimit == null || rule.usedCount < rule.usageLimit
        val validCoupon = rule.ruleType != PromotionRuleType.COUPON_CODE || isCouponMatch(rule, couponCode)
        val validHappyHour = rule.ruleType != PromotionRuleType.HAPPY_HOUR || isHappyHourMatch(rule, nowMillis)

        return rule.isActive && notExpired && withinLimit && validCoupon && validHappyHour
    }

    private fun isCouponMatch(rule: PromotionRule, couponCode: String?): Boolean {
        if (couponCode.isNullOrBlank()) return false
        return rule.code?.equals(couponCode.trim(), ignoreCase = true) == true
    }

    private fun isHappyHourMatch(rule: PromotionRule, nowMillis: Long): Boolean {
        if (rule.startHourOfDay == null || rule.endHourOfDay == null) return true
        val cal = Calendar.getInstance().apply { time = Date(nowMillis) }
        val hour = cal.get(Calendar.HOUR_OF_DAY)
        return hour in rule.startHourOfDay..<rule.endHourOfDay
    }

    private fun isRuleApplicableToLine(
        rule: PromotionRule,
        item: CartLineInput,
        itemCategoryId: String?,
        customerGroupId: String?
    ): Boolean = when (rule.ruleType) {
        PromotionRuleType.CATEGORY_PERCENT -> rule.categoryId != null && rule.categoryId == itemCategoryId
        PromotionRuleType.CUSTOMER_GROUP -> rule.customerGroupId != null && rule.customerGroupId == customerGroupId
        PromotionRuleType.VOLUME_TIER -> isVolumeTierMatch(rule, item)
        PromotionRuleType.BOGO -> isBogoMatch(rule, item)
        PromotionRuleType.COMBO_BUNDLE -> rule.productId != null && rule.productId == item.key
        PromotionRuleType.HAPPY_HOUR -> rule.categoryId == null || rule.categoryId == itemCategoryId
        else -> false
    }

    private fun isVolumeTierMatch(rule: PromotionRule, item: CartLineInput): Boolean {
        val prodMatch = rule.productId == null || rule.productId == item.key
        return prodMatch && rule.minQty != null && item.quantity.toDouble() >= rule.minQty
    }

    private fun isBogoMatch(rule: PromotionRule, item: CartLineInput): Boolean {
        val prodMatch = rule.productId == null || rule.productId == item.key
        return prodMatch && rule.buyQty != null && item.quantity.toDouble() >= rule.buyQty
    }

    private fun calculateLineDiscountAmount(rule: PromotionRule, item: CartLineInput): Money {
        val gross = (BigDecimal.valueOf(item.unitPrice.minorUnits) * item.quantity)
            .setScale(0, RoundingMode.HALF_UP).toLong()

        return when (rule.ruleType) {
            PromotionRuleType.CATEGORY_PERCENT, PromotionRuleType.CUSTOMER_GROUP, PromotionRuleType.HAPPY_HOUR -> {
                calculatePercentOrFixedDiscount(rule, gross)
            }
            PromotionRuleType.BOGO -> calculateBogoDiscount(rule, item)
            PromotionRuleType.VOLUME_TIER, PromotionRuleType.COMBO_BUNDLE -> {
                Money(calculateTierDiscount(rule, item, gross))
            }
            else -> Money.ZERO
        }
    }

    private fun calculatePercentOrFixedDiscount(rule: PromotionRule, gross: Long): Money = when {
        rule.discountPercentBasisPoints != null -> Money((gross * rule.discountPercentBasisPoints) / 10000L)
        rule.fixedDiscountMinor != null -> Money(minOf(gross, rule.fixedDiscountMinor))
        else -> Money.ZERO
    }

    private fun calculateBogoDiscount(rule: PromotionRule, item: CartLineInput): Money {
        val buyQty = rule.buyQty ?: return Money.ZERO
        val getFreeQty = rule.getFreeQty ?: 1
        val totalSets = item.quantity.toInt() / (buyQty + getFreeQty)
        val freeUnits = totalSets * getFreeQty
        return Money(item.unitPrice.minorUnits * freeUnits)
    }

    private fun calculateTierDiscount(rule: PromotionRule, item: CartLineInput, gross: Long): Long {
        if (rule.specialPriceMinor != null) {
            val tierPriceTotal = (BigDecimal.valueOf(rule.specialPriceMinor) * item.quantity)
                .setScale(0, RoundingMode.HALF_UP).toLong()
            return maxOf(0L, gross - tierPriceTotal)
        }
        val pct = rule.discountPercentBasisPoints
        return if (pct != null) (gross * pct) / 10000L else 0L
    }
}
