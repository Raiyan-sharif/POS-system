package com.supperpos.feature.restaurant

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Print
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.supperpos.core.common.Money
import com.supperpos.core.common.MoneyFormatConfig
import com.supperpos.core.common.MoneyFormatter
import com.supperpos.core.designsystem.theme.StatusOfflineAmber
import com.supperpos.core.designsystem.theme.StatusOnlineGreen
import com.supperpos.core.model.DiningOrderType
import com.supperpos.core.model.RestaurantOrder
import com.supperpos.core.model.RestaurantTableStatus

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TableLayoutCard(state: RestaurantUiState, callbacks: RestaurantCallbacks) {
    Card(modifier = Modifier.fillMaxWidth().testTag("restaurant_tables_card")) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(stringResource(R.string.restaurant_tables_title), style = MaterialTheme.typography.titleMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(
                        onClick = { callbacks.onAction(RestaurantAction.OpenCounterOrder(DiningOrderType.TAKEAWAY)) },
                        modifier = Modifier.testTag("btn_new_takeaway")
                    ) { Text(stringResource(R.string.restaurant_takeaway)) }
                    OutlinedButton(
                        onClick = { callbacks.onAction(RestaurantAction.OpenCounterOrder(DiningOrderType.DELIVERY)) }
                    ) { Text(stringResource(R.string.restaurant_delivery)) }
                    OutlinedButton(
                        onClick = { callbacks.onShowAddTable(true) },
                        modifier = Modifier.testTag("btn_add_table")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null)
                        Text(stringResource(R.string.restaurant_add_table))
                    }
                }
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                state.tables.forEach { table ->
                    val isOccupied = table.status == RestaurantTableStatus.OCCUPIED
                    val badgeColor = if (isOccupied) StatusOfflineAmber else StatusOnlineGreen
                    Surface(
                        onClick = { callbacks.onAction(RestaurantAction.OpenTable(table)) },
                        shape = MaterialTheme.shapes.medium,
                        color = badgeColor.copy(alpha = 0.14f),
                        modifier = Modifier.testTag("table_tile_${table.name}")
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                            Text(table.name, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall)
                            Text(
                                "${table.seats} seats · ${table.status.name}",
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun ModifiersAndMenuCard(state: RestaurantUiState, callbacks: RestaurantCallbacks) {
    Card(modifier = Modifier.fillMaxWidth().testTag("restaurant_menu_card")) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(stringResource(R.string.restaurant_modifiers_title), style = MaterialTheme.typography.titleSmall)
                OutlinedButton(onClick = { callbacks.onShowAddModifier(true) }) {
                    Text(stringResource(R.string.restaurant_add_modifier))
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                state.modifiers.forEach { mod ->
                    FilterChip(
                        selected = mod.id in state.selectedModifierIds,
                        onClick = { callbacks.onAction(RestaurantAction.ToggleModifier(mod.id)) },
                        label = {
                            val tag = if (mod.isCombo) "Combo · " else ""
                            Text("$tag${mod.name} (+${MoneyFormatter.format(mod.priceDelta, state.moneyConfig)})")
                        },
                        modifier = Modifier.testTag("chip_modifier_${mod.name}")
                    )
                }
            }
            HorizontalDivider()
            Text(stringResource(R.string.restaurant_menu_items), style = MaterialTheme.typography.titleSmall)
            if (state.menuProducts.isEmpty()) {
                Text(stringResource(R.string.restaurant_no_menu_items), style = MaterialTheme.typography.bodySmall)
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    state.menuProducts.take(20).forEach { product ->
                        OutlinedButton(
                            onClick = { callbacks.onAction(RestaurantAction.AddDishToOrder(product)) },
                            modifier = Modifier.testTag("btn_add_dish_${product.nameEn}")
                        ) {
                            Text(
                                "${product.nameEn} · ${MoneyFormatter.format(product.sellingPrice, state.moneyConfig)}"
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ActiveOrderPanelCard(order: RestaurantOrder, state: RestaurantUiState, callbacks: RestaurantCallbacks) {
    val cfg: MoneyFormatConfig = state.moneyConfig
    val summary = state.billSummary
    Card(modifier = Modifier.fillMaxWidth().testTag("restaurant_active_order_card")) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "${order.tableLabel} (${order.orderType.name})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf(0, 5, 10).forEach { pct ->
                        FilterChip(
                            selected = state.serviceChargePercent == pct,
                            onClick = { callbacks.onAction(RestaurantAction.SetServiceChargePercent(pct)) },
                            label = { Text("SC $pct%") }
                        )
                    }
                }
            }
            OrderItemsColumn(order = order, cfg = cfg, onRemove = { itemId ->
                callbacks.onAction(RestaurantAction.RemoveOrderItem(itemId))
            })
            HorizontalDivider()
            SummaryPairRow("Subtotal + Modifiers", summary.itemsSubtotal + summary.modifiersTotal, cfg)
            SummaryPairRow("Service Charge", summary.serviceCharge, cfg)
            SummaryPairRow("Total", summary.grandTotal, cfg, bold = true)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { callbacks.onAction(RestaurantAction.SendKot) },
                    modifier = Modifier.testTag("btn_send_kot")
                ) {
                    Icon(Icons.Default.Print, contentDescription = null)
                    Text(" " + stringResource(R.string.restaurant_send_kot))
                }
                OutlinedButton(
                    onClick = { callbacks.onShowMergeDialog(true) },
                    modifier = Modifier.testTag("btn_merge_table")
                ) { Text(stringResource(R.string.restaurant_merge_tables)) }
                OutlinedButton(
                    onClick = { callbacks.onShowSplitDialog(true) },
                    modifier = Modifier.testTag("btn_split_bill")
                ) { Text(stringResource(R.string.restaurant_split_bill)) }
                Button(
                    onClick = { callbacks.onAction(RestaurantAction.SettleSelectedOrder) },
                    modifier = Modifier.testTag("btn_settle_order")
                ) { Text(stringResource(R.string.restaurant_settle_order)) }
            }
        }
    }
}

@Composable
private fun OrderItemsColumn(order: RestaurantOrder, cfg: MoneyFormatConfig, onRemove: (String) -> Unit) {
    order.items.forEach { item ->
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                val kotLabel = if (item.pendingKotQty > 0.0001) "NEW KOT" else "KOT SENT"
                Text(
                    "${item.quantity.toInt()}x ${item.productName} · $kotLabel",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium
                )
                if (item.modifiersSummary.isNotBlank()) {
                    Text(
                        item.modifiersSummary,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Text(MoneyFormatter.format(item.lineTotal, cfg), fontWeight = FontWeight.SemiBold)
            IconButton(onClick = { onRemove(item.id) }) {
                Icon(Icons.Default.Delete, contentDescription = "Remove item")
            }
        }
    }
}

@Composable
private fun SummaryPairRow(label: String, amount: Money, cfg: MoneyFormatConfig, bold: Boolean = false) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(
            label,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal
        )
        Text(
            MoneyFormatter.format(amount, cfg),
            style = MaterialTheme.typography.bodySmall,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.SemiBold
        )
    }
}
