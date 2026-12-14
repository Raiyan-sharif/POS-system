package com.supperpos.feature.sales

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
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
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.supperpos.core.common.Money
import com.supperpos.core.common.MoneyFormatConfig
import com.supperpos.core.common.MoneyFormatter
import com.supperpos.core.model.HeldCart
import com.supperpos.core.model.PaymentMethod
import com.supperpos.core.model.Sale
import com.supperpos.core.model.SaleDetails
import com.supperpos.core.model.usecase.ReturnLineRequest
import com.supperpos.core.model.usecase.ShiftSummaryReport

@Composable
fun HeldCartsPane(heldCarts: List<HeldCart>, onResume: (HeldCart) -> Unit, onDelete: (String) -> Unit) {
    if (heldCarts.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("No held carts", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        return
    }
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items(heldCarts, key = { it.id }) { cart ->
            Card(modifier = Modifier.fillMaxWidth().clickable { onResume(cart) }) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(cart.label, style = MaterialTheme.typography.titleMedium)
                        Text("${cart.items.size} items · ${cart.note}", style = MaterialTheme.typography.bodySmall)
                    }
                    Row {
                        Button(onClick = { onResume(cart) }) { Text("Resume") }
                        IconButton(onClick = { onDelete(cart.id) }) {
                            Icon(Icons.Default.Delete, contentDescription = "Delete held cart")
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SalesHistoryPane(
    sales: List<Sale>,
    moneyConfig: MoneyFormatConfig,
    onSearchInvoice: (String) -> Unit,
    onSelectSale: (Sale) -> Unit
) {
    var invoiceQuery by remember { mutableStateOf("") }
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = invoiceQuery,
                onValueChange = { invoiceQuery = it },
                label = { Text("Search invoice #") },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            Button(onClick = { if (invoiceQuery.isNotBlank()) onSearchInvoice(invoiceQuery.trim()) }) {
                Text("Find")
            }
        }
        val filtered = sales.filter {
            invoiceQuery.isBlank() || it.invoiceNumber.contains(invoiceQuery, ignoreCase = true)
        }
        LazyColumn(
            contentPadding = PaddingValues(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(filtered, key = { it.id }) { sale ->
                Card(modifier = Modifier.fillMaxWidth().clickable { onSelectSale(sale) }) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text(sale.invoiceNumber, fontWeight = FontWeight.Bold)
                            Text(
                                if (sale.isVoided) {
                                    "VOIDED"
                                } else {
                                    "Paid: ${MoneyFormatter.format(
                                        sale.paid,
                                        moneyConfig
                                    )}"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = if (sale.isVoided) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                        Text(MoneyFormatter.format(sale.grandTotal, moneyConfig), fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SaleDetailsDialog(
    details: SaleDetails,
    shopName: String,
    moneyConfig: MoneyFormatConfig,
    onOpenReturn: () -> Unit,
    onOpenVoid: () -> Unit,
    onPrintThermal: () -> Unit = {},
    onPrintPdf: () -> Unit = {},
    onShareA4Pdf: () -> Unit = {},
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(details.sale.invoiceNumber) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    OutlinedButton(onClick = onPrintThermal) { Text(stringResource(R.string.sales_print_thermal)) }
                    OutlinedButton(onClick = onPrintPdf) { Text(stringResource(R.string.sales_print_pdf)) }
                    OutlinedButton(onClick = onShareA4Pdf) { Text(stringResource(R.string.sales_share_a4_pdf)) }
                }
                Text(
                    text = SalesCartLogic.formatReceiptShareText(details, shopName, moneyConfig),
                    modifier = Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState()),
                    style = MaterialTheme.typography.bodySmall
                )
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!details.sale.isVoided) {
                    OutlinedButton(onClick = onOpenReturn) {
                        Text(stringResource(R.string.sales_return_items))
                    }
                    if (details.returns.isEmpty()) {
                        OutlinedButton(onClick = onOpenVoid) {
                            Text(stringResource(R.string.sales_void_sale), color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
                TextButton(onClick = onDismiss) { Text("Close") }
            }
        }
    )
}

@Composable
fun ReturnItemsDialog(
    details: SaleDetails,
    onSubmit: (List<ReturnLineRequest>, PaymentMethod, String) -> Unit,
    onDismiss: () -> Unit
) {
    val selectedQty = remember { mutableStateMapOf<String, String>() }
    val restockFlags = remember { mutableStateMapOf<String, Boolean>() }
    var refundMethod by remember { mutableStateOf(PaymentMethod.CASH) }
    var reason by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${stringResource(R.string.sales_return_items)} · ${details.sale.invoiceNumber}") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().heightIn(max = 400.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                details.items.forEach { item ->
                    val maxRet = (item.quantity - (details.returnedQtyBySaleItemId[item.id] ?: 0.0)).coerceAtLeast(0.0)
                    ReturnLineEditorRow(
                        itemName = item.productName,
                        maxQty = maxRet,
                        qtyText = selectedQty[item.id].orEmpty(),
                        restock = restockFlags[item.id] ?: true,
                        onCheckedChange = { checked -> selectedQty[item.id] = if (checked) maxRet.toString() else "" },
                        onQtyChange = { selectedQty[item.id] = it },
                        onRestockChange = { restockFlags[item.id] = it }
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(PaymentMethod.CASH, PaymentMethod.STORE_CREDIT, PaymentMethod.DUE).forEach { m ->
                        FilterChip(selected = refundMethod == m, onClick = {
                            refundMethod = m
                        }, label = { Text(m.name) })
                    }
                }
                OutlinedTextField(value = reason, onValueChange = { reason = it }, label = { Text("Return reason") })
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val lines = details.items.mapNotNull { item ->
                        val qty = selectedQty[item.id]?.toDoubleOrNull()?.takeIf { it > 0.0 } ?: return@mapNotNull null
                        ReturnLineRequest(item.id, qty, restockFlags[item.id] ?: true)
                    }
                    onSubmit(lines, refundMethod, reason)
                }
            ) { Text("Submit Return") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.sales_cancel)) } }
    )
}

