package com.supperpos.feature.reports

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle

const val REPORTS_ROUTE = "reports"

@Composable
fun ReportsScreen(modifier: Modifier = Modifier, viewModel: ReportsViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current

    LaunchedEffect(state.pendingShare) {
        val pending = state.pendingShare ?: return@LaunchedEffect
        viewModel.dispatchShare(context, pending)
    }

    ReportsScreenContent(
        state = state,
        callbacks = ReportsCallbacks(
            onSelectType = viewModel::selectType,
            onSelectDatePreset = viewModel::selectDatePreset,
            onSelectGranularity = viewModel::selectGranularity,
            onSelectBranch = viewModel::selectBranchFilter,
            onSelectUser = viewModel::selectUserFilter,
            onSelectCategory = viewModel::selectCategoryFilter,
            onExport = { fmt -> viewModel.exportReport(context.cacheDir, fmt) },
            onClearMessages = viewModel::clearMessages
        ),
        modifier = modifier
    )
}

@Composable
fun ReportsScreenContent(state: ReportsUiState, callbacks: ReportsCallbacks, modifier: Modifier = Modifier) {
    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(state.snackbarMessage, state.errorMessage) {
        val msg = state.snackbarMessage ?: state.errorMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            callbacks.onClearMessages()
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Text(stringResource(R.string.feature_reports_title), style = MaterialTheme.typography.headlineSmall)
                Text(
                    stringResource(R.string.feature_reports_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            item {
                ReportTypePickerRow(
                    selectedType = state.selectedType,
                    isBangla = state.isBangla,
                    onSelect = callbacks.onSelectType
                )
            }
            item {
                ReportFiltersAndExportCard(state = state, callbacks = callbacks)
            }
            val table = state.table
            if (table != null) {
                item {
                    ReportDataTableCard(table = table)
                }
            }
        }
    }
}
