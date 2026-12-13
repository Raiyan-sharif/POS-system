package com.supperpos.feature.auth

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.supperpos.core.ui.component.ModuleEmptyStateScreen

const val AUTH_ROUTE = "auth"

@Composable
fun AuthScreen(modifier: Modifier = Modifier) {
    ModuleEmptyStateScreen(
        title = stringResource(R.string.feature_auth_title),
        subtitle = stringResource(R.string.feature_auth_subtitle),
        icon = Icons.Default.Lock,
        modifier = modifier
    )
}
