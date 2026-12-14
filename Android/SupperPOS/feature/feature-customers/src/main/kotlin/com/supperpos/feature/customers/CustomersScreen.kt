package com.supperpos.feature.customers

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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.supperpos.core.common.MoneyFormatConfig
import com.supperpos.core.common.MoneyFormatter

const val CUSTOMERS_ROUTE = "customers"

@Composable
fun CustomersScreen(modifier: Modifier = Modifier, viewModel: CustomersViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    CustomersScreenContent(
        state = state,
        callbacks = CustomersCallbacks(
            onSearchChange = viewModel::updateSearch,
            onSelectGroup = viewModel::selectGroup,
            onToggleDueOnly = viewModel::toggleDueOnly,
            onOpenAddCustomer = viewModel::openAddCustomer,
            onOpenEditCustomer = viewModel::openEditCustomer,
            onDismissCustomerDialog = viewModel::dismissCustomerDialog,
            onSaveCustomer = viewModel::saveCustomer,
            onOpenAddGroup = viewModel::setAddGroupVisible,
            onSaveGroup = viewModel::saveGroup,
            onOpenCustomerLedger = viewModel::openCustomerLedger,
            onDismissCustomerLedger = viewModel::dismissCustomerLedger,
            onOpenPayDue = viewModel::openPayDue,
            onSubmitDuePayment = viewModel::submitDuePayment,
            onOpenLoyalty = viewModel::openLoyalty,
            onSubmitLoyalty = viewModel::submitLoyalty,
            onClearMessages = viewModel::clearMessages
        ),
        modifier = modifier
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CustomersScreenContent(state: CustomersUiState, callbacks: CustomersCallbacks, modifier: Modifier = Modifier) {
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
                Text(stringResource(R.string.feature_customers_title), style = MaterialTheme.typography.titleLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = callbacks.onOpenAddCustomer, modifier = Modifier.testTag("btn_add_customer")) {
                        Text(stringResource(R.string.cust_add_customer))
                    }
                    OutlinedButton(onClick = { callbacks.onOpenAddGroup(true) }) {
                        Text(stringResource(R.string.cust_add_group))
                    }
                }
                OutlinedTextField(
                    value = state.searchQuery,
                    onValueChange = callbacks.onSearchChange,
                    label = { Text("Search name / phone") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(
                        selected = state.onlyWithDue,
                        onClick = { callbacks.onToggleDueOnly(!state.onlyWithDue) },
                        label = { Text("Has Due (Baki)") }
                    )
                    FilterChip(
                        selected = state.selectedGroupId == null,
                        onClick = { callbacks.onSelectGroup(null) },
                        label = { Text("All Groups") }
                    )
                    state.groups.forEach { g ->
                        FilterChip(
                            selected = state.selectedGroupId == g.id,
                            onClick = { callbacks.onSelectGroup(g.id) },
                            label = { Text(g.name) }
                        )
                    }
                }
            }
            LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(state.filteredCustomers, key = { it.id }) { customer ->
                    CustomerCardRow(customer = customer, moneyConfig = moneyConfig, callbacks = callbacks)
                }
            }
        }
    }

    CustomersDialogsHost(state = state, moneyConfig = moneyConfig, callbacks = callbacks)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CustomerCardRow(
    customer: com.supperpos.core.model.Customer,
    moneyConfig: MoneyFormatConfig,
    callbacks: CustomersCallbacks
) {
    Card(modifier = Modifier.fillMaxWidth().testTag("customer_card_${customer.name}")) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(customer.name, fontWeight = FontWeight.Bold)
                    Text(
                        "${customer.phone} · Pts: ${customer.loyaltyPoints}",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                Text(
                    MoneyFormatter.format(customer.currentDue, moneyConfig),
                    fontWeight = FontWeight.Bold,
                    color = if (customer.currentDue.minorUnits > 0L) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.primary
                    }
                )
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { callbacks.onOpenPayDue(customer) },
                    modifier = Modifier.testTag("btn_collect_due_${customer.name}")
                ) { Text(stringResource(R.string.cust_collect_due)) }
                TextButton(onClick = { callbacks.onOpenCustomerLedger(customer) }) { Text("Ledger & Statement") }
                TextButton(onClick = { callbacks.onOpenLoyalty(customer) }) {
                    Text(stringResource(R.string.cust_loyalty))
                }
                TextButton(onClick = { callbacks.onOpenEditCustomer(customer) }) { Text("Edit") }
            }
        }
    }
}

@Composable
private fun CustomersDialogsHost(
    state: CustomersUiState,
    moneyConfig: MoneyFormatConfig,
    callbacks: CustomersCallbacks
) {
    state.editingCustomer?.let { editor ->
        CustomerEditorDialog(editor, state.groups, callbacks.onSaveCustomer, callbacks.onDismissCustomerDialog)
    }
    state.payingCustomer?.let { cust ->
        CollectDueDialog(
            customer = cust,
            moneyConfig = moneyConfig,
            onSubmit = { amt, method, note -> callbacks.onSubmitDuePayment(cust, amt, method, note) },
            onDismiss = { callbacks.onOpenPayDue(null) }
        )
    }
    state.loyaltyTargetCustomer?.let { cust ->
        LoyaltyAdjustDialog(
            customer = cust,
            onSubmit = { delta, note -> callbacks.onSubmitLoyalty(cust, delta, note) },
            onDismiss = { callbacks.onOpenLoyalty(null) }
        )
    }
    state.selectedCustomer?.let { cust ->
        CustomerLedgerDialog(
            shopName = state.shopName,
            customer = cust,
            entries = state.ledgerEntries,
            loyalty = state.loyaltyTransactions,
            moneyConfig = moneyConfig,
            onDismiss = callbacks.onDismissCustomerLedger
        )
    }
    if (state.showAddGroupDialog) {
        AddCustomerGroupDialog(
            onSave = callbacks.onSaveGroup,
            onDismiss = { callbacks.onOpenAddGroup(false) }
        )
    }
}

@Composable
private fun AddCustomerGroupDialog(onSave: (String) -> Unit, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.cust_add_group)) },
        text = { OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Group Name *") }) },
        confirmButton = { Button(onClick = { onSave(name) }, enabled = name.isNotBlank()) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
