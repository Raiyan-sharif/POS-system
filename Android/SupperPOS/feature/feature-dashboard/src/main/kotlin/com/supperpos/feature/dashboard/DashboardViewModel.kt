package com.supperpos.feature.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.supperpos.core.data.reports.ReportsRepository
import com.supperpos.core.data.repository.BusinessRepository
import com.supperpos.core.datastore.AppPreferencesDataSource
import com.supperpos.core.sync.SyncEngine
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@HiltViewModel
class DashboardViewModel @Inject constructor(
    private val preferencesDataSource: AppPreferencesDataSource,
    private val businessRepository: BusinessRepository,
    private val reportsRepository: ReportsRepository,
    private val syncEngine: SyncEngine
) : ViewModel() {

    private val _uiState = MutableStateFlow(DashboardUiState())
    val uiState: StateFlow<DashboardUiState> = _uiState.asStateFlow()

    private var branchObserverJob: Job? = null

    init {
        observeAppContext()
    }

    private fun observeAppContext() {
        viewModelScope.launch {
            combine(
                preferencesDataSource.preferences,
                businessRepository.observePrimaryBusiness(),
                syncEngine.state
            ) { prefs, business, syncSnap ->
                Triple(prefs, business?.name ?: "SupperPOS", syncSnap.connectionState)
            }.collect { (prefs, shopName, syncConn) ->
                val branchId = prefs.branchId.ifBlank { "default-branch" }
                val businessId = prefs.businessId.ifBlank { "default-business" }
                val branch = businessRepository.getBranch(branchId)
                _uiState.update {
                    it.copy(
                        shopName = shopName,
                        branchName = branch?.name.orEmpty(),
                        moneyConfig = prefs.toMoneyFormatConfig(),
                        syncConnectionState = syncConn
                    )
                }
                startDashboardStream(businessId, branchId)
            }
        }
    }

    private fun startDashboardStream(businessId: String, branchId: String) {
        branchObserverJob?.cancel()
        branchObserverJob = viewModelScope.launch {
            reportsRepository.observeDashboardBundle(businessId, branchId).collect { bundle ->
                _uiState.update { it.copy(isLoading = false, bundle = bundle) }
            }
        }
    }

    fun selectTrendWindow(days: Int) {
        _uiState.update { it.copy(trendDays = if (days >= 30) 30 else 7) }
    }
}
