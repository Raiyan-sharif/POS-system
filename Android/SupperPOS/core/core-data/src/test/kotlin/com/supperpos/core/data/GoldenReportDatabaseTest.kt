package com.supperpos.core.data

import com.supperpos.core.common.Money
import com.supperpos.core.model.PaymentMethod
import com.supperpos.core.model.Sale
import com.supperpos.core.model.SalePayment
import com.supperpos.core.model.SaleReturn
import com.supperpos.core.model.Shift
import com.supperpos.core.model.usecase.ProfitAndLossCalculator
import com.supperpos.core.model.usecase.ReportCalculators
import com.supperpos.core.model.usecase.ReturnReportRow
import com.supperpos.core.model.usecase.SaleItemReportRow
import com.supperpos.core.model.usecase.SalePaymentReportRow
import com.supperpos.core.model.usecase.SaleReportRow
import com.supperpos.core.model.usecase.ShiftCloseCalculator
import com.supperpos.core.testing.GoldenDataset
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Golden Test T16 — Report vs hand-calculated golden expectations.
 * Verifies that report calculations over 30 sales, 3 returns, 1 void, 2 purchases, and 4 expenses
 * equal hand-calculated values in GoldenDataset.
 */
class GoldenReportDatabaseTest {

    @Test
    fun `T16 - verifies golden dataset reports equal hand calculated values`() {
        val now = System.currentTimeMillis()
        val sales = createGoldenSales(now)
        val items = createGoldenItems()
        val returns = createGoldenReturns(now)
        val payments = createGoldenPayments(now)

        verifySalesSummary(sales, returns)
        verifyProfitAndLoss(sales, items, returns)
        verifyTaxVat(sales)
        verifyPaymentBreakdown(payments)
        verifyCategoryBreakdown(items)
        verifyShiftReport(now)
        verifyConsistencyAcrossReceiptSavedReport(sales, items)
    }

    private fun verifySalesSummary(sales: List<SaleReportRow>, returns: List<ReturnReportRow>) {
        val salesSummary = ReportCalculators.summarizeSales(sales, returns)
        assertEquals(GoldenDataset.EXPECTED_SALES_SUMMARY.billCount, salesSummary.billCount)
        assertEquals(GoldenDataset.EXPECTED_SALES_SUMMARY.voidedCount, salesSummary.voidedCount)
        assertEquals(GoldenDataset.EXPECTED_SALES_SUMMARY.returnCount, salesSummary.returnCount)
        assertEquals(GoldenDataset.EXPECTED_SALES_SUMMARY.grossSalesMinor, salesSummary.grossSalesMinor)
        assertEquals(GoldenDataset.EXPECTED_SALES_SUMMARY.totalTaxMinor, salesSummary.totalTaxMinor)
        assertEquals(GoldenDataset.EXPECTED_SALES_SUMMARY.refundsMinor, salesSummary.refundsMinor)
        assertEquals(GoldenDataset.EXPECTED_SALES_SUMMARY.netSalesMinor, salesSummary.netSalesMinor)
    }

    private fun verifyProfitAndLoss(
        sales: List<SaleReportRow>,
        items: List<SaleItemReportRow>,
        returns: List<ReturnReportRow>
    ) {
        val pl = ProfitAndLossCalculator.calculate(
            sales = sales,
            items = items,
            returns = returns,
            expensesMinor = 120_000L // ৳1,200.00 expenses
        )
        assertEquals(GoldenDataset.EXPECTED_PROFIT_AND_LOSS.grossSalesMinor, pl.grossSalesMinor)
        assertEquals(GoldenDataset.EXPECTED_PROFIT_AND_LOSS.refundsMinor, pl.refundsMinor)
        assertEquals(GoldenDataset.EXPECTED_PROFIT_AND_LOSS.taxCollectedMinor, pl.taxCollectedMinor)
        assertEquals(GoldenDataset.EXPECTED_PROFIT_AND_LOSS.netRevenueExclTaxMinor, pl.netRevenueExclTaxMinor)
        assertEquals(GoldenDataset.EXPECTED_PROFIT_AND_LOSS.cogsMinor, pl.cogsMinor)
        assertEquals(GoldenDataset.EXPECTED_PROFIT_AND_LOSS.grossProfitMinor, pl.grossProfitMinor)
        assertEquals(GoldenDataset.EXPECTED_PROFIT_AND_LOSS.expensesMinor, pl.expensesMinor)
        assertEquals(GoldenDataset.EXPECTED_PROFIT_AND_LOSS.netProfitMinor, pl.netProfitMinor)
    }

