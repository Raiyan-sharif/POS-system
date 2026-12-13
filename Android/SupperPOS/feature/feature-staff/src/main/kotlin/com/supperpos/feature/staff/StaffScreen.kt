package com.supperpos.feature.staff

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Badge
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.supperpos.core.ui.component.ModuleEmptyStateScreen

const val STAFF_ROUTE = "staff"

@Composable
fun StaffScreen(modifier: Modifier = Modifier) {
    ModuleEmptyStateScreen(
        title = stringResource(R.string.feature_staff_title),
        subtitle = stringResource(R.string.feature_staff_subtitle),
        icon = Icons.Default.Badge,
        modifier = modifier
    )
}
