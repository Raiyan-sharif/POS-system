package com.supperpos.core.network

import com.supperpos.core.common.AppResult
import com.supperpos.core.common.TimeProvider
import com.supperpos.core.common.UuidV7
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.serialization.Serializable

@Serializable
data class SyncMutationDto(
    val outboxId: String,
    val entityType: String,
    val entityId: String,
    val operation: String,
    val payloadJson: String,
    val clientUpdatedAt: Long,
    val version: Long = 1L
)

@Serializable
data class RemoteSyncDocument(
    val entityType: String,
    val entityId: String,
    val branchId: String,
    val payloadJson: String,
    val isDeleted: Boolean = false,
    val serverUpdatedAt: Long,
    val clientUpdatedAt: Long,
    val version: Long = 1L
)

@Serializable
data class PushResultItem(
    val outboxId: String,
    val entityId: String,
    val success: Boolean,
    val serverUpdatedAt: Long,
    val conflictDetected: Boolean = false,
    val serverDocument: RemoteSyncDocument? = null,
    val errorMessage: String? = null
)

@Serializable
data class PullPageResult(
    val documents: List<RemoteSyncDocument>,
    val nextCursor: Long,
    val hasMore: Boolean,
    val serverTimeMillis: Long
)

@Serializable
data class CloudBackupMeta(val backupId: String, val branchId: String, val createdAt: Long, val sizeBytes: Long)

@Serializable
data class RemoteBranchSummaryDto(
    val branchId: String,
    val dayKey: String,
    val totalSalesMinor: Long,
    val totalPaidMinor: Long,
    val totalDueMinor: Long,
    val billCount: Int,
    val updatedAt: Long
)

interface SyncRemoteDataSource {
    suspend fun pushBatch(
        businessId: String,
        branchId: String,
        deviceId: String,
        mutations: List<SyncMutationDto>
    ): AppResult<List<PushResultItem>>

    suspend fun pullCollection(
        businessId: String,
        collection: String,
        afterServerUpdatedAt: Long,
        pageSize: Int = 100
    ): AppResult<PullPageResult>

    suspend fun fetchServerTimeMillis(): AppResult<Long>

    suspend fun uploadBackupSnapshot(
        businessId: String,
        branchId: String,
        backupJson: String
    ): AppResult<CloudBackupMeta>

    suspend fun listCloudBackups(businessId: String): AppResult<List<CloudBackupMeta>>

    suspend fun downloadCloudBackup(businessId: String, backupId: String): AppResult<String>

    suspend fun fetchBranchDailySummaries(businessId: String, dayKey: String): AppResult<List<RemoteBranchSummaryDto>> =
        AppResult.Success(emptyList())
}

/**
 * Default local-safe cloud sync data source used when Firebase `google-services.json`
 * is not bundled; swap in Firestore/REST implementation via [NetworkModule] when deploying.
 */
@Singleton
class OfflineCapableSyncRemoteDataSource @Inject constructor(private val timeProvider: TimeProvider) :
    SyncRemoteDataSource {

    private val backups = linkedMapOf<String, Pair<CloudBackupMeta, String>>()

    override suspend fun pushBatch(
        businessId: String,
        branchId: String,
        deviceId: String,
        mutations: List<SyncMutationDto>
    ): AppResult<List<PushResultItem>> {
        val now = timeProvider.nowMillis()
        return AppResult.Success(
            mutations.mapIndexed { idx, mutation ->
                PushResultItem(
                    outboxId = mutation.outboxId,
                    entityId = mutation.entityId,
                    success = true,
                    serverUpdatedAt = now + idx
                )
            }
        )
    }

    override suspend fun pullCollection(
        businessId: String,
        collection: String,
        afterServerUpdatedAt: Long,
        pageSize: Int
    ): AppResult<PullPageResult> = AppResult.Success(
        PullPageResult(
            documents = emptyList(),
            nextCursor = afterServerUpdatedAt,
            hasMore = false,
            serverTimeMillis = timeProvider.nowMillis()
        )
    )

    override suspend fun fetchServerTimeMillis(): AppResult<Long> = AppResult.Success(timeProvider.nowMillis())

    override suspend fun uploadBackupSnapshot(
        businessId: String,
        branchId: String,
        backupJson: String
    ): AppResult<CloudBackupMeta> {
        val now = timeProvider.nowMillis()
        val meta = CloudBackupMeta(
            backupId = UuidV7.generate(now),
            branchId = branchId,
            createdAt = now,
            sizeBytes = backupJson.toByteArray().size.toLong()
        )
        synchronized(backups) {
            backups["$businessId:${meta.backupId}"] = meta to backupJson
        }
        return AppResult.Success(meta)
    }

    override suspend fun listCloudBackups(businessId: String): AppResult<List<CloudBackupMeta>> = AppResult.Success(
        synchronized(backups) {
            backups.entries
                .filter { it.key.startsWith("$businessId:") }
                .map { it.value.first }
                .sortedByDescending { it.createdAt }
        }
    )

    override suspend fun downloadCloudBackup(businessId: String, backupId: String): AppResult<String> {
        val payload = synchronized(backups) { backups["$businessId:$backupId"]?.second }
        return if (payload != null) {
            AppResult.Success(payload)
        } else {
            AppResult.Error("Cloud backup not found")
        }
    }
}
