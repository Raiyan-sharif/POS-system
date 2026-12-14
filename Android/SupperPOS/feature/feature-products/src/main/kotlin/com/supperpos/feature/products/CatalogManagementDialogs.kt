package com.supperpos.feature.products

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.supperpos.core.data.catalog.ProductImportResult
import com.supperpos.core.model.Brand
import com.supperpos.core.model.Category
import com.supperpos.core.model.Product
import com.supperpos.core.model.UnitOfMeasure
import com.supperpos.core.printing.LabelPaperFormat

@Composable
fun CategoryEditorDialog(initial: Category?, onDismiss: () -> Unit, onSave: (String?, String, String, Int) -> Unit) {
    var nameEn by remember(initial) { mutableStateOf(initial?.nameEn.orEmpty()) }
    var nameBn by remember(initial) { mutableStateOf(initial?.nameBn.orEmpty()) }
    var sortOrder by remember(initial) { mutableStateOf((initial?.sortOrder ?: 0).toString()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                stringResource(if (initial == null) R.string.products_add_category else R.string.products_edit_category)
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = nameEn, onValueChange = { nameEn = it }, label = { Text("Name (English) *") })
                OutlinedTextField(value = nameBn, onValueChange = { nameBn = it }, label = { Text("Name (Bangla)") })
                OutlinedTextField(
                    value = sortOrder,
                    onValueChange = { sortOrder = it },
                    label = { Text("Sort order") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                )
            }
        },
        confirmButton = {
            Button(onClick = { onSave(initial?.id, nameEn, nameBn, sortOrder.toIntOrNull() ?: 0) }) {
                Text(stringResource(R.string.products_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.products_cancel)) }
        }
    )
}

@Composable
fun UnitEditorDialog(
    initial: UnitOfMeasure?,
    onDismiss: () -> Unit,
    onSave: (String?, String, String, Boolean) -> Unit
) {
    var name by remember(initial) { mutableStateOf(initial?.name.orEmpty()) }
    var shortName by remember(initial) { mutableStateOf(initial?.shortName.orEmpty()) }
    var allowDecimal by remember(initial) { mutableStateOf(initial?.allowDecimal ?: false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(stringResource(if (initial == null) R.string.products_add_unit else R.string.products_edit_unit))
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Unit Name *") })
                OutlinedTextField(
                    value = shortName,
                    onValueChange = { shortName = it },
                    label = { Text("Short Name * (e.g. kg, pcs)") }
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Allow decimal qty")
                    Switch(checked = allowDecimal, onCheckedChange = { allowDecimal = it })
                }
            }
        },
        confirmButton = {
            Button(onClick = { onSave(initial?.id, name, shortName, allowDecimal) }) {
                Text(stringResource(R.string.products_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.products_cancel)) }
        }
    )
}

@Composable
fun BrandEditorDialog(initial: Brand?, onDismiss: () -> Unit, onSave: (String?, String, Boolean) -> Unit) {
    var name by remember(initial) { mutableStateOf(initial?.name.orEmpty()) }
    var isActive by remember(initial) { mutableStateOf(initial?.isActive ?: true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(stringResource(if (initial == null) R.string.products_add_brand else R.string.products_edit_brand))
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Brand Name *") })
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(stringResource(R.string.products_toggle_active))
                    Switch(checked = isActive, onCheckedChange = { isActive = it })
                }
            }
        },
        confirmButton = {
            Button(onClick = { onSave(initial?.id, name, isActive) }) {
                Text(stringResource(R.string.products_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.products_cancel)) }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ImportExportDialog(
    importResult: ProductImportResult?,
    onExport: (ExportPayloadKind) -> Unit,
    onImportBytes: (ByteArray, Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val bytes = ProductFileActions.readBytesFromUri(context, uri)
            val mime = context.contentResolver.getType(uri).orEmpty()
            val isXlsx = mime.contains("spreadsheet") || uri.toString().endsWith(".xlsx", ignoreCase = true)
            if (bytes != null) {
                onImportBytes(bytes, isXlsx)
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.products_import_title)) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(onClick = { onExport(ExportPayloadKind.CSV_TEMPLATE) }) {
                        Text(stringResource(R.string.products_download_csv_template))
                    }
                    OutlinedButton(onClick = { onExport(ExportPayloadKind.XLSX_TEMPLATE) }) {
                        Text(stringResource(R.string.products_download_xlsx_template))
                    }
                    Button(
                        onClick = {
                            filePicker.launch(
                                arrayOf(
                                    "text/csv",
                                    "text/comma-separated-values",
                                    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                                    "*/*"
                                )
                            )
                        }
                    ) {
                        Text(stringResource(R.string.products_import_file))
                    }
                    OutlinedButton(onClick = { onExport(ExportPayloadKind.CATALOG_CSV) }) {
                        Text(stringResource(R.string.products_export_csv))
                    }
                    OutlinedButton(onClick = { onExport(ExportPayloadKind.CATALOG_XLSX) }) {
                        Text(stringResource(R.string.products_export_xlsx))
                    }
                }
                ImportResultSummaryCard(importResult = importResult, onExportErrors = {
                    onExport(ExportPayloadKind.ERROR_REPORT_CSV)
                })
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.products_cancel)) }
        }
    )
}

