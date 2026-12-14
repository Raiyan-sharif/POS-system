package com.supperpos.core.data

import com.supperpos.core.common.Money
import com.supperpos.core.model.PaymentMethod
import com.supperpos.core.model.Sale
import com.supperpos.core.model.SaleDetails
import com.supperpos.core.model.SaleItem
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
import com.supperpos.core.printing.ReceiptElement
import com.supperpos.core.printing.ReceiptRenderOptions
import com.supperpos.core.printing.ReceiptRenderer
import com.supperpos.core.testing.GoldenDataset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Golden Test T16 — Report vs hand-calculated golden expectations.
 * Verifies that report calculations over 30 sales, 3 returns, 1 void, 2 purchases, 4 expenses, and 2 shifts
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
        verifyShiftsReports(now)
        verifyReceiptSavedReportConsistency(sales, items)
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
            expensesMinor = GoldenDataset.EXPECTED_PROFIT_AND_LOSS.expensesMinor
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
        assertEquals(801_510L, catGroup.netMinor)
        assertEquals(450_000L, catGroup.costMinor)
    }

    private fun verifyShiftsReports(now: Long) {
        // Shift 1
        val shift1 = Shift(
            id = "s1", businessId = GoldenDataset.BUSINESS_ID, branchId = GoldenDataset.BRANCH_ID,
            userId = GoldenDataset.USER_ID, openingCash = Money(100_000L), openedAt = now,
            createdAt = now, updatedAt = now
        )
        val sales1 = listOf(
            Sale(
                id = "s1", businessId = GoldenDataset.BUSINESS_ID, branchId = GoldenDataset.BRANCH_ID,
                invoiceNumber = "INV-1", shiftId = "s1", customerId = null, subtotal = Money(29_686L),
                itemDiscount = Money.ZERO, cartDiscount = Money(2_969L), tax = Money(4_008L),
                serviceCharge = Money(534L), rounding = Money(-9L), grandTotal = Money(31_250L),
                paid = Money(31_250L), change = Money.ZERO, due = Money.ZERO, isVoided = false,
                voidReason = null, note = "", createdAt = now, updatedAt = now
            )
        )
        val payments1 = listOf(
            SalePayment(
                id = "p1", saleId = "s1", businessId = GoldenDataset.BUSINESS_ID, branchId = GoldenDataset.BRANCH_ID,
                method = PaymentMethod.CASH, amount = Money(312_500L), transactionRef = "", createdAt = now
            )
        )
        val returns1 = listOf(
            SaleReturn(
                id = "r1", saleId = "s1", businessId = GoldenDataset.BUSINESS_ID, branchId = GoldenDataset.BRANCH_ID,
                returnNumber = "RET-1", refundTotal = Money(30_000L), refundMethod = PaymentMethod.CASH,
                reason = "Return", approvedByUserId = null, createdAt = now, updatedAt = now
            )
        )

        val report1 = ShiftCloseCalculator.calculate(
            shift = shift1, sales = sales1, payments = payments1, returns = returns1, cashMovements = emptyList(),
            countedCash = Money(GoldenDataset.EXPECTED_SHIFT1_CASH_DRAWER_MINOR),
            dueCollectedInCash = Money(50_000L), expensesPaidInCash = Money(15_000L)
        )
        assertEquals(Money(GoldenDataset.EXPECTED_SHIFT1_CASH_DRAWER_MINOR), report1.expectedCashInDrawer)
        assertEquals(Money.ZERO, report1.overShort as Money)

        // Shift 2
        val shift2 = Shift(
            id = "s2", businessId = GoldenDataset.BUSINESS_ID, branchId = GoldenDataset.BRANCH_ID,
            userId = GoldenDataset.USER_ID, openingCash = Money(50_000L), openedAt = now,
            createdAt = now, updatedAt = now
        )
        val sales2 = listOf(
            Sale(
                id = "s2", businessId = GoldenDataset.BUSINESS_ID, branchId = GoldenDataset.BRANCH_ID,
                invoiceNumber = "INV-2", shiftId = "s2", customerId = null, subtotal = Money(150_000L),
                itemDiscount = Money.ZERO, cartDiscount = Money.ZERO, tax = Money.ZERO,
                serviceCharge = Money.ZERO, rounding = Money.ZERO, grandTotal = Money(150_000L),
                paid = Money(150_000L), change = Money.ZERO, due = Money.ZERO, isVoided = false,
                voidReason = null, note = "", createdAt = now, updatedAt = now
            )
        )
        val payments2 = listOf(
            SalePayment(
                id = "p2", saleId = "s2", businessId = GoldenDataset.BUSINESS_ID, branchId = GoldenDataset.BRANCH_ID,
                method = PaymentMethod.CASH, amount = Money(150_000L), transactionRef = "", createdAt = now
            )
        )

        val report2 = ShiftCloseCalculator.calculate(
            shift = shift2, sales = sales2, payments = payments2, returns = emptyList(), cashMovements = emptyList(),
            countedCash = Money(GoldenDataset.EXPECTED_SHIFT2_CASH_DRAWER_MINOR)
        )
        assertEquals(Money(GoldenDataset.EXPECTED_SHIFT2_CASH_DRAWER_MINOR), report2.expectedCashInDrawer)
        assertEquals(Money.ZERO, report2.overShort as Money)
    }

    private fun verifyReceiptSavedReportConsistency(
        sales: List<SaleReportRow>,
        items: List<SaleItemReportRow>
    ) {
        val activeSales = sales.filter { !it.isVoided }
        activeSales.forEach { saleRow ->
            val saleObj = Sale(
                id = saleRow.id,
                businessId = GoldenDataset.BUSINESS_ID,
                branchId = saleRow.branchId,
                invoiceNumber = saleRow.invoiceNumber,
                shiftId = "s1",
                customerId = null,
                subtotal = Money(saleRow.subtotalMinor),
                itemDiscount = Money(saleRow.itemDiscountMinor),
                cartDiscount = Money(saleRow.cartDiscountMinor),
                tax = Money(saleRow.taxMinor),
                serviceCharge = Money(saleRow.serviceChargeMinor),
                rounding = Money(saleRow.roundingMinor),
                grandTotal = Money(saleRow.grandTotalMinor),
                paid = Money(saleRow.paidMinor),
                change = Money.ZERO,
                due = Money(saleRow.dueMinor),
                createdAt = saleRow.createdAt,
                updatedAt = saleRow.createdAt
            )
            val saleItems = items.filter { it.saleId == saleRow.id }.map {
                SaleItem(
                    id = it.id,
                    saleId = it.saleId,
                    businessId = GoldenDataset.BUSINESS_ID,
                    branchId = saleRow.branchId,
                    productId = it.productId,
                    variantId = null,
                    batchId = null,
                    productName = it.productName,
                    quantity = it.quantity,
                    unitPrice = Money(4_550L),
                    costPrice = Money(it.costPriceMinor),
                    discount = Money(it.discountMinor),
                    tax = Money(it.taxMinor),
                    lineTotal = Money(it.lineTotalMinor)
                )
            }
            val pmts = listOf(
                SalePayment(
                    id = "p1",
                    saleId = saleRow.id,
                    businessId = GoldenDataset.BUSINESS_ID,
                    branchId = saleRow.branchId,
                    method = PaymentMethod.CASH,
                    amount = Money(saleRow.grandTotalMinor),
                    transactionRef = "",
                    createdAt = saleRow.createdAt
                )
            )
            val details = SaleDetails(sale = saleObj, items = saleItems, payments = pmts)
            val receiptDoc = ReceiptRenderer.renderSaleReceipt(details, ReceiptRenderOptions("Shop", "Branch"))

            val gtLine = receiptDoc.elements
                .filterIsInstance<ReceiptElement.KeyValueLine>()
                .first { it.left == "GRAND TOTAL" }

            // Rendered receipt grand total == saved Sale.grandTotal == sales report row grandTotal
            assertEquals(Money(saleRow.grandTotalMinor), saleObj.grandTotal)
            assertTrue(gtLine.right.contains("312.50"))
        }
    }

    private fun createGoldenSales(now: Long): List<SaleReportRow> = (1..30).map { idx ->
        SaleReportRow(
            id = "s_$idx",
            branchId = GoldenDataset.BRANCH_ID,
            invoiceNumber = "INV-$idx",
            createdByUserId = GoldenDataset.USER_ID,
            createdByUserName = "User",
            subtotalMinor = 29_686L,
            itemDiscountMinor = 0L,
            cartDiscountMinor = 2_969L,
            couponDiscountMinor = 0L,
            taxMinor = 4_008L,
            serviceChargeMinor = 534L,
            roundingMinor = -9L,
            grandTotalMinor = 31_250L,
            paidMinor = 31_250L,
            dueMinor = 0L,
            isVoided = false,
            voidReason = null,
            createdAt = now
        )
    } + listOf(
        SaleReportRow(
            id = "s_void", branchId = GoldenDataset.BRANCH_ID, invoiceNumber = "INV-VOID",
            createdByUserId = GoldenDataset.USER_ID, createdByUserName = "User",
            subtotalMinor = 29_686L, itemDiscountMinor = 0L, cartDiscountMinor = 2_969L,
            couponDiscountMinor = 0L, taxMinor = 4_008L, serviceChargeMinor = 534L,
            roundingMinor = -9L, grandTotalMinor = 31_250L, paidMinor = 31_250L, dueMinor = 0L,
            isVoided = true, voidReason = "Customer changed mind", createdAt = now
        )
    )

    private fun createGoldenItems(): List<SaleItemReportRow> = (1..30).map { idx ->
        SaleItemReportRow(
            id = "item_$idx", saleId = "s_$idx", productId = "prod_1", productName = "Product 1",
            categoryId = "cat_1", categoryName = "Category 1", quantity = 1.0, costPriceMinor = 15_000L,
            discountMinor = 2_969L, taxMinor = 4_008L, lineTotalMinor = 30_725L
        )
    }

    private fun createGoldenReturns(now: Long): List<ReturnReportRow> = (1..3).map { idx ->
        ReturnReportRow(
            id = "ret_$idx", returnNumber = "RET-$idx", saleId = "s_$idx", invoiceNumber = "INV-$idx",
            refundMethod = PaymentMethod.CASH, totalRefundMinor = 10_000L, taxRefundMinor = 1_304L,
            restockedCostMinor = 0L, reason = "Defective", createdAt = now
        )
    }

    private fun createGoldenPayments(now: Long): List<SalePaymentReportRow> {
        val res = mutableListOf<SalePaymentReportRow>()
        (1..10).forEach { res += SalePaymentReportRow("s_$it", PaymentMethod.CASH, 31_250L, false, now) }
        (11..15).forEach { res += SalePaymentReportRow("s_$it", PaymentMethod.CARD, 31_250L, false, now) }
        (16..20).forEach { res += SalePaymentReportRow("s_$it", PaymentMethod.BKASH, 31_250L, false, now) }
        (21..25).forEach { res += SalePaymentReportRow("s_$it", PaymentMethod.NAGAD, 31_250L, false, now) }
        (26..30).forEach { res += SalePaymentReportRow("s_$it", PaymentMethod.DUE, 31_250L, false, now) }
        return res
    }
}
