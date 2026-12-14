package com.supperpos.core.data.reports

import com.supperpos.core.common.AppResult
import com.supperpos.core.common.Money
import com.supperpos.core.common.MoneyFormatConfig
import com.supperpos.core.common.TimeProvider
import com.supperpos.core.database.dao.CatalogMetadataDao
import com.supperpos.core.database.dao.CustomerDao
import com.supperpos.core.database.dao.ExpenseDao
import com.supperpos.core.database.dao.OrganizationDao
import com.supperpos.core.database.dao.OutboxDao
import com.supperpos.core.database.dao.ProductDao
import com.supperpos.core.database.dao.PurchaseAndSupplierDao
import com.supperpos.core.database.dao.ReportsSalesDao
import com.supperpos.core.database.dao.SalesDao
import com.supperpos.core.database.dao.ShiftDao
import com.supperpos.core.database.dao.StockLedgerDao
import com.supperpos.core.database.entity.SaleEntity
import com.supperpos.core.model.PaymentMethod
import com.supperpos.core.model.usecase.BranchDailyAggregate
import com.supperpos.core.model.usecase.ChartPoint
import com.supperpos.core.model.usecase.DashboardAlertsSnapshot
import com.supperpos.core.model.usecase.DashboardKpiSnapshot
import com.supperpos.core.model.usecase.ProfitAndLossCalculator
import com.supperpos.core.model.usecase.ReportCalculators
import com.supperpos.core.model.usecase.ReportFilter
import com.supperpos.core.model.usecase.ReportTableData
import com.supperpos.core.model.usecase.ReportType
import com.supperpos.core.model.usecase.ReturnReportRow
import com.supperpos.core.model.usecase.SaleItemReportRow
import com.supperpos.core.model.usecase.SalePaymentReportRow
import com.supperpos.core.model.usecase.SaleReportRow
import com.supperpos.core.model.usecase.TimeBucketGranularity
import com.supperpos.core.network.SyncRemoteDataSource
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first

@Singleton
class ReportingDaoGroupA @Inject constructor(
    val salesDao: SalesDao,
    val reportsSalesDao: ReportsSalesDao,
    val productDao: ProductDao,
    val catalogMetadataDao: CatalogMetadataDao,
    val stockLedgerDao: StockLedgerDao,
    val customerDao: CustomerDao
)

@Singleton
class ReportingDaoGroupB @Inject constructor(
    val purchaseDao: PurchaseAndSupplierDao,
    val expenseDao: ExpenseDao,
    val shiftDao: ShiftDao,
    val organizationDao: OrganizationDao,
    val outboxDao: OutboxDao
)

