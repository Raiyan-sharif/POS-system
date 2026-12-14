package com.supperpos.core.data.repository

import com.supperpos.core.model.PromotionRule
import kotlinx.coroutines.flow.Flow

interface PromotionRepository {
    fun observeActivePromotions(branchId: String): Flow<List<PromotionRule>>
    suspend fun getActivePromotions(branchId: String): List<PromotionRule>
    suspend fun findByCode(branchId: String, code: String): PromotionRule?
    suspend fun savePromotion(promotion: PromotionRule)
    suspend fun savePromotions(promotions: List<PromotionRule>)
}
