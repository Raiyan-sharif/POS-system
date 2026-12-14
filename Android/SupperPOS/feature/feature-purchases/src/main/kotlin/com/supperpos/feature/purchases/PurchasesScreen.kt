package com.supperpos.feature.purchases

import androidx.compose.foundation.clickable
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.supperpos.core.common.MoneyFormatConfig
import com.supperpos.core.common.MoneyFormatter

const val PURCHASES_ROUTE = "purchases"

@Composable
fun PurchasesScreen(modifier: Modifier = Modifier, viewModel: PurchasesViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    PurchasesScreenContent(
        state = state,
        callbacks = PurchasesCallbacks(
            onSelectTab = viewModel::selectTab,
            onOpenAddSupplier = viewModel::openAddSupplier,
            onOpenEditSupplier = viewModel::openEditSupplier,
            onDismissSupplierDialog = viewModel::dismissSupplierDialog,
            onSaveSupplier = viewModel::saveSupplier,
            onOpenSupplierLedger = viewModel::openSupplierLedger,
            onDismissSupplierLedger = viewModel::dismissSupplierLedger,
            onOpenPaySupplier = viewModel::openPaySupplier,
            onDismissPaySupplier = { viewModel.openPaySupplier(null) },
            onSubmitSupplierPayment = viewModel::submitSupplierPayment,
            onOpenCreatePurchase = { viewModel.setCreatePurchaseVisible(true) },
            onDismissCreatePurchase = { viewModel.setCreatePurchaseVisible(false) },
            onSubmitPurchase = viewModel::submitPurchase,
            onSelectPurchase = viewModel::openPurchaseDetails,
            onDismissPurchaseDetails = viewModel::dismissPurchaseDetails,
            onReceivePurchase = viewModel::receivePurchase,
            onReturnPurchaseFull = viewModel::returnPurchaseFull,
            onClearMessages = viewModel::clearMessages
        ),
        modifier = modifier
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PurchasesScreenContent(state: PurchasesUiState, callbacks: PurchasesCallbacks, modifier: Modifier = Modifier) {
    val snackbarHostState = remember { SnackbarHostState() }
    val moneyConfig = remember(state.currencySymbol, state.useBanglaDigits) {
        MoneyFormatConfig(currencySymbol = state.currencySymbol, useBanglaDigits = state.useBanglaDigits)
    }
    LaunchedEffect(state.snackbarMessage, state.errorMessage) {
        val msg = state.snackbarMessage ?: state.errorMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            callbacks.onClearMessages()
        }
    }

    Scaffold(modifier = modifier.fillMaxSize(), snackbarHost = { SnackbarHost(snackbarHostState) }) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                Text(stringResource(R.string.feature_purchases_title), style = MaterialTheme.typography.titleLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = callbacks.onOpenCreatePurchase, modifier = Modifier.testTag("btn_new_purchase")) {
                        Text(stringResource(R.string.pur_new_purchase))
                    }
                    OutlinedButton(
                        onClick = callbacks.onOpenAddSupplier,
                        modifier = Modifier.testTag("btn_add_supplier")
                    ) {
                        Text(stringResource(R.string.pur_add_supplier))
                    }
                }
            }
            PrimaryTabRow(selectedTabIndex = state.selectedTab.ordinal) {
                Tab(
                    selected = state.selectedTab == PurchasesTab.PURCHASES,
                    onClick = { callbacks.onSelectTab(PurchasesTab.PURCHASES) },
                    text = { Text(stringResource(R.string.pur_tab_purchases)) }
                )
                Tab(
                    selected = state.selectedTab == PurchasesTab.SUPPLIERS,
                    onClick = { callbacks.onSelectTab(PurchasesTab.SUPPLIERS) },
                    text = { Text("${stringResource(R.string.pur_tab_suppliers)} (${state.suppliers.size})") }
                )
            }
            when (state.selectedTab) {
                PurchasesTab.PURCHASES -> PurchasesListPane(state, moneyConfig, callbacks)
                PurchasesTab.SUPPLIERS -> SuppliersListPane(state, moneyConfig, callbacks)
            }
        }
    }

    PurchasesDialogsHost(state, moneyConfig, callbacks)
}

@Composable
private fun PurchasesListPane(state: PurchasesUiState, moneyConfig: MoneyFormatConfig, callbacks: PurchasesCallbacks) {
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items(state.purchases, key = { it.id }) { purchase ->
            Card(modifier = Modifier.fillMaxWidth().clickable { callbacks.onSelectPurchase(purchase.id) }) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("${purchase.referenceNumber} · ${purchase.status.name}", fontWeight = FontWeight.Bold)
                        Text(
                            purchase.supplierName.ifBlank {
                                purchase.supplierId
                            },
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(MoneyFormatter.format(purchase.totalAmount, moneyConfig), fontWeight = FontWeight.Bold)
                        Text(
                            "Paid: ${MoneyFormatter.format(purchase.paidAmount, moneyConfig)}",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SuppliersListPane(state: PurchasesUiState, moneyConfig: MoneyFormatConfig, callbacks: PurchasesCallbacks) {
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items(state.suppliers, key = { it.id }) { supplier ->
            Card(modifier = Modifier.fillMaxWidth().testTag("supplier_card_${supplier.name}")) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(supplier.name, fontWeight = FontWeight.Bold)
                            Text("${supplier.phone} · ${supplier.address}", style = MaterialTheme.typography.bodySmall)
                        }
                        Text(
                            MoneyFormatter.format(supplier.payableBalance, moneyConfig),
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { callbacks.onOpenPaySupplier(supplier) }) {
                            Text(stringResource(R.string.pur_pay_supplier))
                        }
                        TextButton(onClick = { callbacks.onOpenSupplierLedger(supplier) }) { Text("Ledger") }
                        TextButton(onClick = { callbacks.onOpenEditSupplier(supplier) }) { Text("Edit") }
                    }
                }
            }
        }
    }
}

@Composable
private fun PurchasesDialogsHost(
    state: PurchasesUiState,
    moneyConfig: MoneyFormatConfig,
    callbacks: PurchasesCallbacks
) {
    state.editingSupplier?.let { editor ->
        SupplierEditorDialog(editor, callbacks.onSaveSupplier, callbacks.onDismissSupplierDialog)
    }
    if (state.showCreatePurchaseDialog) {
        CreatePurchaseDialog(
            state.suppliers,
            state.products,
            callbacks.onSubmitPurchase,
            callbacks.onDismissCreatePurchase
        )
    }
    state.payingSupplier?.let { sup ->
        SupplierPaymentDialog(
            supplier = sup,
            moneyConfig = moneyConfig,
            onSubmit = { amt, method, note -> callbacks.onSubmitSupplierPayment(sup, amt, method, note) },
            onDismiss = callbacks.onDismissPaySupplier
        )
    }
    state.selectedPurchaseDetails?.let { purchase ->
        PurchaseDetailsDialog(
            purchase = purchase,
            moneyConfig = moneyConfig,
            onReceive = { paid, method -> callbacks.onReceivePurchase(purchase, paid, method) },
            onReturnFull = { note -> callbacks.onReturnPurchaseFull(purchase, note) },
            onDismiss = callbacks.onDismissPurchaseDetails
        )
    }
    state.selectedSupplierLedgerOwner?.let { sup ->
        SupplierLedgerDialog(sup, state.supplierLedger, moneyConfig, callbacks.onDismissSupplierLedger)
    }
}
