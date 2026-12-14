package com.supperpos.core.sync

import com.supperpos.core.common.AppResult
import com.supperpos.core.common.TimeProvider
import com.supperpos.core.data.TransactionRunner
import com.supperpos.core.database.dao.CatalogMetadataDao
import com.supperpos.core.database.dao.CustomerDao
import com.supperpos.core.database.dao.ExpenseDao
import com.supperpos.core.database.dao.ProductDao
import com.supperpos.core.database.dao.PurchaseAndSupplierDao
import com.supperpos.core.database.entity.CategoryEntity
import com.supperpos.core.database.entity.CustomerEntity
import com.supperpos.core.database.entity.ExpenseEntity
import com.supperpos.core.database.entity.ProductEntity
import com.supperpos.core.database.entity.SettingEntity
import com.supperpos.core.database.entity.SupplierEntity
import com.supperpos.core.datastore.AppPreferencesDataSource
import com.supperpos.core.model.PaymentMethod
import com.supperpos.core.network.CloudBackupMeta
import com.supperpos.core.network.SyncRemoteDataSource
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.first
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class BackupCategoryRecord(val id: String, val name: String, val createdAt: Long, val updatedAt: Long)

@Serializable
data class BackupProductRecord(
    val id: String,
    val nameEn: String,
    val nameBn: String,
    val sku: String,
    val primaryBarcode: String,
    val costPriceMinor: Long,
    val sellingPriceMinor: Long,
    val wholesalePriceMinor: Long,
    val mrpMinor: Long,
    val lowStockAlertLevel: Double,
    val createdAt: Long,
    val updatedAt: Long
)

@Serializable
data class BackupCustomerRecord(
    val id: String,
    val name: String,
    val phone: String,
    val address: String,
    val creditLimitMinor: Long,
    val openingDueMinor: Long,
    val createdAt: Long,
    val updatedAt: Long
)

@Serializable
data class BackupSupplierRecord(
    val id: String,
    val name: String,
    val phone: String,
    val address: String,
    val openingBalanceMinor: Long,
    val createdAt: Long,
    val updatedAt: Long
)

@Serializable
data class BackupExpenseRecord(
    val id: String,
    val categoryId: String,
    val amountMinor: Long,
    val method: String,
    val note: String,
    val createdAt: Long,
    val updatedAt: Long
)

@Serializable
data class BackupSettingRecord(val key: String, val value: String, val updatedAt: Long)

@Serializable
data class SupperPosBackupSnapshot(
    val schemaVersion: Int = 2,
    val businessId: String,
    val branchId: String,
    val createdAtMillis: Long,
    val categories: List<BackupCategoryRecord> = emptyList(),
    val products: List<BackupProductRecord> = emptyList(),
    val customers: List<BackupCustomerRecord> = emptyList(),
    val suppliers: List<BackupSupplierRecord> = emptyList(),
    val expenses: List<BackupExpenseRecord> = emptyList(),
    val settings: List<BackupSettingRecord> = emptyList()
)

data class LocalBackupInfo(val fileName: String, val file: File, val createdAtMillis: Long, val sizeBytes: Long)

interface BackupStorageProvider {
    fun getBackupsDirectory(): File
}

@Singleton
class BackupDaoBundle @Inject constructor(
    val productDao: ProductDao,
    val catalogMetadataDao: CatalogMetadataDao,
    val customerDao: CustomerDao,
    val purchaseAndSupplierDao: PurchaseAndSupplierDao,
    val expenseDao: ExpenseDao
)

