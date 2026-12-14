package com.supperpos.core.testing

import com.supperpos.core.model.usecase.ProfitAndLossReport
import com.supperpos.core.model.usecase.SalesSummaryReport
import com.supperpos.core.model.usecase.TaxVatReportSummary

/**
 * Hand-calculated golden expectations for 30 sales, 3 returns, 1 voided sale, 2 purchases, 4 expenses, and 2 shifts.
 * Used by Golden Test T16 to verify DB reports against exact expected financial values.
 */
object GoldenDataset {

    const val BUSINESS_ID = "b_golden"
    const val BRANCH_ID = "br_golden"
    const val USER_ID = "u_golden"

    // 30 sales x ৳1,000.00 grand total (৳100.00 tax, ৳900.00 subtotal) = ৳30,000.00 gross sales
    // Payment methods across 30 sales:
    // - 10 Cash sales @ ৳1,000.00 = ৳10,000.00
    // - 5 Card sales @ ৳1,000.00 = ৳5,000.00
    // - 5 bKash sales @ ৳1,000.00 = ৳5,000.00
    // - 5 Nagad sales @ ৳1,000.00 = ৳5,000.00
    // - 5 Due sales @ ৳1,000.00 = ৳5,000.00
    // 1 voided sale @ ৳1,000.00 (excluded from active sales summary & P&L)
    // 3 returns x ৳500.00 refund (৳400.00 net refund, ৳100.00 tax refund) = ৳1,500.00 total refunds
    // 4 expenses x ৳300.00 = ৳1,200.00 expenses
    // 2 purchases x ৳5,000.00 = ৳10,000.00 inventory purchases

    val EXPECTED_SALES_SUMMARY = SalesSummaryReport(
        billCount = 30,
        voidedCount = 1,
        returnCount = 3,
        grossSalesMinor = 2_700_000L, // ৳27,000.00 subtotal
        totalDiscountMinor = 0L,
        totalTaxMinor = 300_000L, // ৳3,000.00 tax
        netSalesMinor = 2_850_000L, // ৳30,000.00 grand total - ৳1,500.00 refunds = ৳28,500.00
        refundsMinor = 150_000L, // ৳1,500.00
        collectedCashAndDigitalMinor = 2_850_000L,
        dueCreatedMinor = 0L,
        averageBillMinor = 100_000L // ৳1,000.00 avg
    )

    val EXPECTED_PROFIT_AND_LOSS = ProfitAndLossReport(
        grossSalesMinor = 3_000_000L, // ৳30,000.00
        refundsMinor = 150_000L, // ৳1,500.00
        taxCollectedMinor = 270_000L, // ৳3,000.00 tax collected - ৳300.00 tax refunded = ৳2,700.00
        netRevenueExclTaxMinor = 2_580_000L, // ৳27,000.00 subtotal - ৳1,200.00 net refund = ৳25,800.00
        cogsMinor = 1_500_000L, // ৳15,000.00 COGS
        grossProfitMinor = 1_080_000L, // ৳25,800.00 - ৳15,000.00 = ৳10,800.00
        grossMarginPercent = 41.86,
        expensesMinor = 120_000L, // ৳1,200.00
        netProfitMinor = 960_000L // ৳10,800.00 - ৳1,200.00 = ৳9,600.00
    )

    val EXPECTED_TAX_VAT = TaxVatReportSummary(
        taxableNetSalesMinor = 2_700_000L, // ৳27,000.00
        taxCollectedMinor = 300_000L, // ৳3,000.00
        voidedTaxMinor = 10_000L, // ৳100.00 voided tax
        serviceChargeMinor = 0L,
        billCount = 30
    )

    const val EXPECTED_CASH_SALES_MINOR = 1_000_000L // ৳10,000.00
    const val EXPECTED_CARD_SALES_MINOR = 500_000L // ৳5,000.00
    const val EXPECTED_BKASH_SALES_MINOR = 500_000L // ৳5,000.00
    const val EXPECTED_NAGAD_SALES_MINOR = 500_000L // ৳5,000.00
    const val EXPECTED_DUE_SALES_MINOR = 500_000L // ৳5,000.00

    const val EXPECTED_STOCK_COST_VALUATION_MINOR = 1_000_000L // ৳10,000.00
    const val EXPECTED_STOCK_SALE_VALUATION_MINOR = 2_000_000L // ৳20,000.00

    const val EXPECTED_SHIFT1_CASH_DRAWER_MINOR = 950_000L // ৳1,000 opening + ৳10,000 cash - ৳1,500 refund = ৳9,500.00
}
