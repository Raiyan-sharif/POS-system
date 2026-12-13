package com.supperpos.feature.customers

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.People
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.supperpos.core.ui.component.ModuleEmptyStateScreen

const val CUSTOMERS_ROUTE = "customers"

@Composable
fun CustomersScreen(modifier: Modifier = Modifier) {
    ModuleEmptyStateScreen(
        title = stringResource(R.string.feature_customers_title),
        subtitle = stringResource(R.string.feature_customers_subtitle),
        icon = Icons.Default.People,
        modifier = modifier
    )
}
