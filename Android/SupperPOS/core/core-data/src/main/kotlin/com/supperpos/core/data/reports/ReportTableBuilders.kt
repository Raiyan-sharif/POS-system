package com.supperpos.core.data.reports

import com.supperpos.core.common.Money
import com.supperpos.core.common.MoneyFormatConfig
import com.supperpos.core.common.MoneyFormatter
import com.supperpos.core.database.entity.BatchEntity
import com.supperpos.core.database.entity.CashMovementEntity
import com.supperpos.core.database.entity.PurchaseEntity
import com.supperpos.core.database.entity.ShiftEntity
import com.supperpos.core.database.entity.StockMovementEntity
import com.supperpos.core.model.usecase.ProfitAndLossCalculator
import com.supperpos.core.model.usecase.ReportCalculators
import com.supperpos.core.model.usecase.ReportFilter
import com.supperpos.core.model.usecase.ReportTableData
import com.supperpos.core.model.usecase.ReportType
import com.supperpos.core.model.usecase.ReturnReportRow
import com.supperpos.core.model.usecase.SaleItemReportRow
import com.supperpos.core.model.usecase.SalePaymentReportRow
import com.supperpos.core.model.usecase.SaleReportRow
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

internal data class ReportDataset(
    val filter: ReportFilter,
    val sales: List<SaleReportRow>,
    val items: List<SaleItemReportRow>,
    val payments: List<SalePaymentReportRow>,
    val returns: List<ReturnReportRow>,
    val expensesMinor: Long,
    val productsWithStock: List<com.supperpos.core.database.dao.ProductWithStockRow>,
    val stockMovements: List<StockMovementEntity>,
    val batches: List<BatchEntity>,
    val purchases: List<PurchaseEntity>,
    val supplierBalances: List<Pair<String, Long>>,
    val customerDues: List<Pair<String, Long>>,
    val shifts: List<ShiftEntity>,
    val cashMovements: List<CashMovementEntity>,
    val productNameMap: Map<String, String>,
    val nowMillis: Long
)

internal object ReportTableBuilders {

    private val dateFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm", Locale.US)

    fun build(type: ReportType, dataset: ReportDataset, cfg: MoneyFormatConfig, isBangla: Boolean): ReportTableData =
        when (type) {
            ReportType.SALES_SUMMARY -> buildSalesSummary(type, dataset, cfg, isBangla)
            ReportType.SALES_BY_PRODUCT -> buildGroupedTable(
                type,
                dataset,
                cfg,
                isBangla,
                "Product",
                ReportCalculators.groupByProduct(dataset.items)
            )
            ReportType.SALES_BY_CATEGORY -> buildGroupedTable(
                type,
                dataset,
                cfg,
                isBangla,
                "Category",
                ReportCalculators.groupByCategory(dataset.items)
            )
            ReportType.SALES_BY_STAFF -> buildGroupedTable(
                type,
                dataset,
                cfg,
                isBangla,
                "Staff",
                ReportCalculators.groupByStaff(dataset.sales)
            )
            ReportType.SALES_BY_PAYMENT_METHOD -> buildGroupedTable(
                type,
                dataset,
                cfg,
                isBangla,
                "Method",
                ReportCalculators.groupByPaymentMethod(dataset.payments)
            )
            ReportType.SALES_BY_TIME_BUCKET -> buildGroupedTable(
                type,
                dataset,
                cfg,
                isBangla,
                "Period",
                ReportCalculators.groupByTimeBucket(dataset.sales, dataset.filter.granularity)
            )
            ReportType.PROFIT_AND_LOSS -> buildProfitAndLoss(type, dataset, cfg, isBangla)
            ReportType.PRODUCT_GROSS_MARGIN -> buildProductMargin(type, dataset, cfg, isBangla)
            ReportType.STOCK_VALUATION,
            ReportType.STOCK_MOVEMENT,
            ReportType.LOW_STOCK,
            ReportType.EXPIRY_ALERT -> buildInventoryReport(type, dataset, cfg, isBangla)
            ReportType.PURCHASE_REPORT,
            ReportType.SUPPLIER_DUE,
            ReportType.CUSTOMER_DUE -> buildTradeAndDueReport(type, dataset, cfg, isBangla)
            ReportType.TAX_VAT,
            ReportType.SHIFT_REPORTS,
            ReportType.VOIDS_AND_REFUNDS,
            ReportType.DISCOUNT_AUDIT -> buildComplianceReport(type, dataset, cfg, isBangla)
        }

    private fun subtitleFor(dataset: ReportDataset): String {
        val zone = ZoneId.systemDefault()
        val from = Instant.ofEpochMilli(dataset.filter.startMillis).atZone(zone).format(dateFormatter)
        val to = Instant.ofEpochMilli(dataset.filter.endMillis).atZone(zone).format(dateFormatter)
        return "$from to $to"
    }