@Singleton
class OfflineFirstReportsRepository @Inject constructor(
    private val daoA: ReportingDaoGroupA,
    private val daoB: ReportingDaoGroupB,
    private val syncRemoteDataSource: SyncRemoteDataSource,
    private val timeProvider: TimeProvider
) : ReportsRepository {

    override fun observeDashboardBundle(businessId: String, branchId: String): Flow<DashboardBundle> {
        val now = timeProvider.nowMillis()
        val zone = ZoneId.systemDefault()
        val startOf30Days = LocalDate.now(zone).minusDays(29).atStartOfDay(zone).toInstant().toEpochMilli()

        val primaryFlow = combine(
            daoA.reportsSalesDao.observeSalesSince(branchId, startOf30Days),
            daoA.productDao.observeProducts(branchId),
            daoA.stockLedgerDao.observeBatches(branchId),
            daoA.customerDao.observeCustomersWithDue(branchId),
            daoB.purchaseDao.observeSuppliersWithBalance(branchId)
        ) { sales, products, batches, customers, suppliers ->
            DashboardPrimaryInputs(sales, products, batches, customers, suppliers)
        }

        return combine(
            primaryFlow,
            daoB.shiftDao.observeActiveShift(branchId),
            daoB.outboxDao.observePendingCount(),
            daoB.organizationDao.observeBranches(businessId)
        ) { primary, activeShift, pendingSync, branches ->
            val currentTime = timeProvider.nowMillis()
            val todayStart = LocalDate.now(zone).atStartOfDay(zone).toInstant().toEpochMilli()
            buildDashboardBundle(
                businessId = businessId,
                branchId = branchId,
                primary = primary,
                activeShiftExpectedCash = computeActiveCash(activeShift?.id, activeShift?.openingCashMinor ?: 0L),
                pendingSyncCount = pendingSync,
                branches = branches.map { it.id to it.name },
                todayStart = todayStart,
                nowMillis = currentTime,
                zone = zone
            )
        }
    }

    private suspend fun computeActiveCash(shiftId: String?, openingMinor: Long): Long {
        if (shiftId == null) return 0L
        val payments = daoA.salesDao.getPaymentsForShift(shiftId)
            .filter { it.method == PaymentMethod.CASH }
            .sumOf { it.amountMinor }
        val cashRefunds = daoA.salesDao.getReturnsForShift(shiftId)
            .filter { it.refundMethod == PaymentMethod.CASH }
            .sumOf { it.refundTotalMinor }
        val movements = daoB.shiftDao.getCashMovementsForShift(shiftId)
        val cashIn = movements.filter { it.isCashIn }.sumOf { it.amountMinor }
        val cashOut = movements.filter { !it.isCashIn }.sumOf { it.amountMinor }
        return (openingMinor + payments + cashIn - cashOut - cashRefunds).coerceAtLeast(0L)
    }

    private suspend fun buildDashboardBundle(
        businessId: String,
        branchId: String,
        primary: DashboardPrimaryInputs,
        activeShiftExpectedCash: Long,
        pendingSyncCount: Int,
        branches: List<Pair<String, String>>,
        todayStart: Long,
        nowMillis: Long,
        zone: ZoneId
    ): DashboardBundle {
        val todaySales = primary.sales.filter { !it.isVoided && it.createdAt >= todayStart }
        val todaySaleRows = todaySales.map { it.toReportRow(emptyMap()) }
        val kpis = computeTodayKpis(branchId, todaySales, todaySaleRows, activeShiftExpectedCash, todayStart, nowMillis)

        val dayFmt = DateTimeFormatter.ofPattern("MM-dd", Locale.US)
        val trend30 = buildDayTrend(primary.sales, 30, zone, dayFmt)
        val trend7 = trend30.takeLast(7)

        val last7Start = LocalDate.now(zone).minusDays(6).atStartOfDay(zone).toInstant().toEpochMilli()
        val items7 = daoA.reportsSalesDao.getSaleItemsInRange(branchId, last7Start, nowMillis)
            .map { it.toReportRow(emptyMap(), emptySet()) }
        val topProducts = ReportCalculators.groupByProduct(items7).take(5).map { ChartPoint(it.label, it.netMinor) }

        val paymentsToday = daoA.reportsSalesDao.getSalePaymentsInRange(branchId, todayStart, nowMillis)
            .map { SalePaymentReportRow(it.saleId, it.method, it.amountMinor, false, it.createdAt) }
        val byPayment = ReportCalculators.groupByPaymentMethod(paymentsToday).map { ChartPoint(it.label, it.netMinor) }
        val byHour = ReportCalculators.groupByTimeBucket(todaySaleRows, TimeBucketGranularity.HOUR, zone)
            .map { ChartPoint(it.label.takeLast(5), it.netMinor) }

        val alertPack = computeDashboardAlerts(primary, pendingSyncCount, nowMillis)
        val dayKey = LocalDate.now(zone).format(DateTimeFormatter.ofPattern("yyMMdd", Locale.US))
        val branchAggregates = buildBranchAggregates(businessId, branchId, branches, todaySales, dayKey)

        return DashboardBundle(
            kpis = kpis,
            salesTrend7Days = trend7,
            salesTrend30Days = trend30,
            topProducts = topProducts,
            salesByPaymentMethod = byPayment,
            salesByHour = byHour,
            alerts = alertPack.alerts,
            lowStockProductNames = alertPack.lowStockNames,
            expiringBatchLabels = alertPack.expiringNames,
            highDueCustomerNames = alertPack.highDueNames,
            branchAggregates = branchAggregates
        )
    }

    private suspend fun computeTodayKpis(
        branchId: String,
        todaySales: List<SaleEntity>,
        todaySaleRows: List<SaleReportRow>,
        activeShiftExpectedCash: Long,
        todayStart: Long,
        nowMillis: Long
    ): DashboardKpiSnapshot {
        val todayItems = daoA.reportsSalesDao.getSaleItemsInRange(branchId, todayStart, nowMillis)
            .map { it.toReportRow(emptyMap(), emptySet()) }
        val todayReturns = daoA.reportsSalesDao.getReturnsInRange(branchId, todayStart, nowMillis).map {
            ReturnReportRow(
                id = it.id,
                returnNumber = it.returnNumber,
                saleId = it.saleId,
                invoiceNumber = "",
                refundMethod = it.refundMethod,
                totalRefundMinor = it.refundTotalMinor,
                restockedCostMinor = 0L,
                reason = it.reason,
                createdAt = it.createdAt
            )
        }
        val plToday = ProfitAndLossCalculator.calculate(todaySaleRows, todayItems, todayReturns, 0L)
        val todayCollections = daoA.customerDao.getLedgerEntriesInRange(branchId, todayStart, nowMillis)
            .filter { it.entryType == "PAYMENT" }
            .sumOf { kotlin.math.abs(it.amountMinor) }
        val salesMinorToday = todaySales.sumOf { it.grandTotalMinor }
        val billsToday = todaySales.size
        val avgMinorToday = if (billsToday > 0) salesMinorToday / billsToday else 0L
        return DashboardKpiSnapshot(
            todaySales = Money(salesMinorToday),
            billCount = billsToday,
            averageBill = Money(avgMinorToday),
            grossProfit = Money(plToday.grossProfitMinor),
            cashInDrawer = Money(activeShiftExpectedCash),
            dueGiven = Money(todaySales.sumOf { it.dueMinor }),
            dueCollected = Money(todayCollections)
        )
    }

    private fun computeDashboardAlerts(
        primary: DashboardPrimaryInputs,
        pendingSyncCount: Int,
        nowMillis: Long
    ): AlertPack {
        val lowStock = primary.products.filter {
            it.product.trackStock && (it.currentStock ?: 0.0) <= it.product.lowStockAlertLevel
        }
        val expHorizon = nowMillis + 30L * 86_400_000L
        val expiring = primary.batches.filter { it.expiryDateMillis != null && it.expiryDateMillis!! <= expHorizon }
        val unpaidSuppliers = primary.suppliers.count { it.payableBalanceMinor > 0L }
        val highDueCustomers = primary.customers.filter {
            it.currentDueMinor > 0L &&
                (it.customer.creditLimitMinor == 0L || it.currentDueMinor >= (it.customer.creditLimitMinor * 8) / 10)
        }
        return AlertPack(
            alerts = DashboardAlertsSnapshot(
                lowStockCount = lowStock.size,
                expiringSoonCount = expiring.size,
                pendingSyncCount = pendingSyncCount,
                unpaidSuppliersCount = unpaidSuppliers,
                highDueCustomersCount = highDueCustomers.size
            ),
            lowStockNames = lowStock.take(8).map { it.product.nameEn },
            expiringNames = expiring.take(8).map { it.batchNumber },
            highDueNames = highDueCustomers.take(8).map { it.customer.name }
        )
    }

    private data class AlertPack(
        val alerts: DashboardAlertsSnapshot,
        val lowStockNames: List<String>,
        val expiringNames: List<String>,
        val highDueNames: List<String>
    )

    private suspend fun buildBranchAggregates(
        businessId: String,
        currentBranchId: String,
        branches: List<Pair<String, String>>,
        todaySales: List<SaleEntity>,
        dayKey: String
    ): List<BranchDailyAggregate> {
        val nameMap = branches.toMap()
        val localRow = BranchDailyAggregate(
            branchId = currentBranchId,
            branchName = nameMap[currentBranchId] ?: currentBranchId,
            dayKey = dayKey,
            totalSalesMinor = todaySales.sumOf { it.grandTotalMinor },
            totalPaidMinor = todaySales.sumOf { it.paidMinor },
            totalDueMinor = todaySales.sumOf { it.dueMinor },
            billCount = todaySales.size,
            sourceLabel = "Local"
        )
        val cloudRows = when (val res = syncRemoteDataSource.fetchBranchDailySummaries(businessId, dayKey)) {
            is AppResult.Success -> res.data.filter { it.branchId != currentBranchId }.map {
                BranchDailyAggregate(
                    branchId = it.branchId,
                    branchName = nameMap[it.branchId] ?: it.branchId,
                    dayKey = it.dayKey,
                    totalSalesMinor = it.totalSalesMinor,
                    totalPaidMinor = it.totalPaidMinor,
                    totalDueMinor = it.totalDueMinor,
                    billCount = it.billCount,
                    sourceLabel = "Cloud"
                )
            }
            is AppResult.Error -> emptyList()
        }
        return listOf(localRow) + cloudRows
    }

    private fun buildDayTrend(
        sales: List<SaleEntity>,
        days: Int,
        zone: ZoneId,
        fmt: DateTimeFormatter
    ): List<ChartPoint> {
        val grouped = sales.filter { !it.isVoided }.groupBy {
            Instant.ofEpochMilli(it.createdAt).atZone(zone).toLocalDate()
        }
        val today = LocalDate.now(zone)
        return (days - 1 downTo 0).map { offset ->
            val day = today.minusDays(offset.toLong())
            ChartPoint(day.format(fmt), grouped[day]?.sumOf { it.grandTotalMinor } ?: 0L)
        }
    }

    override suspend fun generateReport(
        businessId: String,
        filter: ReportFilter,
        type: ReportType,
        moneyConfig: MoneyFormatConfig,
        isBangla: Boolean
    ): ReportTableData {
        val dataset = buildReportDataset(filter, isBangla)
        return ReportTableBuilders.build(type, dataset, moneyConfig, isBangla)
    }

    private suspend fun buildReportDataset(filter: ReportFilter, isBangla: Boolean): ReportDataset {
        val bId = filter.branchId?.ifBlank { null }
        val targetBranchForMeta = bId ?: "default-branch"
        val categories = daoA.catalogMetadataDao.observeCategories(targetBranchForMeta).first().associateBy { it.id }
        val products = daoA.productDao.observeProducts(targetBranchForMeta).first()
        val productMap = products.associateBy { it.product.id }
        val staffNames = if (bId != null) {
            daoB.organizationDao.observeUsers(bId).first().associate { it.id to it.name }
        } else {
            emptyMap()
        }

        val rawSales = daoA.reportsSalesDao.getSalesInRange(bId, filter.startMillis, filter.endMillis)
            .filter { filter.userId.isNullOrBlank() || it.createdBy == filter.userId }
        val filteredSaleIds = rawSales.map { it.id }.toSet()
        val voidedSaleIds = rawSales.filter { it.isVoided }.map { it.id }.toSet()
        val saleInvoices = rawSales.associate { it.id to it.invoiceNumber }

        val items = mapFilteredSaleItems(bId, filter, filteredSaleIds, voidedSaleIds, productMap, categories, isBangla)
        val payments = daoA.reportsSalesDao.getSalePaymentsInRange(bId, filter.startMillis, filter.endMillis)
            .filter { it.saleId in filteredSaleIds }
            .map {
                SalePaymentReportRow(it.saleId, it.method, it.amountMinor, it.saleId in voidedSaleIds, it.createdAt)
            }
        val returns = mapReturnsInRange(bId, filter, filteredSaleIds, saleInvoices, productMap)
        val expensesMinor = daoB.expenseDao.observeExpensesByRange(
            targetBranchForMeta,
            filter.startMillis,
            filter.endMillis
        ).first().sumOf { it.amountMinor }

        return ReportDataset(
            filter = filter,
            sales = rawSales.map { it.toReportRow(staffNames) },
            items = items,
            payments = payments,
            returns = returns,
            expensesMinor = expensesMinor,
            productsWithStock = products,
            stockMovements = daoA.stockLedgerDao.getMovementsInRange(bId, filter.startMillis, filter.endMillis),
            batches = daoA.stockLedgerDao.observeBatches(targetBranchForMeta).first(),
            purchases = daoB.purchaseDao.getPurchasesInRange(bId, filter.startMillis, filter.endMillis),
            supplierBalances = daoB.purchaseDao.observeSuppliersWithBalance(targetBranchForMeta).first()
                .map { it.supplier.name to it.payableBalanceMinor },
            customerDues = daoA.customerDao.observeCustomersWithDue(targetBranchForMeta).first()
                .map { it.customer.name to it.currentDueMinor },
            shifts = daoB.shiftDao.getShiftsInRange(bId, filter.startMillis, filter.endMillis),
            cashMovements = daoB.shiftDao.getCashMovementsInRange(bId, filter.startMillis, filter.endMillis),
            productNameMap = productMap.mapValues { it.value.product.nameEn },
            nowMillis = timeProvider.nowMillis()
        )
    }

    private suspend fun mapFilteredSaleItems(
        branchId: String?,
        filter: ReportFilter,
        filteredSaleIds: Set<String>,
        voidedSaleIds: Set<String>,
        productMap: Map<String, com.supperpos.core.database.dao.ProductWithStockRow>,
        categories: Map<String, com.supperpos.core.database.entity.CategoryEntity>,
        isBangla: Boolean
    ): List<SaleItemReportRow> {
        val rawItems = daoA.reportsSalesDao.getSaleItemsInRange(branchId, filter.startMillis, filter.endMillis)
        return rawItems
            .filter { it.saleId in filteredSaleIds }
            .filter { item ->
                filter.categoryId.isNullOrBlank() ||
                    productMap[item.productId]?.product?.categoryId == filter.categoryId
            }
            .map { item ->
                val catId = productMap[item.productId]?.product?.categoryId.orEmpty()
                val catName = categories[catId]?.let { c ->
                    if (isBangla && c.nameBn.isNotBlank()) c.nameBn else c.nameEn
                }.orEmpty()
                SaleItemReportRow(
                    id = item.id,
                    saleId = item.saleId,
                    productId = item.productId,
                    productName = item.productName,
                    categoryId = catId,
                    categoryName = catName,
                    quantity = item.quantity,
                    costPriceMinor = item.costPriceMinor,
                    discountMinor = item.discountMinor,
                    taxMinor = item.taxMinor,
                    lineTotalMinor = item.lineTotalMinor,
                    isVoidedSale = item.saleId in voidedSaleIds
                )
            }
    }

    private suspend fun mapReturnsInRange(
        branchId: String?,
        filter: ReportFilter,
        filteredSaleIds: Set<String>,
        saleInvoices: Map<String, String>,
        productMap: Map<String, com.supperpos.core.database.dao.ProductWithStockRow>
    ): List<ReturnReportRow> {
        val returnItems = daoA.reportsSalesDao.getReturnItemsInRange(branchId, filter.startMillis, filter.endMillis)
            .groupBy { it.saleReturnId }
        return daoA.reportsSalesDao.getReturnsInRange(branchId, filter.startMillis, filter.endMillis)
            .filter { filter.userId.isNullOrBlank() || it.saleId in filteredSaleIds }
            .map { ret ->
                val restockedCost = returnItems[ret.id].orEmpty().filter { it.restocked }.sumOf { ri ->
                    val cost = productMap[ri.productId]?.product?.costPriceMinor ?: 0L
                    kotlin.math.round(cost * ri.quantityReturned).toLong()
                }
                ReturnReportRow(
                    id = ret.id,
                    returnNumber = ret.returnNumber,
                    saleId = ret.saleId,
                    invoiceNumber = saleInvoices[ret.saleId] ?: ret.saleId.take(8),
                    refundMethod = ret.refundMethod,
                    totalRefundMinor = ret.refundTotalMinor,
                    restockedCostMinor = restockedCost,
                    reason = ret.reason,
                    createdAt = ret.createdAt
                )
            }
    }

    private fun SaleEntity.toReportRow(staffNames: Map<String, String>): SaleReportRow = SaleReportRow(
        id = id,
        branchId = branchId,
        invoiceNumber = invoiceNumber,
        createdByUserId = createdBy,
        createdByUserName = staffNames[createdBy] ?: createdBy.ifBlank { "Staff" },
        subtotalMinor = subtotalMinor,
        itemDiscountMinor = itemDiscountMinor,
        cartDiscountMinor = cartDiscountMinor,
        couponDiscountMinor = 0L,
        taxMinor = taxMinor,
        serviceChargeMinor = serviceChargeMinor,
        roundingMinor = roundingMinor,
        grandTotalMinor = grandTotalMinor,
        paidMinor = paidMinor,
        dueMinor = dueMinor,
        isVoided = isVoided,
        voidReason = voidReason,
        createdAt = createdAt
    )

    private fun com.supperpos.core.database.entity.SaleItemEntity.toReportRow(
        categories: Map<String, String>,
        voidedSaleIds: Set<String>
    ): SaleItemReportRow = SaleItemReportRow(
        id = id,
        saleId = saleId,
        productId = productId,
        productName = productName,
        categoryId = "",
        categoryName = categories[productId].orEmpty(),
        quantity = quantity,
        costPriceMinor = costPriceMinor,
        discountMinor = discountMinor,
        taxMinor = taxMinor,
        lineTotalMinor = lineTotalMinor,
        isVoidedSale = saleId in voidedSaleIds
    )

    private data class DashboardPrimaryInputs(
        val sales: List<SaleEntity>,
        val products: List<com.supperpos.core.database.dao.ProductWithStockRow>,
        val batches: List<com.supperpos.core.database.entity.BatchEntity>,
        val customers: List<com.supperpos.core.database.dao.CustomerWithDueRow>,
        val suppliers: List<com.supperpos.core.database.dao.SupplierWithBalanceRow>
    )
}