@Composable
private fun ReturnLineEditorRow(
    itemName: String,
    maxQty: Double,
    qtyText: String,
    restock: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    onQtyChange: (String) -> Unit,
    onRestockChange: (Boolean) -> Unit
) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Checkbox(checked = (qtyText.toDoubleOrNull() ?: 0.0) > 0.0, onCheckedChange = onCheckedChange)
        Column(modifier = Modifier.weight(1f)) {
            Text("$itemName (Max $maxQty)")
            OutlinedTextField(
                value = qtyText,
                onValueChange = onQtyChange,
                label = { Text("Return qty") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Restock", style = MaterialTheme.typography.bodySmall)
                Switch(checked = restock, onCheckedChange = onRestockChange)
            }
        }
    }
}

@Composable
fun VoidSaleDialog(onConfirm: (String) -> Unit, onDismiss: () -> Unit) {
    var reason by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.sales_void_sale)) },
        text = {
            OutlinedTextField(
                value = reason,
                onValueChange = { reason = it },
                label = { Text("Void reason *") },
                singleLine = true
            )
        },
        confirmButton = {
            Button(onClick = { onConfirm(reason) }, enabled = reason.isNotBlank()) {
                Text(stringResource(R.string.sales_void_sale))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.sales_cancel)) } }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ShiftRegisterPane(state: SalesUiState, moneyConfig: MoneyFormatConfig, onEvent: (SalesUiEvent) -> Unit) {
    val shift = state.activeShift
    val report = state.shiftSummary
    Column(
        modifier = Modifier.fillMaxSize().padding(16.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (shift == null) {
            Text("No open shift for this branch.", style = MaterialTheme.typography.titleMedium)
            Button(onClick = { onEvent(SalesUiEvent.SetOpenShiftVisible(true)) }) {
                Text(stringResource(R.string.sales_open_shift))
            }
        } else {
            Text("Active Shift (X-Report)", style = MaterialTheme.typography.titleLarge)
            if (report != null) {
                ShiftSummaryCard(report = report, moneyConfig = moneyConfig)
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                OutlinedButton(onClick = { onEvent(SalesUiEvent.SetCashMovementVisible(true)) }) {
                    Text(stringResource(R.string.sales_cash_in_out))
                }
                OutlinedButton(onClick = { onEvent(SalesUiEvent.PrintShiftReport(isZReport = false)) }) {
                    Text(stringResource(R.string.sales_print_x_report))
                }
                OutlinedButton(onClick = { onEvent(SalesUiEvent.KickCashDrawer) }) {
                    Text(stringResource(R.string.sales_open_drawer))
                }
                Button(onClick = { onEvent(SalesUiEvent.SetCloseShiftVisible(true)) }) {
                    Text(stringResource(R.string.sales_close_shift))
                }
            }
        }
    }
}

@Composable
private fun ShiftSummaryCard(report: ShiftSummaryReport, moneyConfig: MoneyFormatConfig) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Opening Cash: ${MoneyFormatter.format(report.openingCash, moneyConfig)}")
            Text(
                "Gross Sales (${report.totalSalesCount} bills): ${MoneyFormatter.format(
                    report.grossSales,
                    moneyConfig
                )}"
            )
            Text("Returns: -${MoneyFormatter.format(report.totalReturns, moneyConfig)}")
            Text("Net Sales: ${MoneyFormatter.format(report.netSales, moneyConfig)}", fontWeight = FontWeight.Bold)
            Text(
                "Cash In: +${MoneyFormatter.format(report.cashIn, moneyConfig)} · " +
                    "Out: -${MoneyFormatter.format(report.cashOut, moneyConfig)}"
            )
            Text(
                "Expected Cash in Drawer: ${MoneyFormatter.format(report.expectedCashInDrawer, moneyConfig)}",
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            report.paymentTotals.filterValues { it.minorUnits > 0L }.forEach { (method, total) ->
                Text("  • ${method.name}: ${MoneyFormatter.format(total, moneyConfig)}")
            }
        }
    }
}