    private fun fmt(minor: Long, cfg: MoneyFormatConfig): String = MoneyFormatter.format(Money(minor), cfg)

    private fun titleOf(type: ReportType, isBangla: Boolean): String = if (isBangla) type.titleBn else type.titleEn

    private fun buildSalesSummary(
        type: ReportType,
        dataset: ReportDataset,
        cfg: MoneyFormatConfig,
        isBangla: Boolean
    ): ReportTableData {
        val summary = ReportCalculators.summarizeSales(dataset.sales, dataset.returns)
        val rows = listOf(
            listOf("Active Bills", summary.billCount.toString()),
            listOf("Voided Bills", summary.voidedCount.toString()),
            listOf("Returns", summary.returnCount.toString()),
            listOf("Gross Sales", fmt(summary.grossSalesMinor, cfg)),
            listOf("Total Discounts", fmt(summary.totalDiscountMinor, cfg)),
            listOf("Tax / VAT", fmt(summary.totalTaxMinor, cfg)),
            listOf("Refunds", fmt(summary.refundsMinor, cfg)),
            listOf("Net Sales", fmt(summary.netSalesMinor, cfg)),
            listOf("Average Bill", fmt(summary.averageBillMinor, cfg)),
            listOf("Due Created (Baki)", fmt(summary.dueCreatedMinor, cfg))
        )
        return ReportTableData(
            type = type,
            title = titleOf(type, isBangla),
            subtitle = subtitleFor(dataset),
            headers = listOf("Metric", "Value"),
            rows = rows,
            summaryLines = listOf(
                "Net Sales" to fmt(summary.netSalesMinor, cfg),
                "Bills" to summary.billCount.toString()
            )
        )
    }

    private fun buildGroupedTable(
        type: ReportType,
        dataset: ReportDataset,
        cfg: MoneyFormatConfig,
        isBangla: Boolean,
        keyHeader: String,
        metrics: List<com.supperpos.core.model.usecase.GroupedReportMetric>
    ): ReportTableData {
        val rows = metrics.map {
            listOf(
                it.label,
                it.count.toString(),
                String.format(Locale.US, "%.2f", it.quantity),
                fmt(it.discountMinor, cfg),
                fmt(it.netMinor, cfg)
            )
        }
        val total = metrics.sumOf { it.netMinor }
        return ReportTableData(
            type = type,
            title = titleOf(type, isBangla),
            subtitle = subtitleFor(dataset),
            headers = listOf(keyHeader, "Count", "Qty", "Discount", "Net"),
            rows = rows,
            summaryLines = listOf("Total" to fmt(total, cfg))
        )
    }

    private fun buildProfitAndLoss(
        type: ReportType,
        dataset: ReportDataset,
        cfg: MoneyFormatConfig,
        isBangla: Boolean
    ): ReportTableData {
        val pl = ProfitAndLossCalculator.calculate(dataset.sales, dataset.items, dataset.returns, dataset.expensesMinor)
        val rows = listOf(
            listOf("Gross Sales (incl. tax)", fmt(pl.grossSalesMinor, cfg)),
            listOf("Tax / VAT Collected", fmt(pl.taxCollectedMinor, cfg)),
            listOf("Sales Refunds", fmt(pl.refundsMinor, cfg)),
            listOf("Net Revenue (excl. tax)", fmt(pl.netRevenueExclTaxMinor, cfg)),
            listOf("Cost of Goods Sold (COGS)", fmt(pl.cogsMinor, cfg)),
            listOf("Gross Profit", fmt(pl.grossProfitMinor, cfg)),
            listOf("Gross Margin %", "${pl.grossMarginPercent}%"),
            listOf("Operating Expenses", fmt(pl.expensesMinor, cfg)),
            listOf("Net Profit", fmt(pl.netProfitMinor, cfg))
        )
        return ReportTableData(
            type = type,
            title = titleOf(type, isBangla),
            subtitle = subtitleFor(dataset),
            headers = listOf("Line Item", "Amount"),
            rows = rows,
            summaryLines = listOf(
                "Gross Profit" to "${fmt(pl.grossProfitMinor, cfg)} (${pl.grossMarginPercent}%)",
                "Net Profit" to fmt(pl.netProfitMinor, cfg)
            )
        )
    }

