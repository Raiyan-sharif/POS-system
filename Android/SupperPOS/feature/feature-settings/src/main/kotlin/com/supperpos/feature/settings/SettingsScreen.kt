package com.supperpos.feature.settings

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.supperpos.core.model.PrinterConfig
import com.supperpos.core.model.PrinterTransportType
import com.supperpos.core.printing.DiscoveredPrinter
import com.supperpos.core.printing.PrintJobSnapshot
import com.supperpos.core.printing.PrintJobStatus

const val SETTINGS_ROUTE = "settings"

@Composable
fun SettingsScreen(modifier: Modifier = Modifier, viewModel: SettingsViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val btLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { viewModel.refreshDiscovery() }

    val requestBluetooth: () -> Unit = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            btLauncher.launch(
                arrayOf(Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_SCAN)
            )
        } else {
            viewModel.refreshDiscovery()
        }
    }

    SettingsScreenContent(
        state = state,
        callbacks = SettingsCallbacks(
            onRefreshDiscovery = { viewModel.refreshDiscovery() },
            onRequestBluetooth = requestBluetooth,
            onRequestUsbPermission = viewModel::requestUsbPermission,
            onAddPrinter = { viewModel.openAddPrinterDialog(it) },
            onEditPrinter = viewModel::openEditPrinterDialog,
            onSavePrinter = viewModel::savePrinter,
            onDismissPrinterDialog = viewModel::dismissPrinterDialog,
            onSetDefaultPrinter = viewModel::setDefaultPrinter,
            onDeletePrinter = viewModel::deletePrinter,
            onTestPrint = viewModel::sendTestPrint,
            onOpenDrawer = viewModel::openCashDrawerTest,
            onSaveReceiptSettings = viewModel::saveReceiptSettings,
            onRetryJob = viewModel::retryPrintJob,
            onClearJobs = viewModel::clearCompletedPrintJobs,
            onSyncNow = { viewModel.onSyncAction(SettingsSyncAction.SyncNow) },
            onToggleWifiOnlySync = { viewModel.onSyncAction(SettingsSyncAction.SetWifiOnly(it)) },
            onResolveConflict = { id, keepLocal ->
                viewModel.onSyncAction(SettingsSyncAction.ResolveConflict(id, keepLocal))
            },
            onCreateLocalBackup = { viewModel.onSyncAction(SettingsSyncAction.CreateLocalBackup) },
            onUploadCloudBackup = { viewModel.onSyncAction(SettingsSyncAction.UploadCloudBackup) },
            onRestoreLatestLocalBackup = {
                viewModel.onSyncAction(SettingsSyncAction.RestoreLatestLocal(state))
            },
            onClearMessages = viewModel::clearMessages
        ),
        modifier = modifier
    )
}

data class SettingsCallbacks(
    val onRefreshDiscovery: () -> Unit = {},
    val onRequestBluetooth: () -> Unit = {},
    val onRequestUsbPermission: (String) -> Unit = {},
    val onAddPrinter: (DiscoveredPrinter?) -> Unit = {},
    val onEditPrinter: (PrinterConfig) -> Unit = {},
    val onSavePrinter: (PrinterEditorState) -> Unit = {},
    val onDismissPrinterDialog: () -> Unit = {},
    val onSetDefaultPrinter: (String) -> Unit = {},
    val onDeletePrinter: (String) -> Unit = {},
    val onTestPrint: (PrinterConfig) -> Unit = {},
    val onOpenDrawer: (PrinterConfig) -> Unit = {},
    val onSaveReceiptSettings: (String, String, Boolean, Int) -> Unit = { _, _, _, _ -> },
    val onRetryJob: (String) -> Unit = {},
    val onClearJobs: () -> Unit = {},
    val onSyncNow: () -> Unit = {},
    val onToggleWifiOnlySync: (Boolean) -> Unit = {},
    val onResolveConflict: (String, Boolean) -> Unit = { _, _ -> },
    val onCreateLocalBackup: () -> Unit = {},
    val onUploadCloudBackup: () -> Unit = {},
    val onRestoreLatestLocalBackup: () -> Unit = {},
    val onClearMessages: () -> Unit = {}
)

