package com.supperpos.core.data.di

import com.supperpos.core.common.SystemTimeProvider
import com.supperpos.core.common.TimeProvider
import com.supperpos.core.data.RoomTransactionRunner
import com.supperpos.core.data.TransactionRunner
import com.supperpos.core.data.repository.AuditLogRepository
import com.supperpos.core.data.repository.BusinessRepository
import com.supperpos.core.data.repository.CatalogRepository
import com.supperpos.core.data.repository.OfflineFirstAuditLogRepository
import com.supperpos.core.data.repository.OfflineFirstBusinessRepository
import com.supperpos.core.data.repository.OfflineFirstCatalogRepository
import com.supperpos.core.data.repository.OfflineFirstOutboxRepository
import com.supperpos.core.data.repository.OfflineFirstSettingRepository
import com.supperpos.core.data.repository.OfflineFirstStaffRepository
import com.supperpos.core.data.repository.OutboxRepository
import com.supperpos.core.data.repository.SampleDataSeeder
import com.supperpos.core.data.repository.SettingRepository
import com.supperpos.core.data.repository.StaffRepository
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
}

@Module
@InstallIn(SingletonComponent::class)
object DataProvidersModule {

    @Provides
    @Singleton
    fun provideTimeProvider(): TimeProvider = SystemTimeProvider()
}