    private fun buildProductMargin(
        type: ReportType,
        dataset: ReportDataset,
        cfg: MoneyFormatConfig,
        isBangla: Boolean
    ): ReportTableData {
        val grouped = ReportCalculators.groupByProduct(dataset.items)
        val rows = grouped.map {
            val pct = if (it.netMinor > 0L) (it.profitMinor * 100.0) / it.netMinor.toDouble() else 0.0
            listOf(
                it.label,
                String.format(Locale.US, "%.2f", it.quantity),
                fmt(it.netMinor, cfg),
                fmt(it.costMinor, cfg),
                fmt(it.profitMinor, cfg),
                String.format(Locale.US, "%.1f%%", pct)
            )
        }
        return ReportTableData(
            type = type,
            title = titleOf(type, isBangla),
            subtitle = subtitleFor(dataset),
            headers = listOf("Product", "Qty", "Net Rev", "COGS", "Profit", "Margin"),
            rows = rows,
            summaryLines = listOf("Total Gross Profit" to fmt(grouped.sumOf { it.profitMinor }, cfg))
        )
    }

    private fun buildInventoryReport(
        type: ReportType,
        dataset: ReportDataset,
        cfg: MoneyFormatConfig,
        isBangla: Boolean
    ): ReportTableData = when (type) {
        ReportType.STOCK_VALUATION -> buildStockValuationTable(type, dataset, cfg, isBangla)
        ReportType.LOW_STOCK -> buildLowStockTable(type, dataset, isBangla)
        ReportType.EXPIRY_ALERT -> buildExpiryAlertTable(type, dataset, isBangla)
        else -> {
            val mvRows = dataset.stockMovements.map { m ->
                listOf(
                    dataset.productNameMap[m.productId] ?: m.productId,
                    m.type.name,
                    String.format(Locale.US, "%.2f", m.quantityDelta),
                    m.reason
                )
            }
            ReportTableData(
                type,
                titleOf(type, isBangla),
                subtitleFor(dataset),
                listOf("Product", "Type", "Delta", "Reason"),
                mvRows
            )
        }
    }

    private fun buildStockValuationTable(
        type: ReportType,
        dataset: ReportDataset,
        cfg: MoneyFormatConfig,
        isBangla: Boolean
    ): ReportTableData {
        var totalCost = 0L
        var totalRetail = 0L
        val rows = dataset.productsWithStock.map { row ->
            val stock = row.currentStock ?: 0.0
            val costVal = kotlin.math.round(stock * row.product.costPriceMinor).toLong()
            val sellVal = kotlin.math.round(stock * row.product.sellingPriceMinor).toLong()
            totalCost += costVal
            totalRetail += sellVal
            listOf(row.product.nameEn, String.format(Locale.US, "%.2f", stock), fmt(costVal, cfg), fmt(sellVal, cfg))
        }
        return ReportTableData(
            type,
            titleOf(type, isBangla),
            subtitleFor(dataset),
            listOf("Product", "Stock", "Cost Value", "Sale Value"),
            rows,
            listOf("Total Cost Value" to fmt(totalCost, cfg), "Total Sale Value" to fmt(totalRetail, cfg))
        )
    }

    private fun buildLowStockTable(type: ReportType, dataset: ReportDataset, isBangla: Boolean): ReportTableData {
        val lowRows = dataset.productsWithStock.filter {
            val stock = it.currentStock ?: 0.0
            it.product.trackStock && stock <= it.product.lowStockAlertLevel
        }.map {
            listOf(
                it.product.nameEn,
                String.format(Locale.US, "%.2f", it.currentStock ?: 0.0),
                String.format(Locale.US, "%.2f", it.product.lowStockAlertLevel)
            )
        }
        return ReportTableData(
            type,
            titleOf(type, isBangla),
            subtitleFor(dataset),
            listOf("Product", "Current Stock", "Alert Level"),
            lowRows
        )
    }

    private fun buildExpiryAlertTable(type: ReportType, dataset: ReportDataset, isBangla: Boolean): ReportTableData {
        val horizon = dataset.nowMillis + 30L * 86_400_000L
        val expRows = dataset.batches
            .filter { it.expiryDateMillis != null && it.expiryDateMillis!! <= horizon }
            .sortedBy { it.expiryDateMillis }
            .map { b ->
                val name = dataset.productNameMap[b.productId] ?: b.productId
                val dateStr = Instant.ofEpochMilli(b.expiryDateMillis!!).atZone(ZoneId.systemDefault())
                    .toLocalDate().toString()
                listOf(name, b.batchNumber, dateStr, String.format(Locale.US, "%.2f", b.quantityRemaining))
            }
        return ReportTableData(
            type,
            titleOf(type, isBangla),
            "Expiring within 30 days",
            listOf("Product", "Batch", "Expiry", "Remaining"),
            expRows
        )
    }

