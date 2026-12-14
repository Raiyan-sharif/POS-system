package com.supperpos.feature.expenses

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.supperpos.core.common.MoneyFormatConfig
import com.supperpos.core.common.MoneyFormatter
import com.supperpos.core.model.Expense
import com.supperpos.core.model.ExpenseCategory
import com.supperpos.core.model.PaymentMethod
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

const val EXPENSES_ROUTE = "expenses"

@Composable
fun ExpensesScreen(modifier: Modifier = Modifier, viewModel: ExpensesViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    ExpensesScreenContent(
        state = state,
        callbacks = ExpensesCallbacks(
            onSelectCategory = viewModel::selectCategory,
            onOpenAddExpense = viewModel::openAddExpense,
            onOpenEditExpense = viewModel::openEditExpense,
            onDismissExpenseDialog = viewModel::dismissExpenseDialog,
            onSaveExpense = viewModel::saveExpense,
            onDeleteExpense = viewModel::deleteExpense,
            onOpenAddCategory = viewModel::setAddCategoryVisible,
            onSaveCategory = viewModel::saveCategory,
            onClearMessages = viewModel::clearMessages
        ),
        modifier = modifier
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ExpensesScreenContent(state: ExpensesUiState, callbacks: ExpensesCallbacks, modifier: Modifier = Modifier) {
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
            Column(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(stringResource(R.string.feature_expenses_title), style = MaterialTheme.typography.titleLarge)
                Text(
                    "Total: ${MoneyFormatter.format(state.totalFilteredExpense, moneyConfig)}",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = callbacks.onOpenAddExpense, modifier = Modifier.testTag("btn_add_expense")) {
                        Text(stringResource(R.string.exp_add_expense))
                    }
                    OutlinedButton(onClick = { callbacks.onOpenAddCategory(true) }) {
                        Text(stringResource(R.string.exp_add_category))
                    }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(
                        selected = state.selectedCategoryId == null,
                        onClick = { callbacks.onSelectCategory(null) },
                        label = { Text("All") }
                    )
                    state.categories.forEach { cat ->
                        FilterChip(
                            selected = state.selectedCategoryId == cat.id,
                            onClick = { callbacks.onSelectCategory(cat.id) },
                            label = { Text(cat.name) }
                        )
                    }
                }
            }
            LazyColumn(
                contentPadding = PaddingValues(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(state.filteredExpenses, key = { it.id }) { expense ->
                    ExpenseRowCard(expense = expense, moneyConfig = moneyConfig, callbacks = callbacks)
                }
            }
        }
    }

    state.editingExpense?.let { editor ->
        ExpenseEditorDialog(
            initial = editor,
            categories = state.categories,
            onSave = callbacks.onSaveExpense,
            onDismiss = callbacks.onDismissExpenseDialog
        )
    }
    if (state.showAddCategoryDialog) {
        AddExpenseCategoryDialog(
            onSave = callbacks.onSaveCategory,
            onDismiss = { callbacks.onOpenAddCategory(false) }
        )
    }
}

@Composable
private fun ExpenseRowCard(expense: Expense, moneyConfig: MoneyFormatConfig, callbacks: ExpensesCallbacks) {
    val dateStr = remember(expense.createdAt) {
        SimpleDateFormat("dd MMM yyyy", Locale.US).format(Date(expense.createdAt))
    }
    Card(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(expense.categoryName.ifBlank { "Expense" }, fontWeight = FontWeight.Bold)
                Text("$dateStr · ${expense.method.name} · ${expense.note}", style = MaterialTheme.typography.bodySmall)
            }
            Text(MoneyFormatter.format(expense.amount, moneyConfig), fontWeight = FontWeight.Bold)
            IconButton(onClick = { callbacks.onOpenEditExpense(expense) }) {
                Icon(Icons.Default.Edit, contentDescription = "Edit expense")
            }
            IconButton(onClick = { callbacks.onDeleteExpense(expense.id) }) {
                Icon(Icons.Default.Delete, contentDescription = "Delete expense")
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ExpenseEditorDialog(
    initial: ExpenseEditorState,
    categories: List<ExpenseCategory>,
    onSave: (ExpenseEditorState) -> Unit,
    onDismiss: () -> Unit
) {
    var form by remember(initial) { mutableStateOf(initial) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) form = form.copy(receiptImageUri = uri.toString())
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial.id == null) "Add Expense" else "Edit Expense") },
        text = {
            ExpenseEditorFormBody(
                form = form,
                categories = categories,
                onUpdate = { form = it },
                onPickImage = { picker.launch("image/*") }
            )
        },
        confirmButton = {
            Button(
                onClick = { onSave(form) },
                modifier = Modifier.testTag("btn_save_expense")
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ExpenseEditorFormBody(
    form: ExpenseEditorState,
    categories: List<ExpenseCategory>,
    onUpdate: (ExpenseEditorState) -> Unit,
    onPickImage: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text("Category *", style = MaterialTheme.typography.labelMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            categories.forEach { cat ->
                FilterChip(
                    selected = form.categoryId == cat.id,
                    onClick = { onUpdate(form.copy(categoryId = cat.id)) },
                    label = { Text(cat.name) },
                    modifier = Modifier.testTag("chip_exp_cat_${cat.name}")
                )
            }
        }
        OutlinedTextField(
            value = form.amountText,
            onValueChange = { onUpdate(form.copy(amountText = it)) },
            label = { Text("Amount *") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("input_expense_amount")
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(PaymentMethod.CASH, PaymentMethod.BKASH, PaymentMethod.BANK_TRANSFER).forEach { m ->
                FilterChip(
                    selected = form.method == m,
                    onClick = { onUpdate(form.copy(method = m)) },
                    label = { Text(m.name) }
                )
            }
        }
        OutlinedTextField(
            value = form.note,
            onValueChange = { onUpdate(form.copy(note = it)) },
            label = { Text("Note") },
            modifier = Modifier.fillMaxWidth().testTag("input_expense_note")
        )
        OutlinedButton(onClick = onPickImage) {
            Text(if (form.receiptImageUri == null) "Attach Receipt Photo" else "Change Receipt Photo")
        }
        form.receiptImageUri?.let { uri ->
            AsyncImage(
                model = uri,
                contentDescription = "Receipt photo",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxWidth().height(96.dp)
            )
        }
    }
}

@Composable
private fun AddExpenseCategoryDialog(onSave: (String) -> Unit, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.exp_add_category)) },
        text = { OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Category Name *") }) },
        confirmButton = { Button(onClick = { onSave(name) }, enabled = name.isNotBlank()) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
