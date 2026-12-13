package com.supperpos.feature.purchases

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.supperpos.core.ui.component.ModuleEmptyStateScreen

const val PURCHASES_ROUTE = "purchases"

@Composable
fun PurchasesScreen(modifier: Modifier = Modifier) {
    ModuleEmptyStateScreen(
        title = stringResource(R.string.feature_purchases_title),
        subtitle = stringResource(R.string.feature_purchases_subtitle),
        icon = Icons.Default.LocalShipping,
        modifier = modifier
    )
}
