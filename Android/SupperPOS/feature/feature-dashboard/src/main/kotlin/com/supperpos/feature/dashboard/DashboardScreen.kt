package com.supperpos.feature.dashboard

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.supperpos.core.ui.component.ModuleEmptyStateScreen

const val DASHBOARD_ROUTE = "dashboard"

@Composable
fun DashboardScreen(modifier: Modifier = Modifier) {
    ModuleEmptyStateScreen(
        title = stringResource(R.string.feature_dashboard_title),
        subtitle = stringResource(R.string.feature_dashboard_subtitle),
        icon = Icons.Default.Dashboard,
        modifier = modifier
    )
}
