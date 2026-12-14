package com.supperpos.core.network.di

import com.supperpos.core.network.AuthRemoteDataSource
import com.supperpos.core.network.OfflineCapableAuthRemoteDataSource
import com.supperpos.core.network.OfflineCapableSyncRemoteDataSource
import com.supperpos.core.network.SyncRemoteDataSource
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class NetworkModule {

    @Binds
    @Singleton
    abstract fun bindAuthRemoteDataSource(impl: OfflineCapableAuthRemoteDataSource): AuthRemoteDataSource

    @Binds
    @Singleton
    abstract fun bindSyncRemoteDataSource(impl: OfflineCapableSyncRemoteDataSource): SyncRemoteDataSource
}
