package com.supperpos.feature.settings

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.supperpos.core.ui.component.ModuleEmptyStateScreen

const val SETTINGS_ROUTE = "settings"

@Composable
fun SettingsScreen(modifier: Modifier = Modifier) {
    ModuleEmptyStateScreen(
        title = stringResource(R.string.feature_settings_title),
        subtitle = stringResource(R.string.feature_settings_subtitle),
        icon = Icons.Default.Settings,
        modifier = modifier
    )
}
