package com.supperpos.core.data.di

import com.supperpos.core.common.SystemTimeProvider
import com.supperpos.core.common.TimeProvider
import com.supperpos.core.data.RoomTransactionRunner
import com.supperpos.core.data.TransactionRunner
import com.supperpos.core.data.reports.OfflineFirstReportsRepository
import com.supperpos.core.data.reports.ReportsRepository
import com.supperpos.core.data.repository.AuditLogRepository
import com.supperpos.core.data.repository.BusinessRepository
import com.supperpos.core.data.repository.CatalogRepository
import com.supperpos.core.data.repository.CustomerRepository
import com.supperpos.core.data.repository.ExpenseRepository
import com.supperpos.core.data.repository.InventoryRepository
import com.supperpos.core.data.repository.OfflineFirstAuditLogRepository
import com.supperpos.core.data.repository.OfflineFirstBusinessRepository
import com.supperpos.core.data.repository.OfflineFirstCatalogRepository
import com.supperpos.core.data.repository.OfflineFirstCustomerRepository
import com.supperpos.core.data.repository.OfflineFirstExpenseRepository
import com.supperpos.core.data.repository.OfflineFirstInventoryRepository
import com.supperpos.core.data.repository.OfflineFirstOutboxRepository
import com.supperpos.core.data.repository.OfflineFirstPrinterRepository
import com.supperpos.core.data.repository.OfflineFirstPromotionRepository
import com.supperpos.core.data.repository.OfflineFirstPurchaseRepository
import com.supperpos.core.data.repository.OfflineFirstSalesRepository
import com.supperpos.core.data.repository.OfflineFirstSettingRepository
import com.supperpos.core.data.repository.OfflineFirstShiftRepository
import com.supperpos.core.data.repository.OfflineFirstStaffRepository
import com.supperpos.core.data.repository.OutboxRepository
import com.supperpos.core.data.repository.PrinterRepository
import com.supperpos.core.data.repository.PromotionRepository
import com.supperpos.core.data.repository.PurchaseRepository
import com.supperpos.core.data.repository.SalesRepository
import com.supperpos.core.data.repository.SampleDataSeeder
import com.supperpos.core.data.repository.SettingRepository
import com.supperpos.core.data.repository.ShiftRepository
import com.supperpos.core.data.repository.StaffRepository
import com.supperpos.core.data.restaurant.OfflineFirstRestaurantRepository
import com.supperpos.core.data.restaurant.RestaurantRepository
import com.supperpos.core.data.seed.SampleDataSeederImpl
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class DataBindingsModule {

    @Binds
    @Singleton
    abstract fun bindTransactionRunner(impl: RoomTransactionRunner): TransactionRunner

    @Binds
    @Singleton
    abstract fun bindBusinessRepository(impl: OfflineFirstBusinessRepository): BusinessRepository

    @Binds
    @Singleton
    abstract fun bindStaffRepository(impl: OfflineFirstStaffRepository): StaffRepository

    @Binds
    @Singleton
    abstract fun bindCatalogRepository(impl: OfflineFirstCatalogRepository): CatalogRepository

    @Binds
    @Singleton
    abstract fun bindSettingRepository(impl: OfflineFirstSettingRepository): SettingRepository

    @Binds
    @Singleton
    abstract fun bindOutboxRepository(impl: OfflineFirstOutboxRepository): OutboxRepository

    @Binds
    @Singleton
    abstract fun bindAuditLogRepository(impl: OfflineFirstAuditLogRepository): AuditLogRepository

    @Binds
    @Singleton
    abstract fun bindSampleDataSeeder(impl: SampleDataSeederImpl): SampleDataSeeder

    @Binds
    @Singleton
    abstract fun bindCustomerRepository(impl: OfflineFirstCustomerRepository): CustomerRepository

    @Binds
    @Singleton
    abstract fun bindShiftRepository(impl: OfflineFirstShiftRepository): ShiftRepository

    @Binds
    @Singleton
    abstract fun bindSalesRepository(impl: OfflineFirstSalesRepository): SalesRepository

    @Binds
    @Singleton
    abstract fun bindPrinterRepository(impl: OfflineFirstPrinterRepository): PrinterRepository

    @Binds
    @Singleton
    abstract fun bindInventoryRepository(impl: OfflineFirstInventoryRepository): InventoryRepository

    @Binds
    @Singleton
    abstract fun bindPurchaseRepository(impl: OfflineFirstPurchaseRepository): PurchaseRepository

    @Binds
    @Singleton
    abstract fun bindExpenseRepository(impl: OfflineFirstExpenseRepository): ExpenseRepository

    @Binds
    @Singleton
    abstract fun bindReportsRepository(impl: OfflineFirstReportsRepository): ReportsRepository

    @Binds
    @Singleton
    abstract fun bindRestaurantRepository(impl: OfflineFirstRestaurantRepository): RestaurantRepository

    @Binds
    @Singleton
    abstract fun bindPromotionRepository(impl: OfflineFirstPromotionRepository): PromotionRepository
}

@Module
@InstallIn(SingletonComponent::class)
object DataProvidersModule {

    @Provides
    @Singleton
    fun provideTimeProvider(): TimeProvider = SystemTimeProvider()
}
