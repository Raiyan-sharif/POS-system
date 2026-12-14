package com.supperpos.feature.dashboard

import com.supperpos.core.common.MoneyFormatConfig
import com.supperpos.core.data.reports.DashboardBundle
import com.supperpos.core.model.SyncConnectionState

data class DashboardUiState(
    val isLoading: Boolean = true,
    val shopName: String = "SupperPOS",
    val branchName: String = "",
    val moneyConfig: MoneyFormatConfig = MoneyFormatConfig(),
    val trendDays: Int = 7,
    val bundle: DashboardBundle = DashboardBundle(),
    val syncConnectionState: SyncConnectionState = SyncConnectionState.OFFLINE
)
