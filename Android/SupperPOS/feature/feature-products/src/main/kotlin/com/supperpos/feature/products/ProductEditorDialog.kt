package com.supperpos.feature.products

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Image
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.supperpos.core.common.MoneyFormatConfig
import com.supperpos.core.common.MoneyFormatter
import com.supperpos.core.model.ProductVariant

@Composable
fun ProductEditorDialog(state: ProductsUiState, draft: ProductEditorDraft, onEvent: (ProductsUiEvent) -> Unit) {
    val context = LocalContext.current
    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            val storedUri = ProductFileActions.copyPickedImageToInternalStorage(context, uri)
            if (storedUri != null) {
                onEvent(ProductsUiEvent.UpdateDraft { it.copy(imageUri = storedUri) })
            }
        }
    }
    var editingVariant by remember { mutableStateOf<ProductVariant?>(null) }
    var showVariantDialog by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = { onEvent(ProductsUiEvent.DismissProductEditor) },
        title = {
            Text(
                stringResource(
                    if (draft.id == null) R.string.products_add_product else R.string.products_edit_product
                )
            )
        },
        text = {
            ProductEditorBody(
                state = state,
                draft = draft,
                onEvent = onEvent,
                onPickImage = {
                    imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                },
                onAddVariant = {
                    editingVariant = null
                    showVariantDialog = true
                },
                onEditVariant = { variant ->
                    editingVariant = variant
                    showVariantDialog = true
                }
            )
        },
        confirmButton = {
            Button(
                onClick = { onEvent(ProductsUiEvent.SaveProduct) },
                modifier = Modifier.testTag("btn_save_product")
            ) {
                Text(stringResource(R.string.products_save))
            }
        },
        dismissButton = {
            TextButton(onClick = { onEvent(ProductsUiEvent.DismissProductEditor) }) {
                Text(stringResource(R.string.products_cancel))
            }
        }
    )

    if (showVariantDialog) {
        VariantEditorDialog(
            initial = editingVariant,
            onDismiss = { showVariantDialog = false },
            onSave = { name, sku, barcode, cost, sell, openingStock, isActive ->
                onEvent(
                    ProductsUiEvent.SaveVariant(
                        id = editingVariant?.id,
                        name = name,
                        sku = sku,
                        barcode = barcode,
                        costText = cost,
                        sellText = sell,
                        openingStockText = openingStock,
                        isActive = isActive
                    )
                )
                showVariantDialog = false
            }
        )
    }
}

@Composable
private fun ProductEditorBody(
    state: ProductsUiState,
    draft: ProductEditorDraft,
    onEvent: (ProductsUiEvent) -> Unit,
    onPickImage: () -> Unit,
    onAddVariant: () -> Unit,
    onEditVariant: (ProductVariant) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 520.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        ProductImageSection(
            imageUri = draft.imageUri,
            onPickClick = onPickImage,
            onRemoveClick = { onEvent(ProductsUiEvent.UpdateDraft { it.copy(imageUri = null) }) }
        )
        ProductIdentityFields(draft = draft, onEvent = onEvent)
        ProductClassificationSection(state = state, draft = draft, onEvent = onEvent)
        ProductPricingFields(draft = draft, onEvent = onEvent)
        ProductInventorySection(draft = draft, onEvent = onEvent)
        ProductVariantsSection(
            state = state,
            draft = draft,
            onAddVariant = onAddVariant,
            onEditVariant = onEditVariant,
            onDeleteVariant = { variantId -> onEvent(ProductsUiEvent.DeleteVariant(variantId)) }
        )
        if (!state.errorMessage.isNullOrBlank()) {
            Text(
                text = state.errorMessage,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}

@Composable
private fun ProductImageSection(imageUri: String?, onPickClick: () -> Unit, onRemoveClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center
        ) {
            if (!imageUri.isNullOrBlank()) {
                AsyncImage(
                    model = imageUri,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(64.dp)
                )
            } else {
                Icon(Icons.Default.Image, contentDescription = null)
            }
        }
        OutlinedButton(onClick = onPickClick) {
            Text(stringResource(R.string.products_pick_photo))
        }
        if (!imageUri.isNullOrBlank()) {
            TextButton(onClick = onRemoveClick) {
                Text(stringResource(R.string.products_remove_photo))
            }
        }
    }
}

