package com.supperpos.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.calculateWindowSizeClass
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.supperpos.app.ui.SupperPosAppShell
import com.supperpos.core.data.auth.SessionState
import com.supperpos.core.designsystem.theme.SupperPosTheme
import com.supperpos.feature.auth.AuthScreen
import com.supperpos.feature.onboarding.OnboardingScreen
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.delay

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    private val mainViewModel: MainViewModel by viewModels()

    override fun onUserInteraction() {
        super.onUserInteraction()
        mainViewModel.onUserInteraction()
    }

    override fun onResume() {
        super.onResume()
        mainViewModel.checkAutoLock()
    }

    @OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val windowSizeClass = calculateWindowSizeClass(this)
            val sessionState by mainViewModel.sessionState.collectAsStateWithLifecycle()
            val syncState by mainViewModel.syncState.collectAsStateWithLifecycle()

            LaunchedEffect(sessionState) {
                if (sessionState is SessionState.Unlocked) {
                    while (true) {
                        delay(AUTO_LOCK_POLL_MS)
                        mainViewModel.checkAutoLock()
                    }
                }
            }

            SupperPosTheme {
                when (val current = sessionState) {
                    SessionState.Loading -> {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator()
                        }
                    }
                    SessionState.NeedsOnboarding -> OnboardingScreen()
                    is SessionState.Locked -> AuthScreen()
                    is SessionState.Unlocked -> {
                        SupperPosAppShell(
                            widthSizeClass = windowSizeClass.widthSizeClass,
                            branchLabel = current.branch.name,
                            staffLabel = "${current.user.name} (${current.role.name})",
                            pendingSyncCount = syncState.pendingCount,
                            syncConnectionState = syncState.connectionState,
                            firstSyncProgress = syncState.firstSyncProgress,
                            onLockClick = mainViewModel::lockNow
                        )
                    }
                }
            }
        }
    }

    companion object {
        private const val AUTO_LOCK_POLL_MS = 30_000L
    }
}
