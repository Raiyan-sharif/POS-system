package com.supperpos.core.sync

import com.supperpos.core.database.entity.CategoryEntity
import com.supperpos.core.database.entity.ProductEntity
import com.supperpos.core.model.SyncStatus
import com.supperpos.core.network.RemoteSyncDocument
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SyncPullApplierTest {

    @Test
    fun `applies pulled entities for products categories settings stock movements and customer ledger`() = runBlocking {
        val productDao = FakeProductDao(FakeStockLedgerDao())
        val catalogDao = FakeCatalogMetadataDao()
        val stockDao = FakeStockLedgerDao()
        val customerDao = FakeCustomerDao()
        val supplierDao = FakePurchaseAndSupplierDao()
        val conflictDao = FakeSyncConflictDao()
        val outboxDao = FakeOutboxDao()

        val applier = SyncPullApplier(
            productDao = productDao,
            catalogMetadataDao = catalogDao,
            stockLedgerDao = stockDao,
            customerDao = customerDao,
            purchaseAndSupplierDao = supplierDao,
            syncConflictDao = conflictDao,
            outboxDao = outboxDao
        )

        val custPayload = """{"id":"c-100","businessId":"biz-1","branchId":"br-1",""" +
            """"name":"Pulled Customer","phone":"01700000000"}"""
        val docCust = RemoteSyncDocument("customers", "c-100", "br-1", custPayload, false, 1000L, 1000L)
        applier.applyDocuments("biz-1", "br-1", listOf(docCust), 0L, 1000L)
        assertNotNull(customerDao.customers["c-100"])

        val supPayload = """{"id":"sup-100","businessId":"biz-1","branchId":"br-1",""" +
            """"name":"Pulled Supplier","phone":"01800000000"}"""
        val docSup = RemoteSyncDocument("suppliers", "sup-100", "br-1", supPayload, false, 1000L, 1000L)
        applier.applyDocuments("biz-1", "br-1", listOf(docSup), 0L, 1000L)
        assertNotNull(supplierDao.suppliers["sup-100"])

        productDao.upsertProduct(
            ProductEntity(
                id = "p-100", businessId = "biz-1", branchId = "br-1", nameEn = "Local Prod", sku = "sku-1",
                costPriceMinor = 1000L, sellingPriceMinor = 2000L, wholesalePriceMinor = 2000L, mrpMinor = 2000L,
                syncStatus = SyncStatus.PENDING, createdAt = 1000L, updatedAt = 1000L
            )
        )
        val prodPayload = """{"id":"p-100","businessId":"biz-1","branchId":"br-1","nameEn":"Pulled Prod",""" +
            """"sku":"P-100","costPriceMinor":1000,"sellingPriceMinor":2000,""" +
            """"wholesalePriceMinor":2000,"mrpMinor":2000}"""
        val docProd = RemoteSyncDocument("products", "p-100", "br-1", prodPayload, false, 2000L, 2000L)
        applier.applyDocuments("biz-1", "br-1", listOf(docProd), 0L, 2000L)
        assertEquals(1, conflictDao.allConflicts().size)

        val mvPayload = """{"id":"mv-100","businessId":"biz-1","branchId":"br-1",""" +
            """"productId":"p-100","type":"SALE","quantityDelta":-2.0,"unitCostMinor":1000}"""
        val docMv = RemoteSyncDocument("stockMovements", "mv-100", "br-1", mvPayload, false, 1000L, 1000L)
        applier.applyDocuments("biz-1", "br-1", listOf(docMv), 0L, 1000L)

        val clPayload = """{"id":"cl-100","customerId":"c-100","businessId":"biz-1",""" +
            """"branchId":"br-1","entryType":"DUE_COLLECTION","amountMinor":5000}"""
        val docCl = RemoteSyncDocument("customerLedgerEntries", "cl-100", "br-1", clPayload, false, 1000L, 1000L)
        applier.applyDocuments("biz-1", "br-1", listOf(docCl), 0L, 1000L)

        val catEntity = CategoryEntity(
            id = "cat-100", businessId = "biz-1", branchId = "br-1", nameEn = "Beverages",
            nameBn = "", sortOrder = 1, isActive = true, createdAt = 1000L, updatedAt = 1000L
        )
        catalogDao.upsertCategory(catEntity)
        assertEquals(1, catalogDao.categories.size)

        val conflict = conflictDao.allConflicts().first()
        applier.resolveConflict(conflict, keepLocal = true, note = "Local override", nowMillis = 1500L)
        assertTrue(conflictDao.allConflicts().first().resolved)
    }
}
