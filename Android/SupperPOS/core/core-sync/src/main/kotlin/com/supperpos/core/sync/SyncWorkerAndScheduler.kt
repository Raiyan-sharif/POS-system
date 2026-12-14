package com.supperpos.core.sync

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.supperpos.core.common.AppResult
import com.supperpos.core.datastore.AppPreferencesDataSource
import dagger.Binds
import dagger.Module
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.io.File
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

@EntryPoint
@InstallIn(SingletonComponent::class)
interface SyncWorkerEntryPoint {
    fun syncEngine(): SyncEngine
    fun backupManager(): LocalAndCloudBackupManager
}

class SyncWorker(appContext: Context, workerParams: WorkerParameters) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val entryPoint = EntryPointAccessors.fromApplication(applicationContext, SyncWorkerEntryPoint::class.java)
        return when (entryPoint.syncEngine().syncNow()) {
            is AppResult.Success -> Result.success()
            is AppResult.Error -> if (runAttemptCount < MAX_SYNC_ATTEMPTS) Result.retry() else Result.failure()
        }
    }

    companion object {
        private const val MAX_SYNC_ATTEMPTS = 5
    }
}

class DailyBackupWorker(appContext: Context, workerParams: WorkerParameters) :
    CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val entryPoint = EntryPointAccessors.fromApplication(applicationContext, SyncWorkerEntryPoint::class.java)
        return when (entryPoint.backupManager().createLocalEncryptedBackup()) {
            is AppResult.Success -> Result.success()
            is AppResult.Error -> Result.success() // Onboarding incomplete; try next day
        }
    }
}

@Singleton
class SyncScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
    private val preferencesDataSource: AppPreferencesDataSource,
    private val networkMonitor: NetworkStateProvider
) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    fun startAutomaticTriggers() {
        networkMonitor.addOnRegainedListener {
            scope.launch { enqueueImmediateSync() }
        }
        scope.launch {
            val prefs = preferencesDataSource.preferences.first()
            schedulePeriodicSync(prefs.wifiOnlySync)
            scheduleDailyBackup()
            enqueueImmediateSync()
        }
    }

    suspend fun enqueueImmediateSync() {
        val wifiOnly = preferencesDataSource.preferences.first().wifiOnlySync
        val req = OneTimeWorkRequestBuilder<SyncWorker>()
            .setConstraints(buildNetworkConstraints(wifiOnly))
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.SECONDS)
            .build()
        WorkManager.getInstance(context)
            .enqueueUniqueWork(UNIQUE_IMMEDIATE_SYNC, ExistingWorkPolicy.KEEP, req)
    }

    fun enqueueDebouncedPostSaleSync() {
        scope.launch {
            val wifiOnly = preferencesDataSource.preferences.first().wifiOnlySync
            val req = OneTimeWorkRequestBuilder<SyncWorker>()
                .setInitialDelay(10, TimeUnit.SECONDS)
                .setConstraints(buildNetworkConstraints(wifiOnly))
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.SECONDS)
                .build()
            WorkManager.getInstance(context)
                .enqueueUniqueWork(UNIQUE_POST_SALE_SYNC, ExistingWorkPolicy.REPLACE, req)
        }
    }

    fun schedulePeriodicSync(wifiOnly: Boolean) {
        val req = PeriodicWorkRequestBuilder<SyncWorker>(15, TimeUnit.MINUTES)
            .setConstraints(buildNetworkConstraints(wifiOnly))
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .build()
        WorkManager.getInstance(context)
            .enqueueUniquePeriodicWork(UNIQUE_PERIODIC_SYNC, ExistingPeriodicWorkPolicy.UPDATE, req)
    }

    fun scheduleDailyBackup() {
        val req = PeriodicWorkRequestBuilder<DailyBackupWorker>(24, TimeUnit.HOURS).build()
        WorkManager.getInstance(context)
            .enqueueUniquePeriodicWork(UNIQUE_DAILY_BACKUP, ExistingPeriodicWorkPolicy.KEEP, req)
    }

    private fun buildNetworkConstraints(wifiOnly: Boolean): Constraints = Constraints.Builder()
        .setRequiredNetworkType(if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
        .build()

    companion object {
        const val UNIQUE_IMMEDIATE_SYNC = "supperpos_immediate_sync"
        const val UNIQUE_POST_SALE_SYNC = "supperpos_post_sale_sync"
        const val UNIQUE_PERIODIC_SYNC = "supperpos_periodic_sync"
        const val UNIQUE_DAILY_BACKUP = "supperpos_daily_backup"
    }
}

class AndroidBackupStorageProvider @Inject constructor(@ApplicationContext private val context: Context) :
    BackupStorageProvider {
    override fun getBackupsDirectory(): File = File(context.filesDir, "backups")
}

@Module
@InstallIn(SingletonComponent::class)
abstract class SyncBindingsModule {

    @Binds
    @Singleton
    abstract fun bindNetworkStateProvider(impl: AndroidNetworkMonitor): NetworkStateProvider

    @Binds
    @Singleton
    abstract fun bindBackupStorageProvider(impl: AndroidBackupStorageProvider): BackupStorageProvider

    @Binds
    @Singleton
    abstract fun bindBackupCipher(impl: AndroidKeystoreBackupCipher): BackupCipher
}