    private fun buildTradeAndDueReport(
        type: ReportType,
        dataset: ReportDataset,
        cfg: MoneyFormatConfig,
        isBangla: Boolean
    ): ReportTableData = when (type) {
        ReportType.PURCHASE_REPORT -> {
            val rows = dataset.purchases.map {
                listOf(it.referenceNumber, it.status, fmt(it.totalMinor, cfg), fmt(it.paidMinor, cfg))
            }
            ReportTableData(
                type,
                titleOf(type, isBangla),
                subtitleFor(dataset),
                listOf("PO #", "Status", "Total", "Paid"),
                rows,
                listOf("Total Purchases" to fmt(dataset.purchases.sumOf { it.totalMinor }, cfg))
            )
        }
        ReportType.SUPPLIER_DUE -> {
            val rows = dataset.supplierBalances.filter { it.second > 0L }.map { (name, due) ->
                listOf(name, fmt(due, cfg))
            }
            ReportTableData(
                type,
                titleOf(type, isBangla),
                "Outstanding supplier payables",
                listOf("Supplier", "Payable Due"),
                rows,
                listOf("Total Payable" to fmt(dataset.supplierBalances.sumOf { it.second.coerceAtLeast(0L) }, cfg))
            )
        }
        else -> {
            val rows = dataset.customerDues.filter { it.second > 0L }.map { (name, due) ->
                listOf(name, fmt(due, cfg))
            }
            ReportTableData(
                type,
                titleOf(type, isBangla),
                "Outstanding customer receivables (Baki)",
                listOf("Customer", "Due Balance"),
                rows,
                listOf("Total Receivable" to fmt(dataset.customerDues.sumOf { it.second.coerceAtLeast(0L) }, cfg))
            )
        }
    }

    private fun buildComplianceReport(
        type: ReportType,
        dataset: ReportDataset,
        cfg: MoneyFormatConfig,
        isBangla: Boolean
    ): ReportTableData = when (type) {
        ReportType.TAX_VAT -> {
            val vat = ReportCalculators.calculateTaxVat(dataset.sales)
            ReportTableData(
                type,
                titleOf(type, isBangla),
                subtitleFor(dataset),
                listOf("Metric", "Amount"),
                listOf(
                    listOf("Active Bills", vat.billCount.toString()),
                    listOf("Taxable Net Sales", fmt(vat.taxableNetSalesMinor, cfg)),
                    listOf("VAT / Tax Collected", fmt(vat.taxCollectedMinor, cfg)),
                    listOf("Service Charges", fmt(vat.serviceChargeMinor, cfg)),
                    listOf("Voided Tax", fmt(vat.voidedTaxMinor, cfg))
                )
            )
        }
        ReportType.SHIFT_REPORTS -> {
            val rows = dataset.shifts.map { s ->
                val status = if (s.isClosed) "Z-Closed" else "X-Open"
                val counted = s.countedCashMinor?.let { fmt(it, cfg) } ?: "-"
                val variance = s.countedCashMinor?.let { fmt(it - s.expectedCashMinor, cfg) } ?: "-"
                listOf(
                    s.id.take(8),
                    status,
                    fmt(s.openingCashMinor, cfg),
                    fmt(s.expectedCashMinor, cfg),
                    counted,
                    variance
                )
            }
            ReportTableData(
                type,
                titleOf(type, isBangla),
                subtitleFor(dataset),
                listOf("Shift", "State", "Opening", "Expected", "Counted", "Over/Short"),
                rows
            )
        }
        ReportType.VOIDS_AND_REFUNDS -> {
            val voidRows = dataset.sales.filter { it.isVoided }.map {
                listOf("VOID", it.invoiceNumber, fmt(it.grandTotalMinor, cfg), it.voidReason ?: "-")
            }
            val retRows = dataset.returns.map {
                listOf("RETURN", "${it.returnNumber} (${it.invoiceNumber})", fmt(it.totalRefundMinor, cfg), it.reason)
            }
            ReportTableData(
                type,
                titleOf(type, isBangla),
                subtitleFor(dataset),
                listOf("Type", "Ref #", "Amount", "Reason"),
                voidRows + retRows
            )
        }
        else -> {
            val discRows = dataset.sales
                .filter { !it.isVoided && it.totalDiscountMinor > 0L }
                .map {
                    listOf(
                        it.invoiceNumber,
                        it.createdByUserName,
                        fmt(it.totalDiscountMinor, cfg),
                        fmt(it.grandTotalMinor, cfg)
                    )
                }
            ReportTableData(
                type,
                titleOf(type, isBangla),
                subtitleFor(dataset),
                listOf("Invoice", "Staff", "Discount", "Grand Total"),
                discRows,
                listOf(
                    "Total Discount Given" to
                        fmt(dataset.sales.filter { !it.isVoided }.sumOf { it.totalDiscountMinor }, cfg)
                )
            )
        }
    }
}
