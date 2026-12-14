package com.supperpos.feature.sales

import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.supperpos.core.common.Money
import com.supperpos.core.common.MoneyFormatConfig
import com.supperpos.core.common.MoneyFormatter
import com.supperpos.core.model.Customer
import com.supperpos.core.model.DiscountType
import com.supperpos.core.model.PaymentMethod
import com.supperpos.core.model.SaleDetails
import com.supperpos.core.model.usecase.PaymentLineInput
import com.supperpos.core.model.usecase.SplitPaymentValidationResult
import com.supperpos.core.model.usecase.SplitPaymentValidator

@Composable
fun CartLineEditDialog(
    line: SalesCartLine,
    onSave: (String, String, DiscountType, String, String) -> Unit,
    onRemove: () -> Unit,
    onDismiss: () -> Unit
) {
    var qtyText by remember(line) { mutableStateOf(line.quantity.toString()) }
    var priceText by remember(line) { mutableStateOf(line.unitPrice.toMajorBigDecimal().toPlainString()) }
    var discountType by remember(line) { mutableStateOf(line.discountType) }
    var discountText by remember(line) {
        val initial = if (line.discountValue == 0L) {
            ""
        } else if (line.discountType == DiscountType.PERCENTAGE) {
            (line.discountValue / 100.0).toString()
        } else {
            Money(line.discountValue).toMajorBigDecimal().toPlainString()
        }
        mutableStateOf(initial)
    }
    var note by remember(line) { mutableStateOf(line.note) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(line.name) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = qtyText,
                    onValueChange = { qtyText = it },
                    label = { Text("Quantity") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true
                )
                OutlinedTextField(
                    value = priceText,
                    onValueChange = { priceText = it },
                    label = { Text("Unit Price") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = discountType == DiscountType.FIXED_AMOUNT,
                        onClick = { discountType = DiscountType.FIXED_AMOUNT },
                        label = { Text("Amount") }
                    )
                    FilterChip(
                        selected = discountType == DiscountType.PERCENTAGE,
                        onClick = { discountType = DiscountType.PERCENTAGE },
                        label = { Text("% Percent") }
                    )
                }
                OutlinedTextField(
                    value = discountText,
                    onValueChange = { discountText = it },
                    label = { Text("Line Discount") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true
                )
                OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("Item note") })
                TextButton(onClick = onRemove) {
                    Text("Remove from cart", color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            Button(onClick = { onSave(qtyText, priceText, discountType, discountText, note) }) {
                Text(stringResource(R.string.sales_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.sales_cancel)) }
        }
    )
}

@Composable
fun CustomerPickerDialog(
    customers: List<Customer>,
    moneyConfig: MoneyFormatConfig,
    onSelect: (Customer?) -> Unit,
    onQuickAdd: (String, String, String) -> Unit,
    onDismiss: () -> Unit
) {
    var search by remember { mutableStateOf("") }
    var showCreate by remember { mutableStateOf(false) }
    var newName by remember { mutableStateOf("") }
    var newPhone by remember { mutableStateOf("") }
    var creditLimit by remember { mutableStateOf("5000") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.sales_attach_customer)) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (showCreate) {
                    OutlinedTextField(value = newName, onValueChange = { newName = it }, label = { Text("Name *") })
                    OutlinedTextField(value = newPhone, onValueChange = { newPhone = it }, label = { Text("Phone") })
                    OutlinedTextField(
                        value = creditLimit,
                        onValueChange = { creditLimit = it },
                        label = { Text("Credit Limit (0 = unlimited)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                    )
                    Button(onClick = { onQuickAdd(newName, newPhone, creditLimit) }) { Text("Save & Attach") }
                } else {
                    OutlinedTextField(
                        value = search,
                        onValueChange = { search = it },
                        label = { Text("Search name or phone") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { onSelect(null) }) {
                            Text(stringResource(R.string.sales_walk_in_customer))
                        }
                        Button(onClick = { showCreate = true }) { Text("+ Quick Add") }
                    }
                    val filtered = customers.filter {
                        search.isBlank() || it.name.contains(search, true) || it.phone.contains(search)
                    }
                    filtered.forEach { customer ->
                        Card(modifier = Modifier.fillMaxWidth().clickable { onSelect(customer) }) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text("${customer.name} (${customer.phone})", fontWeight = FontWeight.Medium)
                                Text(
                                    "Due: ${MoneyFormatter.format(customer.currentDue, moneyConfig)}",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.sales_cancel)) } }
    )
}

