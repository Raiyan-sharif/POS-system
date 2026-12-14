package com.supperpos.core.data.reports

import com.supperpos.core.common.MoneyFormatConfig
import com.supperpos.core.model.usecase.BranchDailyAggregate
import com.supperpos.core.model.usecase.ChartPoint
import com.supperpos.core.model.usecase.DashboardAlertsSnapshot
import com.supperpos.core.model.usecase.DashboardKpiSnapshot
import com.supperpos.core.model.usecase.ReportFilter
import com.supperpos.core.model.usecase.ReportTableData
import com.supperpos.core.model.usecase.ReportType
import kotlinx.coroutines.flow.Flow

data class DashboardBundle(
    val kpis: DashboardKpiSnapshot = DashboardKpiSnapshot(),
    val salesTrend7Days: List<ChartPoint> = emptyList(),
    val salesTrend30Days: List<ChartPoint> = emptyList(),
    val topProducts: List<ChartPoint> = emptyList(),
    val salesByPaymentMethod: List<ChartPoint> = emptyList(),
    val salesByHour: List<ChartPoint> = emptyList(),
    val alerts: DashboardAlertsSnapshot = DashboardAlertsSnapshot(),
    val lowStockProductNames: List<String> = emptyList(),
    val expiringBatchLabels: List<String> = emptyList(),
    val highDueCustomerNames: List<String> = emptyList(),
    val branchAggregates: List<BranchDailyAggregate> = emptyList()
)

interface ReportsRepository {
    fun observeDashboardBundle(businessId: String, branchId: String): Flow<DashboardBundle>

    suspend fun generateReport(
        businessId: String,
        filter: ReportFilter,
        type: ReportType,
        moneyConfig: MoneyFormatConfig,
        isBangla: Boolean
    ): ReportTableData
}
