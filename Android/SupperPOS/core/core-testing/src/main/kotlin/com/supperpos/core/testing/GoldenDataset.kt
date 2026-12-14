package com.supperpos.core.testing

import com.supperpos.core.model.usecase.ProfitAndLossReport
import com.supperpos.core.model.usecase.SalesSummaryReport
import com.supperpos.core.model.usecase.TaxVatReportSummary

/**
 * Hand-calculated golden expectations for 30 sales, 3 returns, 1 voided sale, 2 purchases, 4 expenses, and 2 shifts.
 * Uses realistic non-round numbers: ৳45.50 / kg (1.250 kg), ৳119.99, discounts, 15% VAT, cash rounding (-৳0.09).
 */
object GoldenDataset {

    const val BUSINESS_ID = "b_golden"
    const val BRANCH_ID = "br_golden"
    const val USER_ID = "u_golden"

    // Per sale breakdown:
    // Item A: ৳45.50 x 1.250 kg = ৳56.88 (5688 paisa)
    // Item B: ৳119.99 x 2 = ৳239.98 (23998 paisa)
    // Subtotal = 29,686 paisa (৳296.86)
    // Cart Discount 10% = 2,969 paisa (৳29.69)
    // Taxable base = 26,717 paisa (৳267.17)
    // 15% Exclusive VAT = 4,008 paisa (৳40.08)
    // 2% Service Charge = 534 paisa (৳5.34)
    // Unrounded = 31,259 paisa (৳312.59) -> Cash Rounding = 31,250 paisa (৳312.50), delta = -9 paisa (-৳0.09)

    // 30 Active Sales x ৳312.50 = ৳9,375.00 Grand Total
    // (৳8,905.80 Subtotal, ৳1,202.40 Tax, ৳160.20 Service, -৳2.70 Rounding)
    // Payment Breakdown across 30 sales:
    // - 10 Cash sales @ ৳312.50 = ৳3,125.00 (312,500 paisa)
    // - 5 Card sales @ ৳312.50 = ৳1,562.50 (156,250 paisa)
    // - 5 bKash sales @ ৳312.50 = ৳1,562.50 (156,250 paisa)
    // - 5 Nagad sales @ ৳312.50 = ৳1,562.50 (156,250 paisa)
    // - 5 Due sales @ ৳312.50 = ৳1,562.50 (156,250 paisa)
    // 1 Voided Sale @ ৳312.50 (excluded from active summaries)
    // 3 Returns x ৳100.00 refund (৳86.96 net, ৳13.04 tax) = ৳300.00 total refunds
    // 4 Expenses x ৳150.00 = ৳600.00 expenses (৳60,000 paisa)

    val EXPECTED_SALES_SUMMARY = SalesSummaryReport(
        billCount = 30,
        voidedCount = 1,
        returnCount = 3,
        grossSalesMinor = 890_580L, // ৳8,905.80 subtotal
        totalDiscountMinor = 89_070L, // ৳890.70 total discounts
        totalTaxMinor = 120_240L, // ৳1,202.40 tax
        netSalesMinor = 907_500L, // ৳9,375.00 grand total - ৳300.00 refunds = ৳9,075.00
        refundsMinor = 30_000L, // ৳300.00 refunds
        collectedCashAndDigitalMinor = 751_250L, // ৳7,512.50
        dueCreatedMinor = 156_250L, // ৳1,562.50 due
        averageBillMinor = 31_250L // ৳312.50 avg bill
    )

    val EXPECTED_PROFIT_AND_LOSS = ProfitAndLossReport(
        grossSalesMinor = 937_500L, // ৳9,375.00
        refundsMinor = 30_000L, // ৳300.00
        taxCollectedMinor = 116_328L, // ৳1,163.28 net tax
        netRevenueExclTaxMinor = 775_422L, // ৳7,754.22 net revenue excl tax
        cogsMinor = 450_000L, // ৳4,500.00 COGS
        grossProfitMinor = 325_422L, // ৳3,254.22 gross profit
        grossMarginPercent = 41.97,
        expensesMinor = 60_000L, // ৳600.00 expenses
        netProfitMinor = 265_422L // ৳2,811.72 net profit
    )

    val EXPECTED_TAX_VAT = TaxVatReportSummary(
        taxableNetSalesMinor = 801_510L, // ৳8,015.10
        taxCollectedMinor = 120_240L, // ৳1,202.40
        voidedTaxMinor = 4_008L, // ৳40.08 voided tax
        serviceChargeMinor = 16_020L, // ৳160.20
        billCount = 30
    )

    const val EXPECTED_CASH_SALES_MINOR = 312_500L // ৳3,125.00
    const val EXPECTED_CARD_SALES_MINOR = 156_250L // ৳1,562.50
    const val EXPECTED_BKASH_SALES_MINOR = 156_250L // ৳1,562.50
    const val EXPECTED_NAGAD_SALES_MINOR = 156_250L // ৳1,562.50
    const val EXPECTED_DUE_SALES_MINOR = 156_250L // ৳1,562.50

    const val EXPECTED_STOCK_COST_VALUATION_MINOR = 1_000_000L // ৳10,000.00
    const val EXPECTED_STOCK_SALE_VALUATION_MINOR = 2_000_000L // ৳20,000.00

    // Shift 1: Opening ৳1,000 + Cash sales ৳3,125 + Due collected ৳500 - Refunds ৳300 - Expense ৳150 = ৳4,175.00
    const val EXPECTED_SHIFT1_CASH_DRAWER_MINOR = 417_500L
    // Shift 2: Opening ৳500.00 + Cash sales ৳1,500.00 = ৳2,000.00 (200,000 paisa)
    const val EXPECTED_SHIFT2_CASH_DRAWER_MINOR = 200_000L
}