@Composable
fun OpenShiftDialog(onConfirm: (String, String) -> Unit, onDismiss: () -> Unit) {
    var openingCash by remember { mutableStateOf("0") }
    var note by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.sales_open_shift)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = openingCash,
                    onValueChange = { openingCash = it },
                    label = { Text("Opening Cash") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true
                )
                OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("Note") })
            }
        },
        confirmButton = {
            Button(onClick = { onConfirm(openingCash, note) }) { Text(stringResource(R.string.sales_open_shift)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.sales_cancel)) } }
    )
}

@Composable
fun CloseShiftZReportDialog(
    report: ShiftSummaryReport?,
    moneyConfig: MoneyFormatConfig,
    onConfirm: (String, String) -> Unit,
    onDismiss: () -> Unit
) {
    var countedCashText by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    val counted = Money.parseMajorOrNull(countedCashText)
    val overShort = if (counted != null && report != null) {
        Money(counted.minorUnits - report.expectedCashInDrawer.minorUnits)
    } else {
        null
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.sales_close_shift)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                report?.let {
                    Text("Expected Cash: ${MoneyFormatter.format(it.expectedCashInDrawer, moneyConfig)}")
                }
                OutlinedTextField(
                    value = countedCashText,
                    onValueChange = { countedCashText = it },
                    label = { Text("Counted Cash *") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true
                )
                overShort?.let {
                    val color = if (it.minorUnits == 0L) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.error
                    }
                    Text(
                        "Over / Short: ${MoneyFormatter.format(it, moneyConfig)}",
                        color = color
                    )
                }
                OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("Closing note") })
            }
        },
        confirmButton = {
            Button(onClick = { onConfirm(countedCashText, note) }, enabled = counted != null) {
                Text(stringResource(R.string.sales_close_shift))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.sales_cancel)) } }
    )
}

@Composable
fun CashMovementDialog(onConfirm: (Boolean, String, String) -> Unit, onDismiss: () -> Unit) {
    var isCashIn by remember { mutableStateOf(false) }
    var amountText by remember { mutableStateOf("") }
    var reason by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.sales_cash_in_out)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = isCashIn, onClick = { isCashIn = true }, label = { Text("Cash In (+)") })
                    FilterChip(selected = !isCashIn, onClick = { isCashIn = false }, label = { Text("Cash Out (-)") })
                }
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it },
                    label = { Text("Amount *") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true
                )
                OutlinedTextField(value = reason, onValueChange = { reason = it }, label = { Text("Reason *") })
            }
        },
        confirmButton = {
            Button(onClick = { onConfirm(isCashIn, amountText, reason) }) { Text(stringResource(R.string.sales_save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.sales_cancel)) } }
    )
}