@Composable
fun PaymentCheckoutDialog(state: SalesUiState, moneyConfig: MoneyFormatConfig, onEvent: (SalesUiEvent) -> Unit) {
    val grandTotal = state.cartTotals.grandTotal
    val validation = SplitPaymentValidator.validate(
        grandTotal = grandTotal,
        payments = state.paymentLines,
        customer = state.attachedCustomer,
        allowPartialAsDue = state.allowPartialAsDue
    )

    AlertDialog(
        onDismissRequest = { onEvent(SalesUiEvent.DismissPaymentDialog) },
        title = { Text("Payment · ${MoneyFormatter.format(grandTotal, moneyConfig)}") },
        text = {
            PaymentCheckoutDialogBody(
                state = state,
                grandTotal = grandTotal,
                validation = validation,
                moneyConfig = moneyConfig,
                onEvent = onEvent
            )
        },
        confirmButton = {
            Button(
                onClick = { onEvent(SalesUiEvent.CompleteSale) },
                enabled = validation is SplitPaymentValidationResult.Valid,
                modifier = Modifier.testTag("btn_confirm_complete_sale")
            ) {
                Text(stringResource(R.string.sales_complete_sale))
            }
        },
        dismissButton = {
            TextButton(onClick = { onEvent(SalesUiEvent.DismissPaymentDialog) }) {
                Text(stringResource(R.string.sales_cancel))
            }
        }
    )
}

