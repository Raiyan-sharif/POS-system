package com.supperpos.feature.settings

import com.supperpos.core.common.AppResult
import com.supperpos.core.datastore.AppPreferencesDataSource
import com.supperpos.core.sync.LocalAndCloudBackupManager
import com.supperpos.core.sync.SyncEngine
import com.supperpos.core.sync.SyncScheduler
import com.supperpos.core.sync.SyncStatusSnapshot
import javax.inject.Inject
import kotlinx.coroutines.flow.StateFlow

sealed interface SettingsSyncAction {
    data object SyncNow : SettingsSyncAction
    data class SetWifiOnly(val wifiOnly: Boolean) : SettingsSyncAction
    data class ResolveConflict(val conflictId: String, val keepLocal: Boolean) : SettingsSyncAction
    data object CreateLocalBackup : SettingsSyncAction
    data object UploadCloudBackup : SettingsSyncAction
    data class RestoreLatestLocal(val currentState: SettingsUiState) : SettingsSyncAction
}

class SettingsSyncCoordinator @Inject constructor(
    private val syncEngine: SyncEngine,
    private val syncScheduler: SyncScheduler,
    private val backupManager: LocalAndCloudBackupManager,
    private val preferencesDataSource: AppPreferencesDataSource
) {
    val syncState: StateFlow<SyncStatusSnapshot> = syncEngine.state

    suspend fun loadBackupsSummary(state: SettingsUiState): SettingsUiState {
        val local = backupManager.listLocalBackups()
        val cloud = when (val res = backupManager.listCloudBackups()) {
            is AppResult.Success -> res.data
            is AppResult.Error -> emptyList()
        }
        return state.copy(localBackups = local, cloudBackups = cloud)
    }

    suspend fun execute(action: SettingsSyncAction, current: SettingsUiState): SettingsUiState = when (action) {
        SettingsSyncAction.SyncNow,
        is SettingsSyncAction.SetWifiOnly,
        is SettingsSyncAction.ResolveConflict -> executeSyncAction(action, current)
        SettingsSyncAction.CreateLocalBackup,
        SettingsSyncAction.UploadCloudBackup,
        is SettingsSyncAction.RestoreLatestLocal -> executeBackupAction(action, current)
    }

    private suspend fun executeSyncAction(action: SettingsSyncAction, current: SettingsUiState): SettingsUiState =
        when (action) {
            SettingsSyncAction.SyncNow -> when (val res = syncEngine.syncNow()) {
                is AppResult.Success -> current.copy(
                    snackbarMessage = "Synced: pushed ${res.data.pushedCount}, pulled ${res.data.pulledCount}"
                )
                is AppResult.Error -> current.copy(errorMessage = res.message)
            }
            is SettingsSyncAction.SetWifiOnly -> {
                preferencesDataSource.setSyncMetadata(wifiOnlySync = action.wifiOnly)
                syncScheduler.schedulePeriodicSync(action.wifiOnly)
                current.copy(
                    wifiOnlySync = action.wifiOnly,
                    snackbarMessage = if (action.wifiOnly) "Wi-Fi only sync enabled" else "Mobile + Wi-Fi sync enabled"
                )
            }
            is SettingsSyncAction.ResolveConflict -> {
                syncEngine.resolveConflict(action.conflictId, action.keepLocal)
                current.copy(
                    snackbarMessage = if (action.keepLocal) {
                        "Conflict resolved: local kept & queued"
                    } else {
                        "Conflict resolved: server version kept"
                    }
                )
            }
            else -> current
        }

    private suspend fun executeBackupAction(action: SettingsSyncAction, current: SettingsUiState): SettingsUiState =
        when (action) {
            SettingsSyncAction.CreateLocalBackup -> when (val res = backupManager.createLocalEncryptedBackup()) {
                is AppResult.Success -> current.copy(
                    isBackupBusy = false,
                    localBackups = backupManager.listLocalBackups(),
                    snackbarMessage = "Encrypted backup created: ${res.data.fileName}"
                )
                is AppResult.Error -> current.copy(isBackupBusy = false, errorMessage = res.message)
            }
            SettingsSyncAction.UploadCloudBackup -> when (val res = backupManager.uploadCloudBackup()) {
                is AppResult.Success -> {
                    val cloud = (backupManager.listCloudBackups() as? AppResult.Success)?.data ?: current.cloudBackups
                    current.copy(
                        isBackupBusy = false,
                        cloudBackups = cloud,
                        snackbarMessage = "Cloud backup uploaded (${res.data.backupId})"
                    )
                }
                is AppResult.Error -> current.copy(isBackupBusy = false, errorMessage = res.message)
            }
            is SettingsSyncAction.RestoreLatestLocal -> restoreLatestLocal(action.currentState, current)
            else -> current
        }

    private suspend fun restoreLatestLocal(sourceState: SettingsUiState, current: SettingsUiState): SettingsUiState {
        val latest = sourceState.localBackups.firstOrNull() ?: return current.copy(isBackupBusy = false)
        return when (val res = backupManager.restoreFromLocalFile(latest.file)) {
            is AppResult.Success -> current.copy(
                isBackupBusy = false,
                snackbarMessage = "Restored ${res.data} records from ${latest.fileName}"
            )
            is AppResult.Error -> current.copy(isBackupBusy = false, errorMessage = res.message)
        }
    }
}