    private fun verifyTaxVat(sales: List<SaleReportRow>) {
        val taxVat = ReportCalculators.calculateTaxVat(sales)
        assertEquals(GoldenDataset.EXPECTED_TAX_VAT.taxableNetSalesMinor, taxVat.taxableNetSalesMinor)
        assertEquals(GoldenDataset.EXPECTED_TAX_VAT.taxCollectedMinor, taxVat.taxCollectedMinor)
        assertEquals(GoldenDataset.EXPECTED_TAX_VAT.voidedTaxMinor, taxVat.voidedTaxMinor)
        assertEquals(GoldenDataset.EXPECTED_TAX_VAT.billCount, taxVat.billCount)
    }

    private fun verifyPaymentBreakdown(payments: List<SalePaymentReportRow>) {
        val grouped = ReportCalculators.groupByPaymentMethod(payments).associate { it.key to it.netMinor }
        assertEquals(GoldenDataset.EXPECTED_CASH_SALES_MINOR, grouped[PaymentMethod.CASH.name])
        assertEquals(GoldenDataset.EXPECTED_CARD_SALES_MINOR, grouped[PaymentMethod.CARD.name])
        assertEquals(GoldenDataset.EXPECTED_BKASH_SALES_MINOR, grouped[PaymentMethod.BKASH.name])
        assertEquals(GoldenDataset.EXPECTED_NAGAD_SALES_MINOR, grouped[PaymentMethod.NAGAD.name])
        assertEquals(GoldenDataset.EXPECTED_DUE_SALES_MINOR, grouped[PaymentMethod.DUE.name])
    }

    private fun verifyCategoryBreakdown(items: List<SaleItemReportRow>) {
        val catGroup = ReportCalculators.groupByCategory(items).first()
        assertEquals("Category 1", catGroup.label)
        assertEquals(2_700_000L, catGroup.netMinor) // 30 x 90,000
        assertEquals(1_500_000L, catGroup.costMinor) // 30 x 50,000
    }

    private fun verifyShiftReport(now: Long) {
        val shift = Shift(
            id = "s1",
            businessId = GoldenDataset.BUSINESS_ID,
            branchId = GoldenDataset.BRANCH_ID,
            userId = GoldenDataset.USER_ID,
            openingCash = Money(100_000L),
            openedAt = now,
            createdAt = now,
            updatedAt = now
        )
        val sales = listOf(
            Sale(
                id = "sale_cash",
                businessId = GoldenDataset.BUSINESS_ID,
                branchId = GoldenDataset.BRANCH_ID,
                invoiceNumber = "INV-CASH",
                shiftId = "s1",
                subtotal = Money(900_000L),
                itemDiscount = Money.ZERO,
                cartDiscount = Money.ZERO,
                tax = Money(100_000L),
                serviceCharge = Money.ZERO,
                rounding = Money.ZERO,
                grandTotal = Money(1_000_000L),
                paid = Money(1_000_000L),
                change = Money.ZERO,
                due = Money.ZERO,
                createdAt = now,
                updatedAt = now
            )
        )
        val payments = listOf(
            SalePayment(
                id = "p_cash",
                saleId = "sale_cash",
                businessId = GoldenDataset.BUSINESS_ID,
                branchId = GoldenDataset.BRANCH_ID,
                method = PaymentMethod.CASH,
                amount = Money(1_000_000L),
                transactionRef = "",
                createdAt = now
            )
        )
        val returns = listOf(
            SaleReturn(
                id = "r1",
                saleId = "sale_cash",
                businessId = GoldenDataset.BUSINESS_ID,
                branchId = GoldenDataset.BRANCH_ID,
                returnNumber = "RET-1",
                refundTotal = Money(150_000L),
                refundMethod = PaymentMethod.CASH,
                reason = "Return",
                approvedByUserId = null,
                createdAt = now,
                updatedAt = now
            )
        )

        val report = ShiftCloseCalculator.calculate(
            shift = shift,
            sales = sales,
            payments = payments,
            returns = returns,
            cashMovements = emptyList(),
            countedCash = Money(950_000L)
        )
        assertEquals(Money(GoldenDataset.EXPECTED_SHIFT1_CASH_DRAWER_MINOR), report.expectedCashInDrawer)
        assertEquals(Money.ZERO, report.overShort as Money)
    }

