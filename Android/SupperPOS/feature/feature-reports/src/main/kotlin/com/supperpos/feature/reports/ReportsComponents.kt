package com.supperpos.feature.reports

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.supperpos.core.model.usecase.ReportExportFormat
import com.supperpos.core.model.usecase.ReportTableData
import com.supperpos.core.model.usecase.ReportType
import com.supperpos.core.model.usecase.TimeBucketGranularity

@Composable
internal fun ReportTypePickerRow(selectedType: ReportType, isBangla: Boolean, onSelect: (ReportType) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .testTag("report_type_picker"),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        ReportType.entries.forEach { type ->
            FilterChip(
                selected = selectedType == type,
                onClick = { onSelect(type) },
                label = { Text(if (isBangla) type.titleBn else type.titleEn) },
                modifier = Modifier.testTag("chip_report_${type.name}")
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ReportFiltersAndExportCard(state: ReportsUiState, callbacks: ReportsCallbacks) {
    Card(modifier = Modifier.fillMaxWidth().testTag("report_filters_card")) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ReportDatePreset.entries.forEach { preset ->
                    FilterChip(
                        selected = state.datePreset == preset,
                        onClick = { callbacks.onSelectDatePreset(preset) },
                        label = { Text(if (state.isBangla) preset.labelBn else preset.labelEn) },
                        modifier = Modifier.testTag("chip_date_${preset.name}")
                    )
                }
            }
            if (state.selectedType == ReportType.SALES_BY_TIME_BUCKET) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TimeBucketGranularity.entries.forEach { g ->
                        FilterChip(
                            selected = state.granularity == g,
                            onClick = { callbacks.onSelectGranularity(g) },
                            label = { Text(g.name) }
                        )
                    }
                }
            }
            SecondaryFilterChips(state = state, callbacks = callbacks)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { callbacks.onExport(ReportExportFormat.PDF) },
                    modifier = Modifier.testTag("btn_export_pdf")
                ) { Text(stringResource(R.string.reports_export_pdf)) }
                OutlinedButton(
                    onClick = { callbacks.onExport(ReportExportFormat.CSV) },
                    modifier = Modifier.testTag("btn_export_csv")
                ) { Text(stringResource(R.string.reports_export_csv)) }
                OutlinedButton(
                    onClick = { callbacks.onExport(ReportExportFormat.XLSX) },
                    modifier = Modifier.testTag("btn_export_xlsx")
                ) { Text(stringResource(R.string.reports_export_xlsx)) }
            }
        }
    }
}

@Composable
private fun SecondaryFilterChips(state: ReportsUiState, callbacks: ReportsCallbacks) {
    if (state.branches.size > 1) {
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            FilterChip(
                selected = state.selectedBranchId == null,
                onClick = { callbacks.onSelectBranch(null) },
                label = { Text(stringResource(R.string.reports_all_branches)) }
            )
            state.branches.forEach { b ->
                FilterChip(
                    selected = state.selectedBranchId == b.id,
                    onClick = { callbacks.onSelectBranch(b.id) },
                    label = { Text(b.name) }
                )
            }
        }
    }
    if (state.staffMembers.isNotEmpty()) {
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            FilterChip(
                selected = state.selectedUserId == null,
                onClick = { callbacks.onSelectUser(null) },
                label = { Text(stringResource(R.string.reports_all_staff)) }
            )
            state.staffMembers.forEach { u ->
                FilterChip(
                    selected = state.selectedUserId == u.id,
                    onClick = { callbacks.onSelectUser(u.id) },
                    label = { Text(u.name) }
                )
            }
        }
    }
    if (state.categories.isNotEmpty()) {
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            FilterChip(
                selected = state.selectedCategoryId == null,
                onClick = { callbacks.onSelectCategory(null) },
                label = { Text(stringResource(R.string.reports_all_categories)) }
            )
            state.categories.forEach { c ->
                FilterChip(
                    selected = state.selectedCategoryId == c.id,
                    onClick = { callbacks.onSelectCategory(c.id) },
                    label = { Text(c.nameEn) }
                )
            }
        }
    }
}

@Composable
internal fun ReportDataTableCard(table: ReportTableData) {
    Card(modifier = Modifier.fillMaxWidth().testTag("report_table_card")) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(table.title, style = MaterialTheme.typography.titleMedium)
            Text(
                table.subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (table.summaryLines.isNotEmpty()) {
                table.summaryLines.forEach { (k, v) ->
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(k, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                        Text(v, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
                    }
                }
                HorizontalDivider()
            }
            if (table.rows.isEmpty()) {
                Text(stringResource(R.string.reports_empty_rows), style = MaterialTheme.typography.bodySmall)
            } else {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    table.headers.forEach { h ->
                        Text(
                            h,
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                HorizontalDivider()
                table.rows.forEach { row ->
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { cell ->
                            Text(cell, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
    }
}
