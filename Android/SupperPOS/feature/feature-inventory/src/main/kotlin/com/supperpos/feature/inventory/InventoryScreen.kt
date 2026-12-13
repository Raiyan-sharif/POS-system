package com.supperpos.feature.inventory

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warehouse
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.supperpos.core.ui.component.ModuleEmptyStateScreen

const val INVENTORY_ROUTE = "inventory"

@Composable
fun InventoryScreen(modifier: Modifier = Modifier) {
    ModuleEmptyStateScreen(
        title = stringResource(R.string.feature_inventory_title),
        subtitle = stringResource(R.string.feature_inventory_subtitle),
        icon = Icons.Default.Warehouse,
        modifier = modifier
    )
}
