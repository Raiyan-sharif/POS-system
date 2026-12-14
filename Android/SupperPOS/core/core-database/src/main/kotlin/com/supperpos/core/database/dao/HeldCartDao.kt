package com.supperpos.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import com.supperpos.core.database.entity.HeldCartEntity
import com.supperpos.core.database.entity.HeldCartItemEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface HeldCartDao {

    @Upsert
    suspend fun upsertHeldCart(cart: HeldCartEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertHeldCartItems(items: List<HeldCartItemEntity>)

    @Query("DELETE FROM held_cart_items WHERE heldCartId = :heldCartId")
    suspend fun deleteHeldCartItems(heldCartId: String)

    @Query("DELETE FROM held_carts WHERE id = :heldCartId")
    suspend fun deleteHeldCart(heldCartId: String)

    @Query(
        """
        SELECT * FROM held_carts
        WHERE branchId = :branchId AND label != :excludedLabel
        ORDER BY updatedAt DESC
        """
    )
    fun observeHeldCarts(branchId: String, excludedLabel: String): Flow<List<HeldCartEntity>>

    @Query("SELECT * FROM held_carts WHERE id = :heldCartId LIMIT 1")
    suspend fun getHeldCart(heldCartId: String): HeldCartEntity?

    @Query("SELECT * FROM held_cart_items WHERE heldCartId = :heldCartId")
    suspend fun getHeldCartItems(heldCartId: String): List<HeldCartItemEntity>
}
