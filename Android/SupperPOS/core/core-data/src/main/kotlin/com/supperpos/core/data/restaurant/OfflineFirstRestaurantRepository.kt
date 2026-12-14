package com.supperpos.core.data.restaurant

import com.supperpos.core.common.AppResult
import com.supperpos.core.common.Money
import com.supperpos.core.common.TimeProvider
import com.supperpos.core.common.UuidV7
import com.supperpos.core.data.TransactionRunner
import com.supperpos.core.database.dao.RestaurantDao
import com.supperpos.core.database.dao.RestaurantOrderWithItemsRow
import com.supperpos.core.database.entity.MenuModifierEntity
import com.supperpos.core.database.entity.RestaurantOrderEntity
import com.supperpos.core.database.entity.RestaurantOrderItemEntity
import com.supperpos.core.database.entity.RestaurantTableEntity
import com.supperpos.core.model.DiningOrderType
import com.supperpos.core.model.MenuModifier
import com.supperpos.core.model.RestaurantOrder
import com.supperpos.core.model.RestaurantOrderItem
import com.supperpos.core.model.RestaurantOrderStatus
import com.supperpos.core.model.RestaurantTable
import com.supperpos.core.model.RestaurantTableStatus
import com.supperpos.core.model.usecase.RestaurantCalculators
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