@Composable
private fun PaymentCheckoutDialogBody(
    state: SalesUiState,
    grandTotal: Money,
    validation: SplitPaymentValidationResult,
    moneyConfig: MoneyFormatConfig,
    onEvent: (SalesUiEvent) -> Unit
) {
    var selectedMethod by remember { mutableStateOf(PaymentMethod.CASH) }
    var amountText by remember {
        val rem = remainingBalanceMinor(grandTotal, state.paymentLines)
        mutableStateOf(Money(rem).toMajorBigDecimal().toPlainString())
    }
    var txRef by remember { mutableStateOf("") }
    val refMethods = setOf(
        PaymentMethod.BKASH,
        PaymentMethod.NAGAD,
        PaymentMethod.ROCKET,
        PaymentMethod.CARD
    )

    Column(
        modifier = Modifier.fillMaxWidth().heightIn(max = 460.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        QuickCashTenderRow(
            grandTotal = grandTotal,
            onQuickCash = { cash ->
                onEvent(SalesUiEvent.SetPaymentLines(listOf(PaymentLineInput(PaymentMethod.CASH, cash))))
            }
        )
        PaymentMethodChips(selected = selectedMethod, onSelect = { selectedMethod = it })
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = amountText,
                onValueChange = { amountText = it },
                label = { Text("Amount") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.weight(1f).testTag("input_payment_amount")
            )
            Button(
                onClick = {
                    val amt = Money.parseMajorOrNull(amountText) ?: return@Button
                    val next = state.paymentLines + PaymentLineInput(selectedMethod, amt, txRef.trim())
                    onEvent(SalesUiEvent.SetPaymentLines(next))
                    amountText = Money(remainingBalanceMinor(grandTotal, next)).toMajorBigDecimal().toPlainString()
                    txRef = ""
                },
                modifier = Modifier.testTag("btn_add_payment_line")
            ) {
                Text("+ Split")
            }
        }
        if (selectedMethod in refMethods) {
            OutlinedTextField(
                value = txRef,
                onValueChange = { txRef = it },
                label = { Text("Transaction ID / Ref (offline)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("input_payment_txref")
            )
        }
        PaymentLinesBreakdown(
            lines = state.paymentLines,
            moneyConfig = moneyConfig,
            onRemoveAt = { idx ->
                onEvent(SalesUiEvent.SetPaymentLines(state.paymentLines.filterIndexed { i, _ -> i != idx }))
            }
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Allow partial payment as Due (Baki)", style = MaterialTheme.typography.bodySmall)
            Switch(checked = state.allowPartialAsDue, onCheckedChange = { onEvent(SalesUiEvent.TogglePartialDue(it)) })
        }
        PaymentValidationSummary(validation = validation, moneyConfig = moneyConfig)
        if (!state.errorMessage.isNullOrBlank()) {
            Text(state.errorMessage, color = MaterialTheme.colorScheme.error)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun QuickCashTenderRow(grandTotal: Money, onQuickCash: (Money) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        FilterChip(selected = false, onClick = { onQuickCash(grandTotal) }, label = { Text("Exact") })
        listOf(100L, 500L, 1000L, 5000L).forEach { note ->
            FilterChip(
                selected = false,
                onClick = { onQuickCash(Money.fromMajor(note)) },
                label = { Text("৳$note") }
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PaymentMethodChips(selected: PaymentMethod, onSelect: (PaymentMethod) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        PaymentMethod.entries.forEach { method ->
            FilterChip(
                selected = selected == method,
                onClick = { onSelect(method) },
                label = { Text(method.name) },
                modifier = Modifier.testTag("chip_method_${method.name}")
            )
        }
    }
}

@Composable
private fun PaymentLinesBreakdown(
    lines: List<PaymentLineInput>,
    moneyConfig: MoneyFormatConfig,
    onRemoveAt: (Int) -> Unit
) {
    lines.forEachIndexed { idx, line ->
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            val refSuffix = if (line.transactionRef.isNotBlank()) " (${line.transactionRef})" else ""
            Text("${line.method.name}$refSuffix: ${MoneyFormatter.format(line.amount, moneyConfig)}")
            IconButton(onClick = { onRemoveAt(idx) }) {
                Icon(Icons.Default.Delete, contentDescription = "Remove payment")
            }
        }
    }
}

@Composable
private fun PaymentValidationSummary(validation: SplitPaymentValidationResult, moneyConfig: MoneyFormatConfig) {
    when (validation) {
        is SplitPaymentValidationResult.Valid -> {
            Text(
                "Paid: ${MoneyFormatter.format(validation.totalPaid, moneyConfig)} · " +
                    "Change: ${MoneyFormatter.format(validation.change, moneyConfig)} · " +
                    "Due: ${MoneyFormatter.format(validation.due, moneyConfig)}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.primary
            )
        }
        is SplitPaymentValidationResult.Invalid -> {
            Text(
                validation.reason,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error
            )
        }
    }
}

@Composable
fun HoldCartDialog(onConfirm: (String, String) -> Unit, onDismiss: () -> Unit) {
    var label by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.sales_hold_cart)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = label, onValueChange = { label = it }, label = { Text("Cart Label / Table") })
                OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("Note") })
            }
        },
        confirmButton = {
            Button(onClick = { onConfirm(label, note) }) { Text(stringResource(R.string.sales_hold_cart)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.sales_cancel)) } }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CompletedSaleReceiptDialog(
    details: SaleDetails,
    shopName: String,
    moneyConfig: MoneyFormatConfig,
    onPrintThermal: () -> Unit = {},
    onPrintPdf: () -> Unit = {},
    onShareA4Pdf: () -> Unit = {},
    onDone: () -> Unit
) {
    val context = LocalContext.current
    val receiptText = remember(details) { SalesCartLogic.formatReceiptShareText(details, shopName, moneyConfig) }

    AlertDialog(
        onDismissRequest = onDone,
        title = { Text("Sale Completed · ${details.sale.invoiceNumber}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    OutlinedButton(onClick = onPrintThermal, modifier = Modifier.testTag("btn_receipt_print_thermal")) {
                        Text(stringResource(R.string.sales_print_thermal))
                    }
                    OutlinedButton(onClick = onPrintPdf, modifier = Modifier.testTag("btn_receipt_print_pdf")) {
                        Text(stringResource(R.string.sales_print_pdf))
                    }
                    OutlinedButton(onClick = onShareA4Pdf, modifier = Modifier.testTag("btn_receipt_share_pdf")) {
                        Text(stringResource(R.string.sales_share_a4_pdf))
                    }
                }
                Text(
                    text = receiptText,
                    modifier = Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState()),
                    style = MaterialTheme.typography.bodySmall
                )
            }
        },
        confirmButton = {
            Button(onClick = onDone, modifier = Modifier.testTag("btn_receipt_done")) {
                Text(stringResource(R.string.sales_new_sale))
            }
        },
        dismissButton = {
            OutlinedButton(
                onClick = {
                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, receiptText)
                    }
                    context.startActivity(Intent.createChooser(shareIntent, details.sale.invoiceNumber))
                }
            ) {
                Text(stringResource(R.string.sales_share_receipt))
            }
        }
    )
}

private fun remainingBalanceMinor(grandTotal: Money, lines: List<PaymentLineInput>): Long =
    (grandTotal.minorUnits - lines.sumOf { it.amount.minorUnits }).coerceAtLeast(0L)
