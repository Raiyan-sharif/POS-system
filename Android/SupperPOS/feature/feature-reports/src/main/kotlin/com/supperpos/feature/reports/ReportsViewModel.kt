package com.supperpos.feature.reports

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.supperpos.core.common.TimeProvider
import com.supperpos.core.data.catalog.ProductSpreadsheetCodec
import com.supperpos.core.data.reports.ReportsRepository
import com.supperpos.core.data.repository.BusinessRepository
import com.supperpos.core.data.repository.CatalogRepository
import com.supperpos.core.data.repository.StaffRepository
import com.supperpos.core.datastore.AppPreferencesDataSource
import com.supperpos.core.model.usecase.ReportExportFormat
import com.supperpos.core.model.usecase.ReportFilter
import com.supperpos.core.model.usecase.ReportTableData
import com.supperpos.core.model.usecase.ReportType
import com.supperpos.core.model.usecase.TimeBucketGranularity
import com.supperpos.core.printing.ReportPdfWriter
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@HiltViewModel
class ReportsViewModel @Inject constructor(
    private val preferencesDataSource: AppPreferencesDataSource,
    private val businessRepository: BusinessRepository,
    private val catalogRepository: CatalogRepository,
    private val staffRepository: StaffRepository,
    private val reportsRepository: ReportsRepository,
    private val reportPdfWriter: ReportPdfWriter,
    private val timeProvider: TimeProvider
) : ViewModel() {

    private val _uiState = MutableStateFlow(ReportsUiState())
    val uiState: StateFlow<ReportsUiState> = _uiState.asStateFlow()

    private var metaJob: Job? = null

    init {
        observeContext()
    }

    private fun observeContext() {
        viewModelScope.launch {
            combine(
                preferencesDataSource.preferences,
                businessRepository.observePrimaryBusiness()
            ) { prefs, business ->
                prefs to (business?.name ?: "SupperPOS")
            }.collect { (prefs, shopName) ->
                val branchId = prefs.branchId.ifBlank { "default-branch" }
                val businessId = prefs.businessId.ifBlank { "default-business" }
                _uiState.update {
                    it.copy(
                        shopName = shopName,
                        businessId = businessId,
                        activeBranchId = branchId,
                        selectedBranchId = it.selectedBranchId ?: branchId,
                        moneyConfig = prefs.toMoneyFormatConfig(),
                        isBangla = prefs.languageCode == "bn"
                    )
                }
                observeFilterOptions(businessId, branchId)
                refreshReport()
            }
        }
    }

    private fun observeFilterOptions(businessId: String, branchId: String) {
        metaJob?.cancel()
        metaJob = viewModelScope.launch {
            combine(
                businessRepository.observeBranches(businessId),
                staffRepository.observeUsers(branchId),
                catalogRepository.observeCategories(branchId)
            ) { branches, staff, categories ->
                Triple(branches, staff, categories)
            }.collect { (branches, staff, categories) ->
                _uiState.update {
                    it.copy(branches = branches, staffMembers = staff, categories = categories)
                }
            }
        }
    }

    fun selectType(type: ReportType) {
        _uiState.update { it.copy(selectedType = type) }
        refreshReport()
    }

    fun selectDatePreset(preset: ReportDatePreset) {
        _uiState.update { it.copy(datePreset = preset) }
        refreshReport()
    }

    fun selectGranularity(granularity: TimeBucketGranularity) {
        _uiState.update { it.copy(granularity = granularity) }
        refreshReport()
    }

    fun selectBranchFilter(branchId: String?) {
        _uiState.update { it.copy(selectedBranchId = branchId) }
        refreshReport()
    }

    fun selectUserFilter(userId: String?) {
        _uiState.update { it.copy(selectedUserId = userId) }
        refreshReport()
    }

    fun selectCategoryFilter(categoryId: String?) {
        _uiState.update { it.copy(selectedCategoryId = categoryId) }
        refreshReport()
    }

    fun refreshReport() {
        val s = _uiState.value
        val businessId = s.businessId.ifBlank { "default-business" }
        val (start, end) = resolveDateRange(s.datePreset, timeProvider.nowMillis())
        val filter = ReportFilter(
            branchId = s.selectedBranchId,
            startMillis = start,
            endMillis = end,
            userId = s.selectedUserId,
            categoryId = s.selectedCategoryId,
            granularity = s.granularity
        )
        viewModelScope.launch {
            val table = reportsRepository.generateReport(
                businessId = businessId,
                filter = filter,
                type = s.selectedType,
                moneyConfig = s.moneyConfig,
                isBangla = s.isBangla
            )
            _uiState.update { it.copy(isLoading = false, table = table) }
        }
    }

    fun exportReport(outputDir: File, format: ReportExportFormat) {
        val s = _uiState.value
        val table = s.table ?: return
        val file = writeExportFile(outputDir, s.shopName, table, format)
        _uiState.update {
            it.copy(
                pendingShare = PendingReportShare(file, format, table.title),
                snackbarMessage = "Exported ${file.name}"
            )
        }
    }

    fun dispatchShare(context: Context, pending: PendingReportShare) {
        reportPdfWriter.shareFile(context, pending.file, pending.format.mimeType, pending.title)
        _uiState.update { it.copy(pendingShare = null) }
    }

    fun clearMessages() {
        _uiState.update { it.copy(snackbarMessage = null, errorMessage = null) }
    }

    private fun writeExportFile(
        outputDir: File,
        shopName: String,
        table: ReportTableData,
        format: ReportExportFormat
    ): File {
        outputDir.mkdirs()
        val safeName = "supperpos_${table.type.name.lowercase()}.${format.extension}"
        val file = File(outputDir, safeName)
        when (format) {
            ReportExportFormat.PDF -> reportPdfWriter.writeReportPdf(table, shopName, file)
            ReportExportFormat.CSV -> {
                val csv = ProductSpreadsheetCodec.writeCsv(listOf(table.headers) + table.rows)
                file.writeText(csv, Charsets.UTF_8)
            }
            ReportExportFormat.XLSX -> {
                val bytes = ProductSpreadsheetCodec.writeXlsx(listOf(table.headers) + table.rows)
                file.writeBytes(bytes)
            }
        }
        return file
    }

    private fun resolveDateRange(preset: ReportDatePreset, nowMillis: Long): Pair<Long, Long> {
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        val start = when (preset) {
            ReportDatePreset.TODAY -> today.atStartOfDay(zone).toInstant().toEpochMilli()
            ReportDatePreset.LAST_7_DAYS -> today.minusDays(6).atStartOfDay(zone).toInstant().toEpochMilli()
            ReportDatePreset.THIS_MONTH -> today.withDayOfMonth(1).atStartOfDay(zone).toInstant().toEpochMilli()
            ReportDatePreset.ALL_TIME -> 0L
        }
        return start to nowMillis.coerceAtLeast(start)
    }
}