@Singleton
class OfflineFirstRestaurantRepository @Inject constructor(
    private val dao: RestaurantDao,
    private val transactionRunner: TransactionRunner,
    private val timeProvider: TimeProvider
) : RestaurantRepository {

    override fun observeTables(branchId: String): Flow<List<RestaurantTable>> =
        dao.observeTables(branchId).map { list -> list.map { it.toDomain() } }

    override fun observeModifiers(branchId: String): Flow<List<MenuModifier>> =
        dao.observeModifiers(branchId).map { list -> list.map { it.toDomain() } }

    override fun observeOpenOrders(branchId: String): Flow<List<RestaurantOrder>> =
        dao.observeOpenOrders(branchId).map { rows -> rows.map { it.toDomain() } }

    override suspend fun createTable(
        businessId: String,
        branchId: String,
        name: String,
        seats: Int
    ): AppResult<RestaurantTable> {
        val clean = name.trim()
        if (clean.isBlank()) return AppResult.Error("Table name is required")
        val now = timeProvider.nowMillis()
        val entity = RestaurantTableEntity(
            id = UuidV7.generate(now),
            businessId = businessId,
            branchId = branchId,
            name = clean,
            seats = seats.coerceAtLeast(1),
            updatedAt = now
        )
        dao.upsertTable(entity)
        return AppResult.Success(entity.toDomain())
    }

    override suspend fun createModifier(
        businessId: String,
        branchId: String,
        name: String,
        priceDelta: Money,
        isCombo: Boolean
    ): AppResult<MenuModifier> {
        val clean = name.trim()
        if (clean.isBlank()) return AppResult.Error("Modifier name is required")
        val now = timeProvider.nowMillis()
        val entity = MenuModifierEntity(
            id = UuidV7.generate(now),
            businessId = businessId,
            branchId = branchId,
            name = clean,
            priceDeltaMinor = priceDelta.minorUnits,
            isCombo = isCombo,
            updatedAt = now
        )
        dao.upsertModifier(entity)
        return AppResult.Success(entity.toDomain())
    }

    override suspend fun openOrder(
        businessId: String,
        branchId: String,
        tableId: String?,
        orderType: DiningOrderType,
        guestCount: Int,
        serviceChargeRateBps: Int
    ): AppResult<RestaurantOrder> {
        val now = timeProvider.nowMillis()
        return transactionRunner.runInTransaction {
            val table = if (tableId != null) dao.getTable(tableId) else null
            val existing = table?.activeOrderId?.let { dao.getOrderWithItems(it) }
            if (existing != null) {
                AppResult.Success(existing.toDomain())
            } else {
                val orderId = UuidV7.generate(now)
                val order = RestaurantOrderEntity(
                    id = orderId,
                    businessId = businessId,
                    branchId = branchId,
                    tableId = table?.id,
                    tableLabel = table?.name ?: orderType.name,
                    orderType = orderType.name,
                    guestCount = guestCount.coerceAtLeast(1),
                    serviceChargeRateBps = serviceChargeRateBps.coerceAtLeast(0),
                    status = RestaurantOrderStatus.OPEN.name,
                    createdAt = now,
                    updatedAt = now
                )
                dao.upsertOrder(order)
                if (table != null) {
                    dao.upsertTable(
                        table.copy(
                            status = RestaurantTableStatus.OCCUPIED.name,
                            activeOrderId = orderId,
                            updatedAt = now
                        )
                    )
                }
                AppResult.Success(RestaurantOrderWithItemsRow(order, emptyList()).toDomain())
            }
        }
    }

    override suspend fun addOrderItem(
        orderId: String,
        productId: String,
        productName: String,
        quantity: Double,
        unitPrice: Money,
        selectedModifiers: List<MenuModifier>,
        note: String
    ): AppResult<RestaurantOrderItem> {
        if (quantity <= 0.0) return AppResult.Error("Quantity must be greater than zero")
        val now = timeProvider.nowMillis()
        val modSummary = selectedModifiers.joinToString(", ") { it.name }
        val modDeltaMinor = selectedModifiers.sumOf { it.priceDelta.minorUnits }
        return transactionRunner.runInTransaction {
            val existingOrder = dao.getOrderWithItems(orderId)
            if (existingOrder == null) {
                AppResult.Error("Order not found")
            } else {
                val itemEntity = RestaurantOrderItemEntity(
                    id = UuidV7.generate(now),
                    orderId = orderId,
                    productId = productId,
                    productName = productName,
                    quantity = quantity,
                    unitPriceMinor = unitPrice.minorUnits,
                    modifiersSummary = modSummary,
                    modifiersDeltaPerUnitMinor = modDeltaMinor,
                    sentToKitchenQty = 0.0,
                    note = note.trim()
                )
                dao.upsertOrderItem(itemEntity)
                dao.upsertOrder(existingOrder.order.copy(updatedAt = now))
                AppResult.Success(itemEntity.toDomain())
            }
        }
    }

    override suspend fun removeOrderItem(orderId: String, itemId: String) {
        val now = timeProvider.nowMillis()
        transactionRunner.runInTransaction {
            val existingOrder = dao.getOrderWithItems(orderId)?.order
            if (existingOrder != null) {
                dao.deleteOrderItem(itemId)
                dao.upsertOrder(existingOrder.copy(updatedAt = now))
            }
        }
    }

    override suspend fun markItemsSentToKitchen(orderId: String): List<RestaurantOrderItem> {
        val now = timeProvider.nowMillis()
        return transactionRunner.runInTransaction {
            val row = dao.getOrderWithItems(orderId)
            val pending = if (row != null) {
                RestaurantCalculators.extractPendingKotItems(row.items.map { it.toDomain() })
            } else {
                emptyList()
            }
            if (row != null && pending.isNotEmpty()) {
                val updated = row.items.map { item -> item.copy(sentToKitchenQty = item.quantity) }
                dao.upsertOrderItems(updated)
                dao.upsertOrder(row.order.copy(updatedAt = now))
            }
            pending
        }
    }

    override suspend fun mergeTables(sourceTableId: String, targetTableId: String): AppResult<RestaurantOrder> {
        if (sourceTableId == targetTableId) return AppResult.Error("Select two different tables to merge")
        val now = timeProvider.nowMillis()
        return transactionRunner.runInTransaction {
            val src = dao.getTable(sourceTableId)
            val dst = dao.getTable(targetTableId)
            val srcRow = src?.activeOrderId?.let { dao.getOrderWithItems(it) }
            if (src == null || dst == null || srcRow == null) {
                AppResult.Error("Both tables and an active source order are required")
            } else {
                performTableMerge(src, dst, srcRow, now)
            }
        }
    }

    private suspend fun performTableMerge(
        src: RestaurantTableEntity,
        dst: RestaurantTableEntity,
        srcRow: RestaurantOrderWithItemsRow,
        now: Long
    ): AppResult<RestaurantOrder> {
        val dstOrderId = dst.activeOrderId
        val dstRow = dstOrderId?.let { dao.getOrderWithItems(it) }
        return if (dstOrderId != null && dstRow != null) {
            dao.upsertOrderItems(srcRow.items.map { it.copy(orderId = dstOrderId) })
            dao.upsertOrder(
                dstRow.order.copy(
                    tableLabel = "${dst.name} + ${src.name}",
                    guestCount = dstRow.order.guestCount + srcRow.order.guestCount,
                    updatedAt = now
                )
            )
            dao.upsertOrder(srcRow.order.copy(status = RestaurantOrderStatus.CANCELLED.name, updatedAt = now))
            dao.upsertTable(
                src.copy(
                    status = RestaurantTableStatus.AVAILABLE.name,
                    activeOrderId = null,
                    mergedIntoTableId = dst.id,
                    updatedAt = now
                )
            )
            AppResult.Success(dao.getOrderWithItems(dstOrderId)!!.toDomain())
        } else {
            dao.upsertOrder(srcRow.order.copy(tableId = dst.id, tableLabel = dst.name, updatedAt = now))
            dao.upsertTable(
                dst.copy(status = RestaurantTableStatus.OCCUPIED.name, activeOrderId = srcRow.order.id, updatedAt = now)
            )
            dao.upsertTable(
                src.copy(status = RestaurantTableStatus.AVAILABLE.name, activeOrderId = null, updatedAt = now)
            )
            AppResult.Success(dao.getOrderWithItems(srcRow.order.id)!!.toDomain())
        }
    }

    override suspend fun splitOrderByItems(
        sourceOrderId: String,
        itemIdsToSplit: Set<String>
    ): AppResult<RestaurantOrder> {
        if (itemIdsToSplit.isEmpty()) return AppResult.Error("Select at least one item to split")
        val now = timeProvider.nowMillis()
        return transactionRunner.runInTransaction {
            val src = dao.getOrderWithItems(sourceOrderId)
            val moving = src?.items?.filter { it.id in itemIdsToSplit }.orEmpty()
            val remaining = src?.items?.filter { it.id !in itemIdsToSplit }.orEmpty()
            if (src == null || moving.isEmpty() || remaining.isEmpty()) {
                AppResult.Error("Select a subset of items to split into a new bill")
            } else {
                val newOrderId = UuidV7.generate(now)
                val newOrder = src.order.copy(
                    id = newOrderId,
                    tableId = null,
                    tableLabel = "${src.order.tableLabel} (Split)",
                    guestCount = 1,
                    createdAt = now,
                    updatedAt = now
                )
                dao.upsertOrder(newOrder)
                val movedEntities = moving.map { it.copy(orderId = newOrderId) }
                dao.upsertOrderItems(movedEntities)
                dao.upsertOrder(src.order.copy(updatedAt = now))
                AppResult.Success(RestaurantOrderWithItemsRow(newOrder, movedEntities).toDomain())
            }
        }
    }

    override suspend fun settleOrder(orderId: String): AppResult<Unit> {
        val now = timeProvider.nowMillis()
        return transactionRunner.runInTransaction {
            val row = dao.getOrderWithItems(orderId)
            if (row == null) {
                AppResult.Error("Order not found")
            } else {
                dao.upsertOrder(row.order.copy(status = RestaurantOrderStatus.SETTLED.name, updatedAt = now))
                row.order.tableId?.let { tid ->
                    dao.getTable(tid)?.let { tbl ->
                        dao.upsertTable(
                            tbl.copy(
                                status = RestaurantTableStatus.AVAILABLE.name,
                                activeOrderId = null,
                                mergedIntoTableId = null,
                                updatedAt = now
                            )
                        )
                    }
                }
                AppResult.Success(Unit)
            }
        }
    }

    override suspend fun seedDefaultsIfEmpty(businessId: String, branchId: String) {
        val existingTables = dao.observeTables(branchId).first()
        val now = timeProvider.nowMillis()
        if (existingTables.isEmpty()) {
            val tables = listOf("T1" to 4, "T2" to 4, "T3" to 6, "T4" to 2, "VIP-1" to 8).map { (name, seats) ->
                RestaurantTableEntity(
                    id = UuidV7.generate(now),
                    businessId = businessId,
                    branchId = branchId,
                    name = name,
                    seats = seats,
                    updatedAt = now
                )
            }
            dao.upsertTables(tables)
        }
        val existingMods = dao.observeModifiers(branchId).first()
        if (existingMods.isEmpty()) {
            val mods = listOf(
                Triple("Extra Cheese", 3_000L, false),
                Triple("Spicy Garlic Sauce", 1_500L, false),
                Triple("Combo: Fries + Coke", 12_000L, true)
            ).map { (name, minor, isCombo) ->
                MenuModifierEntity(
                    id = UuidV7.generate(now),
                    businessId = businessId,
                    branchId = branchId,
                    name = name,
                    priceDeltaMinor = minor,
                    isCombo = isCombo,
                    updatedAt = now
                )
            }
            dao.upsertModifiers(mods)
        }
    }

    private fun RestaurantTableEntity.toDomain() = RestaurantTable(
        id = id,
        businessId = businessId,
        branchId = branchId,
        name = name,
        seats = seats,
        status = runCatching { RestaurantTableStatus.valueOf(status) }.getOrDefault(RestaurantTableStatus.AVAILABLE),
        activeOrderId = activeOrderId,
        mergedIntoTableId = mergedIntoTableId,
        updatedAt = updatedAt
    )

    private fun MenuModifierEntity.toDomain() = MenuModifier(
        id = id,
        businessId = businessId,
        branchId = branchId,
        name = name,
        priceDelta = Money(priceDeltaMinor),
        isCombo = isCombo,
        isActive = isActive
    )

    private fun RestaurantOrderItemEntity.toDomain() = RestaurantOrderItem(
        id = id,
        orderId = orderId,
        productId = productId,
        productName = productName,
        quantity = quantity,
        unitPrice = Money(unitPriceMinor),
        modifiersSummary = modifiersSummary,
        modifiersDeltaPerUnit = Money(modifiersDeltaPerUnitMinor),
        sentToKitchenQty = sentToKitchenQty,
        note = note
    )

    private fun RestaurantOrderWithItemsRow.toDomain() = RestaurantOrder(
        id = order.id,
        businessId = order.businessId,
        branchId = order.branchId,
        tableId = order.tableId,
        tableLabel = order.tableLabel,
        orderType = runCatching { DiningOrderType.valueOf(order.orderType) }.getOrDefault(DiningOrderType.DINE_IN),
        guestCount = order.guestCount,
        serviceChargeRateBps = order.serviceChargeRateBps,
        status = runCatching { RestaurantOrderStatus.valueOf(order.status) }.getOrDefault(RestaurantOrderStatus.OPEN),
        items = items.map { it.toDomain() },
        note = order.note,
        createdAt = order.createdAt,
        updatedAt = order.updatedAt
    )
}