@Composable
private fun ImportResultSummaryCard(importResult: ProductImportResult?, onExportErrors: () -> Unit) {
    if (importResult == null) return
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            "Rows: ${importResult.totalDataRows} · Created: ${importResult.createdCount} · " +
                "Updated: ${importResult.updatedCount} · Errors: ${importResult.failedCount}",
            style = MaterialTheme.typography.bodyMedium
        )
        importResult.errors.take(5).forEach { err ->
            Text(
                "Row ${err.rowNumber} (${err.sku.ifBlank { "-" }}): ${err.message}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error
            )
        }
        if (importResult.errors.isNotEmpty()) {
            OutlinedButton(onClick = onExportErrors) {
                Text(stringResource(R.string.products_export_errors))
            }
        }
    }
}

@Composable
fun LabelPrintDialog(
    products: List<Product>,
    onPrint: (List<Pair<Product, Int>>, LabelPaperFormat, Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    var format by remember { mutableStateOf(LabelPaperFormat.A4_SHEET) }
    val selectedIds = remember {
        mutableStateMapOf<String, Boolean>().apply {
            products.take(10).forEach { put(it.id, true) }
        }
    }
    var copiesText by remember { mutableStateOf("1") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.products_labels_title)) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = format == LabelPaperFormat.A4_SHEET,
                        onClick = { format = LabelPaperFormat.A4_SHEET },
                        label = { Text(stringResource(R.string.products_label_a4)) }
                    )
                    FilterChip(
                        selected = format == LabelPaperFormat.THERMAL_58MM,
                        onClick = { format = LabelPaperFormat.THERMAL_58MM },
                        label = { Text(stringResource(R.string.products_label_thermal)) }
                    )
                }
                OutlinedTextField(
                    value = copiesText,
                    onValueChange = { copiesText = it },
                    label = { Text("Copies per product") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true
                )
                products.forEach { product ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = selectedIds[product.id] == true,
                            onCheckedChange = { checked -> selectedIds[product.id] = checked }
                        )
                        Text("${product.nameEn} (${product.primaryBarcode.ifBlank { product.sku }})")
                    }
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = {
                        val copies = copiesText.toIntOrNull()?.coerceIn(1, 50) ?: 1
                        val items = products.filter { selectedIds[it.id] == true }.map { it to copies }
                        if (items.isNotEmpty()) onPrint(items, format, false)
                    }
                ) {
                    Text(stringResource(R.string.products_label_share))
                }
                Button(
                    onClick = {
                        val copies = copiesText.toIntOrNull()?.coerceIn(1, 50) ?: 1
                        val items = products.filter { selectedIds[it.id] == true }.map { it to copies }
                        if (items.isNotEmpty()) onPrint(items, format, true)
                    }
                ) {
                    Text(stringResource(R.string.products_label_print))
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.products_cancel)) }
        }
    )
}
