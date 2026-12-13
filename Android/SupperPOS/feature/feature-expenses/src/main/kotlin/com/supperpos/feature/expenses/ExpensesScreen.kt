package com.supperpos.feature.expenses

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.supperpos.core.ui.component.ModuleEmptyStateScreen

const val EXPENSES_ROUTE = "expenses"

@Composable
fun ExpensesScreen(modifier: Modifier = Modifier) {
    ModuleEmptyStateScreen(
        title = stringResource(R.string.feature_expenses_title),
        subtitle = stringResource(R.string.feature_expenses_subtitle),
        icon = Icons.AutoMirrored.Filled.ReceiptLong,
        modifier = modifier
    )
}
