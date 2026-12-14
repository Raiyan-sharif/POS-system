package com.supperpos.core.model

enum class PrinterTransportType {
    BLUETOOTH,
    USB,
    LAN
}

data class PrinterConfig(
    val id: String,
    val businessId: String,
    val branchId: String,
    val name: String,
    val transportType: PrinterTransportType,
    val address: String,
    val paperWidthMm: Int = 80,
    val printAsImage: Boolean = false,
    val isDefaultReceipt: Boolean = false,
    val isKitchenPrinter: Boolean = false,
    val createdAt: Long,
    val updatedAt: Long
)
