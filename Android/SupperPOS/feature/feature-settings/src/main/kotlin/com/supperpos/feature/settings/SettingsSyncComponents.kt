package com.supperpos.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.supperpos.core.designsystem.component.SyncStatusBadge
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SyncAndConflictsCard(state: SettingsUiState, callbacks: SettingsCallbacks) {
    Card(modifier = Modifier.fillMaxWidth().testTag("sync_settings_card")) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(stringResource(R.string.settings_sync_title), style = MaterialTheme.typography.titleMedium)
                SyncStatusBadge(state = state.syncConnectionState, pendingCount = state.pendingSyncCount)
            }
            Text(
                stringResource(R.string.settings_pending_items, state.pendingSyncCount),
                style = MaterialTheme.typography.bodySmall
            )
            val locales = LocalConfiguration.current.locales
            val locale = if (locales.isEmpty) Locale.US else locales[0]
            val syncedText = if (state.lastSyncAtMillis > 0L) {
                SimpleDateFormat("dd MMM HH:mm:ss", locale).format(Date(state.lastSyncAtMillis))
            } else {
                stringResource(R.string.settings_never_synced)
            }
            Text(
                stringResource(R.string.settings_last_sync, syncedText),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (!state.syncLastError.isNullOrBlank()) {
                Text(
                    state.syncLastError,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(stringResource(R.string.settings_wifi_only_sync), style = MaterialTheme.typography.bodyMedium)
                Switch(
                    checked = state.wifiOnlySync,
                    onCheckedChange = callbacks.onToggleWifiOnlySync,
                    modifier = Modifier.testTag("switch_wifi_only_sync")
                )
            }
            Button(
                onClick = callbacks.onSyncNow,
                modifier = Modifier.testTag("btn_sync_now")
            ) {
                Text(stringResource(R.string.settings_sync_now))
            }
            if (state.unresolvedConflicts.isNotEmpty()) {
                SyncConflictsList(conflicts = state.unresolvedConflicts, callbacks = callbacks)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SyncConflictsList(
    conflicts: List<com.supperpos.core.model.SyncConflictRecord>,
    callbacks: SettingsCallbacks
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            stringResource(R.string.settings_conflicts_title, conflicts.size),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.error
        )
        conflicts.forEach { conflict ->
            Column(
                modifier = Modifier.fillMaxWidth().testTag("conflict_item_${conflict.id}"),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    "${conflict.entityType} · ${conflict.entityId}",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { callbacks.onResolveConflict(conflict.id, false) },
                        modifier = Modifier.testTag("btn_keep_server_${conflict.id}")
                    ) {
                        Text(stringResource(R.string.settings_keep_server))
                    }
                    TextButton(
                        onClick = { callbacks.onResolveConflict(conflict.id, true) },
                        modifier = Modifier.testTag("btn_keep_local_${conflict.id}")
                    ) {
                        Text(stringResource(R.string.settings_keep_local))
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun BackupAndRestoreCard(state: SettingsUiState, callbacks: SettingsCallbacks) {
    Card(modifier = Modifier.fillMaxWidth().testTag("backup_settings_card")) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.settings_backup_title), style = MaterialTheme.typography.titleMedium)
            Text(
                stringResource(R.string.settings_local_backups_count, state.localBackups.size),
                style = MaterialTheme.typography.bodySmall
            )
            Text(
                stringResource(R.string.settings_cloud_backups_count, state.cloudBackups.size),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = callbacks.onCreateLocalBackup,
                    enabled = !state.isBackupBusy,
                    modifier = Modifier.testTag("btn_create_local_backup")
                ) {
                    Text(stringResource(R.string.settings_create_local_backup))
                }
                OutlinedButton(
                    onClick = callbacks.onUploadCloudBackup,
                    enabled = !state.isBackupBusy,
                    modifier = Modifier.testTag("btn_upload_cloud_backup")
                ) {
                    Text(stringResource(R.string.settings_upload_cloud_backup))
                }
                if (state.localBackups.isNotEmpty()) {
                    TextButton(
                        onClick = callbacks.onRestoreLatestLocalBackup,
                        enabled = !state.isBackupBusy,
                        modifier = Modifier.testTag("btn_restore_latest_backup")
                    ) {
                        Text(stringResource(R.string.settings_restore_latest_backup))
                    }
                }
            }
        }
    }
}
