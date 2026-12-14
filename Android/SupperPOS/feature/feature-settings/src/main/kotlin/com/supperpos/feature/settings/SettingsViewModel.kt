package com.supperpos.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.supperpos.core.common.TimeProvider
import com.supperpos.core.common.UuidV7
import com.supperpos.core.data.repository.BusinessRepository
import com.supperpos.core.data.repository.PrinterRepository
import com.supperpos.core.data.repository.SettingRepository
import com.supperpos.core.datastore.AppPreferencesDataSource
import com.supperpos.core.model.PrinterConfig
import com.supperpos.core.model.StoreSetting
import com.supperpos.core.printing.DiscoveredPrinter
import com.supperpos.core.printing.EscPosEncoder
import com.supperpos.core.printing.PrintQueueManager
import com.supperpos.core.printing.PrinterTransportRouter
import com.supperpos.core.printing.ReceiptBitmapRenderer
import com.supperpos.core.printing.ReceiptRenderer
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val businessRepository: BusinessRepository,
    private val printerRepository: PrinterRepository,
    private val settingRepository: SettingRepository,
    private val appPreferencesDataSource: AppPreferencesDataSource,
    private val printerTransportRouter: PrinterTransportRouter,
    private val printQueueManager: PrintQueueManager,
    private val syncCoordinator: SettingsSyncCoordinator,
    private val timeProvider: TimeProvider
) : ViewModel() {

    private val _uiState = MutableStateFlow(SettingsUiState())
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    private var branchJob: Job? = null

    init {
        observePreferences()
        observeQueueAndSync()
        refreshDiscovery()
        viewModelScope.launch {
            _uiState.update { syncCoordinator.loadBackupsSummary(it) }
        }
    }

    private fun observeQueueAndSync() {
        viewModelScope.launch {
            combine(
                printQueueManager.jobs,
                syncCoordinator.syncState
            ) { jobs, snap -> jobs to snap }.collect { (jobs, snap) ->
                _uiState.update {
                    it.copy(
                        printJobs = jobs,
                        syncConnectionState = snap.connectionState,
                        pendingSyncCount = snap.pendingCount,
                        lastSyncAtMillis = snap.lastSyncAtMillis,
                        syncLastError = snap.lastError,
                        unresolvedConflicts = snap.unresolvedConflicts
                    )
                }
            }
        }
    }

    private fun observePreferences() {
        viewModelScope.launch {
            combine(
                appPreferencesDataSource.preferences,
                businessRepository.observePrimaryBusiness()
            ) { prefs, business ->
                Triple(prefs, business?.name ?: "SupperPOS", prefs.branchId)
            }.collect { (prefs, shopName, branchId) ->
                val branch = if (branchId.isNotBlank()) businessRepository.getBranch(branchId) else null
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        businessId = prefs.businessId,
                        branchId = branchId,
                        deviceId = prefs.deviceId,
                        currentUserId = prefs.currentUserId,
                        shopName = shopName,
                        branchName = branch?.name.orEmpty(),
                        receiptHeader = branch?.receiptHeader.orEmpty(),
                        receiptFooter = branch?.receiptFooter ?: "Thank you for shopping!",
                        wifiOnlySync = prefs.wifiOnlySync
                    )
                }
                if (branchId.isNotBlank()) {
                    observeBranchPrintingData(branchId)
                }
            }
        }
    }

    private fun observeBranchPrintingData(branchId: String) {
        branchJob?.cancel()
        branchJob = viewModelScope.launch {
            combine(
                printerRepository.observePrinters(branchId),
                settingRepository.observeSettings(branchId)
            ) { printers, settings ->
                printers to settings.associate { it.key to it.value }
            }.collect { (printers, settingsMap) ->
                _uiState.update { current ->
                    current.copy(
                        printers = printers,
                        receiptHeader = settingsMap[PrintingSettingKeys.RECEIPT_HEADER] ?: current.receiptHeader,
                        receiptFooter = settingsMap[PrintingSettingKeys.RECEIPT_FOOTER] ?: current.receiptFooter,
                        autoPrintOnSale = settingsMap[PrintingSettingKeys.AUTO_PRINT]?.toBooleanStrictOrNull() ?: false,
                        receiptCopies = (
                            settingsMap[PrintingSettingKeys.RECEIPT_COPIES]?.toIntOrNull() ?: 1
                            ).coerceIn(1, 5)
                    )
                }
            }
        }
    }

    fun refreshDiscovery() {
        val hasBt = printerTransportRouter.hasBluetoothPermission()
        val bt = if (hasBt) printerTransportRouter.discoverBluetoothPrinters() else emptyList()
        val usb = printerTransportRouter.discoverUsbPrinters()
        _uiState.update {
            it.copy(hasBluetoothPermission = hasBt, discoveredBluetooth = bt, discoveredUsb = usb)
        }
    }

    fun requestUsbPermission(address: String) {
        printerTransportRouter.requestUsbPermission(address)
        _uiState.update { it.copy(snackbarMessage = "USB permission requested for $address") }
    }

    fun openAddPrinterDialog(prefill: DiscoveredPrinter? = null) {
        val editor = if (prefill != null) {
            PrinterEditorState(
                name = prefill.name,
                transportType = prefill.transportType,
                address = prefill.address,
                isDefaultReceipt = _uiState.value.printers.none { it.isDefaultReceipt }
            )
        } else {
            PrinterEditorState(isDefaultReceipt = _uiState.value.printers.none { it.isDefaultReceipt })
        }
        _uiState.update { it.copy(editingPrinter = editor, showPrinterDialog = true) }
    }

    fun openEditPrinterDialog(printer: PrinterConfig) {
        _uiState.update {
            it.copy(
                editingPrinter = PrinterEditorState(
                    id = printer.id,
                    name = printer.name,
                    transportType = printer.transportType,
                    address = printer.address,
                    paperWidthMm = printer.paperWidthMm,
                    printAsImage = printer.printAsImage,
                    isDefaultReceipt = printer.isDefaultReceipt,
                    isKitchenPrinter = printer.isKitchenPrinter
                ),
                showPrinterDialog = true
            )
        }
    }

    fun dismissPrinterDialog() {
        _uiState.update { it.copy(editingPrinter = null, showPrinterDialog = false) }
    }

    fun savePrinter(editor: PrinterEditorState) {
        val s = _uiState.value
        val name = editor.name.trim()
        val addr = editor.address.trim()
        if (name.isBlank() || addr.isBlank()) {
            _uiState.update { it.copy(errorMessage = "Printer name and address are required") }
            return
        }
        val branchId = s.branchId.ifBlank { "default-branch" }
        val businessId = s.businessId.ifBlank { "default-business" }
        val now = timeProvider.nowMillis()
        val existingCreated = editor.id?.let { id -> s.printers.firstOrNull { it.id == id }?.createdAt } ?: now
        val config = PrinterConfig(
            id = editor.id ?: UuidV7.generate(),
            businessId = businessId,
            branchId = branchId,
            name = name,
            transportType = editor.transportType,
            address = addr,
            paperWidthMm = if (editor.paperWidthMm <= 58) 58 else 80,
            printAsImage = editor.printAsImage,
            isDefaultReceipt = editor.isDefaultReceipt,
            isKitchenPrinter = editor.isKitchenPrinter,
            createdAt = existingCreated,
            updatedAt = now
        )
        viewModelScope.launch {
            printerRepository.savePrinter(config)
            _uiState.update {
                it.copy(
                    editingPrinter = null,
                    showPrinterDialog = false,
                    snackbarMessage = "Printer saved: ${config.name}"
                )
            }
        }
    }

    fun setDefaultPrinter(printerId: String) {
        val branchId = _uiState.value.branchId.ifBlank { return }
        viewModelScope.launch {
            printerRepository.setDefaultReceiptPrinter(branchId, printerId)
            _uiState.update { it.copy(snackbarMessage = "Default receipt printer updated") }
        }
    }

    fun deletePrinter(printerId: String) {
        viewModelScope.launch {
            printerRepository.deletePrinter(printerId)
            _uiState.update { it.copy(snackbarMessage = "Printer removed") }
        }
    }

    fun sendTestPrint(printer: PrinterConfig) {
        val doc = ReceiptRenderer.renderTestReceipt(
            printerName = printer.name,
            address = printer.address,
            paperWidthMm = printer.paperWidthMm
        )
        val bytes = if (printer.printAsImage) {
            ReceiptBitmapRenderer.encodeAsEscPosRaster(doc)
        } else {
            EscPosEncoder.encode(doc)
        }
        printQueueManager.enqueue(title = "Test: ${printer.name}", printer = printer, bytes = bytes)
        _uiState.update { it.copy(snackbarMessage = "Test print queued for ${printer.name}") }
    }

    fun openCashDrawerTest(printer: PrinterConfig) {
        printQueueManager.enqueue(
            title = "Drawer: ${printer.name}",
            printer = printer,
            bytes = EscPosEncoder.openDrawerCommand()
        )
        _uiState.update { it.copy(snackbarMessage = "Cash drawer pulse queued") }
    }

    fun saveReceiptSettings(header: String, footer: String, autoPrint: Boolean, copies: Int) {
        val s = _uiState.value
        val branchId = s.branchId.ifBlank { "default-branch" }
        val businessId = s.businessId.ifBlank { "default-business" }
        val now = timeProvider.nowMillis()
        val entries = listOf(
            PrintingSettingKeys.RECEIPT_HEADER to header.trim(),
            PrintingSettingKeys.RECEIPT_FOOTER to footer.trim(),
            PrintingSettingKeys.AUTO_PRINT to autoPrint.toString(),
            PrintingSettingKeys.RECEIPT_COPIES to copies.coerceIn(1, 5).toString()
        )
        viewModelScope.launch {
            entries.forEach { (key, value) ->
                settingRepository.saveSetting(
                    setting = StoreSetting(key, businessId, branchId, value, now),
                    deviceId = s.deviceId,
                    userId = s.currentUserId
                )
            }
            _uiState.update { it.copy(snackbarMessage = "Receipt settings saved") }
        }
    }

    fun retryPrintJob(jobId: String) {
        printQueueManager.retry(jobId)
    }

    fun clearCompletedPrintJobs() {
        printQueueManager.clearCompleted()
    }

    fun clearMessages() {
        _uiState.update { it.copy(snackbarMessage = null, errorMessage = null) }
    }

    fun onSyncAction(action: SettingsSyncAction) {
        viewModelScope.launch {
            val isBackupOp = action is SettingsSyncAction.CreateLocalBackup ||
                action is SettingsSyncAction.UploadCloudBackup ||
                action is SettingsSyncAction.RestoreLatestLocal
            if (isBackupOp) {
                _uiState.update { it.copy(isBackupBusy = true) }
            }
            _uiState.value = syncCoordinator.execute(action, _uiState.value)
        }
    }
}
