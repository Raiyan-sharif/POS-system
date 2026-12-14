package com.supperpos.core.database.dao

import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Query
import androidx.room.Relation
import androidx.room.Transaction
import androidx.room.Upsert
import com.supperpos.core.database.entity.MenuModifierEntity
import com.supperpos.core.database.entity.RestaurantOrderEntity
import com.supperpos.core.database.entity.RestaurantOrderItemEntity
import com.supperpos.core.database.entity.RestaurantTableEntity
import kotlinx.coroutines.flow.Flow

data class RestaurantOrderWithItemsRow(
    @Embedded val order: RestaurantOrderEntity,
    @Relation(parentColumn = "id", entityColumn = "orderId")
    val items: List<RestaurantOrderItemEntity>
)

@Dao
interface RestaurantDao {

    @Upsert
    suspend fun upsertTable(table: RestaurantTableEntity)

    @Upsert
    suspend fun upsertTables(tables: List<RestaurantTableEntity>)

    @Query("SELECT * FROM restaurant_tables WHERE branchId = :branchId AND isDeleted = 0 ORDER BY name ASC")
    fun observeTables(branchId: String): Flow<List<RestaurantTableEntity>>

    @Query("SELECT * FROM restaurant_tables WHERE id = :tableId AND isDeleted = 0 LIMIT 1")
    suspend fun getTable(tableId: String): RestaurantTableEntity?

    @Upsert
    suspend fun upsertModifier(modifier: MenuModifierEntity)

    @Upsert
    suspend fun upsertModifiers(modifiers: List<MenuModifierEntity>)

    @Query(
        "SELECT * FROM restaurant_modifiers WHERE branchId = :branchId " +
            "AND isActive = 1 AND isDeleted = 0 ORDER BY name ASC"
    )
    fun observeModifiers(branchId: String): Flow<List<MenuModifierEntity>>

    @Upsert
    suspend fun upsertOrder(order: RestaurantOrderEntity)

    @Upsert
    suspend fun upsertOrderItem(item: RestaurantOrderItemEntity)

    @Upsert
    suspend fun upsertOrderItems(items: List<RestaurantOrderItemEntity>)

    @Query("DELETE FROM restaurant_order_items WHERE id = :itemId")
    suspend fun deleteOrderItem(itemId: String)

    @Query("DELETE FROM restaurant_order_items WHERE orderId = :orderId")
    suspend fun clearOrderItems(orderId: String)

    @Transaction
    @Query(
        "SELECT * FROM restaurant_orders WHERE branchId = :branchId " +
            "AND status = 'OPEN' AND isDeleted = 0 ORDER BY updatedAt DESC"
    )
    fun observeOpenOrders(branchId: String): Flow<List<RestaurantOrderWithItemsRow>>

    @Transaction
    @Query("SELECT * FROM restaurant_orders WHERE id = :orderId AND isDeleted = 0 LIMIT 1")
    suspend fun getOrderWithItems(orderId: String): RestaurantOrderWithItemsRow?
}
