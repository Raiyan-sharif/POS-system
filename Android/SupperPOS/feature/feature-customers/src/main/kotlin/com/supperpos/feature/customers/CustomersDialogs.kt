package com.supperpos.feature.customers

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.supperpos.core.common.MoneyFormatConfig
import com.supperpos.core.common.MoneyFormatter
import com.supperpos.core.model.Customer
import com.supperpos.core.model.CustomerGroup
import com.supperpos.core.model.CustomerLedgerEntry
import com.supperpos.core.model.LoyaltyTransaction
import com.supperpos.core.model.PaymentMethod
import com.supperpos.core.printing.ReceiptPdfFormat
import com.supperpos.core.printing.ReceiptPdfGenerator
import java.io.File

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CustomerEditorDialog(
    initial: CustomerEditorState,
    groups: List<CustomerGroup>,
    onSave: (CustomerEditorState) -> Unit,
    onDismiss: () -> Unit
) {
    var form by remember(initial) { mutableStateOf(initial) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial.id == null) "Add Customer" else "Edit Customer") },
        text = {
            CustomerEditorFormBody(
                form = form,
                groups = groups,
                onUpdate = { form = it }
            )
        },
        confirmButton = {
            Button(
                onClick = { onSave(form) },
                modifier = Modifier.testTag("btn_save_customer")
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CustomerEditorFormBody(
    form: CustomerEditorState,
    groups: List<CustomerGroup>,
    onUpdate: (CustomerEditorState) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        OutlinedTextField(
            value = form.name,
            onValueChange = { onUpdate(form.copy(name = it)) },
            label = { Text("Customer Name *") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("input_cust_name")
        )
        OutlinedTextField(
            value = form.phone,
            onValueChange = { onUpdate(form.copy(phone = it)) },
            label = { Text("Phone (01XXXXXXXXX)") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("input_cust_phone")
        )
        OutlinedTextField(
            value = form.address,
            onValueChange = { onUpdate(form.copy(address = it)) },
            label = { Text("Address") },
            modifier = Modifier.fillMaxWidth()
        )
        if (groups.isNotEmpty()) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(
                    selected = form.groupId == null,
                    onClick = { onUpdate(form.copy(groupId = null)) },
                    label = { Text("General") }
                )
                groups.forEach { g ->
                    FilterChip(
                        selected = form.groupId == g.id,
                        onClick = { onUpdate(form.copy(groupId = g.id)) },
                        label = { Text(g.name) }
                    )
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = form.creditLimitText,
                onValueChange = { onUpdate(form.copy(creditLimitText = it)) },
                label = { Text("Credit Limit") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = form.openingDueText,
                onValueChange = { onUpdate(form.copy(openingDueText = it)) },
                label = { Text("Opening Due") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.weight(1f).testTag("input_cust_opening_due")
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CollectDueDialog(
    customer: Customer,
    moneyConfig: MoneyFormatConfig,
    onSubmit: (String, PaymentMethod, String) -> Unit,
    onDismiss: () -> Unit
) {
    var amountText by remember { mutableStateOf("") }
    var method by remember { mutableStateOf(PaymentMethod.CASH) }
    var note by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Collect Due · ${customer.name}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Current Due: ${MoneyFormatter.format(customer.currentDue, moneyConfig)}",
                    fontWeight = FontWeight.Bold
                )
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it },
                    label = { Text("Amount Collected *") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("input_collect_due_amount")
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(
                        PaymentMethod.CASH,
                        PaymentMethod.BKASH,
                        PaymentMethod.NAGAD,
                        PaymentMethod.BANK_TRANSFER
                    ).forEach { m ->
                        FilterChip(selected = method == m, onClick = { method = m }, label = { Text(m.name) })
                    }
                }
                OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("Note") })
            }
        },
        confirmButton = {
            Button(
                onClick = { onSubmit(amountText, method, note) },
                modifier = Modifier.testTag("btn_confirm_collect_due")
            ) { Text("Collect Payment") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
fun LoyaltyAdjustDialog(customer: Customer, onSubmit: (Long, String) -> Unit, onDismiss: () -> Unit) {
    var isEarn by remember { mutableStateOf(true) }
    var pointsText by remember { mutableStateOf("10") }
    var note by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Loyalty Points · ${customer.name}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Available Points: ${customer.loyaltyPoints}", fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = isEarn, onClick = { isEarn = true }, label = { Text("Earn (+)") })
                    FilterChip(selected = !isEarn, onClick = { isEarn = false }, label = { Text("Redeem (-)") })
                }
                OutlinedTextField(
                    value = pointsText,
                    onValueChange = { pointsText = it },
                    label = { Text("Points *") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true
                )
                OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("Note") })
            }
        },
        confirmButton = {
            val pts = pointsText.trim().toLongOrNull() ?: 0L
            Button(
                onClick = { onSubmit(if (isEarn) pts else -pts, note) },
                enabled = pts > 0L
            ) { Text("Apply") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CustomerLedgerDialog(
    shopName: String,
    customer: Customer,
    entries: List<CustomerLedgerEntry>,
    loyalty: List<LoyaltyTransaction>,
    moneyConfig: MoneyFormatConfig,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val pdfGenerator = remember { ReceiptPdfGenerator() }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${customer.name} · Baki Ledger") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().heightIn(max = 380.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text("Due: ${MoneyFormatter.format(customer.currentDue, moneyConfig)}", fontWeight = FontWeight.Bold)
                Text("Loyalty Points: ${customer.loyaltyPoints}", style = MaterialTheme.typography.bodySmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(
                        onClick = {
                            val reminder = CustomerStatementHelper.buildDueReminderText(shopName, customer, moneyConfig)
                            val intent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, reminder)
                            }
                            context.startActivity(Intent.createChooser(intent, "Send Reminder"))
                        }
                    ) { Text(stringResource(R.string.cust_send_reminder)) }
                    OutlinedButton(
                        onClick = {
                            val doc = CustomerStatementHelper.buildStatementDocument(
                                shopName,
                                customer,
                                entries,
                                moneyConfig
                            )
                            val file = pdfGenerator.generateToFile(
                                doc,
                                ReceiptPdfFormat.A4_INVOICE,
                                File(context.cacheDir, "receipts/statement_${customer.id}.pdf")
                            )
                            pdfGenerator.sharePdf(context, file, "${customer.name} Statement")
                        }
                    ) { Text(stringResource(R.string.cust_share_statement)) }
                }
                HorizontalDivider()
                entries.forEach { entry ->
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(entry.entryType, style = MaterialTheme.typography.bodyMedium)
                            Text(entry.note, style = MaterialTheme.typography.bodySmall)
                        }
                        Text(MoneyFormatter.format(entry.amount, moneyConfig), fontWeight = FontWeight.Medium)
                    }
                }
                if (loyalty.isNotEmpty()) {
                    HorizontalDivider()
                    Text("Loyalty History", style = MaterialTheme.typography.labelMedium)
                    loyalty.take(10).forEach { tx ->
                        Text("${if (tx.pointsDelta > 0) "+" else ""}${tx.pointsDelta} pts · ${tx.note}")
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}
