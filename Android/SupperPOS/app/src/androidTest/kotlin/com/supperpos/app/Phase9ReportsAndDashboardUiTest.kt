package com.supperpos.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.platform.app.InstrumentationRegistry
import com.supperpos.core.common.Money
import com.supperpos.core.data.reports.DashboardBundle
import com.supperpos.core.designsystem.theme.SupperPosTheme
import com.supperpos.core.model.SyncConnectionState
import com.supperpos.core.model.usecase.BranchDailyAggregate
import com.supperpos.core.model.usecase.ChartPoint
import com.supperpos.core.model.usecase.DashboardAlertsSnapshot
import com.supperpos.core.model.usecase.DashboardKpiSnapshot
import com.supperpos.core.model.usecase.ReportExportFormat
import com.supperpos.core.model.usecase.ReportTableData
import com.supperpos.core.model.usecase.ReportType
import com.supperpos.core.printing.ReportPdfWriter
import com.supperpos.feature.dashboard.DashboardScreenContent
import com.supperpos.feature.dashboard.DashboardUiState
import com.supperpos.feature.reports.ReportsCallbacks
import com.supperpos.feature.reports.ReportsScreenContent
import com.supperpos.feature.reports.ReportsUiState
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

@HiltAndroidTest
class Phase9ReportsAndDashboardUiTest {

    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val composeRule = createAndroidComposeRule<HiltTestActivity>()

    @Before
    fun setUp() {
        hiltRule.inject()
    }

    @Test
    fun dashboardDisplaysKpisChartsAlertsAndSwitchesTrendWindow() {
        var selectedDays = 7
        val bundle = DashboardBundle(
            kpis = DashboardKpiSnapshot(
                todaySales = Money.fromMajor(260),
                billCount = 2,
                averageBill = Money.fromMajor(130),
                grossProfit = Money.fromMajor(50),
                cashInDrawer = Money.fromMajor(150),
                dueGiven = Money.fromMajor(20),
                dueCollected = Money.fromMajor(10)
            ),
            salesTrend7Days = List(7) { ChartPoint("12-0${it + 1}", 10_000L) },
            salesTrend30Days = List(30) { ChartPoint("D${it + 1}", 20_000L) },
            topProducts = listOf(ChartPoint("Miniket Rice", 13_000L)),
            salesByPaymentMethod = listOf(ChartPoint("CASH", 13_000L)),
            salesByHour = listOf(ChartPoint("11:00", 21_000L)),
            alerts = DashboardAlertsSnapshot(lowStockCount = 2, expiringSoonCount = 1, pendingSyncCount = 3),
            lowStockProductNames = listOf("Miniket Rice"),
            branchAggregates = listOf(BranchDailyAggregate("br-1", "Mirpur", "261214", 26_000L, 24_000L, 2_000L, 2, "Local"))
        )

        composeRule.setContent {
            SupperPosTheme {
                DashboardScreenContent(
                    state = DashboardUiState(
                        isLoading = false,
                        shopName = "Bismillah Store",
                        branchName = "Mirpur",
                        trendDays = selectedDays,
                        bundle = bundle,
                        syncConnectionState = SyncConnectionState.ONLINE
                    ),
                    onSelectTrendDays = { selectedDays = it }
                )
            }
        }

        composeRule.onNodeWithTag("dashboard_kpi_grid").assertIsDisplayed()
        composeRule.onNodeWithText("৳ 260.00").assertIsDisplayed()
        composeRule.onNodeWithTag("chip_trend_30d").performClick()
        assertEquals(30, selectedDays)
        composeRule.onNodeWithTag("dashboard_list").performScrollToNode(hasTestTag("dashboard_alerts_card"))
        composeRule.onNodeWithText("Low stock items: 2").assertIsDisplayed()
        composeRule.onNodeWithTag("dashboard_list").performScrollToNode(hasTestTag("dashboard_multibranch_card"))
        composeRule.onNodeWithTag("dashboard_multibranch_card").assertIsDisplayed()
    }

    @Test
    fun reportsScreenSwitchesReportAndExportsPdfCsvXlsx() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        var chosenType = ReportType.SALES_SUMMARY
        val exports = mutableListOf<ReportExportFormat>()
        val sampleTable = ReportTableData(
            type = ReportType.PROFIT_AND_LOSS,
            title = "Profit & Loss",
            subtitle = "2026-12-14",
            headers = listOf("Line Item", "Amount"),
            rows = listOf(listOf("Net Profit", "৳ 20.00")),
            summaryLines = listOf("Net Profit" to "৳ 20.00")
        )

        composeRule.setContent {
            SupperPosTheme {
                ReportsScreenContent(
                    state = ReportsUiState(
                        isLoading = false,
                        selectedType = chosenType,
                        table = sampleTable
                    ),
                    callbacks = ReportsCallbacks(
                        onSelectType = { chosenType = it },
                        onExport = { exports += it }
                    )
                )
            }
        }

        composeRule.onNodeWithTag("btn_export_pdf").performClick()
        composeRule.onNodeWithTag("btn_export_csv").performClick()
        composeRule.onNodeWithTag("btn_export_xlsx").performClick()
        assertEquals(listOf(ReportExportFormat.PDF, ReportExportFormat.CSV, ReportExportFormat.XLSX), exports)

        val pdfOut = ReportPdfWriter().writeReportPdf(
            table = sampleTable,
            shopName = "Bismillah Store",
            outputFile = File(ctx.cacheDir, "phase9_report_test.pdf")
        )
        assertTrue(pdfOut.exists() && pdfOut.length() > 400L)
        assertEquals("%PDF", pdfOut.readBytes().take(4).toByteArray().decodeToString())
    }
}
