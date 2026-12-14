package com.supperpos.core.data.repository

import com.supperpos.core.common.TimeProvider
import com.supperpos.core.common.UuidV7
import com.supperpos.core.data.TransactionRunner
import com.supperpos.core.data.mapper.toDomain
import com.supperpos.core.database.dao.CustomerDao
import com.supperpos.core.database.dao.HeldCartDao
import com.supperpos.core.database.dao.SalesDao
import com.supperpos.core.database.entity.HeldCartEntity
import com.supperpos.core.database.entity.HeldCartItemEntity
import com.supperpos.core.model.HeldCart
import com.supperpos.core.model.HeldCartItem
import com.supperpos.core.model.Sale
import com.supperpos.core.model.SaleDetails
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

interface SalesRepository {
    fun observeSales(branchId: String): Flow<List<Sale>>
    fun observeHeldCarts(branchId: String): Flow<List<HeldCart>>
    suspend fun getSaleDetails(saleId: String): SaleDetails?
    suspend fun findSaleByInvoice(branchId: String, invoiceNumber: String): SaleDetails?
    suspend fun getHeldCart(heldCartId: String): HeldCart?
    suspend fun saveHeldCart(cart: HeldCart)
    suspend fun deleteHeldCart(heldCartId: String)
    suspend fun saveActiveCartSnapshot(
        businessId: String,
        branchId: String,
        customerId: String?,
        items: List<HeldCartItem>
    )
    suspend fun loadActiveCartSnapshot(branchId: String): HeldCart?
    suspend fun clearActiveCartSnapshot(branchId: String)
}

class OfflineFirstSalesRepository @Inject constructor(
    private val salesDao: SalesDao,
    private val heldCartDao: HeldCartDao,
    private val customerDao: CustomerDao,
    private val transactionRunner: TransactionRunner,
    private val timeProvider: TimeProvider
) : SalesRepository {

    override fun observeSales(branchId: String): Flow<List<Sale>> =
        salesDao.observeSales(branchId).map { list -> list.map { it.toDomain() } }

    override fun observeHeldCarts(branchId: String): Flow<List<HeldCart>> =
        heldCartDao.observeHeldCarts(branchId, ACTIVE_CART_SENTINEL_LABEL).map { carts ->
            carts.map { cart ->
                val items = heldCartDao.getHeldCartItems(cart.id)
                cart.toDomain(items)
            }
        }

    override suspend fun getSaleDetails(saleId: String): SaleDetails? {
        val saleEntity = salesDao.getSale(saleId) ?: return null
        val items = salesDao.getSaleItems(saleId).map { it.toDomain() }
        val payments = salesDao.getSalePayments(saleId).map { it.toDomain() }
        val returns = salesDao.getReturnsForSale(saleId).map { it.toDomain() }
        val returnItems = salesDao.getReturnItemsForSale(saleId)
        val returnedMap = returnItems.groupBy { it.saleItemId }
            .mapValues { (_, list) -> list.sumOf { it.quantityReturned } }
        val customer = saleEntity.customerId?.let { customerDao.getCustomerWithDue(it)?.toDomain() }
        return SaleDetails(
            sale = saleEntity.toDomain(),
            items = items,
            payments = payments,
            returns = returns,
            returnedQtyBySaleItemId = returnedMap,
            customer = customer
        )
    }

    override suspend fun findSaleByInvoice(branchId: String, invoiceNumber: String): SaleDetails? {
        val sale = salesDao.findSaleByInvoice(branchId, invoiceNumber.trim()) ?: return null
        return getSaleDetails(sale.id)
    }

    override suspend fun getHeldCart(heldCartId: String): HeldCart? {
        val cart = heldCartDao.getHeldCart(heldCartId) ?: return null
        val items = heldCartDao.getHeldCartItems(heldCartId)
        return cart.toDomain(items)
    }

    override suspend fun saveHeldCart(cart: HeldCart) {
        val now = timeProvider.nowMillis()
        transactionRunner.runInTransaction {
            val cartId = cart.id.ifBlank { UuidV7.generate(now) }
            heldCartDao.upsertHeldCart(
                HeldCartEntity(
                    id = cartId,
                    businessId = cart.businessId,
                    branchId = cart.branchId,
                    customerId = cart.customerId,
                    label = cart.label,
                    note = cart.note,
                    createdAt = cart.createdAt,
                    updatedAt = now
                )
            )
            heldCartDao.deleteHeldCartItems(cartId)
            if (cart.items.isNotEmpty()) {
                heldCartDao.upsertHeldCartItems(
                    cart.items.mapIndexed { idx, item ->
                        HeldCartItemEntity(
                            id = item.id.ifBlank { UuidV7.generate(now + idx + 1) },
                            heldCartId = cartId,
                            productId = item.productId,
                            variantId = item.variantId,
                            quantity = item.quantity,
                            overridePriceMinor = item.overridePrice?.minorUnits,
                            discountMinor = item.discount.minorUnits,
                            note = item.note
                        )
                    }
                )
            }
        }
    }

    override suspend fun deleteHeldCart(heldCartId: String) {
        transactionRunner.runInTransaction {
            heldCartDao.deleteHeldCartItems(heldCartId)
            heldCartDao.deleteHeldCart(heldCartId)
        }
    }

    override suspend fun saveActiveCartSnapshot(
        businessId: String,
        branchId: String,
        customerId: String?,
        items: List<HeldCartItem>
    ) {
        val activeId = activeCartId(branchId)
        if (items.isEmpty() && customerId == null) {
            deleteHeldCart(activeId)
            return
        }
        val now = timeProvider.nowMillis()
        saveHeldCart(
            HeldCart(
                id = activeId,
                businessId = businessId,
                branchId = branchId,
                customerId = customerId,
                label = ACTIVE_CART_SENTINEL_LABEL,
                items = items.map { it.copy(heldCartId = activeId) },
                createdAt = now,
                updatedAt = now
            )
        )
    }

    override suspend fun loadActiveCartSnapshot(branchId: String): HeldCart? = getHeldCart(activeCartId(branchId))

    override suspend fun clearActiveCartSnapshot(branchId: String) {
        deleteHeldCart(activeCartId(branchId))
    }

    companion object {
        private const val ACTIVE_CART_SENTINEL_LABEL = "__ACTIVE_CART__"
        fun activeCartId(branchId: String): String = "active_cart_$branchId"
    }
}
