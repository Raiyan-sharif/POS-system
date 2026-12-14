package com.supperpos.core.model.usecase

import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

object ProfitAndLossCalculator {

    fun calculate(
        sales: List<SaleReportRow>,
        items: List<SaleItemReportRow>,
        returns: List<ReturnReportRow>,
        expensesMinor: Long,
        damageWriteOffMinor: Long = 0L
    ): ProfitAndLossReport {
        val activeSales = sales.filter { !it.isVoided }
        val activeItems = items.filter { !it.isVoidedSale }

        // Net sales excl VAT = sum of line net amounts (taxable base) - returns net
        val grossNetSalesExclVatMinor = activeSales.sumOf { it.subtotalMinor - it.totalDiscountMinor }
        val refundsNetMinor = returns.sumOf { it.totalRefundMinor - it.taxRefundMinor }
        val netSalesAfterReturnsMinor = (grossNetSalesExclVatMinor - refundsNetMinor).coerceAtLeast(0L)

        val taxCollectedMinor = activeSales.sumOf { it.taxMinor } - returns.sumOf { it.taxRefundMinor }

        val grossCogsMinor = activeItems.sumOf { it.totalCostMinor }
        val restockedCostMinor = returns.sumOf { it.restockedCostMinor }
        val cogsMinor = (grossCogsMinor - restockedCostMinor).coerceAtLeast(0L)

        val grossProfitMinor = netSalesAfterReturnsMinor - cogsMinor
        val grossMarginPercent = if (netSalesAfterReturnsMinor > 0L) {
            BigDecimal(grossProfitMinor)
                .multiply(BigDecimal(100))
                .divide(BigDecimal(netSalesAfterReturnsMinor), 2, RoundingMode.HALF_UP)
                .toDouble()
        } else {
            0.0
        }
        val netProfitMinor = grossProfitMinor - expensesMinor - damageWriteOffMinor
        return ProfitAndLossReport(
            grossSalesMinor = activeSales.sumOf { it.grandTotalMinor },
            refundsMinor = returns.sumOf { it.totalRefundMinor },
            taxCollectedMinor = taxCollectedMinor,
            netRevenueExclTaxMinor = netSalesAfterReturnsMinor,
            cogsMinor = cogsMinor,
            grossProfitMinor = grossProfitMinor,
            grossMarginPercent = grossMarginPercent,
            expensesMinor = expensesMinor,
            netProfitMinor = netProfitMinor
        )
    }
}

object ReportCalculators {

    fun summarizeSales(sales: List<SaleReportRow>, returns: List<ReturnReportRow>): SalesSummaryReport {
        val active = sales.filter { !it.isVoided }
        val voidedCount = sales.count { it.isVoided }
        val gross = active.sumOf { it.subtotalMinor }
        val discounts = active.sumOf { it.totalDiscountMinor }
        val tax = active.sumOf { it.taxMinor }
        val grandTotal = active.sumOf { it.grandTotalMinor }
        val refunds = returns.sumOf { it.totalRefundMinor }
        val netSales = (grandTotal - refunds).coerceAtLeast(0L)
        val paid = active.sumOf { it.paidMinor }
        val due = active.sumOf { it.dueMinor }
        val avg = if (active.isNotEmpty()) grandTotal / active.size else 0L
        return SalesSummaryReport(
            billCount = active.size,
            voidedCount = voidedCount,
            returnCount = returns.size,
            grossSalesMinor = gross,
            totalDiscountMinor = discounts,
            totalTaxMinor = tax,
            netSalesMinor = netSales,
            refundsMinor = refunds,
            collectedCashAndDigitalMinor = paid,
            dueCreatedMinor = due,
            averageBillMinor = avg
        )
    }

    fun groupByProduct(items: List<SaleItemReportRow>): List<GroupedReportMetric> = items.filter { !it.isVoidedSale }
        .groupBy { it.productId }
        .map { (productId, list) ->
            val qty = list.sumOf { it.quantity }
            val gross = list.sumOf { it.lineTotalMinor + it.discountMinor }
            val disc = list.sumOf { it.discountMinor }
            val tax = list.sumOf { it.taxMinor }
            val net = list.sumOf { it.lineTotalMinor - it.taxMinor }
            val cost = list.sumOf { it.totalCostMinor }
            GroupedReportMetric(
                key = productId,
                label = list.first().productName,
                count = list.size,
                quantity = qty,
                grossMinor = gross,
                discountMinor = disc,
                taxMinor = tax,
                netMinor = net,
                costMinor = cost,
                profitMinor = net - cost
            )
        }.sortedByDescending { it.netMinor }

