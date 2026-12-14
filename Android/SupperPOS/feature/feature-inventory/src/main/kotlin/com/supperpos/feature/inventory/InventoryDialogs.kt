package com.supperpos.feature.inventory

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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.supperpos.core.model.Branch
import com.supperpos.core.model.Product
import com.supperpos.core.model.StockMovementType

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StockAdjustmentDialog(
    product: Product,
    onConfirm: (StockMovementType, String, String) -> Unit,
    onDismiss: () -> Unit
) {
    var moveType by remember { mutableStateOf(StockMovementType.ADJUSTMENT_IN) }
    var qtyText by remember { mutableStateOf("1") }
    var reason by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Adjust Stock · ${product.nameEn}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Current Stock: ${product.currentStock}", style = MaterialTheme.typography.bodySmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(
                        StockMovementType.ADJUSTMENT_IN to "Add (+)",
                        StockMovementType.ADJUSTMENT_OUT to "Remove (-)",
                        StockMovementType.DAMAGE to "Damage (-)"
                    ).forEach { (type, label) ->
                        FilterChip(
                            selected = moveType == type,
                            onClick = { moveType = type },
                            label = { Text(label) },
                            modifier = Modifier.testTag("chip_adj_${type.name}")
                        )
                    }
                }
                OutlinedTextField(
                    value = qtyText,
                    onValueChange = { qtyText = it },
                    label = { Text("Quantity *") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("input_adj_qty")
                )
                OutlinedTextField(
                    value = reason,
                    onValueChange = { reason = it },
                    label = { Text("Reason (correction, loss, damage) *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("input_adj_reason")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(moveType, qtyText, reason) },
                enabled = reason.isNotBlank(),
                modifier = Modifier.testTag("btn_confirm_adjustment")
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
fun StockCountDialog(
    draftLines: List<StockCountDraftLine>,
    onUpdateLine: (String, String) -> Unit,
    onSubmit: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var note by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Physical Stock Count") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().heightIn(max = 380.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Count Note / Shelf") },
                    modifier = Modifier.fillMaxWidth()
                )
                draftLines.forEach { line ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(line.productName, style = MaterialTheme.typography.bodyMedium)
                            Text("System: ${line.systemQuantity}", style = MaterialTheme.typography.bodySmall)
                        }
                        OutlinedTextField(
                            value = line.countedText,
                            onValueChange = { onUpdateLine(line.productId, it) },
                            label = { Text("Counted") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(0.7f)
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { onSubmit(note) }, enabled = draftLines.isNotEmpty()) { Text("Post Differences") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StockTransferDialog(
    products: List<Product>,
    otherBranches: List<Branch>,
    onSubmit: (String, Product, String, String) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedBranchId by remember { mutableStateOf(otherBranches.firstOrNull()?.id ?: "") }
    var manualBranchId by remember { mutableStateOf("") }
    var selectedProduct by remember { mutableStateOf(products.firstOrNull()) }
    var qtyText by remember { mutableStateOf("1") }
    var note by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Send Stock Transfer") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().heightIn(max = 380.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (otherBranches.isNotEmpty()) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        otherBranches.forEach { b ->
                            FilterChip(
                                selected = selectedBranchId == b.id,
                                onClick = { selectedBranchId = b.id },
                                label = { Text("${b.name} (${b.code})") }
                            )
                        }
                    }
                } else {
                    OutlinedTextField(
                        value = manualBranchId,
                        onValueChange = {
                            manualBranchId = it
                            selectedBranchId = it
                        },
                        label = { Text("Destination Branch ID *") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Text("Product", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    products.take(8).forEach { p ->
                        FilterChip(
                            selected = selectedProduct?.id == p.id,
                            onClick = { selectedProduct = p },
                            label = { Text(p.nameEn) }
                        )
                    }
                }
                OutlinedTextField(
                    value = qtyText,
                    onValueChange = { qtyText = it },
                    label = { Text("Quantity *") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Transfer Note") },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            val product = selectedProduct
            Button(
                onClick = { if (product != null) onSubmit(selectedBranchId, product, qtyText, note) },
                enabled = product != null && selectedBranchId.isNotBlank()
            ) { Text("Send") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
