package com.supperpos.feature.restaurant

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.supperpos.core.common.Money
import com.supperpos.core.common.MoneyFormatter

@Composable
internal fun AddTableDialog(onSave: (String, Int) -> Unit, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf("") }
    var seatsText by remember { mutableStateOf("4") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.restaurant_add_table)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.restaurant_table_name)) },
                    modifier = Modifier.testTag("input_table_name")
                )
                OutlinedTextField(
                    value = seatsText,
                    onValueChange = { seatsText = it },
                    label = { Text(stringResource(R.string.restaurant_table_seats)) }
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSave(name, seatsText.toIntOrNull() ?: 4) },
                modifier = Modifier.testTag("btn_save_table")
            ) { Text(stringResource(R.string.restaurant_save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.restaurant_cancel)) } }
    )
}

@Composable
internal fun AddModifierDialog(onSave: (String, Long, Boolean) -> Unit, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf("") }
    var priceText by remember { mutableStateOf("") }
    var isCombo by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.restaurant_add_modifier)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.restaurant_modifier_name)) }
                )
                OutlinedTextField(
                    value = priceText,
                    onValueChange = { priceText = it },
                    label = { Text(stringResource(R.string.restaurant_modifier_price)) }
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(stringResource(R.string.restaurant_is_combo))
                    Switch(checked = isCombo, onCheckedChange = { isCombo = it })
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val minor = Money.parseMajorOrNull(priceText)?.minorUnits ?: 0L
                    onSave(name, minor, isCombo)
                }
            ) { Text(stringResource(R.string.restaurant_save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.restaurant_cancel)) } }
    )
}

@Composable
internal fun MergeTablesDialog(state: RestaurantUiState, onConfirm: (String, String) -> Unit, onDismiss: () -> Unit) {
    val occupied = state.tables.filter { it.activeOrderId != null }
    var srcId by remember { mutableStateOf(occupied.firstOrNull()?.id.orEmpty()) }
    var dstId by remember { mutableStateOf(state.tables.firstOrNull { it.id != srcId }?.id.orEmpty()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.restaurant_merge_tables)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.restaurant_merge_source), style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    occupied.forEach { t ->
                        FilterChip(selected = srcId == t.id, onClick = { srcId = t.id }, label = { Text(t.name) })
                    }
                }
                Text(stringResource(R.string.restaurant_merge_target), style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    state.tables.filter { it.id != srcId }.forEach { t ->
                        FilterChip(selected = dstId == t.id, onClick = { dstId = t.id }, label = { Text(t.name) })
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { if (srcId.isNotBlank() && dstId.isNotBlank()) onConfirm(srcId, dstId) },
                modifier = Modifier.testTag("btn_confirm_merge")
            ) { Text(stringResource(R.string.restaurant_merge_confirm)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.restaurant_cancel)) } }
    )
}

@Composable
internal fun SplitBillDialog(state: RestaurantUiState, callbacks: RestaurantCallbacks) {
    var ways by remember { mutableIntStateOf(state.evenSplitWays) }
    val order = state.selectedOrder
    AlertDialog(
        onDismissRequest = { callbacks.onShowSplitDialog(false) },
        title = { Text(stringResource(R.string.restaurant_split_bill)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    stringResource(
                        R.string.restaurant_bill_total,
                        MoneyFormatter.format(state.billSummary.grandTotal, state.moneyConfig)
                    ),
                    fontWeight = FontWeight.Bold
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(2, 3, 4).forEach { w ->
                        OutlinedButton(
                            onClick = {
                                ways = w
                                callbacks.onAction(RestaurantAction.SplitEvenly(w))
                            },
                            modifier = Modifier.testTag("btn_split_ways_$w")
                        ) { Text("${w}x") }
                    }
                }
                if (state.evenSplitAmounts.isNotEmpty()) {
                    Text(
                        state.evenSplitAmounts.mapIndexed { idx, amt ->
                            "#${idx + 1}: ${MoneyFormatter.format(amt, state.moneyConfig)}"
                        }.joinToString(" | "),
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                HorizontalDivider()
                Text(stringResource(R.string.restaurant_split_by_items), style = MaterialTheme.typography.labelMedium)
                order?.items.orEmpty().forEach { item ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = item.id in state.selectedSplitItemIds,
                            onCheckedChange = { callbacks.onAction(RestaurantAction.ToggleSplitItem(item.id)) }
                        )
                        Text(
                            "${item.productName} (${MoneyFormatter.format(item.lineTotal, state.moneyConfig)})",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { callbacks.onAction(RestaurantAction.ConfirmSplitByItems) },
                enabled = state.selectedSplitItemIds.isNotEmpty(),
                modifier = Modifier.testTag("btn_confirm_split_items")
            ) { Text(stringResource(R.string.restaurant_split_items_confirm)) }
        },
        dismissButton = {
            TextButton(onClick = { callbacks.onShowSplitDialog(false) }) {
                Text(stringResource(R.string.restaurant_cancel))
            }
        }
    )
}
