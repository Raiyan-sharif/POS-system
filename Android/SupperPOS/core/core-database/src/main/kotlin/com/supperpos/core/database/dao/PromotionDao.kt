package com.supperpos.core.database.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.supperpos.core.database.entity.PromotionEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface PromotionDao {

    @Upsert
    suspend fun upsertPromotion(promotion: PromotionEntity)

    @Upsert
    suspend fun upsertPromotions(promotions: List<PromotionEntity>)

    @Query("SELECT * FROM promotions WHERE branchId = :branchId AND isActive = 1")
    fun observeActivePromotions(branchId: String): Flow<List<PromotionEntity>>

    @Query("SELECT * FROM promotions WHERE branchId = :branchId AND isActive = 1")
    suspend fun getActivePromotions(branchId: String): List<PromotionEntity>

    @Query("SELECT * FROM promotions WHERE branchId = :branchId AND code = :code AND isActive = 1 LIMIT 1")
    suspend fun findByCode(branchId: String, code: String): PromotionEntity?
}