@Composable
private fun ProductIdentityFields(draft: ProductEditorDraft, onEvent: (ProductsUiEvent) -> Unit) {
    OutlinedTextField(
        value = draft.nameEn,
        onValueChange = { value -> onEvent(ProductsUiEvent.UpdateDraft { it.copy(nameEn = value) }) },
        label = { Text(stringResource(R.string.products_field_name_en)) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth().testTag("input_product_name_en")
    )
    OutlinedTextField(
        value = draft.nameBn,
        onValueChange = { value -> onEvent(ProductsUiEvent.UpdateDraft { it.copy(nameBn = value) }) },
        label = { Text(stringResource(R.string.products_field_name_bn)) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )
    OutlinedTextField(
        value = draft.sku,
        onValueChange = { value -> onEvent(ProductsUiEvent.UpdateDraft { it.copy(sku = value) }) },
        label = { Text(stringResource(R.string.products_field_sku)) },
        singleLine = true,
        trailingIcon = {
            IconButton(
                onClick = {
                    val prefix = draft.nameEn.trim().uppercase().replace(Regex("[^A-Z0-9]"), "").take(4)
                        .ifEmpty { "SKU" }
                    val suffix = (System.currentTimeMillis() % 100_000L).toString().padStart(5, '0')
                    onEvent(ProductsUiEvent.UpdateDraft { it.copy(sku = "$prefix-$suffix") })
                }
            ) {
                Icon(Icons.Default.AutoFixHigh, contentDescription = "Auto SKU")
            }
        },
        modifier = Modifier.fillMaxWidth().testTag("input_product_sku")
    )
    OutlinedTextField(
        value = draft.primaryBarcode,
        onValueChange = { value -> onEvent(ProductsUiEvent.UpdateDraft { it.copy(primaryBarcode = value) }) },
        label = { Text(stringResource(R.string.products_field_primary_barcode)) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth().testTag("input_product_barcode")
    )
    AdditionalBarcodesSection(barcodes = draft.additionalBarcodes, onEvent = onEvent)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AdditionalBarcodesSection(barcodes: List<String>, onEvent: (ProductsUiEvent) -> Unit) {
    var extraBarcodeInput by remember { mutableStateOf("") }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = extraBarcodeInput,
            onValueChange = { extraBarcodeInput = it },
            label = { Text(stringResource(R.string.products_field_extra_barcode)) },
            singleLine = true,
            modifier = Modifier.weight(1f)
        )
        IconButton(
            onClick = {
                val code = extraBarcodeInput.trim()
                if (code.isNotEmpty() && code !in barcodes) {
                    onEvent(ProductsUiEvent.UpdateDraft { it.copy(additionalBarcodes = it.additionalBarcodes + code) })
                    extraBarcodeInput = ""
                }
            }
        ) {
            Icon(Icons.Default.Add, contentDescription = "Add barcode")
        }
    }
    if (barcodes.isNotEmpty()) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            barcodes.forEach { code ->
                InputChip(
                    selected = false,
                    onClick = {
                        onEvent(
                            ProductsUiEvent.UpdateDraft {
                                it.copy(additionalBarcodes = it.additionalBarcodes - code)
                            }
                        )
                    },
                    label = { Text(code) },
                    trailingIcon = { Icon(Icons.Default.Close, contentDescription = null, Modifier.size(16.dp)) }
                )
            }
        }
    }
}