@Composable
fun SettingsScreenContent(state: SettingsUiState, callbacks: SettingsCallbacks, modifier: Modifier = Modifier) {
    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(state.snackbarMessage, state.errorMessage) {
        val msg = state.snackbarMessage ?: state.errorMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            callbacks.onClearMessages()
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(innerPadding).testTag("settings_list"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Text(stringResource(R.string.feature_settings_title), style = MaterialTheme.typography.headlineSmall)
                if (state.branchName.isNotBlank()) {
                    Text(
                        "${state.shopName} · ${state.branchName}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            item { ReceiptPreferencesCard(state = state, onSave = callbacks.onSaveReceiptSettings) }
            item {
                PrintersHeaderRow(
                    hasBtPermission = state.hasBluetoothPermission,
                    onRequestBt = callbacks.onRequestBluetooth,
                    onRefresh = callbacks.onRefreshDiscovery,
                    onAddPrinter = { callbacks.onAddPrinter(null) }
                )
            }
            if (state.discoveredBluetooth.isNotEmpty() || state.discoveredUsb.isNotEmpty()) {
                item {
                    DiscoveredDevicesCard(
                        devices = state.discoveredBluetooth + state.discoveredUsb,
                        onAttach = callbacks.onAddPrinter,
                        onRequestUsb = callbacks.onRequestUsbPermission
                    )
                }
            }
            items(state.printers, key = { it.id }) { printer ->
                ConfiguredPrinterCard(printer = printer, callbacks = callbacks)
            }
            if (state.printJobs.isNotEmpty()) {
                item { PrintQueueCard(state.printJobs, callbacks.onRetryJob, callbacks.onClearJobs) }
            }
            item(key = "sync_settings") { SyncAndConflictsCard(state = state, callbacks = callbacks) }
            item(key = "backup_settings") { BackupAndRestoreCard(state = state, callbacks = callbacks) }
        }
    }

    if (state.showPrinterDialog && state.editingPrinter != null) {
        PrinterEditorDialog(
            initial = state.editingPrinter,
            onSave = callbacks.onSavePrinter,
            onDismiss = callbacks.onDismissPrinterDialog
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReceiptPreferencesCard(state: SettingsUiState, onSave: (String, String, Boolean, Int) -> Unit) {
    var header by remember(state.receiptHeader) { mutableStateOf(state.receiptHeader) }
    var footer by remember(state.receiptFooter) { mutableStateOf(state.receiptFooter) }
    var autoPrint by remember(state.autoPrintOnSale) { mutableStateOf(state.autoPrintOnSale) }
    var copies by remember(state.receiptCopies) { mutableIntStateOf(state.receiptCopies) }

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.settings_receipt_prefs_title), style = MaterialTheme.typography.titleMedium)
            OutlinedTextField(
                value = header,
                onValueChange = { header = it },
                label = { Text(stringResource(R.string.settings_receipt_header)) },
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = footer,
                onValueChange = { footer = it },
                label = { Text(stringResource(R.string.settings_receipt_footer)) },
                modifier = Modifier.fillMaxWidth()
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(stringResource(R.string.settings_auto_print), modifier = Modifier.weight(1f))
                Switch(checked = autoPrint, onCheckedChange = { autoPrint = it })
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("${stringResource(R.string.settings_receipt_copies)}:")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (count in 1..3) {
                        FilterChip(selected = copies == count, onClick = { copies = count }, label = { Text("$count") })
                    }
                }
            }
            Button(onClick = { onSave(header, footer, autoPrint, copies) }) {
                Text(stringResource(R.string.settings_save_prefs))
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PrintersHeaderRow(
    hasBtPermission: Boolean,
    onRequestBt: () -> Unit,
    onRefresh: () -> Unit,
    onAddPrinter: () -> Unit
) {
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            stringResource(R.string.settings_printers_title),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.align(Alignment.CenterVertically)
        )
        if (!hasBtPermission) {
            OutlinedButton(onClick = onRequestBt) { Text(stringResource(R.string.settings_grant_bt)) }
        }
        OutlinedButton(onClick = onRefresh) {
            Icon(Icons.Default.Refresh, contentDescription = null)
            Text(" " + stringResource(R.string.settings_scan_printers))
        }
        Button(onClick = onAddPrinter, modifier = Modifier.testTag("btn_add_printer")) {
            Icon(Icons.Default.Add, contentDescription = null)
            Text(" " + stringResource(R.string.settings_add_printer))
        }
    }
}

@Composable
private fun DiscoveredDevicesCard(
    devices: List<DiscoveredPrinter>,
    onAttach: (DiscoveredPrinter) -> Unit,
    onRequestUsb: (String) -> Unit
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Discovered Devices", style = MaterialTheme.typography.labelLarge)
            devices.forEach { dev ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(dev.name, fontWeight = FontWeight.Medium)
                        Text("${dev.transportType.name} · ${dev.address}", style = MaterialTheme.typography.bodySmall)
                    }
                    if (dev.transportType == PrinterTransportType.USB) {
                        TextButton(onClick = { onRequestUsb(dev.address) }) { Text("Grant USB") }
                    }
                    OutlinedButton(onClick = { onAttach(dev) }) { Text("Use") }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ConfiguredPrinterCard(printer: PrinterConfig, callbacks: SettingsCallbacks) {
    Card(modifier = Modifier.fillMaxWidth().testTag("printer_card_${printer.name}")) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    val badges = buildList {
                        if (printer.isDefaultReceipt) add("DEFAULT")
                        if (printer.isKitchenPrinter) add("KOT")
                        if (printer.printAsImage) add("Bangla Image")
                    }.joinToString(" · ")
                    Text(printer.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text(
                        "${printer.transportType.name} · ${printer.address} · ${printer.paperWidthMm}mm" +
                            if (badges.isNotBlank()) " · $badges" else "",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                IconButton(onClick = { callbacks.onEditPrinter(printer) }) {
                    Icon(Icons.Default.Edit, contentDescription = "Edit printer")
                }
                IconButton(onClick = { callbacks.onDeletePrinter(printer.id) }) {
                    Icon(Icons.Default.Delete, contentDescription = "Delete printer")
                }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { callbacks.onTestPrint(printer) },
                    modifier = Modifier.testTag("btn_test_print_${printer.name}")
                ) {
                    Icon(Icons.Default.Print, contentDescription = null)
                    Text(" " + stringResource(R.string.settings_test_print))
                }
                OutlinedButton(onClick = { callbacks.onOpenDrawer(printer) }) {
                    Text(stringResource(R.string.settings_open_drawer))
                }
                if (!printer.isDefaultReceipt) {
                    TextButton(onClick = { callbacks.onSetDefaultPrinter(printer.id) }) {
                        Text(stringResource(R.string.settings_set_default))
                    }
                }
            }
        }
    }
}

@Composable
private fun PrintQueueCard(jobs: List<PrintJobSnapshot>, onRetry: (String) -> Unit, onClear: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth().testTag("print_queue_card")) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(stringResource(R.string.settings_print_queue_title), style = MaterialTheme.typography.titleSmall)
                TextButton(onClick = onClear) { Text(stringResource(R.string.settings_clear_completed)) }
            }
            jobs.take(8).forEach { job ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("${job.title} (${job.printerName})", fontWeight = FontWeight.Medium)
                        val err = job.lastError?.let { " · $it" }.orEmpty()
                        Text(
                            "${job.status.name} · attempt ${job.attempts}/${job.maxAttempts}$err",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (job.status == PrintJobStatus.FAILED) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                    if (job.status == PrintJobStatus.FAILED) {
                        TextButton(onClick = { onRetry(job.id) }) {
                            Text(stringResource(R.string.settings_retry))
                        }
                    }
                }
            }
        }
    }
}