    fun groupByCategory(items: List<SaleItemReportRow>): List<GroupedReportMetric> = items.filter { !it.isVoidedSale }
        .groupBy { it.categoryId.ifBlank { "uncategorized" } }
        .map { (catId, list) ->
            val net = list.sumOf { it.lineTotalMinor - it.taxMinor }
            val cost = list.sumOf { it.totalCostMinor }
            GroupedReportMetric(
                key = catId,
                label = list.first().categoryName.ifBlank { "Uncategorized" },
                count = list.size,
                quantity = list.sumOf { it.quantity },
                grossMinor = list.sumOf { it.lineTotalMinor + it.discountMinor },
                discountMinor = list.sumOf { it.discountMinor },
                taxMinor = list.sumOf { it.taxMinor },
                netMinor = net,
                costMinor = cost,
                profitMinor = net - cost
            )
        }.sortedByDescending { it.netMinor }

    fun groupByStaff(sales: List<SaleReportRow>): List<GroupedReportMetric> = sales.filter { !it.isVoided }
        .groupBy { it.createdByUserId.ifBlank { "unknown" } }
        .map { (uid, list) ->
            val net = list.sumOf { it.grandTotalMinor }
            GroupedReportMetric(
                key = uid,
                label = list.first().createdByUserName.ifBlank { uid },
                count = list.size,
                quantity = list.size.toDouble(),
                grossMinor = list.sumOf { it.subtotalMinor },
                discountMinor = list.sumOf { it.totalDiscountMinor },
                taxMinor = list.sumOf { it.taxMinor },
                netMinor = net,
                costMinor = 0L,
                profitMinor = 0L
            )
        }.sortedByDescending { it.netMinor }

    fun groupByPaymentMethod(payments: List<SalePaymentReportRow>): List<GroupedReportMetric> =
        payments.filter { !it.isVoidedSale }
            .groupBy { it.method }
            .map { (method, list) ->
                val amt = list.sumOf { it.amountMinor }
                GroupedReportMetric(
                    key = method.name,
                    label = method.name,
                    count = list.size,
                    quantity = list.size.toDouble(),
                    grossMinor = amt,
                    discountMinor = 0L,
                    taxMinor = 0L,
                    netMinor = amt,
                    costMinor = 0L,
                    profitMinor = 0L
                )
            }.sortedByDescending { it.netMinor }

    fun groupByTimeBucket(
        sales: List<SaleReportRow>,
        granularity: TimeBucketGranularity,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): List<GroupedReportMetric> {
        val formatter = when (granularity) {
            TimeBucketGranularity.HOUR -> DateTimeFormatter.ofPattern("yyyy-MM-dd HH:00", Locale.US)
            TimeBucketGranularity.DAY -> DateTimeFormatter.ofPattern("yyyy-MM-dd", Locale.US)
            TimeBucketGranularity.MONTH -> DateTimeFormatter.ofPattern("yyyy-MM", Locale.US)
        }
        return sales.filter { !it.isVoided }
            .groupBy { Instant.ofEpochMilli(it.createdAt).atZone(zoneId).format(formatter) }
            .toSortedMap()
            .map { (bucket, list) ->
                val net = list.sumOf { it.grandTotalMinor }
                GroupedReportMetric(
                    key = bucket,
                    label = bucket,
                    count = list.size,
                    quantity = list.size.toDouble(),
                    grossMinor = list.sumOf { it.subtotalMinor },
                    discountMinor = list.sumOf { it.totalDiscountMinor },
                    taxMinor = list.sumOf { it.taxMinor },
                    netMinor = net,
                    costMinor = 0L,
                    profitMinor = 0L
                )
            }
    }

    fun calculateTaxVat(sales: List<SaleReportRow>): TaxVatReportSummary {
        val active = sales.filter { !it.isVoided }
        val voided = sales.filter { it.isVoided }
        return TaxVatReportSummary(
            taxableNetSalesMinor = active.sumOf { it.subtotalMinor - it.totalDiscountMinor },
            taxCollectedMinor = active.sumOf { it.taxMinor },
            voidedTaxMinor = voided.sumOf { it.taxMinor },
            serviceChargeMinor = active.sumOf { it.serviceChargeMinor },
            billCount = active.size
        )
    }
}
