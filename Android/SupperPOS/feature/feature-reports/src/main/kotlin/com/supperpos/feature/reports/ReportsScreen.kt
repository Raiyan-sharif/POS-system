package com.supperpos.feature.reports

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.supperpos.core.ui.component.ModuleEmptyStateScreen

const val REPORTS_ROUTE = "reports"

@Composable
fun ReportsScreen(modifier: Modifier = Modifier) {
    ModuleEmptyStateScreen(
        title = stringResource(R.string.feature_reports_title),
        subtitle = stringResource(R.string.feature_reports_subtitle),
        icon = Icons.Default.Assessment,
        modifier = modifier
    )
}
