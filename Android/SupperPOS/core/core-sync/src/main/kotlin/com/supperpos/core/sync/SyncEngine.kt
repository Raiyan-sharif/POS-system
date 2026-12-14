package com.supperpos.core.sync

import com.supperpos.core.common.AppResult
import com.supperpos.core.common.TimeProvider
import com.supperpos.core.common.UuidV7
import com.supperpos.core.data.TransactionRunner
import com.supperpos.core.database.dao.OutboxDao
import com.supperpos.core.database.dao.SyncConflictDao
import com.supperpos.core.database.entity.SyncConflictEntity
import com.supperpos.core.database.entity.SyncCursorEntity
import com.supperpos.core.datastore.AppPreferencesDataSource
import com.supperpos.core.model.SyncConflictRecord
import com.supperpos.core.model.SyncConnectionState
import com.supperpos.core.network.RemoteSyncDocument
import com.supperpos.core.network.SyncMutationDto
import com.supperpos.core.network.SyncRemoteDataSource
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.SerializationException

@Singleton
class SyncEngine @Inject constructor(
    private val outboxDao: OutboxDao,
    private val syncConflictDao: SyncConflictDao,
    private val pullApplier: SyncPullApplier,
    private val remoteDataSource: SyncRemoteDataSource,
    private val preferencesDataSource: AppPreferencesDataSource,
    private val networkMonitor: NetworkStateProvider,
    private val transactionRunner: TransactionRunner,
    private val timeProvider: TimeProvider
) {

    private val syncMutex = Mutex()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val isSyncingFlow = MutableStateFlow(false)
    private val lastErrorFlow = MutableStateFlow<String?>(null)
    private val firstSyncProgressFlow = MutableStateFlow<FirstSyncProgress?>(null)
    private val _state = MutableStateFlow(SyncStatusSnapshot())
    val state: StateFlow<SyncStatusSnapshot> = _state.asStateFlow()

    init {
        scope.launch { observeStateStreams() }
    }

    private suspend fun observeStateStreams() {
        combine(
            networkMonitor.isOnline,
            networkMonitor.isUnmetered,
            outboxDao.observePendingCount(),
            syncConflictDao.observeUnresolved(),
            preferencesDataSource.preferences
        ) { online, unmetered, pending, conflicts, prefs ->
            SnapshotInputs(
                online,
                unmetered,
                pending,
                conflicts.map {
                    it.toDomain()
                },
                prefs.lastSyncAtMillis,
                prefs.serverClockOffsetMillis
            )
        }.combine(
            combine(isSyncingFlow, lastErrorFlow, firstSyncProgressFlow) { s, e, p -> Triple(s, e, p) }
        ) { inputs, run ->
            val conn = when {
                run.first -> SyncConnectionState.SYNCING
                !inputs.online -> SyncConnectionState.OFFLINE
                !run.second.isNullOrBlank() -> SyncConnectionState.ERROR
                else -> SyncConnectionState.ONLINE
            }
            SyncStatusSnapshot(
                connectionState = conn,
                isNetworkConnected = inputs.online,
                isUnmeteredNetwork = inputs.unmetered,
                pendingCount = inputs.pending,
                unresolvedConflicts = inputs.conflicts,
                lastSyncAtMillis = inputs.lastSyncAt,
                serverClockOffsetMillis = inputs.clockOffset,
                lastError = run.second,
                firstSyncProgress = run.third
            )
        }.collect { snap ->
            _state.value = snap
        }
    }

    suspend fun syncNow(): AppResult<SyncRunReport> = syncMutex.withLock {
        val prefs = preferencesDataSource.preferences.first()
        if (prefs.businessId.isBlank()) {
            return@withLock AppResult.Success(SyncRunReport(0, 0, 0, 0, timeProvider.nowMillis()))
        }
        val blockedReason = checkConnectivityBlocked(prefs.wifiOnlySync)
        if (blockedReason != null) {
            return@withLock AppResult.Error(blockedReason)
        }

        isSyncingFlow.value = true
        lastErrorFlow.value = null
        return@withLock try {
            val clockOffset = refreshClockOffset(prefs.serverClockOffsetMillis)
            val pushOutcome = pushOutboxBatches(prefs.businessId, prefs.branchId, prefs.deviceId, clockOffset)
            val pullOutcome = pullCollections(prefs.businessId, prefs.branchId, clockOffset)
            val now = timeProvider.nowMillis()
            preferencesDataSource.setSyncMetadata(lastSyncAtMillis = now, serverClockOffsetMillis = clockOffset)
            firstSyncProgressFlow.value = null
            if (pushOutcome.failedCount > 0 && pullOutcome.error != null) {
                lastErrorFlow.value = pullOutcome.error
                AppResult.Error(pullOutcome.error)
            } else {
                val report = SyncRunReport(
                    pushedCount = pushOutcome.pushedCount,
                    pulledCount = pullOutcome.pulledCount,
                    conflictsDetected = pushOutcome.conflictCount + pullOutcome.conflictCount,
                    failedPushCount = pushOutcome.failedCount,
                    syncedAtMillis = now
                )
                if (pushOutcome.failedCount > 0) {
                    lastErrorFlow.value = "Some items pending retry (${pushOutcome.failedCount})"
                }
                AppResult.Success(report)
            }
        } catch (ex: IOException) {
            recordSyncFailure(ex.message)
        } catch (ex: SerializationException) {
            recordSyncFailure(ex.message)
        } catch (ex: IllegalStateException) {
            recordSyncFailure(ex.message)
        } finally {
            isSyncingFlow.value = false
        }
    }

    private fun recordSyncFailure(message: String?): AppResult.Error {
        val msg = message ?: "Sync failed"
        lastErrorFlow.value = msg
        return AppResult.Error(msg)
    }

    suspend fun resolveConflict(conflictId: String, keepLocal: Boolean, note: String = "") {
        val conflict = syncConflictDao.getConflict(conflictId) ?: return
        transactionRunner.runInTransaction {
            pullApplier.resolveConflict(conflict, keepLocal, note, timeProvider.nowMillis())
        }
    }

    private fun checkConnectivityBlocked(wifiOnly: Boolean): String? = when {
        !networkMonitor.isOnline.value -> "Offline — changes saved locally and queued"
        wifiOnly && !networkMonitor.isUnmetered.value -> "Wi-Fi only sync enabled — waiting for Wi-Fi"
        else -> null
    }

    private suspend fun refreshClockOffset(fallback: Long): Long =
        when (val res = remoteDataSource.fetchServerTimeMillis()) {
            is AppResult.Success -> res.data - timeProvider.nowMillis()
            is AppResult.Error -> fallback
        }

    private suspend fun pushOutboxBatches(
        businessId: String,
        branchId: String,
        deviceId: String,
        clockOffsetMillis: Long
    ): PushPhaseStats {
        var totalPushed = 0
        var totalConflicts = 0
        var failed = 0
        var keepPushing = true
        while (keepPushing) {
            val batch = outboxDao.getPendingBatch(BATCH_SIZE)
            if (batch.isEmpty()) {
                keepPushing = false
            } else {
                val dtos = batch.map { item ->
                    SyncMutationDto(
                        outboxId = item.id,
                        entityType = item.entityType,
                        entityId = item.entityId,
                        operation = item.operation.name,
                        payloadJson = item.payloadJson,
                        clientUpdatedAt = item.createdAt
                    )
                }
                when (val res = remoteDataSource.pushBatch(businessId, branchId, deviceId, dtos)) {
                    is AppResult.Error -> {
                        batch.forEach { outboxDao.recordFailure(it.id, res.message) }
                        failed += batch.size
                        keepPushing = false
                    }
                    is AppResult.Success -> {
                        val step = applyPushResults(businessId, branchId, batch, res.data, clockOffsetMillis)
                        totalPushed += step.pushedCount
                        totalConflicts += step.conflictCount
                        failed += step.failedCount
                        keepPushing = step.failedCount == 0 && (step.pushedCount + step.conflictCount) > 0
                    }
                }
            }
        }
        return PushPhaseStats(totalPushed, totalConflicts, failed)
    }

    private suspend fun applyPushResults(
        businessId: String,
        branchId: String,
        batch: List<com.supperpos.core.database.entity.OutboxEntity>,
        results: List<com.supperpos.core.network.PushResultItem>,
        clockOffsetMillis: Long
    ): PushPhaseStats {
        val resultByOutboxId = results.associateBy { it.outboxId }
        val succeededIds = mutableListOf<String>()
        val conflictServerDocs = mutableListOf<RemoteSyncDocument>()
        var pushed = 0
        var conflicts = 0
        var failed = 0
        batch.forEach { outboxItem ->
            val itemRes = resultByOutboxId[outboxItem.id]
            val serverDoc = itemRes?.serverDocument
            if (itemRes != null && itemRes.conflictDetected && serverDoc != null) {
                conflicts++
                succeededIds += outboxItem.id
                syncConflictDao.insert(
                    SyncConflictEntity(
                        id = UuidV7.generate(timeProvider.nowMillis()),
                        entityType = outboxItem.entityType,
                        entityId = outboxItem.entityId,
                        localPayloadJson = outboxItem.payloadJson,
                        serverPayloadJson = serverDoc.payloadJson,
                        localUpdatedAt = outboxItem.createdAt,
                        serverUpdatedAt = serverDoc.serverUpdatedAt,
                        createdAt = timeProvider.nowMillis()
                    )
                )
                conflictServerDocs += serverDoc
            } else if (itemRes == null || itemRes.success) {
                pushed++
                succeededIds += outboxItem.id
            } else {
                failed++
                outboxDao.recordFailure(outboxItem.id, itemRes.errorMessage ?: "Push rejected")
            }
        }
        transactionRunner.runInTransaction {
            if (succeededIds.isNotEmpty()) outboxDao.deleteByIds(succeededIds)
            if (conflictServerDocs.isNotEmpty()) {
                pullApplier.applyDocuments(
                    businessId,
                    branchId,
                    conflictServerDocs,
                    clockOffsetMillis,
                    timeProvider.nowMillis()
                )
            }
        }
        return PushPhaseStats(pushed, conflicts, failed)
    }

    private suspend fun pullCollections(businessId: String, branchId: String, clockOffsetMillis: Long): PullPhaseStats {
        val allCollections = MASTER_COLLECTIONS + LEDGER_COLLECTIONS
        val firstTimeSync = preferencesDataSource.getCollectionCursor("products") == 0L
        var pulled = 0
        var conflicts = 0
        var error: String? = null

        allCollections.forEachIndexed { index, collection ->
            if (firstTimeSync) {
                firstSyncProgressFlow.value = FirstSyncProgress(
                    completedCollections = index,
                    totalCollections = allCollections.size,
                    currentCollection = collection,
                    masterDataReady = index >= MASTER_COLLECTIONS.size
                )
            }
            var cursor = preferencesDataSource.getCollectionCursor(collection)
            var hasMore = true
            while (error == null && hasMore) {
                when (val pageRes = remoteDataSource.pullCollection(businessId, collection, cursor, BATCH_SIZE)) {
                    is AppResult.Error -> {
                        error = pageRes.message
                        hasMore = false
                    }
                    is AppResult.Success -> {
                        val page = pageRes.data
                        if (page.documents.isNotEmpty()) {
                            val pageConflicts = transactionRunner.runInTransaction {
                                pullApplier.applyDocuments(
                                    businessId = businessId,
                                    defaultBranchId = branchId,
                                    documents = page.documents,
                                    clockOffsetMillis = clockOffsetMillis,
                                    nowMillis = timeProvider.nowMillis()
                                )
                            }
                            pulled += page.documents.size
                            conflicts += pageConflicts
                        }
                        if (page.nextCursor > cursor) {
                            cursor = page.nextCursor
                            preferencesDataSource.setCollectionCursor(collection, cursor)
                            syncConflictDao.upsertCursor(
                                SyncCursorEntity(collection, cursor, timeProvider.nowMillis())
                            )
                        }
                        hasMore = page.hasMore && page.documents.isNotEmpty()
                    }
                }
            }
        }
        return PullPhaseStats(pulled, conflicts, error)
    }

    private fun SyncConflictEntity.toDomain(): SyncConflictRecord = SyncConflictRecord(
        id = id,
        entityType = entityType,
        entityId = entityId,
        localPayloadJson = localPayloadJson,
        serverPayloadJson = serverPayloadJson,
        localUpdatedAt = localUpdatedAt,
        serverUpdatedAt = serverUpdatedAt,
        resolved = resolved,
        resolutionNote = resolutionNote,
        createdAt = createdAt
    )

    companion object {
        private const val BATCH_SIZE = 100
        val MASTER_COLLECTIONS = listOf("categories", "products", "customers", "suppliers", "settings")
        val LEDGER_COLLECTIONS = listOf(
            "stockMovements",
            "sales",
            "returns",
            "purchases",
            "customerLedger",
            "supplierPayments",
            "expenses",
            "shifts",
            "cashMovements",
            "auditLogs"
        )
    }
}

private data class SnapshotInputs(
    val online: Boolean,
    val unmetered: Boolean,
    val pending: Int,
    val conflicts: List<SyncConflictRecord>,
    val lastSyncAt: Long,
    val clockOffset: Long
)

private data class PushPhaseStats(val pushedCount: Int, val conflictCount: Int, val failedCount: Int)
private data class PullPhaseStats(val pulledCount: Int, val conflictCount: Int, val error: String?)
