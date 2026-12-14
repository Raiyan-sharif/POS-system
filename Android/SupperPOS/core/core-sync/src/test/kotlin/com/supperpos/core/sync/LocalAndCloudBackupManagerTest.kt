package com.supperpos.core.sync

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.supperpos.core.common.AppResult
import com.supperpos.core.database.entity.CategoryEntity
import com.supperpos.core.database.entity.CustomerEntity
import com.supperpos.core.database.entity.ExpenseEntity
import com.supperpos.core.database.entity.ProductEntity
import com.supperpos.core.database.entity.SupplierEntity
import com.supperpos.core.datastore.AppPreferencesDataSource
import com.supperpos.core.model.PaymentMethod
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class LocalAndCloudBackupManagerTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun createLocalEncryptedBackupEncryptsRestoresAndPrunes() = runBlocking {
        val backupDir = tempFolder.newFolder("backups")
        val dsFile = File(tempFolder.newFolder("ds"), "backup.preferences_pb")
        val prefs = AppPreferencesDataSource(
            PreferenceDataStoreFactory.create(
                scope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
                produceFile = { dsFile }
            )
        )
        prefs.setSessionContext("biz-1", "br-1", "dev-1", "D01")
        prefs.setCurrentUser("user-1")

        val stockDao = FakeStockLedgerDao()
        val productDao = FakeProductDao(stockDao)
        val catalogDao = FakeCatalogMetadataDao()
        val customerDao = FakeCustomerDao()
        val supplierDao = FakePurchaseAndSupplierDao()
        val expenseDao = FakeExpenseDao()
        val cloud = FakeCloudSyncRemoteDataSource()
        val time = FakeTimeProvider(1_700_000_000_000L)

        catalogDao.upsertCategory(CategoryEntity("cat-1", "biz-1", "br-1", "Grocery", createdAt = 1L, updatedAt = 1L))
        productDao.upsertProduct(
            ProductEntity(
                id = "p-1", businessId = "biz-1", branchId = "br-1", nameEn = "Soybean Oil 1L",
                sku = "OIL-1L", costPriceMinor = 15000L, sellingPriceMinor = 17500L,
                wholesalePriceMinor = 17000L, mrpMinor = 17500L, createdAt = 1L, updatedAt = 1L
            )
        )
        customerDao.upsertCustomer(
            CustomerEntity("c-1", "biz-1", "br-1", "Rahim", "01711000001", createdAt = 1L, updatedAt = 1L)
        )
        supplierDao.upsertSupplier(
            SupplierEntity("sup-1", "biz-1", "br-1", "Anek Supplier", "01800000000", createdAt = 1L, updatedAt = 1L)
        )
        expenseDao.upsertExpense(
            ExpenseEntity("exp-1", "biz-1", "br-1", "cat-1", 1500L, PaymentMethod.CASH, "", "Note", 1L, 1L, 1L)
        )

        val manager = LocalAndCloudBackupManager(
            storageProvider = TempBackupStorageProvider(backupDir),
            cipher = InMemoryTestBackupCipher(),
            daos = BackupDaoBundle(productDao, catalogDao, customerDao, supplierDao, expenseDao),
            remoteDataSource = cloud,
            preferencesDataSource = prefs,
            transactionRunner = ImmediateTransactionRunner(),
            timeProvider = time
        )

        repeat(9) { idx ->
            time.currentMillis += 1_000L
            val created = manager.createLocalEncryptedBackup(maxKeep = 7)
            assertTrue(created is AppResult.Success)
            (created as AppResult.Success).data.file.setLastModified(time.currentMillis + idx)
        }

        val backups = manager.listLocalBackups()
        assertEquals(7, backups.size)

        val rawCipherText = backups.first().file.readBytes().toString(Charsets.UTF_8)
        assertFalse(rawCipherText.contains("Soybean Oil 1L"))

        productDao.clearAll()
        assertEquals(0, productDao.observeProducts("br-1").first().size)

        val restored = manager.restoreFromLocalFile(backups.first().file)
        assertTrue(restored is AppResult.Success)
        assertEquals("Soybean Oil 1L", productDao.getProduct("p-1")?.product?.nameEn)
    }

    @Test
    fun cloudBackupAndRestoreOperations() = runBlocking {
        val backupDir = tempFolder.newFolder("backups_cloud")
        val dsFile = File(tempFolder.newFolder("ds_cloud"), "backup.preferences_pb")
        val prefs = AppPreferencesDataSource(
            PreferenceDataStoreFactory.create(
                scope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
                produceFile = { dsFile }
            )
        )
        prefs.setSessionContext("biz-1", "br-1", "dev-1", "D01")

        val stockDao = FakeStockLedgerDao()
        val productDao = FakeProductDao(stockDao)
        val catalogDao = FakeCatalogMetadataDao()
        val customerDao = FakeCustomerDao()
        val supplierDao = FakePurchaseAndSupplierDao()
        val expenseDao = FakeExpenseDao()
        val cloud = FakeCloudSyncRemoteDataSource()
        val time = FakeTimeProvider(1_700_000_000_000L)

        val manager = LocalAndCloudBackupManager(
            storageProvider = TempBackupStorageProvider(backupDir),
            cipher = InMemoryTestBackupCipher(),
            daos = BackupDaoBundle(productDao, catalogDao, customerDao, supplierDao, expenseDao),
            remoteDataSource = cloud,
            preferencesDataSource = prefs,
            transactionRunner = ImmediateTransactionRunner(),
            timeProvider = time
        )

        val uploaded = manager.uploadCloudBackup() as AppResult.Success
        val cloudRestored = manager.restoreCloudBackup(uploaded.data.backupId)
        assertTrue(cloudRestored is AppResult.Success)

        val cloudList = manager.listCloudBackups()
        assertTrue(cloudList is AppResult.Success)

        val badFile = File(backupDir, "bad.enc").apply { writeText("CORRUPTED") }
        assertTrue(manager.restoreFromLocalFile(badFile) is AppResult.Error)
        assertTrue(manager.restoreCloudBackup("non-existent-id") is AppResult.Error)
    }

    @Test
    fun unonboardedUserFailsBackupGracefully() = runBlocking {
        val backupDir = tempFolder.newFolder("backups2")
        val dsFile = File(tempFolder.newFolder("ds2"), "backup2.preferences_pb")
        val prefs = AppPreferencesDataSource(
            PreferenceDataStoreFactory.create(
                scope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
                produceFile = { dsFile }
            )
        )

        val stockDao = FakeStockLedgerDao()
        val productDao = FakeProductDao(stockDao)
        val catalogDao = FakeCatalogMetadataDao()
        val customerDao = FakeCustomerDao()
        val supplierDao = FakePurchaseAndSupplierDao()
        val expenseDao = FakeExpenseDao()
        val cloud = FakeCloudSyncRemoteDataSource()
        val time = FakeTimeProvider(1_700_000_000_000L)

        val manager = LocalAndCloudBackupManager(
            storageProvider = TempBackupStorageProvider(backupDir),
            cipher = InMemoryTestBackupCipher(),
            daos = BackupDaoBundle(productDao, catalogDao, customerDao, supplierDao, expenseDao),
            remoteDataSource = cloud,
            preferencesDataSource = prefs,
            transactionRunner = ImmediateTransactionRunner(),
            timeProvider = time
        )

        assertTrue(manager.createLocalEncryptedBackup() is AppResult.Error)
        assertTrue(manager.uploadCloudBackup() is AppResult.Error)
    }
}
