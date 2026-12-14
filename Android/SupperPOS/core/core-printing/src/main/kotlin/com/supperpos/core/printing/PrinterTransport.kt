package com.supperpos.core.printing

import android.Manifest
import android.annotation.SuppressLint
import android.app.PendingIntent
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbEndpoint
import android.hardware.usb.UsbInterface
import android.hardware.usb.UsbManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.supperpos.core.model.PrinterConfig
import com.supperpos.core.model.PrinterTransportType
import dagger.hilt.android.qualifiers.ApplicationContext
import java.net.InetSocketAddress
import java.net.Socket
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class DiscoveredPrinter(val name: String, val address: String, val transportType: PrinterTransportType)

fun interface PrinterSender {
    suspend fun send(printer: PrinterConfig, bytes: ByteArray): Result<Unit>
}

@Singleton
class PrinterTransportRouter @Inject constructor(@ApplicationContext private val context: Context) : PrinterSender {

    private val bluetooth = BluetoothPrinterTransport(context)
    private val usb = UsbPrinterTransport(context)
    private val lan = LanPrinterTransport()

    override suspend fun send(printer: PrinterConfig, bytes: ByteArray): Result<Unit> = when (printer.transportType) {
        PrinterTransportType.BLUETOOTH -> bluetooth.send(printer, bytes)
        PrinterTransportType.USB -> usb.send(printer, bytes)
        PrinterTransportType.LAN -> lan.send(printer, bytes)
    }

    fun discoverBluetoothPrinters(): List<DiscoveredPrinter> = bluetooth.getPairedPrinters()

    fun discoverUsbPrinters(): List<DiscoveredPrinter> = usb.listPrinters()

    fun hasBluetoothPermission(): Boolean = bluetooth.hasConnectPermission()

    fun requestUsbPermission(addressOrDeviceName: String) {
        usb.requestPermission(addressOrDeviceName)
    }
}

private class BluetoothPrinterTransport(private val context: Context) {

    fun hasConnectPermission(): Boolean = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) ==
            PackageManager.PERMISSION_GRANTED
    } else {
        true
    }

    @SuppressLint("MissingPermission")
    fun getPairedPrinters(): List<DiscoveredPrinter> {
        val adapter = if (hasConnectPermission()) {
            (context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter
        } else {
            null
        }
        return if (adapter == null) {
            emptyList()
        } else {
            runCatching {
                adapter.bondedDevices.orEmpty().map { dev ->
                    DiscoveredPrinter(
                        name = dev.name ?: dev.address,
                        address = dev.address,
                        transportType = PrinterTransportType.BLUETOOTH
                    )
                }
            }.getOrDefault(emptyList())
        }
    }

    @SuppressLint("MissingPermission")
    suspend fun send(printer: PrinterConfig, bytes: ByteArray): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            check(hasConnectPermission()) { "Bluetooth permission not granted" }
            val manager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
            val adapter = manager?.adapter ?: error("Bluetooth adapter unavailable")
            val device = adapter.getRemoteDevice(printer.address.trim())
            val socket = device.createRfcommSocketToServiceRecord(SPP_UUID)
            socket.use { s ->
                s.connect()
                s.outputStream.write(bytes)
                s.outputStream.flush()
            }
        }
    }

    companion object {
        private val SPP_UUID: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
    }
}

private class UsbPrinterTransport(private val context: Context) {

    fun listPrinters(): List<DiscoveredPrinter> {
        val manager = context.getSystemService(Context.USB_SERVICE) as? UsbManager ?: return emptyList()
        return manager.deviceList.values.map { device ->
            DiscoveredPrinter(
                name = device.productName ?: "USB Printer (${device.vendorId}:${device.productId})",
                address = device.deviceName,
                transportType = PrinterTransportType.USB
            )
        }
    }

    fun requestPermission(deviceName: String) {
        val manager = context.getSystemService(Context.USB_SERVICE) as? UsbManager
        val target = manager?.deviceList?.get(deviceName)
        if (manager != null && target != null && !manager.hasPermission(target)) {
            val intent = PendingIntent.getBroadcast(
                context,
                0,
                Intent("com.supperpos.USB_PERMISSION"),
                PendingIntent.FLAG_IMMUTABLE
            )
            manager.requestPermission(target, intent)
        }
    }

    suspend fun send(printer: PrinterConfig, bytes: ByteArray): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val manager = context.getSystemService(Context.USB_SERVICE) as? UsbManager
                ?: error("USB Host service unavailable")
            val device = manager.deviceList[printer.address]
                ?: manager.deviceList.values.firstOrNull {
                    "${it.vendorId}:${it.productId}" == printer.address
                }
                ?: error("USB printer not connected: ${printer.address}")
            check(manager.hasPermission(device)) { "USB printer permission not granted" }
            val (usbInterface, endpoint) = findOutEndpoint(device)
                ?: error("No bulk OUT endpoint found on USB device")
            val connection = manager.openDevice(device) ?: error("Unable to open USB connection")
            try {
                check(connection.claimInterface(usbInterface, true)) { "Failed to claim USB interface" }
                writeChunked(connection, endpoint, bytes)
            } finally {
                connection.releaseInterface(usbInterface)
                connection.close()
            }
        }
    }

    private fun writeChunked(
        connection: android.hardware.usb.UsbDeviceConnection,
        endpoint: UsbEndpoint,
        bytes: ByteArray
    ) {
        var offset = 0
        while (offset < bytes.size) {
            val count = minOf(USB_CHUNK_BYTES, bytes.size - offset)
            val slice = bytes.copyOfRange(offset, offset + count)
            val sent = connection.bulkTransfer(endpoint, slice, count, USB_TIMEOUT_MS)
            check(sent >= 0) { "USB bulk transfer failed" }
            offset += count
        }
    }

    private fun findOutEndpoint(device: UsbDevice): Pair<UsbInterface, UsbEndpoint>? {
        for (i in 0 until device.interfaceCount) {
            val iface = device.getInterface(i)
            for (j in 0 until iface.endpointCount) {
                val ep = iface.getEndpoint(j)
                val isBulkOut = ep.type == UsbConstants.USB_ENDPOINT_XFER_BULK &&
                    ep.direction == UsbConstants.USB_DIR_OUT
                if (isBulkOut) return iface to ep
            }
        }
        return null
    }

    companion object {
        private const val USB_CHUNK_BYTES = 4096
        private const val USB_TIMEOUT_MS = 5000
    }
}

private class LanPrinterTransport {

    suspend fun send(printer: PrinterConfig, bytes: ByteArray): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val (host, port) = parseHostAndPort(printer.address)
            Socket().use { socket ->
                socket.connect(InetSocketAddress(host, port), SOCKET_TIMEOUT_MS)
                socket.soTimeout = SOCKET_TIMEOUT_MS
                socket.getOutputStream().use { stream ->
                    stream.write(bytes)
                    stream.flush()
                }
            }
        }
    }

    private fun parseHostAndPort(address: String): Pair<String, Int> {
        val parts = address.trim().split(":")
        val host = parts.firstOrNull().orEmpty().trim()
        require(host.isNotEmpty()) { "LAN printer IP address is empty" }
        val port = parts.getOrNull(1)?.toIntOrNull() ?: DEFAULT_ESC_POS_PORT
        return host to port
    }

    companion object {
        private const val DEFAULT_ESC_POS_PORT = 9100
        private const val SOCKET_TIMEOUT_MS = 5000
    }
}
