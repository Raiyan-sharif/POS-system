package com.supperpos.feature.settings

import com.supperpos.core.model.PrinterConfig
import com.supperpos.core.model.PrinterTransportType
import com.supperpos.core.model.SyncConflictRecord
import com.supperpos.core.model.SyncConnectionState
import com.supperpos.core.network.CloudBackupMeta
import com.supperpos.core.printing.DiscoveredPrinter
import com.supperpos.core.printing.PrintJobSnapshot
import com.supperpos.core.sync.LocalBackupInfo

object PrintingSettingKeys {
    const val RECEIPT_HEADER = "receipt.header"
    const val RECEIPT_FOOTER = "receipt.footer"
    const val AUTO_PRINT = "printing.auto_print"
    const val RECEIPT_COPIES = "printing.receipt_copies"
}

data class PrinterEditorState(
    val id: String? = null,
    val name: String = "",
    val transportType: PrinterTransportType = PrinterTransportType.LAN,
    val address: String = "",
    val paperWidthMm: Int = 80,
    val printAsImage: Boolean = false,
    val isDefaultReceipt: Boolean = true,
    val isKitchenPrinter: Boolean = false
)

data class SettingsUiState(
    val isLoading: Boolean = true,
    val businessId: String = "",
    val branchId: String = "",
    val deviceId: String = "",
    val currentUserId: String = "",
    val shopName: String = "SupperPOS",
    val branchName: String = "",
    val printers: List<PrinterConfig> = emptyList(),
    val discoveredBluetooth: List<DiscoveredPrinter> = emptyList(),
    val discoveredUsb: List<DiscoveredPrinter> = emptyList(),
    val hasBluetoothPermission: Boolean = false,
    val receiptHeader: String = "",
    val receiptFooter: String = "Thank you for shopping!",
    val autoPrintOnSale: Boolean = false,
    val receiptCopies: Int = 1,
    val printJobs: List<PrintJobSnapshot> = emptyList(),
    val editingPrinter: PrinterEditorState? = null,
    val showPrinterDialog: Boolean = false,
    val syncConnectionState: SyncConnectionState = SyncConnectionState.OFFLINE,
    val pendingSyncCount: Int = 0,
    val wifiOnlySync: Boolean = false,
    val lastSyncAtMillis: Long = 0L,
    val syncLastError: String? = null,
    val unresolvedConflicts: List<SyncConflictRecord> = emptyList(),
    val localBackups: List<LocalBackupInfo> = emptyList(),
    val cloudBackups: List<CloudBackupMeta> = emptyList(),
    val isBackupBusy: Boolean = false,
    val snackbarMessage: String? = null,
    val errorMessage: String? = null
)
