package com.supperpos.feature.reports

import com.supperpos.core.common.MoneyFormatConfig
import com.supperpos.core.model.Branch
import com.supperpos.core.model.Category
import com.supperpos.core.model.StaffUser
import com.supperpos.core.model.usecase.ReportExportFormat
import com.supperpos.core.model.usecase.ReportTableData
import com.supperpos.core.model.usecase.ReportType
import com.supperpos.core.model.usecase.TimeBucketGranularity
import java.io.File

enum class ReportDatePreset(val labelEn: String, val labelBn: String) {
    TODAY("Today", "আজ"),
    LAST_7_DAYS("7 Days", "৭ দিন"),
    THIS_MONTH("This Month", "এই মাস"),
    ALL_TIME("All", "সব")
}

data class PendingReportShare(val file: File, val format: ReportExportFormat, val title: String)

data class ReportsUiState(
    val isLoading: Boolean = true,
    val shopName: String = "SupperPOS",
    val businessId: String = "",
    val activeBranchId: String = "",
    val selectedBranchId: String? = null,
    val selectedUserId: String? = null,
    val selectedCategoryId: String? = null,
    val selectedType: ReportType = ReportType.SALES_SUMMARY,
    val datePreset: ReportDatePreset = ReportDatePreset.TODAY,
    val granularity: TimeBucketGranularity = TimeBucketGranularity.DAY,
    val branches: List<Branch> = emptyList(),
    val staffMembers: List<StaffUser> = emptyList(),
    val categories: List<Category> = emptyList(),
    val moneyConfig: MoneyFormatConfig = MoneyFormatConfig(),
    val isBangla: Boolean = false,
    val table: ReportTableData? = null,
    val pendingShare: PendingReportShare? = null,
    val snackbarMessage: String? = null,
    val errorMessage: String? = null
)

data class ReportsCallbacks(
    val onSelectType: (ReportType) -> Unit = {},
    val onSelectDatePreset: (ReportDatePreset) -> Unit = {},
    val onSelectGranularity: (TimeBucketGranularity) -> Unit = {},
    val onSelectBranch: (String?) -> Unit = {},
    val onSelectUser: (String?) -> Unit = {},
    val onSelectCategory: (String?) -> Unit = {},
    val onExport: (ReportExportFormat) -> Unit = {},
    val onClearMessages: () -> Unit = {}
)
