package com.supperpos.core.sync

import com.supperpos.core.model.SyncConflictRecord
import com.supperpos.core.model.SyncConnectionState

data class FirstSyncProgress(
    val completedCollections: Int,
    val totalCollections: Int,
    val currentCollection: String,
    val masterDataReady: Boolean
)

data class SyncStatusSnapshot(
    val connectionState: SyncConnectionState = SyncConnectionState.OFFLINE,
    val isNetworkConnected: Boolean = false,
    val isUnmeteredNetwork: Boolean = false,
    val pendingCount: Int = 0,
    val unresolvedConflicts: List<SyncConflictRecord> = emptyList(),
    val lastSyncAtMillis: Long = 0L,
    val serverClockOffsetMillis: Long = 0L,
    val lastError: String? = null,
    val firstSyncProgress: FirstSyncProgress? = null
)

data class SyncRunReport(
    val pushedCount: Int,
    val pulledCount: Int,
    val conflictsDetected: Int,
    val failedPushCount: Int,
    val syncedAtMillis: Long
)
