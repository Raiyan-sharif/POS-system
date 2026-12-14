package com.supperpos.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.unit.dp
import com.supperpos.core.model.PrinterTransportType

@Composable
fun PrinterEditorDialog(initial: PrinterEditorState, onSave: (PrinterEditorState) -> Unit, onDismiss: () -> Unit) {
    var name by remember(initial) { mutableStateOf(initial.name) }
    var transport by remember(initial) { mutableStateOf(initial.transportType) }
    var address by remember(initial) { mutableStateOf(initial.address) }
    var paperWidth by remember(initial) { mutableIntStateOf(initial.paperWidthMm) }
    var printAsImage by remember(initial) { mutableStateOf(initial.printAsImage) }
    var isDefault by remember(initial) { mutableStateOf(initial.isDefaultReceipt) }
    var isKitchen by remember(initial) { mutableStateOf(initial.isKitchenPrinter) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial.id == null) "Add Thermal Printer" else "Edit Printer") },
        text = {
            PrinterEditorFormBody(
                name = name,
                onNameChange = { name = it },
                transport = transport,
                onTransportChange = { transport = it },
                address = address,
                onAddressChange = { address = it },
                paperWidth = paperWidth,
                onPaperWidthChange = { paperWidth = it },
                printAsImage = printAsImage,
                onPrintAsImageChange = { printAsImage = it },
                isDefault = isDefault,
                onIsDefaultChange = { isDefault = it },
                isKitchen = isKitchen,
                onIsKitchenChange = { isKitchen = it }
            )
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        initial.copy(
                            name = name,
                            transportType = transport,
                            address = address,
                            paperWidthMm = paperWidth,
                            printAsImage = printAsImage,
                            isDefaultReceipt = isDefault,
                            isKitchenPrinter = isKitchen
                        )
                    )
                },
                modifier = Modifier.testTag("btn_save_printer")
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun PrinterEditorFormBody(
    name: String,
    onNameChange: (String) -> Unit,
    transport: PrinterTransportType,
    onTransportChange: (PrinterTransportType) -> Unit,
    address: String,
    onAddressChange: (String) -> Unit,
    paperWidth: Int,
    onPaperWidthChange: (Int) -> Unit,
    printAsImage: Boolean,
    onPrintAsImageChange: (Boolean) -> Unit,
    isDefault: Boolean,
    onIsDefaultChange: (Boolean) -> Unit,
    isKitchen: Boolean,
    onIsKitchenChange: (Boolean) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        OutlinedTextField(
            value = name,
            onValueChange = onNameChange,
            label = { Text("Printer Name *") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("input_printer_name")
        )
        Text("Connection Type", style = MaterialTheme.typography.labelMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            PrinterTransportType.entries.forEach { mode ->
                FilterChip(
                    selected = transport == mode,
                    onClick = { onTransportChange(mode) },
                    label = { Text(mode.name) },
                    modifier = Modifier.testTag("chip_transport_${mode.name}")
                )
            }
        }
        val addressHint = when (transport) {
            PrinterTransportType.LAN -> "IP / IP:Port (e.g. 192.168.1.50:9100)"
            PrinterTransportType.BLUETOOTH -> "Bluetooth MAC (e.g. 00:11:22:33:44:55)"
            PrinterTransportType.USB -> "USB Device Name"
        }
        OutlinedTextField(
            value = address,
            onValueChange = onAddressChange,
            label = { Text(addressHint) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("input_printer_address")
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Paper:", style = MaterialTheme.typography.labelMedium)
            FilterChip(selected = paperWidth <= 58, onClick = { onPaperWidthChange(58) }, label = { Text("58 mm") })
            FilterChip(selected = paperWidth > 58, onClick = { onPaperWidthChange(80) }, label = { Text("80 mm") })
        }
        ToggleSwitchRow("Print as image (Bangla Unicode)", printAsImage, onPrintAsImageChange)
        ToggleSwitchRow("Default receipt printer", isDefault, onIsDefaultChange)
        ToggleSwitchRow("Kitchen / KOT printer", isKitchen, onIsKitchenChange)
    }
}

@Composable
private fun ToggleSwitchRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
