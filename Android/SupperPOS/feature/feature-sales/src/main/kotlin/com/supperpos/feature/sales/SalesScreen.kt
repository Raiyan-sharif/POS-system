package com.supperpos.feature.sales

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.supperpos.core.ui.component.ModuleEmptyStateScreen

const val SALES_ROUTE = "sales"

@Composable
fun SalesScreen(modifier: Modifier = Modifier) {
    ModuleEmptyStateScreen(
        title = stringResource(R.string.feature_sales_title),
        subtitle = stringResource(R.string.feature_sales_subtitle),
        icon = Icons.Default.PointOfSale,
        modifier = modifier
    )
}
