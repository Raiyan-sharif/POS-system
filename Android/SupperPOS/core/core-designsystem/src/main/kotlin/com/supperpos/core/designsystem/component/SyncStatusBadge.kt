package com.supperpos.core.designsystem.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.supperpos.core.designsystem.R
import com.supperpos.core.designsystem.theme.ErrorRed
import com.supperpos.core.designsystem.theme.StatusOfflineAmber
import com.supperpos.core.designsystem.theme.StatusOnlineGreen
import com.supperpos.core.designsystem.theme.StatusSyncingBlue
import com.supperpos.core.model.SyncConnectionState

@Composable
fun SyncStatusBadge(state: SyncConnectionState, pendingCount: Int, modifier: Modifier = Modifier) {
    val (icon, tint, label) = when (state) {
        SyncConnectionState.ONLINE -> {
            val text = if (pendingCount > 0) {
                stringResource(R.string.sync_status_pending, pendingCount)
            } else {
                stringResource(R.string.sync_status_online)
            }
            Triple(Icons.Default.CloudDone, StatusOnlineGreen, text)
        }
        SyncConnectionState.OFFLINE -> {
            val text = if (pendingCount > 0) {
                stringResource(R.string.sync_status_offline_pending, pendingCount)
            } else {
                stringResource(R.string.sync_status_offline)
            }
            Triple(Icons.Default.CloudOff, StatusOfflineAmber, text)
        }
        SyncConnectionState.SYNCING -> Triple(
            Icons.Default.Sync,
            StatusSyncingBlue,
            stringResource(R.string.sync_status_syncing)
        )
        SyncConnectionState.ERROR -> Triple(
            Icons.Default.ErrorOutline,
            ErrorRed,
            stringResource(R.string.sync_status_error)
        )
    }

    Surface(
        modifier = modifier
            .heightIn(min = 32.dp)
            .semantics { contentDescription = label },
        shape = MaterialTheme.shapes.small,
        color = tint.copy(alpha = 0.14f)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = tint.darkenForText()
            )
        }
    }
}

private fun Color.darkenForText(): Color = Color(
    red = red * 0.85f,
    green = green * 0.85f,
    blue = blue * 0.85f,
    alpha = alpha
)
