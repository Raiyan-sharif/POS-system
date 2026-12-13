package com.supperpos.feature.products

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.supperpos.core.ui.component.ModuleEmptyStateScreen

const val PRODUCTS_ROUTE = "products"

@Composable
fun ProductsScreen(modifier: Modifier = Modifier) {
    ModuleEmptyStateScreen(
        title = stringResource(R.string.feature_products_title),
        subtitle = stringResource(R.string.feature_products_subtitle),
        icon = Icons.Default.Inventory2,
        modifier = modifier
    )
}
