package com.supperpos.feature.inventory

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.supperpos.core.model.Product
import com.supperpos.core.model.StockTransferStatus
import com.supperpos.core.model.usecase.StockCalculator
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

const val INVENTORY_ROUTE = "inventory"

@Composable
fun InventoryScreen(modifier: Modifier = Modifier, viewModel: InventoryViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    InventoryScreenContent(
        state = state,
        callbacks = InventoryCallbacks(
            onSelectTab = viewModel::selectTab,
            onSelectFilter = viewModel::selectFilter,
            onSearchChange = viewModel::updateSearch,
            onOpenAdjust = viewModel::openAdjust,
            onDismissAdjust = { viewModel.openAdjust(null) },
            onSubmitAdjust = viewModel::submitAdjustment,
            onOpenStockCount = viewModel::openStockCount,
            onDismissStockCount = viewModel::dismissStockCount,
            onUpdateCountLine = viewModel::updateCountLine,
            onSubmitStockCount = viewModel::submitStockCount,
            onOpenTransfer = { viewModel.openTransfer(true) },
            onDismissTransfer = { viewModel.openTransfer(false) },
            onSubmitTransfer = viewModel::submitTransfer,
            onReceiveTransfer = viewModel::receiveTransfer,
            onClearMessages = viewModel::clearMessages
        ),
        modifier = modifier
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InventoryScreenContent(state: InventoryUiState, callbacks: InventoryCallbacks, modifier: Modifier = Modifier) {
    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(state.snackbarMessage, state.errorMessage) {
        val msg = state.snackbarMessage ?: state.errorMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            callbacks.onClearMessages()
        }
    }

    Scaffold(modifier = modifier.fillMaxSize(), snackbarHost = { SnackbarHost(snackbarHostState) }) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            InventoryHeaderRow(state = state, callbacks = callbacks)
            PrimaryTabRow(selectedTabIndex = state.selectedTab.ordinal) {
                Tab(
                    selected = state.selectedTab == InventoryTab.STOCK,
                    onClick = { callbacks.onSelectTab(InventoryTab.STOCK) },
                    text = { Text(stringResource(R.string.inv_tab_stock)) }
                )
                Tab(
                    selected = state.selectedTab == InventoryTab.MOVEMENTS,
                    onClick = { callbacks.onSelectTab(InventoryTab.MOVEMENTS) },
                    text = { Text(stringResource(R.string.inv_tab_movements)) }
                )
                Tab(
                    selected = state.selectedTab == InventoryTab.BATCHES,
                    onClick = { callbacks.onSelectTab(InventoryTab.BATCHES) },
                    text = { Text(stringResource(R.string.inv_tab_batches)) }
                )
                Tab(
                    selected = state.selectedTab == InventoryTab.COUNTS,
                    onClick = { callbacks.onSelectTab(InventoryTab.COUNTS) },
                    text = { Text(stringResource(R.string.inv_tab_counts)) }
                )
                Tab(
                    selected = state.selectedTab == InventoryTab.TRANSFERS,
                    onClick = { callbacks.onSelectTab(InventoryTab.TRANSFERS) },
                    text = { Text(stringResource(R.string.inv_tab_transfers)) }
                )
            }
            when (state.selectedTab) {
                InventoryTab.STOCK -> InventoryStockListPane(state, callbacks)
                InventoryTab.MOVEMENTS -> InventoryMovementsList(state)
                InventoryTab.BATCHES -> InventoryBatchesList(state)
                InventoryTab.COUNTS -> InventoryCountsList(state, callbacks)
                InventoryTab.TRANSFERS -> InventoryTransfersList(state, callbacks)
            }
        }
    }

    state.adjustTargetProduct?.let { target ->
        StockAdjustmentDialog(
            product = target,
            onConfirm = { type, qty, reason -> callbacks.onSubmitAdjust(target, type, qty, reason) },
            onDismiss = callbacks.onDismissAdjust
        )
    }
    if (state.showStockCountDialog) {
        StockCountDialog(
            draftLines = state.draftCountLines,
            onUpdateLine = callbacks.onUpdateCountLine,
            onSubmit = callbacks.onSubmitStockCount,
            onDismiss = callbacks.onDismissStockCount
        )
    }
    if (state.showTransferDialog) {
        StockTransferDialog(
            products = state.products,
            otherBranches = state.otherBranches,
            onSubmit = callbacks.onSubmitTransfer,
            onDismiss = callbacks.onDismissTransfer
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun InventoryHeaderRow(state: InventoryUiState, callbacks: InventoryCallbacks) {
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        Text(stringResource(R.string.feature_inventory_title), style = MaterialTheme.typography.titleLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedButton(onClick = callbacks.onOpenStockCount) {
                Text(stringResource(R.string.inv_new_count))
            }
            OutlinedButton(onClick = callbacks.onOpenTransfer) {
                Text(stringResource(R.string.inv_new_transfer))
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun InventoryStockListPane(state: InventoryUiState, callbacks: InventoryCallbacks) {
    Column(modifier = Modifier.fillMaxSize()) {
        OutlinedTextField(
            value = state.searchQuery,
            onValueChange = callbacks.onSearchChange,
            label = { Text("Search product / SKU / barcode") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
        )
        FlowRow(
            modifier = Modifier.padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            FilterChip(
                selected = state.stockFilter == StockFilter.ALL,
                onClick = { callbacks.onSelectFilter(StockFilter.ALL) },
                label = { Text("All (${state.products.size})") }
            )
            FilterChip(
                selected = state.stockFilter == StockFilter.LOW_STOCK,
                onClick = { callbacks.onSelectFilter(StockFilter.LOW_STOCK) },
                label = { Text("Low Stock (${state.lowStockCount})") }
            )
            FilterChip(
                selected = state.stockFilter == StockFilter.OUT_OF_STOCK,
                onClick = { callbacks.onSelectFilter(StockFilter.OUT_OF_STOCK) },
                label = { Text("Out of Stock (${state.outOfStockCount})") }
            )
        }
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(state.filteredProducts, key = { it.id }) { product ->
                StockProductCard(product = product, onAdjust = { callbacks.onOpenAdjust(product) })
            }
        }
    }
}

@Composable
private fun StockProductCard(product: Product, onAdjust: () -> Unit) {
    val reorderQty = StockCalculator.suggestReorderQuantity(product)
    Card(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(product.nameEn, fontWeight = FontWeight.Bold)
                Text(
                    "Stock: ${product.currentStock} · Alert: ${product.lowStockAlertLevel}" +
                        if (reorderQty > 0.0) " · Reorder: +$reorderQty" else "",
                    style = MaterialTheme.typography.bodySmall
                )
            }
            OutlinedButton(onClick = onAdjust, modifier = Modifier.testTag("btn_adjust_${product.sku}")) {
                Text(stringResource(R.string.inv_adjust_stock))
            }
        }
    }
}

@Composable
private fun InventoryMovementsList(state: InventoryUiState) {
    val productNames = remember(state.products) { state.products.associate { it.id to it.nameEn } }
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items(state.movements, key = { it.id }) { move ->
            Card(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(productNames[move.productId] ?: move.productId, fontWeight = FontWeight.Bold)
                        Text("${move.type.name} · ${move.reason}", style = MaterialTheme.typography.bodySmall)
                    }
                    Text(
                        if (move.quantityDelta >= 0) "+${move.quantityDelta}" else "${move.quantityDelta}",
                        fontWeight = FontWeight.Bold,
                        color = if (move.quantityDelta >= 0) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.error
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun InventoryBatchesList(state: InventoryUiState) {
    val productNames = remember(state.products) { state.products.associate { it.id to it.nameEn } }
    val fmt = remember { SimpleDateFormat("dd MMM yyyy", Locale.US) }
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items(state.batches, key = { it.id }) { batch ->
            Card(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(productNames[batch.productId] ?: batch.productId, fontWeight = FontWeight.Bold)
                        val exp = batch.expiryDateMillis?.let { fmt.format(Date(it)) } ?: "No expiry"
                        Text("Batch ${batch.batchNumber} · Exp: $exp", style = MaterialTheme.typography.bodySmall)
                    }
                    Text("Qty: ${batch.quantityRemaining}", fontWeight = FontWeight.Medium)
                }
            }
        }
    }
}

@Composable
private fun InventoryCountsList(state: InventoryUiState, callbacks: InventoryCallbacks) {
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Button(onClick = callbacks.onOpenStockCount) { Text(stringResource(R.string.inv_new_count)) }
        }
        items(state.stockCounts, key = { it.id }) { count ->
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text("${count.status.name} · ${count.note.ifBlank { "Stock Count" }}", fontWeight = FontWeight.Bold)
                    Text("Created: ${SimpleDateFormat("dd/MM hh:mm a", Locale.US).format(Date(count.createdAt))}")
                }
            }
        }
    }
}

@Composable
private fun InventoryTransfersList(state: InventoryUiState, callbacks: InventoryCallbacks) {
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Button(onClick = callbacks.onOpenTransfer) { Text(stringResource(R.string.inv_new_transfer)) }
        }
        items(state.transfers, key = { it.id }) { transfer ->
            Card(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("${transfer.fromBranchId} -> ${transfer.toBranchId}", fontWeight = FontWeight.Bold)
                        Text("${transfer.status.name} · ${transfer.note}", style = MaterialTheme.typography.bodySmall)
                    }
                    if (transfer.status == StockTransferStatus.IN_TRANSIT && transfer.toBranchId == state.branchId) {
                        Button(onClick = { callbacks.onReceiveTransfer(transfer.id) }) {
                            Text(stringResource(R.string.inv_receive_transfer))
                        }
                    }
                }
            }
        }
    }
}
