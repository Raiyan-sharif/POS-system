package com.supperpos.core.database.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.supperpos.core.database.entity.BrandEntity
import com.supperpos.core.database.entity.CategoryEntity
import com.supperpos.core.database.entity.SettingEntity
import com.supperpos.core.database.entity.TaxRateEntity
import com.supperpos.core.database.entity.UnitEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface CatalogMetadataDao {
    @Upsert
    suspend fun upsertCategory(category: CategoryEntity)

    @Upsert
    suspend fun upsertCategories(categories: List<CategoryEntity>)

    @Query(
        "SELECT * FROM categories WHERE branchId = :branchId AND isDeleted = 0 " +
            "ORDER BY sortOrder ASC, nameEn ASC"
    )
    fun observeCategories(branchId: String): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM categories WHERE id = :id AND isDeleted = 0")
    suspend fun getCategory(id: String): CategoryEntity?

    @Upsert
    suspend fun upsertBrand(brand: BrandEntity)

    @Query("SELECT * FROM brands WHERE branchId = :branchId AND isDeleted = 0 ORDER BY name ASC")
    fun observeBrands(branchId: String): Flow<List<BrandEntity>>

    @Query("SELECT * FROM brands WHERE id = :id AND isDeleted = 0")
    suspend fun getBrand(id: String): BrandEntity?

    @Upsert
    suspend fun upsertUnit(unit: UnitEntity)

    @Upsert
    suspend fun upsertUnits(units: List<UnitEntity>)

    @Query("SELECT * FROM units WHERE branchId = :branchId AND isDeleted = 0 ORDER BY name ASC")
    fun observeUnits(branchId: String): Flow<List<UnitEntity>>

    @Query("SELECT * FROM units WHERE id = :id AND isDeleted = 0")
    suspend fun getUnit(id: String): UnitEntity?

    @Upsert
    suspend fun upsertTaxRate(taxRate: TaxRateEntity)

    @Upsert
    suspend fun upsertTaxRates(taxRates: List<TaxRateEntity>)

    @Query("SELECT * FROM tax_rates WHERE branchId = :branchId AND isDeleted = 0 ORDER BY name ASC")
    fun observeTaxRates(branchId: String): Flow<List<TaxRateEntity>>

    @Query("SELECT * FROM tax_rates WHERE id = :id AND isDeleted = 0")
    suspend fun getTaxRate(id: String): TaxRateEntity?

    @Upsert
    suspend fun upsertSetting(setting: SettingEntity)

    @Query("SELECT * FROM settings WHERE branchId = :branchId AND isDeleted = 0")
    fun observeSettings(branchId: String): Flow<List<SettingEntity>>

    @Query("SELECT * FROM settings WHERE branchId = :branchId AND `key` = :key AND isDeleted = 0 LIMIT 1")
    suspend fun getSetting(branchId: String, key: String): SettingEntity?
}