@Singleton
class LocalAndCloudBackupManager @Inject constructor(
    private val storageProvider: BackupStorageProvider,
    private val cipher: BackupCipher,
    private val daos: BackupDaoBundle,
    private val remoteDataSource: SyncRemoteDataSource,
    private val preferencesDataSource: AppPreferencesDataSource,
    private val transactionRunner: TransactionRunner,
    private val timeProvider: TimeProvider
) {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    suspend fun createLocalEncryptedBackup(maxKeep: Int = DEFAULT_MAX_LOCAL_BACKUPS): AppResult<LocalBackupInfo> {
        val prefs = preferencesDataSource.preferences.first()
        if (prefs.businessId.isBlank() || prefs.branchId.isBlank()) {
            return AppResult.Error("Complete onboarding before creating a backup")
        }
        val snapshot = exportSnapshot(prefs.businessId, prefs.branchId)
        val jsonBytes = json.encodeToString(snapshot).toByteArray(Charsets.UTF_8)
        val encrypted = cipher.encrypt(jsonBytes)
        val dir = storageProvider.getBackupsDirectory().apply { mkdirs() }
        val file = File(dir, "supperpos_backup_${snapshot.createdAtMillis}.enc")
        file.writeBytes(encrypted)
        pruneOldBackups(dir, maxKeep)
        return AppResult.Success(LocalBackupInfo(file.name, file, snapshot.createdAtMillis, file.length()))
    }

    fun listLocalBackups(): List<LocalBackupInfo> {
        val dir = storageProvider.getBackupsDirectory()
        if (!dir.exists()) return emptyList()
        return dir.listFiles { f -> f.isFile && f.name.endsWith(".enc") }
            .orEmpty()
            .sortedByDescending { it.lastModified() }
            .map { file -> LocalBackupInfo(file.name, file, file.lastModified(), file.length()) }
    }

    suspend fun restoreFromLocalFile(file: File): AppResult<Int> = runCatching {
        val decrypted = cipher.decrypt(file.readBytes()).toString(Charsets.UTF_8)
        val snapshot = json.decodeFromString<SupperPosBackupSnapshot>(decrypted)
        applySnapshot(snapshot)
    }.fold(
        onSuccess = { AppResult.Success(it) },
        onFailure = { AppResult.Error(it.message ?: "Backup restore failed") }
    )

    suspend fun uploadCloudBackup(): AppResult<CloudBackupMeta> {
        val prefs = preferencesDataSource.preferences.first()
        if (prefs.businessId.isBlank() || prefs.branchId.isBlank()) {
            return AppResult.Error("Complete onboarding before uploading cloud backup")
        }
        val snapshot = exportSnapshot(prefs.businessId, prefs.branchId)
        val payload = json.encodeToString(snapshot)
        return remoteDataSource.uploadBackupSnapshot(prefs.businessId, prefs.branchId, payload)
    }

    suspend fun listCloudBackups(): AppResult<List<CloudBackupMeta>> {
        val prefs = preferencesDataSource.preferences.first()
        return remoteDataSource.listCloudBackups(prefs.businessId)
    }

    suspend fun restoreCloudBackup(backupId: String): AppResult<Int> {
        val prefs = preferencesDataSource.preferences.first()
        return when (val res = remoteDataSource.downloadCloudBackup(prefs.businessId, backupId)) {
            is AppResult.Error -> res
            is AppResult.Success -> runCatching {
                val snapshot = json.decodeFromString<SupperPosBackupSnapshot>(res.data)
                applySnapshot(snapshot)
            }.fold(
                onSuccess = { AppResult.Success(it) },
                onFailure = { AppResult.Error(it.message ?: "Cloud restore failed") }
            )
        }
    }

    private suspend fun exportSnapshot(businessId: String, branchId: String): SupperPosBackupSnapshot {
        val now = timeProvider.nowMillis()
        val categories = daos.catalogMetadataDao.observeCategories(branchId).first().map {
            BackupCategoryRecord(it.id, it.nameEn, it.createdAt, it.updatedAt)
        }
        val products = daos.productDao.observeProducts(branchId).first().map { row ->
            val p = row.product
            BackupProductRecord(
                p.id,
                p.nameEn,
                p.nameBn,
                p.sku,
                p.primaryBarcode,
                p.costPriceMinor,
                p.sellingPriceMinor,
                p.wholesalePriceMinor,
                p.mrpMinor,
                p.lowStockAlertLevel,
                p.createdAt,
                p.updatedAt
            )
        }
        val customers = daos.customerDao.observeCustomersWithDue(branchId).first().map { row ->
            val c = row.customer
            BackupCustomerRecord(
                c.id,
                c.name,
                c.phone,
                c.address,
                c.creditLimitMinor,
                c.openingDueMinor,
                c.createdAt,
                c.updatedAt
            )
        }
        val suppliers = daos.purchaseAndSupplierDao.observeSuppliersWithBalance(branchId).first().map { row ->
            val s = row.supplier
            BackupSupplierRecord(s.id, s.name, s.phone, s.address, s.openingBalanceMinor, s.createdAt, s.updatedAt)
        }
        val expenses = daos.expenseDao.observeExpenses(branchId).first().map {
            BackupExpenseRecord(
                it.id,
                it.categoryId,
                it.amountMinor,
                it.method.name,
                it.note,
                it.createdAt,
                it.updatedAt
            )
        }
        val settings = daos.catalogMetadataDao.observeSettings(branchId).first().map {
            BackupSettingRecord(it.key, it.value, it.updatedAt)
        }
        return SupperPosBackupSnapshot(
            businessId = businessId,
            branchId = branchId,
            createdAtMillis = now,
            categories = categories,
            products = products,
            customers = customers,
            suppliers = suppliers,
            expenses = expenses,
            settings = settings
        )
    }

    private suspend fun applySnapshot(snapshot: SupperPosBackupSnapshot): Int = transactionRunner.runInTransaction {
        applyCatalogAndProducts(snapshot) + applyPartiesAndSettings(snapshot)
    }

    private suspend fun applyCatalogAndProducts(snapshot: SupperPosBackupSnapshot): Int {
        var count = 0
        snapshot.categories.forEach { c ->
            daos.catalogMetadataDao.upsertCategory(
                CategoryEntity(
                    id = c.id,
                    businessId = snapshot.businessId,
                    branchId = snapshot.branchId,
                    nameEn = c.name,
                    createdAt = c.createdAt,
                    updatedAt = c.updatedAt
                )
            )
            count++
        }
        snapshot.products.forEach { p ->
            daos.productDao.upsertProduct(
                ProductEntity(
                    id = p.id,
                    businessId = snapshot.businessId,
                    branchId = snapshot.branchId,
                    nameEn = p.nameEn,
                    nameBn = p.nameBn,
                    sku = p.sku,
                    primaryBarcode = p.primaryBarcode,
                    costPriceMinor = p.costPriceMinor,
                    sellingPriceMinor = p.sellingPriceMinor,
                    wholesalePriceMinor = p.wholesalePriceMinor,
                    mrpMinor = p.mrpMinor,
                    lowStockAlertLevel = p.lowStockAlertLevel,
                    createdAt = p.createdAt,
                    updatedAt = p.updatedAt
                )
            )
            count++
        }
        return count
    }

    private suspend fun applyPartiesAndSettings(snapshot: SupperPosBackupSnapshot): Int {
        var count = 0
        snapshot.customers.forEach { c ->
            daos.customerDao.upsertCustomer(
                CustomerEntity(
                    id = c.id,
                    businessId = snapshot.businessId,
                    branchId = snapshot.branchId,
                    name = c.name,
                    phone = c.phone,
                    address = c.address,
                    creditLimitMinor = c.creditLimitMinor,
                    openingDueMinor = c.openingDueMinor,
                    createdAt = c.createdAt,
                    updatedAt = c.updatedAt
                )
            )
            count++
        }
        snapshot.suppliers.forEach { s ->
            daos.purchaseAndSupplierDao.upsertSupplier(
                SupplierEntity(
                    id = s.id,
                    businessId = snapshot.businessId,
                    branchId = snapshot.branchId,
                    name = s.name,
                    phone = s.phone,
                    address = s.address,
                    openingBalanceMinor = s.openingBalanceMinor,
                    createdAt = s.createdAt,
                    updatedAt = s.updatedAt
                )
            )
            count++
        }
        snapshot.expenses.forEach { e ->
            val method = runCatching { PaymentMethod.valueOf(e.method) }.getOrDefault(PaymentMethod.CASH)
            daos.expenseDao.upsertExpense(
                ExpenseEntity(
                    id = e.id,
                    businessId = snapshot.businessId,
                    branchId = snapshot.branchId,
                    categoryId = e.categoryId,
                    amountMinor = e.amountMinor,
                    method = method,
                    note = e.note,
                    createdAt = e.createdAt,
                    updatedAt = e.updatedAt
                )
            )
            count++
        }
        snapshot.settings.forEach { st ->
            daos.catalogMetadataDao.upsertSetting(
                SettingEntity(
                    compositeKey = "${snapshot.branchId}_${st.key}",
                    key = st.key,
                    businessId = snapshot.businessId,
                    branchId = snapshot.branchId,
                    value = st.value,
                    createdAt = st.updatedAt,
                    updatedAt = st.updatedAt
                )
            )
            count++
        }
        return count
    }

    private fun pruneOldBackups(dir: File, maxKeep: Int) {
        val files = dir.listFiles { f -> f.isFile && f.name.endsWith(".enc") }
            .orEmpty()
            .sortedByDescending { it.lastModified() }
        files.drop(maxKeep.coerceAtLeast(1)).forEach { it.delete() }
    }

    companion object {
        const val DEFAULT_MAX_LOCAL_BACKUPS = 7
    }
}
