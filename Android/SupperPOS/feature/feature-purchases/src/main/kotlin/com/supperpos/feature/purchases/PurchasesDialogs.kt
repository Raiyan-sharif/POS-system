package com.supperpos.feature.purchases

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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.supperpos.core.common.MoneyFormatConfig
import com.supperpos.core.common.MoneyFormatter
import com.supperpos.core.model.PaymentMethod
import com.supperpos.core.model.Product
import com.supperpos.core.model.Purchase
import com.supperpos.core.model.PurchaseStatus
import com.supperpos.core.model.Supplier
import com.supperpos.core.model.SupplierLedgerEntry

@Composable
fun SupplierEditorDialog(initial: SupplierEditorState, onSave: (SupplierEditorState) -> Unit, onDismiss: () -> Unit) {
    var name by remember(initial) { mutableStateOf(initial.name) }
    var phone by remember(initial) { mutableStateOf(initial.phone) }
    var address by remember(initial) { mutableStateOf(initial.address) }
    var opening by remember(initial) { mutableStateOf(initial.openingBalanceText) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial.id == null) "Add Supplier" else "Edit Supplier") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Supplier Name *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("input_supplier_name")
                )
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it },
                    label = { Text("Phone") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("input_supplier_phone")
                )
                OutlinedTextField(
                    value = address,
                    onValueChange = { address = it },
                    label = { Text("Address") },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = opening,
                    onValueChange = { opening = it },
                    label = { Text("Opening Payable Balance") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(initial.copy(name = name, phone = phone, address = address, openingBalanceText = opening))
                },
                modifier = Modifier.testTag("btn_save_supplier")
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

private data class PurchaseDialogFormState(
    val selectedSupplier: String = "",
    val refNo: String = "",
    val receiveNow: Boolean = true,
    val paidText: String = "0",
    val method: PaymentMethod = PaymentMethod.CASH,
    val note: String = "",
    val selectedProduct: Product? = null,
    val draft: PurchaseDraftLine = PurchaseDraftLine("", "", "10", "100"),
    val lines: List<PurchaseDraftLine> = emptyList()
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CreatePurchaseDialog(
    suppliers: List<Supplier>,
    products: List<Product>,
    onSubmit: (PurchaseFormSubmit) -> Unit,
    onDismiss: () -> Unit
) {
    val firstProd = products.firstOrNull()
    var form by remember {
        mutableStateOf(
            PurchaseDialogFormState(
                selectedSupplier = suppliers.firstOrNull()?.id ?: "",
                selectedProduct = firstProd,
                draft = PurchaseDraftLine(
                    productId = firstProd?.id.orEmpty(),
                    productName = firstProd?.nameEn.orEmpty(),
                    qtyText = "10",
                    unitCostText = firstProd?.costPrice?.toMajorBigDecimal()?.toPlainString() ?: "100"
                )
            )
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New Purchase / GRN") },
        text = {
            CreatePurchaseDialogBody(
                suppliers = suppliers,
                products = products,
                form = form,
                onFormChange = { form = it }
            )
        },
        confirmButton = {
            val effectiveLines = form.lines.ifEmpty {
                if (form.selectedProduct != null) listOf(form.draft) else emptyList()
            }
            Button(
                onClick = {
                    onSubmit(
                        PurchaseFormSubmit(
                            supplierId = form.selectedSupplier,
                            referenceNumber = form.refNo,
                            receiveImmediately = form.receiveNow,
                            paidAmountText = form.paidText,
                            method = form.method,
                            note = form.note,
                            lines = effectiveLines
                        )
                    )
                },
                enabled = form.selectedSupplier.isNotBlank() && effectiveLines.isNotEmpty(),
                modifier = Modifier.testTag("btn_submit_purchase")
            ) { Text(if (form.receiveNow) "Receive GRN" else "Save PO") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun CreatePurchaseDialogBody(
    suppliers: List<Supplier>,
    products: List<Product>,
    form: PurchaseDialogFormState,
    onFormChange: (PurchaseDialogFormState) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        PurchaseSupplierAndRefSection(
            suppliers,
            form.selectedSupplier,
            { onFormChange(form.copy(selectedSupplier = it)) },
            form.refNo,
            { onFormChange(form.copy(refNo = it)) }
        )
        PurchaseLineBuilderSection(
            products = products,
            selectedProduct = form.selectedProduct,
            onSelectProduct = { prod ->
                onFormChange(
                    form.copy(
                        selectedProduct = prod,
                        draft = form.draft.copy(
                            productId = prod.id,
                            productName = prod.nameEn,
                            unitCostText = prod.costPrice.toMajorBigDecimal().toPlainString()
                        )
                    )
                )
            },
            draft = form.draft,
            onDraftChange = { onFormChange(form.copy(draft = it)) },
            lines = form.lines,
            onAddLine = {
                if (form.selectedProduct != null) onFormChange(form.copy(lines = form.lines + form.draft))
            }
        )
        HorizontalDivider()
        PurchasePaymentOptionsSection(
            receiveNow = form.receiveNow,
            onReceiveChange = { onFormChange(form.copy(receiveNow = it)) },
            paidText = form.paidText,
            onPaidChange = { onFormChange(form.copy(paidText = it)) },
            method = form.method,
            onMethodChange = { onFormChange(form.copy(method = it)) },
            note = form.note,
            onNoteChange = { onFormChange(form.copy(note = it)) }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PurchaseSupplierAndRefSection(
    suppliers: List<Supplier>,
    selectedSupplier: String,
    onSelectSupplier: (String) -> Unit,
    refNo: String,
    onRefChange: (String) -> Unit
) {
    Text("Supplier *", style = MaterialTheme.typography.labelMedium)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        suppliers.forEach { sup ->
            FilterChip(
                selected = selectedSupplier == sup.id,
                onClick = { onSelectSupplier(sup.id) },
                label = { Text(sup.name) },
                modifier = Modifier.testTag("chip_pur_supplier_${sup.name}")
            )
        }
    }
    OutlinedTextField(
        value = refNo,
        onValueChange = onRefChange,
        label = { Text("PO / Invoice Ref") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PurchaseLineBuilderSection(
    products: List<Product>,
    selectedProduct: Product?,
    onSelectProduct: (Product) -> Unit,
    draft: PurchaseDraftLine,
    onDraftChange: (PurchaseDraftLine) -> Unit,
    lines: List<PurchaseDraftLine>,
    onAddLine: () -> Unit
) {
    Text("Add Item", style = MaterialTheme.typography.labelMedium)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        products.take(8).forEach { prod ->
            FilterChip(
                selected = selectedProduct?.id == prod.id,
                onClick = { onSelectProduct(prod) },
                label = { Text(prod.nameEn) }
            )
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = draft.qtyText,
            onValueChange = { onDraftChange(draft.copy(qtyText = it)) },
            label = { Text("Qty") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier.weight(1f)
        )
        OutlinedTextField(
            value = draft.unitCostText,
            onValueChange = { onDraftChange(draft.copy(unitCostText = it)) },
            label = { Text("Unit Cost") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier.weight(1f)
        )
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = draft.batchNumber,
            onValueChange = { onDraftChange(draft.copy(batchNumber = it)) },
            label = { Text("Batch #") },
            modifier = Modifier.weight(1f)
        )
        OutlinedTextField(
            value = draft.expiryDaysText,
            onValueChange = { onDraftChange(draft.copy(expiryDaysText = it)) },
            label = { Text("Exp Days") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.weight(1f)
        )
    }
    OutlinedButton(onClick = onAddLine, modifier = Modifier.testTag("btn_add_purchase_line")) {
        Text("+ Add Line (${lines.size})")
    }
    lines.forEach { l ->
        Text("• ${l.productName}: ${l.qtyText} @ ${l.unitCostText}", style = MaterialTheme.typography.bodySmall)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PurchasePaymentOptionsSection(
    receiveNow: Boolean,
    onReceiveChange: (Boolean) -> Unit,
    paidText: String,
    onPaidChange: (String) -> Unit,
    method: PaymentMethod,
    onMethodChange: (PaymentMethod) -> Unit,
    note: String,
    onNoteChange: (String) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("Receive goods now (GRN)")
        Switch(checked = receiveNow, onCheckedChange = onReceiveChange)
    }
    if (receiveNow) {
        OutlinedTextField(
            value = paidText,
            onValueChange = onPaidChange,
            label = { Text("Paid Now") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier.fillMaxWidth()
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(PaymentMethod.CASH, PaymentMethod.BANK_TRANSFER, PaymentMethod.BKASH).forEach { m ->
                FilterChip(selected = method == m, onClick = { onMethodChange(m) }, label = { Text(m.name) })
            }
        }
    }
    OutlinedTextField(value = note, onValueChange = onNoteChange, label = { Text("Note") })
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SupplierPaymentDialog(
    supplier: Supplier,
    moneyConfig: MoneyFormatConfig,
    onSubmit: (String, PaymentMethod, String) -> Unit,
    onDismiss: () -> Unit
) {
    var amountText by remember { mutableStateOf("") }
    var method by remember { mutableStateOf(PaymentMethod.CASH) }
    var note by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Pay Supplier · ${supplier.name}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Payable: ${MoneyFormatter.format(supplier.payableBalance, moneyConfig)}")
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it },
                    label = { Text("Payment Amount *") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("input_sup_pay_amount")
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(PaymentMethod.CASH, PaymentMethod.BANK_TRANSFER, PaymentMethod.BKASH).forEach { m ->
                        FilterChip(selected = method == m, onClick = { method = m }, label = { Text(m.name) })
                    }
                }
                OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("Note / Ref") })
            }
        },
        confirmButton = {
            Button(
                onClick = { onSubmit(amountText, method, note) },
                modifier = Modifier.testTag("btn_confirm_sup_pay")
            ) { Text("Record Payment") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
fun PurchaseDetailsDialog(
    purchase: Purchase,
    moneyConfig: MoneyFormatConfig,
    onReceive: (String, PaymentMethod) -> Unit,
    onReturnFull: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var paidText by remember { mutableStateOf("0") }
    var returnNote by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${purchase.referenceNumber} · ${purchase.status.name}") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text("Supplier: ${purchase.supplierName}")
                Text("Total: ${MoneyFormatter.format(purchase.totalAmount, moneyConfig)}", fontWeight = FontWeight.Bold)
                Text("Paid: ${MoneyFormatter.format(purchase.paidAmount, moneyConfig)}")
                HorizontalDivider()
                purchase.items.forEach { item ->
                    Text(
                        "${item.productName}: ${item.quantity} x ${MoneyFormatter.format(
                            item.unitCost,
                            moneyConfig
                        )} = " +
                            MoneyFormatter.format(item.lineTotal, moneyConfig),
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                if (purchase.status == PurchaseStatus.ORDERED) {
                    OutlinedTextField(
                        value = paidText,
                        onValueChange = { paidText = it },
                        label = { Text("Paid on GRN") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                    )
                }
                if (purchase.status == PurchaseStatus.RECEIVED) {
                    OutlinedTextField(
                        value = returnNote,
                        onValueChange = { returnNote = it },
                        label = { Text("Return Reason") }
                    )
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (purchase.status == PurchaseStatus.ORDERED) {
                    Button(onClick = { onReceive(paidText, PaymentMethod.CASH) }) { Text("Receive GRN") }
                } else if (purchase.status == PurchaseStatus.RECEIVED) {
                    OutlinedButton(onClick = { onReturnFull(returnNote) }) { Text("Return Goods") }
                }
                TextButton(onClick = onDismiss) { Text("Close") }
            }
        }
    )
}

@Composable
fun SupplierLedgerDialog(
    supplier: Supplier,
    entries: List<SupplierLedgerEntry>,
    moneyConfig: MoneyFormatConfig,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${supplier.name} · Ledger") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    "Payable: ${MoneyFormatter.format(supplier.payableBalance, moneyConfig)}",
                    fontWeight = FontWeight.Bold
                )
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
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}
