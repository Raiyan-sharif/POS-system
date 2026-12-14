package com.supperpos.feature.restaurant

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle

const val RESTAURANT_ROUTE = "restaurant"

@Composable
fun RestaurantScreen(modifier: Modifier = Modifier, viewModel: RestaurantViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    RestaurantScreenContent(
        state = state,
        callbacks = RestaurantCallbacks(
            onAction = viewModel::onAction,
            onShowAddTable = { viewModel.setDialogVisibility(addTable = it) },
            onShowAddModifier = { viewModel.setDialogVisibility(addModifier = it) },
            onShowMergeDialog = { viewModel.setDialogVisibility(merge = it) },
            onShowSplitDialog = { viewModel.setDialogVisibility(split = it) },
            onClearMessages = viewModel::clearMessages
        ),
        modifier = modifier
    )
}

@Composable
fun RestaurantScreenContent(state: RestaurantUiState, callbacks: RestaurantCallbacks, modifier: Modifier = Modifier) {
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
                Text(stringResource(R.string.feature_restaurant_title), style = MaterialTheme.typography.headlineSmall)
                Text(
                    stringResource(R.string.feature_restaurant_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            item { TableLayoutCard(state = state, callbacks = callbacks) }
            if (state.openOrders.size > 1) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        state.openOrders.forEach { order ->
                            FilterChip(
                                selected = state.selectedOrder?.id == order.id,
                                onClick = { callbacks.onAction(RestaurantAction.SelectOpenOrder(order.id)) },
                                label = { Text("${order.tableLabel} (${order.items.size})") }
                            )
                        }
                    }
                }
            }
            item { ModifiersAndMenuCard(state = state, callbacks = callbacks) }
            val activeOrder = state.selectedOrder
            if (activeOrder != null) {
                item { ActiveOrderPanelCard(order = activeOrder, state = state, callbacks = callbacks) }
            }
        }
    }

    RestaurantDialogsHost(state = state, callbacks = callbacks)
}

@Composable
private fun RestaurantDialogsHost(state: RestaurantUiState, callbacks: RestaurantCallbacks) {
    if (state.showAddTableDialog) {
        AddTableDialog(
            onSave = { name, seats -> callbacks.onAction(RestaurantAction.CreateTable(name, seats)) },
            onDismiss = { callbacks.onShowAddTable(false) }
        )
    }
    if (state.showAddModifierDialog) {
        AddModifierDialog(
            onSave = { name, minor, combo ->
                callbacks.onAction(RestaurantAction.CreateModifier(name, minor, combo))
            },
            onDismiss = { callbacks.onShowAddModifier(false) }
        )
    }
    if (state.showMergeDialog) {
        MergeTablesDialog(
            state = state,
            onConfirm = { src, dst -> callbacks.onAction(RestaurantAction.MergeTables(src, dst)) },
            onDismiss = { callbacks.onShowMergeDialog(false) }
        )
    }
    if (state.showSplitDialog) {
        SplitBillDialog(state = state, callbacks = callbacks)
    }
}
