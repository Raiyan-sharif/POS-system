package com.supperpos.core.data.repository

import com.supperpos.core.model.AuditLog
import com.supperpos.core.model.Branch
import com.supperpos.core.model.Brand
import com.supperpos.core.model.Business
import com.supperpos.core.model.BusinessType
import com.supperpos.core.model.Category
import com.supperpos.core.model.Device
import com.supperpos.core.model.OutboxItem
import com.supperpos.core.model.Product
import com.supperpos.core.model.ProductBarcode
import com.supperpos.core.model.ProductVariant
import com.supperpos.core.model.Role
import com.supperpos.core.model.StaffUser
import com.supperpos.core.model.StoreSetting
import com.supperpos.core.model.TaxRate
import com.supperpos.core.model.UnitOfMeasure
import kotlinx.coroutines.flow.Flow

interface BusinessRepository {
    fun observePrimaryBusiness(): Flow<Business?>
    fun observeBranches(businessId: String): Flow<List<Branch>>
    suspend fun getBranch(branchId: String): Branch?
    suspend fun saveBusiness(business: Business, deviceId: String, userId: String)
    suspend fun saveBranch(branch: Branch, deviceId: String, userId: String)
    suspend fun saveDevice(device: Device, userId: String)
}

interface StaffRepository {
    fun observeRoles(businessId: String): Flow<List<Role>>
    fun observeUsers(branchId: String): Flow<List<StaffUser>>
    suspend fun getRole(roleId: String): Role?
    suspend fun getUser(userId: String): StaffUser?
    suspend fun getActiveUsers(branchId: String): List<StaffUser>
    suspend fun saveRole(role: Role, branchId: String, deviceId: String, userId: String)
    suspend fun saveUser(staffUser: StaffUser, deviceId: String, actorUserId: String)
}

interface CatalogRepository {
    fun observeCategories(branchId: String): Flow<List<Category>>
    fun observeBrands(branchId: String): Flow<List<Brand>>
    fun observeUnits(branchId: String): Flow<List<UnitOfMeasure>>
    fun observeTaxRates(branchId: String): Flow<List<TaxRate>>
    fun observeProducts(branchId: String): Flow<List<Product>>
    fun observeVariants(productId: String): Flow<List<ProductVariant>>
    suspend fun searchProducts(branchId: String, query: String, limit: Int = 100): List<Product>
    suspend fun findProductByBarcode(branchId: String, barcode: String): Product?
    suspend fun getProduct(productId: String): Product?
    suspend fun getBarcodesForProduct(productId: String): List<ProductBarcode>
    suspend fun saveCategory(category: Category, deviceId: String, userId: String)
    suspend fun softDeleteCategory(categoryId: String, branchId: String, deviceId: String, userId: String)
    suspend fun saveBrand(brand: Brand, branchId: String, deviceId: String, userId: String)
    suspend fun saveUnit(unit: UnitOfMeasure, branchId: String, deviceId: String, userId: String)
    suspend fun saveTaxRate(taxRate: TaxRate, branchId: String, deviceId: String, userId: String)
    suspend fun saveProduct(
        product: Product,
        additionalBarcodes: List<ProductBarcode> = emptyList(),
        initialStock: Double? = null,
        deviceId: String,
        userId: String,
        replaceAdditionalBarcodes: Boolean = false
    )
    suspend fun saveVariant(variant: ProductVariant, initialStock: Double? = null, deviceId: String, userId: String)
    suspend fun softDeleteVariant(variantId: String, branchId: String, deviceId: String, userId: String)
    suspend fun softDeleteProduct(productId: String, branchId: String, deviceId: String, userId: String)
}

interface SettingRepository {
    fun observeSettings(branchId: String): Flow<List<StoreSetting>>
    suspend fun getSetting(branchId: String, key: String): StoreSetting?
    suspend fun saveSetting(setting: StoreSetting, deviceId: String, userId: String)
}

interface OutboxRepository {
    fun observePendingCount(): Flow<Int>
    suspend fun getPendingBatch(limit: Int = 100): List<OutboxItem>
}

interface AuditLogRepository {
    fun observeByBranch(branchId: String, limit: Int = 200): Flow<List<AuditLog>>
    suspend fun record(log: AuditLog)
}

interface SampleDataSeeder {
    suspend fun seedForBusinessType(
        businessId: String,
        branchId: String,
        businessType: BusinessType,
        deviceId: String,
        userId: String
    )
}
