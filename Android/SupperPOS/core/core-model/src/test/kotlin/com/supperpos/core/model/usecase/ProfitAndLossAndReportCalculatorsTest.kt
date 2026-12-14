package com.supperpos.core.model.usecase

import com.supperpos.core.model.PaymentMethod
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Test

class ProfitAndLossAndReportCalculatorsTest {

    private val sales = listOf(
        SaleReportRow(
            id = "s-1",
            branchId = "br-1",
            invoiceNumber = "DHK1-D01-261214-0001",
            createdByUserId = "u-1",
            createdByUserName = "Rahim",
            subtotalMinor = 22_000L,
            itemDiscountMinor = 1_000L,
            cartDiscountMinor = 1_000L,
            couponDiscountMinor = 0L,
            taxMinor = 1_000L,
            serviceChargeMinor = 0L,
            roundingMinor = 0L,
            grandTotalMinor = 21_000L,
            paidMinor = 21_000L,
            dueMinor = 0L,
            isVoided = false,
            voidReason = null,
            createdAt = 1_765_699_200_000L
        ),
        SaleReportRow(
            id = "s-2",
            branchId = "br-1",
            invoiceNumber = "DHK1-D01-261214-0002",
            createdByUserId = "u-2",
            createdByUserName = "Karim",
            subtotalMinor = 5_000L,
            itemDiscountMinor = 0L,
            cartDiscountMinor = 0L,
            couponDiscountMinor = 0L,
            taxMinor = 0L,
            serviceChargeMinor = 500L,
            roundingMinor = 0L,
            grandTotalMinor = 5_000L,
            paidMinor = 3_000L,
            dueMinor = 2_000L,
            isVoided = false,
            voidReason = null,
            createdAt = 1_765_702_800_000L
        ),
        SaleReportRow(
            id = "s-void",
            branchId = "br-1",
            invoiceNumber = "DHK1-D01-261214-0003",
            createdByUserId = "u-1",
            createdByUserName = "Rahim",
            subtotalMinor = 9_000L,
            itemDiscountMinor = 0L,
            cartDiscountMinor = 0L,
            couponDiscountMinor = 0L,
            taxMinor = 500L,
            serviceChargeMinor = 0L,
            roundingMinor = 0L,
            grandTotalMinor = 9_500L,
            paidMinor = 9_500L,
            dueMinor = 0L,
            isVoided = true,
            voidReason = "Wrong item",
            createdAt = 1_765_706_400_000L
        )
    )

    private val items = listOf(
        SaleItemReportRow(
            id = "si-1",
            saleId = "s-1",
            productId = "p-rice",
            productName = "Miniket Rice",
            categoryId = "cat-grocery",
            categoryName = "Grocery",
            quantity = 2.0,
            costPriceMinor = 5_500L,
            discountMinor = 1_000L,
            taxMinor = 650L,
            lineTotalMinor = 13_650L,
            isVoidedSale = false
        ),
        SaleItemReportRow(
            id = "si-2",
            saleId = "s-1",
            productId = "p-oil",
            productName = "Soybean Oil",
            categoryId = "cat-grocery",
            categoryName = "Grocery",
            quantity = 1.0,
            costPriceMinor = 6_000L,
            discountMinor = 0L,
            taxMinor = 350L,
            lineTotalMinor = 7_350L,
            isVoidedSale = false
        ),
        SaleItemReportRow(
            id = "si-3",
            saleId = "s-2",
            productId = "p-napa",
            productName = "Paracetamol",
            categoryId = "cat-pharma",
            categoryName = "Pharmacy",
            quantity = 10.0,
            costPriceMinor = 200L,
            discountMinor = 0L,
            taxMinor = 0L,
            lineTotalMinor = 5_000L,
            isVoidedSale = false
        ),
        SaleItemReportRow(
            id = "si-void",
            saleId = "s-void",
            productId = "p-rice",
            productName = "Miniket Rice",
            categoryId = "cat-grocery",
            categoryName = "Grocery",
            quantity = 1.0,
            costPriceMinor = 5_500L,
            discountMinor = 0L,
            taxMinor = 500L,
            lineTotalMinor = 9_500L,
            isVoidedSale = true
        )
    )