@Composable
private fun ProductClassificationSection(
    state: ProductsUiState,
    draft: ProductEditorDraft,
    onEvent: (ProductsUiEvent) -> Unit
) {
    val noneLabel = stringResource(R.string.products_none)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        SelectorChipMenu(
            label = stringResource(R.string.products_field_category),
            selectedText = state.categories.firstOrNull { it.id == draft.categoryId }?.nameEn ?: noneLabel,
            options = listOf(null to noneLabel) + state.categories.map { it.id to it.nameEn },
            onSelect = { id -> onEvent(ProductsUiEvent.UpdateDraft { it.copy(categoryId = id) }) },
            modifier = Modifier.weight(1f)
        )
        SelectorChipMenu(
            label = stringResource(R.string.products_field_brand),
            selectedText = state.brands.firstOrNull { it.id == draft.brandId }?.name ?: noneLabel,
            options = listOf(null to noneLabel) + state.brands.map { it.id to it.name },
            onSelect = { id -> onEvent(ProductsUiEvent.UpdateDraft { it.copy(brandId = id) }) },
            modifier = Modifier.weight(1f)
        )
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        SelectorChipMenu(
            label = stringResource(R.string.products_field_unit),
            selectedText = state.units.firstOrNull { it.id == draft.unitId }?.shortName ?: noneLabel,
            options = listOf(null to noneLabel) + state.units.map { it.id to "${it.name} (${it.shortName})" },
            onSelect = { id -> onEvent(ProductsUiEvent.UpdateDraft { it.copy(unitId = id) }) },
            modifier = Modifier.weight(1f)
        )
        SelectorChipMenu(
            label = stringResource(R.string.products_field_tax_rate),
            selectedText = state.taxRates.firstOrNull { it.id == draft.taxRateId }?.name ?: noneLabel,
            options = listOf(null to noneLabel) + state.taxRates.map { it.id to it.name },
            onSelect = { id -> onEvent(ProductsUiEvent.UpdateDraft { it.copy(taxRateId = id) }) },
            modifier = Modifier.weight(1f)
        )
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        SelectorChipMenu(
            label = stringResource(R.string.products_field_purchase_unit),
            selectedText = state.units.firstOrNull { it.id == draft.purchaseUnitId }?.shortName ?: noneLabel,
            options = listOf(null to noneLabel) + state.units.map { it.id to "${it.name} (${it.shortName})" },
            onSelect = { id -> onEvent(ProductsUiEvent.UpdateDraft { it.copy(purchaseUnitId = id) }) },
            modifier = Modifier.weight(1f)
        )
        OutlinedTextField(
            value = draft.purchaseUnitConversion,
            onValueChange = { value ->
                onEvent(ProductsUiEvent.UpdateDraft { it.copy(purchaseUnitConversion = value) })
            },
            label = { Text(stringResource(R.string.products_field_conversion)) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun ProductPricingFields(draft: ProductEditorDraft, onEvent: (ProductsUiEvent) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        OutlinedTextField(
            value = draft.costPriceText,
            onValueChange = { value -> onEvent(ProductsUiEvent.UpdateDraft { it.copy(costPriceText = value) }) },
            label = { Text(stringResource(R.string.products_field_cost_price)) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.weight(1f).testTag("input_product_cost")
        )
        OutlinedTextField(
            value = draft.sellingPriceText,
            onValueChange = { value -> onEvent(ProductsUiEvent.UpdateDraft { it.copy(sellingPriceText = value) }) },
            label = { Text(stringResource(R.string.products_field_selling_price)) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.weight(1f).testTag("input_product_sell")
        )
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        OutlinedTextField(
            value = draft.wholesalePriceText,
            onValueChange = { value -> onEvent(ProductsUiEvent.UpdateDraft { it.copy(wholesalePriceText = value) }) },
            label = { Text(stringResource(R.string.products_field_wholesale_price)) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.weight(1f)
        )
        OutlinedTextField(
            value = draft.mrpText,
            onValueChange = { value -> onEvent(ProductsUiEvent.UpdateDraft { it.copy(mrpText = value) }) },
            label = { Text(stringResource(R.string.products_field_mrp)) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun ProductInventorySection(draft: ProductEditorDraft, onEvent: (ProductsUiEvent) -> Unit) {
    LabeledSwitchRow(
        label = stringResource(R.string.products_toggle_track_stock),
        checked = draft.trackStock,
        onCheckedChange = { checked -> onEvent(ProductsUiEvent.UpdateDraft { it.copy(trackStock = checked) }) }
    )
    if (draft.trackStock) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            if (draft.id == null) {
                OutlinedTextField(
                    value = draft.openingStockText,
                    onValueChange = { value ->
                        onEvent(ProductsUiEvent.UpdateDraft { it.copy(openingStockText = value) })
                    },
                    label = { Text(stringResource(R.string.products_field_opening_stock)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f).testTag("input_product_opening_stock")
                )
            }
            OutlinedTextField(
                value = draft.lowStockAlertText,
                onValueChange = { value ->
                    onEvent(ProductsUiEvent.UpdateDraft { it.copy(lowStockAlertText = value) })
                },
                label = { Text(stringResource(R.string.products_field_low_stock_alert)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
        }
    }
    LabeledSwitchRow(
        label = stringResource(R.string.products_toggle_batch_expiry),
        checked = draft.trackBatchExpiry,
        onCheckedChange = { checked -> onEvent(ProductsUiEvent.UpdateDraft { it.copy(trackBatchExpiry = checked) }) }
    )
    LabeledSwitchRow(
        label = stringResource(R.string.products_toggle_active),
        checked = draft.isActive,
        onCheckedChange = { checked -> onEvent(ProductsUiEvent.UpdateDraft { it.copy(isActive = checked) }) }
    )
}

@Composable
private fun ProductVariantsSection(
    state: ProductsUiState,
    draft: ProductEditorDraft,
    onAddVariant: () -> Unit,
    onEditVariant: (ProductVariant) -> Unit,
    onDeleteVariant: (String) -> Unit
) {
    Spacer(modifier = Modifier.size(4.dp))
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(stringResource(R.string.products_variants_title), style = MaterialTheme.typography.titleSmall)
        if (draft.id != null) {
            TextButton(onClick = onAddVariant) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Text(stringResource(R.string.products_add_variant))
            }
        }
    }
    if (draft.id == null) {
        Text(
            stringResource(R.string.products_variants_save_first),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    } else {
        state.editingVariants.forEach { variant ->
            Card(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("${variant.name} (${variant.sku})", style = MaterialTheme.typography.bodyMedium)
                        val priceText = MoneyFormatter.format(
                            variant.sellingPrice,
                            MoneyFormatConfig(
                                currencySymbol = state.currencySymbol,
                                useBanglaDigits = state.useBanglaDigits
                            )
                        )
                        Text(
                            "$priceText · Stock ${variant.currentStock}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = { onEditVariant(variant) }) {
                        Icon(Icons.Default.Edit, contentDescription = "Edit variant")
                    }
                    IconButton(onClick = { onDeleteVariant(variant.id) }) {
                        Icon(Icons.Default.Delete, contentDescription = "Delete variant")
                    }
                }
            }
        }
    }
}

@Composable
private fun VariantEditorDialog(
    initial: ProductVariant?,
    onDismiss: () -> Unit,
    onSave: (String, String, String, String, String, String, Boolean) -> Unit
) {
    var name by remember(initial) { mutableStateOf(initial?.name.orEmpty()) }
    var sku by remember(initial) { mutableStateOf(initial?.sku.orEmpty()) }
    var barcode by remember(initial) { mutableStateOf(initial?.barcode.orEmpty()) }
    var cost by remember(initial) { mutableStateOf(initial?.costPrice?.toMajorBigDecimal()?.toPlainString().orEmpty()) }
    var sell by remember(initial) {
        mutableStateOf(initial?.sellingPrice?.toMajorBigDecimal()?.toPlainString().orEmpty())
    }
    var openingStock by remember { mutableStateOf("0") }
    var active by remember(initial) { mutableStateOf(initial?.isActive ?: true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.products_add_variant)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = name, onValueChange = {
                    name = it
                }, label = { Text("Variant (e.g. Red / L)") })
                OutlinedTextField(value = sku, onValueChange = { sku = it }, label = { Text("SKU *") })
                OutlinedTextField(value = barcode, onValueChange = { barcode = it }, label = { Text("Barcode") })
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = cost,
                        onValueChange = { cost = it },
                        label = { Text("Cost *") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = sell,
                        onValueChange = { sell = it },
                        label = { Text("Sell *") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                }
                if (initial == null) {
                    OutlinedTextField(
                        value = openingStock,
                        onValueChange = { openingStock = it },
                        label = { Text("Opening Stock") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                    )
                }
                LabeledSwitchRow(label = "Active", checked = active, onCheckedChange = { active = it })
            }
        },
        confirmButton = {
            Button(onClick = { onSave(name, sku, barcode, cost, sell, openingStock, active) }) {
                Text(stringResource(R.string.products_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.products_cancel)) }
        }
    )
}

@Composable
private fun SelectorChipMenu(
    label: String,
    selectedText: String,
    options: List<Pair<String?, String>>,
    onSelect: (String?) -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier = modifier) {
        OutlinedButton(
            onClick = { expanded = true },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("$label: $selectedText", maxLines = 1)
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { (id, text) ->
                DropdownMenuItem(
                    text = { Text(text) },
                    onClick = {
                        onSelect(id)
                        expanded = false
                    }
                )
            }
        }
    }
}

@Composable
private fun LabeledSwitchRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
