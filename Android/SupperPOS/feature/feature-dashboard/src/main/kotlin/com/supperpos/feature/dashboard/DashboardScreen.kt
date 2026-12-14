package com.supperpos.feature.dashboard

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.supperpos.core.common.Money
import com.supperpos.core.common.MoneyFormatConfig
import com.supperpos.core.common.MoneyFormatter
import com.supperpos.core.designsystem.component.SyncStatusBadge

const val DASHBOARD_ROUTE = "dashboard"

@Composable
fun DashboardScreen(modifier: Modifier = Modifier, viewModel: DashboardViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    DashboardScreenContent(
        state = state,
        onSelectTrendDays = viewModel::selectTrendWindow,
        modifier = modifier
    )
}

@Composable
fun DashboardScreenContent(
    state: DashboardUiState,
    onSelectTrendDays: (Int) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val bundle = state.bundle
    val trendPoints = if (state.trendDays >= 30) bundle.salesTrend30Days else bundle.salesTrend7Days

    LazyColumn(
        modifier = modifier.fillMaxSize().testTag("dashboard_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        stringResource(R.string.feature_dashboard_title),
                        style = MaterialTheme.typography.headlineSmall
                    )
                    val subtitle = if (state.branchName.isNotBlank()) {
                        "${state.shopName} · ${state.branchName}"
                    } else {
                        stringResource(R.string.feature_dashboard_subtitle)
                    }
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                SyncStatusBadge(state = state.syncConnectionState, pendingCount = bundle.alerts.pendingSyncCount)
            }
        }
        item { KpiSummaryGrid(state = state) }
        item {
            SalesTrendChartCard(
                points = trendPoints,
                selectedDays = state.trendDays,
                moneyConfig = state.moneyConfig,
                onSelectDays = onSelectTrendDays
            )
        }
        item {
            BreakdownBarCard(
                title = stringResource(R.string.dashboard_top_products),
                points = bundle.topProducts,
                moneyConfig = state.moneyConfig,
                emptyText = stringResource(R.string.dashboard_no_data),
                modifier = Modifier.testTag("dashboard_top_products_card")
            )
        }
        item {
            BreakdownBarCard(
                title = stringResource(R.string.dashboard_by_payment),
                points = bundle.salesByPaymentMethod,
                moneyConfig = state.moneyConfig,
                emptyText = stringResource(R.string.dashboard_no_data)
            )
        }
        item {
            BreakdownBarCard(
                title = stringResource(R.string.dashboard_by_hour),
                points = bundle.salesByHour,
                moneyConfig = state.moneyConfig,
                emptyText = stringResource(R.string.dashboard_no_data)
            )
        }
        item { DashboardAlertsCard(state = state) }
        if (bundle.branchAggregates.isNotEmpty()) {
            item { MultiBranchOwnerCard(state = state) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun KpiSummaryGrid(state: DashboardUiState) {
    val kpis = state.bundle.kpis
    val cfg = state.moneyConfig
    val cards = listOf(
        stringResource(R.string.dashboard_kpi_sales) to MoneyFormatter.format(kpis.todaySales, cfg),
        stringResource(R.string.dashboard_kpi_bills) to kpis.billCount.toString(),
        stringResource(R.string.dashboard_kpi_avg_bill) to MoneyFormatter.format(kpis.averageBill, cfg),
        stringResource(R.string.dashboard_kpi_gross_profit) to MoneyFormatter.format(kpis.grossProfit, cfg),
        stringResource(R.string.dashboard_kpi_cash_drawer) to MoneyFormatter.format(kpis.cashInDrawer, cfg),
        stringResource(R.string.dashboard_kpi_due_given) to MoneyFormatter.format(kpis.dueGiven, cfg),
        stringResource(R.string.dashboard_kpi_due_collected) to MoneyFormatter.format(kpis.dueCollected, cfg)
    )
    FlowRow(
        modifier = Modifier.fillMaxWidth().testTag("dashboard_kpi_grid"),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        maxItemsInEachRow = 2
    ) {
        cards.forEach { (label, value) ->
            Surface(
                modifier = Modifier.weight(1f),
                shape = MaterialTheme.shapes.medium,
                tonalElevation = 2.dp
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        label,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun DashboardAlertsCard(state: DashboardUiState) {
    val a = state.bundle.alerts
    Card(modifier = Modifier.fillMaxWidth().testTag("dashboard_alerts_card")) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(stringResource(R.string.dashboard_alerts_title), style = MaterialTheme.typography.titleMedium)
            Text(
                stringResource(R.string.dashboard_alert_low_stock, a.lowStockCount),
                style = MaterialTheme.typography.bodySmall
            )
            if (state.bundle.lowStockProductNames.isNotEmpty()) {
                Text(
                    state.bundle.lowStockProductNames.joinToString(", "),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                stringResource(R.string.dashboard_alert_expiring, a.expiringSoonCount),
                style = MaterialTheme.typography.bodySmall
            )
            Text(
                stringResource(R.string.dashboard_alert_pending_sync, a.pendingSyncCount),
                style = MaterialTheme.typography.bodySmall
            )
            Text(
                stringResource(R.string.dashboard_alert_unpaid_suppliers, a.unpaidSuppliersCount),
                style = MaterialTheme.typography.bodySmall
            )
            Text(
                stringResource(R.string.dashboard_alert_high_due, a.highDueCustomersCount),
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}

@Composable
private fun MultiBranchOwnerCard(state: DashboardUiState) {
    val cfg: MoneyFormatConfig = state.moneyConfig
    Card(modifier = Modifier.fillMaxWidth().testTag("dashboard_multibranch_card")) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(stringResource(R.string.dashboard_multibranch_title), style = MaterialTheme.typography.titleMedium)
            state.bundle.branchAggregates.forEach { branch ->
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(
                        "${branch.branchName} (${branch.sourceLabel} · ${branch.billCount} bills)",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        MoneyFormatter.format(Money(branch.totalSalesMinor), cfg),
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}
