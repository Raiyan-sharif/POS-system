package com.supperpos.core.printing

import com.supperpos.core.common.Money
import com.supperpos.core.common.MoneyFormatConfig
import com.supperpos.core.common.MoneyFormatter
import com.supperpos.core.model.PaymentMethod
import com.supperpos.core.model.SaleDetails
import com.supperpos.core.model.usecase.ShiftSummaryReport
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class ReceiptRenderOptions(
    val shopName: String,
    val branchName: String,
    val headerText: String = "",
    val footerText: String = "Thank you for shopping!",
    val moneyConfig: MoneyFormatConfig = MoneyFormatConfig(),
    val paperWidthMm: Int = 80,
    val includeQr: Boolean = true,
    val openCashDrawer: Boolean = false
)

object ReceiptRenderer {

    fun renderSaleReceipt(details: SaleDetails, options: ReceiptRenderOptions): ReceiptDocument {
        val elements = mutableListOf<ReceiptElement>()
        val sale = details.sale
        val dateStr = formatDate(sale.createdAt)

        elements += ReceiptElement.TextLine(options.shopName, ReceiptAlign.CENTER, ReceiptTextStyle.DOUBLE_SIZE)
        if (options.branchName.isNotBlank()) {
            elements += ReceiptElement.TextLine(options.branchName, ReceiptAlign.CENTER, ReceiptTextStyle.BOLD)
        }
        if (options.headerText.isNotBlank()) {
            elements += ReceiptElement.TextLine(options.headerText, ReceiptAlign.CENTER, ReceiptTextStyle.NORMAL)
        }
        elements += ReceiptElement.Divider('=')
        elements += ReceiptElement.KeyValueLine("Invoice:", sale.invoiceNumber, bold = true)
        elements += ReceiptElement.KeyValueLine("Date:", dateStr)
        details.customer?.let { customer ->
            elements += ReceiptElement.KeyValueLine("Customer:", "${customer.name} (${customer.phone})")
        }
        if (sale.isVoided) {
            elements += ReceiptElement.TextLine("*** VOIDED ***", ReceiptAlign.CENTER, ReceiptTextStyle.BOLD)
        }
        elements += ReceiptElement.Divider('-')

        details.items.forEach { item ->
            val unitFormatted = MoneyFormatter.format(item.unitPrice, options.moneyConfig)
            val totalFormatted = MoneyFormatter.format(item.lineTotal, options.moneyConfig)
            val qtyStr = formatQuantity(item.quantity)
            elements += ReceiptElement.ItemLine(
                name = item.productName,
                qtyPrice = "$qtyStr x $unitFormatted",
                total = totalFormatted,
                note = item.note
            )
        }

        appendSaleTotals(elements, details, options.moneyConfig)

        if (options.includeQr) {
            elements += ReceiptElement.Feed(1)
            elements += ReceiptElement.QrCode("SUPPERPOS:${sale.invoiceNumber}")
        }
        if (options.footerText.isNotBlank()) {
            elements += ReceiptElement.Feed(1)
            elements += ReceiptElement.TextLine(options.footerText, ReceiptAlign.CENTER, ReceiptTextStyle.NORMAL)
        }
        elements += ReceiptElement.Feed(3)

        return ReceiptDocument(
            paperWidthMm = options.paperWidthMm,
            elements = elements,
            openCashDrawer = options.openCashDrawer,
            cutPaper = true
        )
    }

    private fun appendSaleTotals(
        elements: MutableList<ReceiptElement>,
        details: SaleDetails,
        config: MoneyFormatConfig
    ) {
        val sale = details.sale
        elements += ReceiptElement.Divider('-')
        elements += ReceiptElement.KeyValueLine("Subtotal", MoneyFormatter.format(sale.subtotal, config))
        val totalDiscountMinor = sale.itemDiscount.minorUnits + sale.cartDiscount.minorUnits
        if (totalDiscountMinor > 0L) {
            elements += ReceiptElement.KeyValueLine(
                "Discount",
                "-${MoneyFormatter.format(Money(totalDiscountMinor), config)}"
            )
        }
        if (sale.tax.minorUnits > 0L) {
            elements += ReceiptElement.KeyValueLine("VAT/Tax", MoneyFormatter.format(sale.tax, config))
        }
        if (sale.serviceCharge.minorUnits > 0L) {
            elements += ReceiptElement.KeyValueLine("Service Charge", MoneyFormatter.format(sale.serviceCharge, config))
        }
        if (sale.rounding.minorUnits != 0L) {
            elements += ReceiptElement.KeyValueLine("Rounding", MoneyFormatter.format(sale.rounding, config))
        }
        elements += ReceiptElement.Divider('=')
        elements += ReceiptElement.KeyValueLine(
            "GRAND TOTAL",
            MoneyFormatter.format(sale.grandTotal, config),
            bold = true
        )
        details.payments.forEach { payment ->
            val label = if (payment.transactionRef.isNotBlank()) {
                "${payment.method.name} (${payment.transactionRef})"
            } else {
                payment.method.name
            }
            elements += ReceiptElement.KeyValueLine(label, MoneyFormatter.format(payment.amount, config))
        }
        if (sale.change.minorUnits > 0L) {
            elements += ReceiptElement.KeyValueLine("Change", MoneyFormatter.format(sale.change, config))
        }
        if (sale.due.minorUnits > 0L) {
            elements += ReceiptElement.KeyValueLine("Due (Baki)", MoneyFormatter.format(sale.due, config), bold = true)
        }
    }

