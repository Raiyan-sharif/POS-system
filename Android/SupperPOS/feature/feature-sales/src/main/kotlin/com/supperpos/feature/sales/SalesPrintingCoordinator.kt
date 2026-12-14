package com.supperpos.feature.sales

import com.supperpos.core.common.AppResult
import com.supperpos.core.common.MoneyFormatConfig
import com.supperpos.core.data.repository.PrinterRepository
import com.supperpos.core.data.repository.SettingRepository
import com.supperpos.core.model.SaleDetails
import com.supperpos.core.model.usecase.ShiftSummaryReport
import com.supperpos.core.printing.EscPosEncoder
import com.supperpos.core.printing.PrintQueueManager
import com.supperpos.core.printing.ReceiptBitmapRenderer
import com.supperpos.core.printing.ReceiptPdfFormat
import com.supperpos.core.printing.ReceiptPdfGenerator
import com.supperpos.core.printing.ReceiptRenderOptions
import com.supperpos.core.printing.ReceiptRenderer
import com.supperpos.core.sync.SyncScheduler
import java.io.File
import javax.inject.Inject

class SalesPrintingCoordinator @Inject constructor(
    private val printerRepository: PrinterRepository,
    private val settingRepository: SettingRepository,
    private val printQueueManager: PrintQueueManager,
    private val receiptPdfGenerator: ReceiptPdfGenerator,
    private val syncScheduler: SyncScheduler
) {

    fun schedulePostSaleSync() {
        syncScheduler.enqueueDebouncedPostSaleSync()
    }

    suspend fun executePrintUiEvent(state: SalesUiState, event: SalesUiEvent): SalesUiState? {
        val moneyCfg = MoneyFormatConfig(
            currencySymbol = state.currencySymbol,
            useBanglaDigits = state.useBanglaDigits
        )
        return when (event) {
            is SalesUiEvent.PrintSaleThermal -> {
                val hasCash = event.details.payments.any { it.method.name == "CASH" }
                val res = printSaleReceipt(
                    state.branchId,
                    state.shopName,
                    state.branchName,
                    event.details,
                    moneyCfg,
                    openCashDrawer = hasCash
                )
                applyPrintMessage(state, res)
            }
            is SalesUiEvent.ExportSalePdf -> {
                val file = generateSalePdf(
                    event.outputDir,
                    state.branchId,
                    state.shopName,
                    state.branchName,
                    event.details,
                    event.format,
                    moneyCfg
                )
                state.copy(
                    pendingPdfDispatch = PendingPdfDispatch(
                        file = file,
                        jobName = "Invoice_${event.details.sale.invoiceNumber}",
                        shareOnly = event.shareOnly
                    )
                )
            }
            is SalesUiEvent.PrintShiftReport -> {
                val report = state.shiftSummary ?: return null
                val res = printShiftReport(
                    state.branchId,
                    state.shopName,
                    state.branchName,
                    report,
                    event.isZReport,
                    moneyCfg
                )
                applyPrintMessage(state, res)
            }
            else -> null
        }
    }

    suspend fun applyCompletedSaleAndAutoPrint(cur: SalesUiState, details: SaleDetails): SalesUiState {
        val moneyCfg = MoneyFormatConfig(
            currencySymbol = cur.currencySymbol,
            useBanglaDigits = cur.useBanglaDigits
        )
        val autoNote = autoPrintSaleIfEnabled(cur.branchId, cur.shopName, cur.branchName, details, moneyCfg)
        val msg = listOfNotNull("Invoice ${details.sale.invoiceNumber} completed", autoNote).joinToString(" · ")
        val reset = cur.copy(
            showPaymentDialog = false,
            showMobileCartSheet = false,
            cartLines = emptyList(),
            attachedCustomer = null,
            cartDiscountText = "",
            appliedCoupon = null,
            serviceChargeText = "",
            saleNote = "",
            resumedHeldCartId = null,
            lastCompletedSale = details,
            snackbarMessage = msg
        )
        return reset.copy(cartTotals = SalesCartLogic.recalculate(reset))
    }

    private fun applyPrintMessage(state: SalesUiState, res: AppResult<String>): SalesUiState = when (res) {
        is AppResult.Success -> state.copy(snackbarMessage = res.data)
        is AppResult.Error -> state.copy(errorMessage = res.message)
    }

    suspend fun autoPrintSaleIfEnabled(
        branchId: String,
        shopName: String,
        branchName: String,
        details: SaleDetails,
        moneyConfig: MoneyFormatConfig
    ): String? {
        val autoPrint = settingRepository.getSetting(branchId, "printing.auto_print")
            ?.value?.toBooleanStrictOrNull() ?: false
        val printer = if (autoPrint) printerRepository.getDefaultReceiptPrinter(branchId) else null
        return if (printer == null) {
            null
        } else {
            val hasCashPayment = details.payments.any { it.method.name == "CASH" }
            when (
                val res = printSaleReceipt(
                    branchId = branchId,
                    shopName = shopName,
                    branchName = branchName,
                    details = details,
                    moneyConfig = moneyConfig,
                    openCashDrawer = hasCashPayment
                )
            ) {
                is AppResult.Success -> "Auto-print queued (${printer.name})"
                is AppResult.Error -> res.message
            }
        }
    }

    suspend fun printSaleReceipt(
        branchId: String,
        shopName: String,
        branchName: String,
        details: SaleDetails,
        moneyConfig: MoneyFormatConfig,
        openCashDrawer: Boolean
    ): AppResult<String> {
        val printer = printerRepository.getDefaultReceiptPrinter(branchId)
            ?: return AppResult.Error("No default receipt printer configured in Settings")
        val header = settingRepository.getSetting(branchId, "receipt.header")?.value.orEmpty()
        val footer = settingRepository.getSetting(branchId, "receipt.footer")
            ?.value?.ifBlank { null } ?: "Thank you for shopping!"
        val copies = (
            settingRepository.getSetting(branchId, "printing.receipt_copies")
                ?.value?.toIntOrNull() ?: 1
            ).coerceIn(1, 5)
        val doc = ReceiptRenderer.renderSaleReceipt(
            details = details,
            options = ReceiptRenderOptions(
                shopName = shopName,
                branchName = branchName,
                headerText = header,
                footerText = footer,
                moneyConfig = moneyConfig,
                paperWidthMm = printer.paperWidthMm,
                includeQr = true,
                openCashDrawer = openCashDrawer
            )
        )
        val bytes = if (printer.printAsImage) {
            ReceiptBitmapRenderer.encodeAsEscPosRaster(doc)
        } else {
            EscPosEncoder.encode(doc)
        }
        printQueueManager.enqueue(
            title = "Receipt ${details.sale.invoiceNumber}",
            printer = printer,
            bytes = bytes,
            copies = copies
        )
        return AppResult.Success("Queued ${copies}x receipt on ${printer.name}")
    }

    suspend fun printShiftReport(
        branchId: String,
        shopName: String,
        branchName: String,
        report: ShiftSummaryReport,
        isZReport: Boolean,
        moneyConfig: MoneyFormatConfig
    ): AppResult<String> {
        val printer = printerRepository.getDefaultReceiptPrinter(branchId)
            ?: return AppResult.Error("No default receipt printer configured in Settings")
        val doc = ReceiptRenderer.renderShiftReport(
            report = report,
            shopName = shopName,
            branchName = branchName,
            config = moneyConfig,
            paperWidthMm = printer.paperWidthMm,
            isZReport = isZReport
        )
        val bytes = if (printer.printAsImage) {
            ReceiptBitmapRenderer.encodeAsEscPosRaster(doc)
        } else {
            EscPosEncoder.encode(doc)
        }
        val label = if (isZReport) "Z-Report" else "X-Report"
        printQueueManager.enqueue(title = label, printer = printer, bytes = bytes)
        return AppResult.Success("Queued $label on ${printer.name}")
    }

    suspend fun kickCashDrawer(branchId: String): AppResult<String> {
        val printer = printerRepository.getDefaultReceiptPrinter(branchId)
            ?: return AppResult.Error("No default receipt printer configured in Settings")
        printQueueManager.enqueue(
            title = "Open Drawer",
            printer = printer,
            bytes = EscPosEncoder.openDrawerCommand()
        )
        return AppResult.Success("Cash drawer command queued on ${printer.name}")
    }

    suspend fun generateSalePdf(
        outputDir: File,
        branchId: String,
        shopName: String,
        branchName: String,
        details: SaleDetails,
        format: ReceiptPdfFormat,
        moneyConfig: MoneyFormatConfig
    ): File {
        val header = settingRepository.getSetting(branchId, "receipt.header")?.value.orEmpty()
        val footer = settingRepository.getSetting(branchId, "receipt.footer")
            ?.value?.ifBlank { null } ?: "Thank you for shopping!"
        val widthMm = when (format) {
            ReceiptPdfFormat.THERMAL_58MM -> 58
            ReceiptPdfFormat.THERMAL_80MM, ReceiptPdfFormat.A4_INVOICE -> 80
        }
        val doc = ReceiptRenderer.renderSaleReceipt(
            details = details,
            options = ReceiptRenderOptions(
                shopName = shopName,
                branchName = branchName,
                headerText = header,
                footerText = footer,
                moneyConfig = moneyConfig,
                paperWidthMm = widthMm,
                includeQr = true,
                openCashDrawer = false
            )
        )
        val safeInvoice = details.sale.invoiceNumber.replace(Regex("[^A-Za-z0-9._-]"), "_")
        val file = File(outputDir, "${safeInvoice}_${format.name}.pdf")
        return receiptPdfGenerator.generateToFile(doc, format, file)
    }
}
