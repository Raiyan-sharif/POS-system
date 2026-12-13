package com.supperpos.core.database

import android.content.Context
import androidx.room.Room
import androidx.room.withTransaction
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.supperpos.core.database.entity.OutboxEntity
import com.supperpos.core.database.entity.ProductBarcodeEntity
import com.supperpos.core.database.entity.ProductEntity
import com.supperpos.core.database.entity.StockMovementEntity
import com.supperpos.core.database.entity.StockSummaryEntity
import com.supperpos.core.model.OutboxOperation
import com.supperpos.core.model.StockMovementType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SupperPosDaoTest {

    private lateinit var context: Context
    private lateinit var database: SupperPosDatabase

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(context, SupperPosDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun ftsSearchFindsProductsByEnglishNameBanglaNameSkuAndBarcode() = runTest {
        val productDao = database.productDao()
        val stockDao = database.stockLedgerDao()
        val now = 1_750_000_000_000L

        val rice = ProductEntity(
            id = "prod-1",
            businessId = "biz-1",
            branchId = "br-1",
            nameEn = "Miniket Rice 5kg",
            nameBn = "মিনিকেট চাল ৫ কেজি",
            sku = "RICE-5KG",
            primaryBarcode = "8901234567890",
            costPriceMinor = 32000L,
            sellingPriceMinor = 36000L,
            wholesalePriceMinor = 34500L,
            mrpMinor = 37000L,
            createdAt = now,
            updatedAt = now
        )
        productDao.upsertProduct(rice)
        productDao.upsertBarcode(
            ProductBarcodeEntity(
                id = "bc-1",
                productId = "prod-1",
                businessId = "biz-1",
                branchId = "br-1",
                barcode = "8909998887771",
                createdAt = now,
                updatedAt = now
            )
        )
        stockDao.upsertSummary(
            StockSummaryEntity(
                compositeKey = "br-1_prod-1_base",
                businessId = "biz-1",
                branchId = "br-1",
                productId = "prod-1",
                currentStock = 24.0,
                updatedAt = now
            )
        )

        assertEquals(1, productDao.searchProductsFts("br-1", "Miniket*").size)
        assertEquals(1, productDao.searchProductsFts("br-1", "মিনিকেট*").size)
        assertEquals(1, productDao.searchProductsFts("br-1", "RICE*").size)
        assertNotNull(productDao.findByBarcode("br-1", "8909998887771"))
        assertEquals(24.0, productDao.observeProducts("br-1").first().first().currentStock ?: 0.0, 0.001)
    }

    @Test
    fun failedTransactionRollsBackBothProductAndOutbox() = runTest {
        val productDao = database.productDao()
        val outboxDao = database.outboxDao()
        val now = 1_750_000_000_000L

        runCatching {
            database.withTransaction {
                productDao.upsertProduct(
                    ProductEntity(
                        id = "prod-rollback",
                        businessId = "biz-1",
                        branchId = "br-1",
                        nameEn = "Rollback Item",
                        sku = "RB-01",
                        costPriceMinor = 1000L,
                        sellingPriceMinor = 1500L,
                        wholesalePriceMinor = 1400L,
                        mrpMinor = 1500L,
                        createdAt = now,
                        updatedAt = now
                    )
                )
                outboxDao.enqueue(
                    OutboxEntity(
                        id = "out-1",
                        entityType = "products",
                        entityId = "prod-rollback",
                        operation = OutboxOperation.CREATE,
                        payloadJson = "{}",
                        createdAt = now
                    )
                )
                error("Simulated crash")
            }
        }

        assertNull(productDao.getProduct("prod-rollback"))
        assertEquals(0, outboxDao.getPendingCount())
    }

    @Test
    fun stockLedgerSumMatchesMovements() = runTest {
        val stockDao = database.stockLedgerDao()
        val now = 1_750_000_000_000L

        stockDao.insertMovements(
            listOf(
                StockMovementEntity(
                    id = "m1",
                    businessId = "biz-1",
                    branchId = "br-1",
                    productId = "p1",
                    type = StockMovementType.OPENING,
                    quantityDelta = 10.0,
                    unitCostMinor = 1000L,
                    createdAt = now,
                    updatedAt = now
                ),
                StockMovementEntity(
                    id = "m2",
                    businessId = "biz-1",
                    branchId = "br-1",
                    productId = "p1",
                    type = StockMovementType.SALE,
                    quantityDelta = -2.5,
                    unitCostMinor = 1000L,
                    createdAt = now + 1,
                    updatedAt = now + 1
                )
            )
        )

        val total = stockDao.calculateStockFromLedger("br-1", "p1")
        assertEquals(7.5, total, 0.0001)
    }

    @Test
    fun sqlCipherEncryptedDatabasePersistsAcrossReopenWithKeystorePassphrase() = runTest {
        System.loadLibrary("sqlcipher")
        val dbFileName = "sqlcipher-test.db"
        context.deleteDatabase(dbFileName)

        val passphraseProvider = DatabasePassphraseProvider(context)
        val pass1 = passphraseProvider.getOrCreatePassphrase()
        val encryptedDb1 = Room.databaseBuilder(context, SupperPosDatabase::class.java, dbFileName)
            .openHelperFactory(SupportOpenHelperFactory(pass1))
            .build()

        encryptedDb1.productDao().upsertProduct(
            ProductEntity(
                id = "enc-prod-1",
                businessId = "biz-1",
                branchId = "br-1",
                nameEn = "Encrypted Tea",
                sku = "TEA-1",
                costPriceMinor = 5000L,
                sellingPriceMinor = 6500L,
                wholesalePriceMinor = 6000L,
                mrpMinor = 6500L,
                createdAt = 1000L,
                updatedAt = 1000L
            )
        )
        encryptedDb1.close()

        val pass2 = passphraseProvider.getOrCreatePassphrase()
        val encryptedDb2 = Room.databaseBuilder(context, SupperPosDatabase::class.java, dbFileName)
            .openHelperFactory(SupportOpenHelperFactory(pass2))
            .build()

        val loaded = encryptedDb2.productDao().getProduct("enc-prod-1")
        assertNotNull(loaded)
        assertEquals("Encrypted Tea", loaded?.product?.nameEn)
        encryptedDb2.close()
        context.deleteDatabase(dbFileName)
    }
}
