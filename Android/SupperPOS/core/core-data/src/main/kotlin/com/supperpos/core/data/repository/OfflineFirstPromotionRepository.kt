package com.supperpos.core.data.repository

import com.supperpos.core.database.dao.PromotionDao
import com.supperpos.core.database.entity.toDomain
import com.supperpos.core.database.entity.toEntity
import com.supperpos.core.model.PromotionRule
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

@Singleton
class OfflineFirstPromotionRepository @Inject constructor(
    private val promotionDao: PromotionDao
) : PromotionRepository {

    override fun observeActivePromotions(branchId: String): Flow<List<PromotionRule>> =
        promotionDao.observeActivePromotions(branchId).map { list -> list.map { it.toDomain() } }

    override suspend fun getActivePromotions(branchId: String): List<PromotionRule> =
        promotionDao.getActivePromotions(branchId).map { it.toDomain() }

    override suspend fun findByCode(branchId: String, code: String): PromotionRule? =
        promotionDao.findByCode(branchId, code)?.toDomain()

    override suspend fun savePromotion(promotion: PromotionRule) {
        promotionDao.upsertPromotion(promotion.toEntity())
    }

    override suspend fun savePromotions(promotions: List<PromotionRule>) {
        promotionDao.upsertPromotions(promotions.map { it.toEntity() })
    }
}