    fun renderShiftReport(
        report: ShiftSummaryReport,
        shopName: String,
        branchName: String,
        config: MoneyFormatConfig,
        paperWidthMm: Int,
        isZReport: Boolean
    ): ReceiptDocument {
        val title = if (isZReport) "SHIFT CLOSE (Z-REPORT)" else "MID-SHIFT (X-REPORT)"
        val elements = mutableListOf<ReceiptElement>(
            ReceiptElement.TextLine(shopName, ReceiptAlign.CENTER, ReceiptTextStyle.BOLD),
            ReceiptElement.TextLine(branchName, ReceiptAlign.CENTER, ReceiptTextStyle.NORMAL),
            ReceiptElement.TextLine(title, ReceiptAlign.CENTER, ReceiptTextStyle.DOUBLE_HEIGHT),
            ReceiptElement.Divider('='),
            ReceiptElement.KeyValueLine("Opening Cash", MoneyFormatter.format(report.openingCash, config)),
            ReceiptElement.KeyValueLine(
                "Bills (${report.totalSalesCount})",
                MoneyFormatter.format(report.grossSales, config)
            ),
            ReceiptElement.KeyValueLine("Returns", "-${MoneyFormatter.format(report.totalReturns, config)}"),
            ReceiptElement.KeyValueLine("Net Sales", MoneyFormatter.format(report.netSales, config), bold = true),
            ReceiptElement.Divider('-'),
            ReceiptElement.KeyValueLine("Cash In", MoneyFormatter.format(report.cashIn, config)),
            ReceiptElement.KeyValueLine("Cash Out", MoneyFormatter.format(report.cashOut, config)),
            ReceiptElement.KeyValueLine(
                "Expected Cash",
                MoneyFormatter.format(report.expectedCashInDrawer, config),
                bold = true
            )
        )
        report.countedCash?.let {
            elements += ReceiptElement.KeyValueLine("Counted Cash", MoneyFormatter.format(it, config))
        }
        report.overShort?.let {
            elements += ReceiptElement.KeyValueLine("Over / Short", MoneyFormatter.format(it, config), bold = true)
        }
        elements += ReceiptElement.Divider('-')
        PaymentMethod.entries.forEach { method ->
            val amt = report.paymentTotals[method]
            if (amt != null && amt.minorUnits > 0L) {
                elements += ReceiptElement.KeyValueLine(method.name, MoneyFormatter.format(amt, config))
            }
        }
        elements += ReceiptElement.Feed(3)
        return ReceiptDocument(paperWidthMm = paperWidthMm, elements = elements, openCashDrawer = isZReport)
    }

    fun renderKitchenOrderTicket(
        shopName: String,
        branchName: String,
        tableLabel: String,
        orderTypeLabel: String,
        guestCount: Int,
        ticketNumber: String,
        items: List<Pair<String, String>>,
        timestampMillis: Long,
        paperWidthMm: Int
    ): ReceiptDocument {
        val elements = mutableListOf<ReceiptElement>(
            ReceiptElement.TextLine("KITCHEN ORDER TICKET", ReceiptAlign.CENTER, ReceiptTextStyle.DOUBLE_HEIGHT),
            ReceiptElement.TextLine("$shopName ($branchName)", ReceiptAlign.CENTER, ReceiptTextStyle.NORMAL),
            ReceiptElement.Divider('='),
            ReceiptElement.KeyValueLine("KOT #", ticketNumber, bold = true),
            ReceiptElement.KeyValueLine("Order Type", "$orderTypeLabel · Guests: $guestCount"),
            ReceiptElement.KeyValueLine("Table", tableLabel.ifBlank { "Counter" }, bold = true),
            ReceiptElement.KeyValueLine("Time", formatDate(timestampMillis)),
            ReceiptElement.Divider('-')
        )
        items.forEach { (qtyTitle, detailLine) ->
            elements += ReceiptElement.TextLine(qtyTitle, ReceiptAlign.LEFT, ReceiptTextStyle.BOLD)
            if (detailLine.isNotBlank()) {
                elements += ReceiptElement.TextLine("  $detailLine", ReceiptAlign.LEFT, ReceiptTextStyle.NORMAL)
            }
        }
        elements += ReceiptElement.Divider('-')
        elements += ReceiptElement.Feed(3)
        return ReceiptDocument(
            paperWidthMm = paperWidthMm,
            elements = elements,
            openCashDrawer = false,
            cutPaper = true
        )
    }

    fun renderTestReceipt(printerName: String, address: String, paperWidthMm: Int): ReceiptDocument = ReceiptDocument(
        paperWidthMm = paperWidthMm,
        elements = listOf(
            ReceiptElement.TextLine("SupperPOS Test Print", ReceiptAlign.CENTER, ReceiptTextStyle.DOUBLE_SIZE),
            ReceiptElement.Divider('='),
            ReceiptElement.KeyValueLine("Printer:", printerName, bold = true),
            ReceiptElement.KeyValueLine("Address:", address),
            ReceiptElement.KeyValueLine("Width:", "$paperWidthMm mm"),
            ReceiptElement.Divider('-'),
            ReceiptElement.TextLine("Bangla Test: মিনিকেট চাল ৫ কেজি", ReceiptAlign.CENTER, ReceiptTextStyle.NORMAL),
            ReceiptElement.Barcode("8901234567890"),
            ReceiptElement.QrCode("SUPPERPOS-TEST-$paperWidthMm"),
            ReceiptElement.Feed(3)
        ),
        openCashDrawer = false,
        cutPaper = true
    )

    private fun formatQuantity(qty: Double): String {
        val longVal = qty.toLong()
        return if (qty == longVal.toDouble()) longVal.toString() else String.format(Locale.US, "%.2f", qty)
    }

    private fun formatDate(epochMillis: Long): String =
        SimpleDateFormat("dd/MM/yyyy hh:mm a", Locale.US).format(Date(epochMillis))
}
