package com.supperpos.core.model.usecase

import com.supperpos.core.common.Money
import com.supperpos.core.model.PaymentMethod
import java.math.BigDecimal
import java.math.RoundingMode

enum class TimeBucketGranularity {
    HOUR,
    DAY,
    MONTH
}

enum class ReportExportFormat(val extension: String, val mimeType: String) {
    PDF("pdf", "application/pdf"),
    CSV("csv", "text/csv"),
    XLSX("xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
}

enum class ReportType(val titleEn: String, val titleBn: String) {
    SALES_SUMMARY("Sales Summary", "বিক্রয় সারাংশ"),
    SALES_BY_PRODUCT("Sales by Product", "পণ্য অনুযায়ী বিক্রয়"),
    SALES_BY_CATEGORY("Sales by Category", "ক্যাটাগরি অনুযায়ী বিক্রয়"),
    SALES_BY_STAFF("Sales by Staff", "কর্মী অনুযায়ী বিক্রয়"),
    SALES_BY_PAYMENT_METHOD("Sales by Payment Method", "পেমেন্ট পদ্ধতি অনুযায়ী বিক্রয়"),
    SALES_BY_TIME_BUCKET("Sales by Hour / Day / Month", "সময় অনুযায়ী বিক্রয়"),
    PROFIT_AND_LOSS("Profit & Loss", "লাভ ও ক্ষতি"),
    PRODUCT_GROSS_MARGIN("Gross Margin per Product", "পণ্যভিত্তিক মুনাফা"),
    STOCK_VALUATION("Stock Valuation", "স্টক মূল্যায়ন"),
    STOCK_MOVEMENT("Stock Movements", "স্টক মুভমেন্ট"),
    LOW_STOCK("Low Stock Report", "কম স্টক রিপোর্ট"),
    EXPIRY_ALERT("Batch Expiry Report", "মেয়াদোত্তীর্ণ রিপোর্ট"),
    PURCHASE_REPORT("Purchase Report", "ক্রয় রিপোর্ট"),
    SUPPLIER_DUE("Supplier Due Report", "সরবরাহকারী বকেয়া"),
    CUSTOMER_DUE("Customer Due (Baki)", "ক্রেতা বকেয়া"),
    TAX_VAT("Tax / VAT Report", "ভ্যাট / ট্যাক্স রিপোর্ট"),
    SHIFT_REPORTS("Shift (X / Z) Reports", "শিফট (X / Z) রিপোর্ট"),
    VOIDS_AND_REFUNDS("Voids & Refunds Audit", "বাতিল ও রিফান্ড অডিট"),
    DISCOUNT_AUDIT("Discount Audit Report", "ডিসকাউন্ট অডিট রিপোর্ট")
}

data class ReportFilter(
    val branchId: String? = null,
    val startMillis: Long,
    val endMillis: Long,
    val userId: String? = null,
    val categoryId: String? = null,
    val granularity: TimeBucketGranularity = TimeBucketGranularity.DAY
)

data class SaleReportRow(
    val id: String,
    val branchId: String,
    val invoiceNumber: String,
    val createdByUserId: String,
    val createdByUserName: String,
    val subtotalMinor: Long,
    val itemDiscountMinor: Long,
    val cartDiscountMinor: Long,
    val couponDiscountMinor: Long,
    val taxMinor: Long,
    val serviceChargeMinor: Long,
    val roundingMinor: Long,
    val grandTotalMinor: Long,
    val paidMinor: Long,
    val dueMinor: Long,
    val isVoided: Boolean,
    val voidReason: String?,
    val createdAt: Long
) {
    val totalDiscountMinor: Long
        get() = itemDiscountMinor + cartDiscountMinor + couponDiscountMinor
}

data class SaleItemReportRow(
    val id: String,
    val saleId: String,
    val productId: String,
    val productName: String,
    val categoryId: String,
    val categoryName: String,
    val quantity: Double,
    val costPriceMinor: Long,
    val discountMinor: Long,
    val taxMinor: Long,
    val lineTotalMinor: Long,
    val isVoidedSale: Boolean = false
) {
    val totalCostMinor: Long
        get() = BigDecimal.valueOf(costPriceMinor)
            .multiply(BigDecimal.valueOf(quantity))
            .setScale(0, RoundingMode.HALF_UP)
            .longValueExact()
}

data class SalePaymentReportRow(
    val saleId: String,
    val method: PaymentMethod,
    val amountMinor: Long,
    val isVoidedSale: Boolean,
    val createdAt: Long
)

data class ReturnReportRow(
    val id: String,
    val returnNumber: String,
    val saleId: String,
    val invoiceNumber: String,
    val refundMethod: PaymentMethod,
    val totalRefundMinor: Long,
    val taxRefundMinor: Long = 0L,
    val restockedCostMinor: Long,
    val reason: String,
    val createdAt: Long
)

data class GroupedReportMetric(
    val key: String,
    val label: String,
    val count: Int,
    val quantity: Double,
    val grossMinor: Long,
    val discountMinor: Long,
    val taxMinor: Long,
    val netMinor: Long,
    val costMinor: Long,
    val profitMinor: Long
) {
    val grossMarginPercent: Double
        get() = if (netMinor > 0L) {
            BigDecimal.valueOf(profitMinor)
                .multiply(BigDecimal.valueOf(100))
                .divide(BigDecimal.valueOf(netMinor), 2, RoundingMode.HALF_UP)
                .toDouble()
        } else {
            0.0
        }
}

data class ProfitAndLossReport(
    val grossSalesMinor: Long,
    val refundsMinor: Long,
    val taxCollectedMinor: Long,
    val netRevenueExclTaxMinor: Long,
    val cogsMinor: Long,
    val grossProfitMinor: Long,
    val grossMarginPercent: Double,
    val expensesMinor: Long,
    val netProfitMinor: Long
) {
    val grossSalesMoney: Money get() = Money(grossSalesMinor)
    val refundsMoney: Money get() = Money(refundsMinor)
    val taxCollectedMoney: Money get() = Money(taxCollectedMinor)
    val netRevenueExclTaxMoney: Money get() = Money(netRevenueExclTaxMinor)
    val cogsMoney: Money get() = Money(cogsMinor)
    val grossProfitMoney: Money get() = Money(grossProfitMinor)
    val expensesMoney: Money get() = Money(expensesMinor)
    val netProfitMoney: Money get() = Money(netProfitMinor)
}

data class SalesSummaryReport(
    val billCount: Int,
    val voidedCount: Int,
    val returnCount: Int,
    val grossSalesMinor: Long,
    val totalDiscountMinor: Long,
    val totalTaxMinor: Long,
    val netSalesMinor: Long,
    val refundsMinor: Long,
    val collectedCashAndDigitalMinor: Long,
    val dueCreatedMinor: Long,
    val averageBillMinor: Long
) {
    val grossSalesMoney: Money get() = Money(grossSalesMinor)
    val totalDiscountMoney: Money get() = Money(totalDiscountMinor)
    val totalTaxMoney: Money get() = Money(totalTaxMinor)
    val netSalesMoney: Money get() = Money(netSalesMinor)
    val refundsMoney: Money get() = Money(refundsMinor)
    val collectedCashAndDigitalMoney: Money get() = Money(collectedCashAndDigitalMinor)
    val dueCreatedMoney: Money get() = Money(dueCreatedMinor)
    val averageBillMoney: Money get() = Money(averageBillMinor)
}

data class TaxVatReportSummary(
    val taxableNetSalesMinor: Long,
    val taxCollectedMinor: Long,
    val voidedTaxMinor: Long,
    val serviceChargeMinor: Long,
    val billCount: Int
)

data class ChartPoint(val label: String, val amountMinor: Long)

data class DashboardKpiSnapshot(
    val todaySales: Money = Money.ZERO,
    val billCount: Int = 0,
    val averageBill: Money = Money.ZERO,
    val grossProfit: Money = Money.ZERO,
    val cashInDrawer: Money = Money.ZERO,
    val dueGiven: Money = Money.ZERO,
    val dueCollected: Money = Money.ZERO
)

data class DashboardAlertsSnapshot(
    val lowStockCount: Int = 0,
    val expiringSoonCount: Int = 0,
    val pendingSyncCount: Int = 0,
    val unpaidSuppliersCount: Int = 0,
    val highDueCustomersCount: Int = 0
)

data class BranchDailyAggregate(
    val branchId: String,
    val branchName: String,
    val dayKey: String,
    val totalSalesMinor: Long,
    val totalPaidMinor: Long,
    val totalDueMinor: Long,
    val billCount: Int,
    val sourceLabel: String
)

data class ReportTableData(
    val type: ReportType = ReportType.SALES_SUMMARY,
    val title: String,
    val subtitle: String,
    val headers: List<String>,
    val rows: List<List<String>>,
    val summaryLines: List<Pair<String, String>> = emptyList(),
    val footerText: String = ""
)
