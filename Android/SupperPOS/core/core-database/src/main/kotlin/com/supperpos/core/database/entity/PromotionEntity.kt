package com.supperpos.core.database.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.supperpos.core.model.PromotionRule
import com.supperpos.core.model.PromotionRuleType

@Entity(
    tableName = "promotions",
    indices = [
        Index(value = ["branchId"]),
        Index(value = ["code"]),
        Index(value = ["ruleType"]),
        Index(value = ["isActive"])
    ]
)
data class PromotionEntity(
    @PrimaryKey val id: String,
    val businessId: String,
    val branchId: String,
    val name: String,
    val ruleType: String,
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
    val isActive: Boolean = true,
    val createdAt: Long,
    val updatedAt: Long
)

fun PromotionEntity.toDomain(): PromotionRule = PromotionRule(
    id = id,
    businessId = businessId,
    branchId = branchId,
    name = name,
    ruleType = PromotionRuleType.valueOf(ruleType),
    categoryId = categoryId,
    productId = productId,
    customerGroupId = customerGroupId,
    minQty = minQty,
    buyQty = buyQty,
    getFreeQty = getFreeQty,
    discountPercentBasisPoints = discountPercentBasisPoints,
    fixedDiscountMinor = fixedDiscountMinor,
    specialPriceMinor = specialPriceMinor,
    minCartSpendMinor = minCartSpendMinor,
    code = code,
    startHourOfDay = startHourOfDay,
    endHourOfDay = endHourOfDay,
    expiresAtMillis = expiresAtMillis,
    usageLimit = usageLimit,
    usedCount = usedCount,
    allowStacking = allowStacking,
    isActive = isActive
)

fun PromotionRule.toEntity(
    createdAt: Long = System.currentTimeMillis(),
    updatedAt: Long = System.currentTimeMillis()
): PromotionEntity = PromotionEntity(
    id = id,
    businessId = businessId,
    branchId = branchId,
    name = name,
    ruleType = ruleType.name,
    categoryId = categoryId,
    productId = productId,
    customerGroupId = customerGroupId,
    minQty = minQty,
    buyQty = buyQty,
    getFreeQty = getFreeQty,
    discountPercentBasisPoints = discountPercentBasisPoints,
    fixedDiscountMinor = fixedDiscountMinor,
    specialPriceMinor = specialPriceMinor,
    minCartSpendMinor = minCartSpendMinor,
    code = code,
    startHourOfDay = startHourOfDay,
    endHourOfDay = endHourOfDay,
    expiresAtMillis = expiresAtMillis,
    usageLimit = usageLimit,
    usedCount = usedCount,
    allowStacking = allowStacking,
    isActive = isActive,
    createdAt = createdAt,
    updatedAt = updatedAt
)
