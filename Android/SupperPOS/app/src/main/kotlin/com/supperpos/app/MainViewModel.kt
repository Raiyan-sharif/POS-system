package com.supperpos.app

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.supperpos.core.data.auth.SessionManager
import com.supperpos.core.data.auth.SessionState
import com.supperpos.core.sync.SyncEngine
import com.supperpos.core.sync.SyncScheduler
import com.supperpos.core.sync.SyncStatusSnapshot
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

@HiltViewModel
class MainViewModel @Inject constructor(
    private val sessionManager: SessionManager,
    private val syncEngine: SyncEngine,
    private val syncScheduler: SyncScheduler
) : ViewModel() {

    val sessionState: StateFlow<SessionState> = sessionManager.sessionState

    val syncState: StateFlow<SyncStatusSnapshot> = syncEngine.state

    init {
        syncScheduler.startAutomaticTriggers()
    }

    fun onUserInteraction() {
        sessionManager.recordUserInteraction()
    }

    fun lockNow() {
        viewModelScope.launch { sessionManager.lockNow() }
    }

    fun checkAutoLock() {
        viewModelScope.launch { sessionManager.checkAutoLockIfIdle() }
    }
}
