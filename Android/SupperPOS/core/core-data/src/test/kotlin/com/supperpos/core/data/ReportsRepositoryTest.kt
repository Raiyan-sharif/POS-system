package com.supperpos.core.data

import com.supperpos.core.common.MoneyFormatConfig
import com.supperpos.core.data.catalog.ProductSpreadsheetCodec
import com.supperpos.core.data.reports.ReportDataset
import com.supperpos.core.data.reports.ReportTableBuilders
import com.supperpos.core.database.dao.ProductWithStockRow
import com.supperpos.core.database.entity.BatchEntity
import com.supperpos.core.database.entity.ProductEntity
import com.supperpos.core.database.entity.PurchaseEntity
import com.supperpos.core.database.entity.ShiftEntity
import com.supperpos.core.database.entity.StockMovementEntity
import com.supperpos.core.model.PaymentMethod
import com.supperpos.core.model.PurchaseStatus
import com.supperpos.core.model.StockMovementType
import com.supperpos.core.model.usecase.ReportFilter
import com.supperpos.core.model.usecase.ReportType
import com.supperpos.core.model.usecase.ReturnReportRow
import com.supperpos.core.model.usecase.SaleItemReportRow
import com.supperpos.core.model.usecase.SalePaymentReportRow
import com.supperpos.core.model.usecase.SaleReportRow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReportsRepositoryTest {

    private fun sampleSales(): List<SaleReportRow> = listOf(
        SaleReportRow(
            id = "s-1",
            branchId = "br-1",
            invoiceNumber = "DHK1-D01-001",
            createdByUserId = "u-1",
            createdByUserName = "Rahim",
            subtotalMinor = 15_000L,
            itemDiscountMinor = 500L,
            cartDiscountMinor = 500L,
            couponDiscountMinor = 0L,
            taxMinor = 1_000L,
            serviceChargeMinor = 0L,
            roundingMinor = 0L,
            grandTotalMinor = 15_000L,
            paidMinor = 15_000L,
            dueMinor = 0L,
            isVoided = false,
            voidReason = null,
            createdAt = 5_000L
        ),
        SaleReportRow(
            id = "s-void",
            branchId = "br-1",
            invoiceNumber = "DHK1-D01-002",
            createdByUserId = "u-1",
            createdByUserName = "Rahim",
            subtotalMinor = 4_000L,
            itemDiscountMinor = 0L,
            cartDiscountMinor = 0L,
            couponDiscountMinor = 0L,
            taxMinor = 200L,
            serviceChargeMinor = 0L,
            roundingMinor = 0L,
            grandTotalMinor = 4_200L,
            paidMinor = 4_200L,
            dueMinor = 0L,
            isVoided = true,
            voidReason = "Mistake",
            createdAt = 6_000L
        )
    )

    private fun sampleProductsAndBatches(): Pair<List<ProductWithStockRow>, List<BatchEntity>> = listOf(
        ProductWithStockRow(
            product = ProductEntity(
                id = "p-1",
                businessId = "b-1",
                branchId = "br-1",
                nameEn = "Rice 5kg",
                sku = "R-5",
                costPriceMinor = 5_000L,
                sellingPriceMinor = 7_500L,
                wholesalePriceMinor = 7_000L,
                mrpMinor = 7_500L,
                lowStockAlertLevel = 5.0,
                createdAt = 1L,
                updatedAt = 1L
            ),
            currentStock = 3.0
        )
    ) to listOf(
        BatchEntity(
            id = "bat-1",
            businessId = "b-1",
            branchId = "br-1",
            productId = "p-1",
            batchNumber = "B-09",
            expiryDateMillis = 9_000_000L,
            quantityRemaining = 3.0,
            costPriceMinor = 5_000L,
            createdAt = 1_000L,
            updatedAt = 1_000L
        )
    )

    private fun samplePurchasesAndShifts(): Pair<List<PurchaseEntity>, List<ShiftEntity>> = listOf(
        PurchaseEntity(
            id = "po-1",
            businessId = "b-1",
            branchId = "br-1",
            supplierId = "sup-1",
            referenceNumber = "PO-01",
            status = PurchaseStatus.RECEIVED.name,
            totalMinor = 25_000L,
            paidMinor = 20_000L,
            createdAt = 2_000L,
            updatedAt = 2_000L
        )
    ) to listOf(
        ShiftEntity(
            id = "sh-1",
            businessId = "b-1",
            branchId = "br-1",
            userId = "u-1",
            openingCashMinor = 10_000L,
            expectedCashMinor = 23_000L,
            countedCashMinor = 22_800L,
            openedAt = 1_000L,
            closedAt = 8_000L,
            isClosed = true,
            createdAt = 1_000L,
            updatedAt = 8_000L
        )
    )

    private fun sampleDataset(): ReportDataset {
        val (products, batches) = sampleProductsAndBatches()
        val (purchases, shifts) = samplePurchasesAndShifts()
        return ReportDataset(
            filter = ReportFilter(branchId = "br-1", startMillis = 0L, endMillis = 10_000_000L),
            sales = sampleSales(),
            items = listOf(
                SaleItemReportRow(
                    id = "i-1",
                    saleId = "s-1",
                    productId = "p-1",
                    productName = "Rice 5kg",
                    categoryId = "c-1",
                    categoryName = "Grocery",
                    quantity = 2.0,
                    costPriceMinor = 5_000L,
                    discountMinor = 500L,
                    taxMinor = 1_000L,
                    lineTotalMinor = 15_000L,
                    isVoidedSale = false
                )
            ),
            payments = listOf(SalePaymentReportRow("s-1", PaymentMethod.CASH, 15_000L, false, 5_000L)),
            returns = listOf(
                ReturnReportRow(
                    id = "r-1",
                    returnNumber = "RET-1",
                    saleId = "s-1",
                    invoiceNumber = "DHK1-D01-001",
                    refundMethod = PaymentMethod.CASH,
                    totalRefundMinor = 2_000L,
                    restockedCostMinor = 1_000L,
                    reason = "Open seal",
                    createdAt = 7_000L
                )
            ),
            expensesMinor = 1_000L,
            productsWithStock = products,
            stockMovements = listOf(
                StockMovementEntity(
                    id = "m-1",
                    businessId = "b-1",
                    branchId = "br-1",
                    productId = "p-1",
                    type = StockMovementType.OPENING,
                    quantityDelta = 5.0,
                    unitCostMinor = 5_000L,
                    reason = "Init",
                    createdAt = 1_000L,
                    updatedAt = 1_000L
                )
            ),
            batches = batches,
            purchases = purchases,
            supplierBalances = listOf("Desh Traders" to 5_000L),
            customerDues = listOf("Hasan" to 1_500L),
            shifts = shifts,
            cashMovements = emptyList(),
            productNameMap = mapOf("p-1" to "Rice 5kg"),
            nowMillis = 8_000_000L
        )
    }

    @Test
    fun allReportTypesProduceExpectedTablesAndSpreadsheetExports() {
        val dataset = sampleDataset()
        val cfg = MoneyFormatConfig()

        val plTable = ReportTableBuilders.build(ReportType.PROFIT_AND_LOSS, dataset, cfg, isBangla = false)
        assertTrue(plTable.rows.any { it[0] == "Net Profit" && it[1].contains("20.00") })

        val valTable = ReportTableBuilders.build(ReportType.STOCK_VALUATION, dataset, cfg, isBangla = false)
        assertEquals(1, valTable.rows.size)
        assertTrue(valTable.summaryLines.any { it.second.contains("150.00") })
        assertTrue(valTable.summaryLines.any { it.second.contains("225.00") })

        val expTable = ReportTableBuilders.build(ReportType.EXPIRY_ALERT, dataset, cfg, isBangla = false)
        assertEquals("B-09", expTable.rows.first()[1])

        val csv = ProductSpreadsheetCodec.writeCsv(listOf(plTable.headers) + plTable.rows)
        assertTrue(csv.contains("Net Profit"))
        val xlsx = ProductSpreadsheetCodec.writeXlsx(listOf(plTable.headers) + plTable.rows)
        assertEquals('P'.code.toByte(), xlsx[0])
        assertEquals('K'.code.toByte(), xlsx[1])

        ReportType.entries.forEach { reportType ->
            val built = ReportTableBuilders.build(reportType, dataset, cfg, isBangla = false)
            assertTrue(built.headers.isNotEmpty())
        }
    }
}