    private val payments = listOf(
        SalePaymentReportRow("s-1", PaymentMethod.CASH, 10_000L, false, 1_765_699_200_000L),
        SalePaymentReportRow("s-1", PaymentMethod.BKASH, 11_000L, false, 1_765_699_200_000L),
        SalePaymentReportRow("s-2", PaymentMethod.CASH, 3_000L, false, 1_765_702_800_000L),
        SalePaymentReportRow("s-void", PaymentMethod.CASH, 9_500L, true, 1_765_706_400_000L)
    )

    private val returns = listOf(
        ReturnReportRow(
            id = "r-1",
            returnNumber = "RET-1",
            saleId = "s-1",
            invoiceNumber = "DHK1-D01-261214-0001",
            refundMethod = PaymentMethod.CASH,
            totalRefundMinor = 2_000L,
            restockedCostMinor = 1_000L,
            reason = "Damaged pack",
            createdAt = 1_765_710_000_000L
        )
    )

    @Test
    fun profitAndLossMatchesKnownExpectedFiguresFromSampleDataset() {
        val report = ProfitAndLossCalculator.calculate(
            sales = sales,
            items = items,
            returns = returns,
            expensesMinor = 3_000L
        )

        assertEquals(26_000L, report.grossSalesMinor)
        assertEquals(1_000L, report.taxCollectedMinor)
        assertEquals(2_000L, report.refundsMinor)
        assertEquals(23_000L, report.netRevenueExclTaxMinor)
        assertEquals(18_000L, report.cogsMinor)
        assertEquals(5_000L, report.grossProfitMinor)
        assertEquals(21.74, report.grossMarginPercent, 0.001)
        assertEquals(3_000L, report.expensesMinor)
        assertEquals(2_000L, report.netProfitMinor)
    }

    @Test
    fun salesSummaryGroupsAndTaxReportMatchKnownDataset() {
        val summary = ReportCalculators.summarizeSales(sales, returns)
        assertEquals(2, summary.billCount)
        assertEquals(1, summary.voidedCount)
        assertEquals(1, summary.returnCount)
        assertEquals(27_000L, summary.grossSalesMinor)
        assertEquals(2_000L, summary.totalDiscountMinor)
        assertEquals(1_000L, summary.totalTaxMinor)
        assertEquals(2_000L, summary.refundsMinor)
        assertEquals(24_000L, summary.netSalesMinor)
        assertEquals(13_000L, summary.averageBillMinor)
        assertEquals(2_000L, summary.dueCreatedMinor)

        val byProduct = ReportCalculators.groupByProduct(items)
        assertEquals(3, byProduct.size)
        assertEquals("Miniket Rice", byProduct.first().label)
        assertEquals(13_000L, byProduct.first().netMinor)
        assertEquals(2_000L, byProduct.first().profitMinor)

        val byCategory = ReportCalculators.groupByCategory(items)
        assertEquals(2, byCategory.size)
        assertEquals("Grocery", byCategory.first().label)
        assertEquals(20_000L, byCategory.first().netMinor)

        val byStaff = ReportCalculators.groupByStaff(sales)
        assertEquals(2, byStaff.size)
        assertEquals("Rahim", byStaff.first().label)
        assertEquals(21_000L, byStaff.first().netMinor)

        val byMethod = ReportCalculators.groupByPaymentMethod(payments)
        assertEquals(PaymentMethod.CASH.name, byMethod.first().label)
        assertEquals(13_000L, byMethod.first().netMinor)

        val byHour = ReportCalculators.groupByTimeBucket(sales, TimeBucketGranularity.HOUR, ZoneOffset.UTC)
        assertEquals(2, byHour.size)

        val vat = ReportCalculators.calculateTaxVat(sales)
        assertEquals(25_000L, vat.taxableNetSalesMinor)
        assertEquals(1_000L, vat.taxCollectedMinor)
        assertEquals(500L, vat.voidedTaxMinor)
        assertEquals(500L, vat.serviceChargeMinor)
    }
}