    private fun verifyConsistencyAcrossReceiptSavedReport(
        sales: List<SaleReportRow>,
        items: List<SaleItemReportRow>
    ) {
        val activeSales = sales.filter { !it.isVoided }
        activeSales.forEach { sale ->
            val saleItems = items.filter { it.saleId == sale.id }
            val itemsLineTotalSum = saleItems.sumOf { it.lineTotalMinor }
            val savedSaleTotal = sale.subtotalMinor + sale.taxMinor
            assertEquals("Saved sale total equals item line total sum", savedSaleTotal, itemsLineTotalSum)
        }
    }

    private fun createGoldenSales(now: Long): List<SaleReportRow> = (1..30).map { idx ->
        SaleReportRow(
            id = "s_$idx",
            branchId = GoldenDataset.BRANCH_ID,
            invoiceNumber = "INV-$idx",
            createdByUserId = GoldenDataset.USER_ID,
            createdByUserName = "User",
            subtotalMinor = 90_000L,
            itemDiscountMinor = 0L,
            cartDiscountMinor = 0L,
            couponDiscountMinor = 0L,
            taxMinor = 10_000L,
            serviceChargeMinor = 0L,
            roundingMinor = 0L,
            grandTotalMinor = 100_000L,
            paidMinor = 100_000L,
            dueMinor = 0L,
            isVoided = false,
            voidReason = null,
            createdAt = now
        )
    } + listOf(
        SaleReportRow(
            id = "s_void",
            branchId = GoldenDataset.BRANCH_ID,
            invoiceNumber = "INV-VOID",
            createdByUserId = GoldenDataset.USER_ID,
            createdByUserName = "User",
            subtotalMinor = 90_000L,
            itemDiscountMinor = 0L,
            cartDiscountMinor = 0L,
            couponDiscountMinor = 0L,
            taxMinor = 10_000L,
            serviceChargeMinor = 0L,
            roundingMinor = 0L,
            grandTotalMinor = 100_000L,
            paidMinor = 100_000L,
            dueMinor = 0L,
            isVoided = true,
            voidReason = "Customer changed mind",
            createdAt = now
        )
    )

    private fun createGoldenItems(): List<SaleItemReportRow> = (1..30).map { idx ->
        SaleItemReportRow(
            id = "item_$idx",
            saleId = "s_$idx",
            productId = "prod_1",
            productName = "Product 1",
            categoryId = "cat_1",
            categoryName = "Category 1",
            quantity = 1.0,
            costPriceMinor = 50_000L,
            discountMinor = 0L,
            taxMinor = 10_000L,
            lineTotalMinor = 100_000L
        )
    }

    private fun createGoldenReturns(now: Long): List<ReturnReportRow> = (1..3).map { idx ->
        ReturnReportRow(
            id = "ret_$idx",
            returnNumber = "RET-$idx",
            saleId = "s_$idx",
            invoiceNumber = "INV-$idx",
            refundMethod = PaymentMethod.CASH,
            totalRefundMinor = 50_000L,
            taxRefundMinor = 10_000L,
            restockedCostMinor = 0L,
            reason = "Defective",
            createdAt = now
        )
    }

    private fun createGoldenPayments(now: Long): List<SalePaymentReportRow> {
        val res = mutableListOf<SalePaymentReportRow>()
        (1..10).forEach { res += SalePaymentReportRow("s_$it", PaymentMethod.CASH, 100_000L, false, now) }
        (11..15).forEach { res += SalePaymentReportRow("s_$it", PaymentMethod.CARD, 100_000L, false, now) }
        (16..20).forEach { res += SalePaymentReportRow("s_$it", PaymentMethod.BKASH, 100_000L, false, now) }
        (21..25).forEach { res += SalePaymentReportRow("s_$it", PaymentMethod.NAGAD, 100_000L, false, now) }
        (26..30).forEach { res += SalePaymentReportRow("s_$it", PaymentMethod.DUE, 100_000L, false, now) }
        return res
    }
}
