package com.supperpos.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import com.supperpos.core.designsystem.theme.SupperPosTheme
import com.supperpos.core.model.SyncConflictRecord
import com.supperpos.core.model.SyncConnectionState
import com.supperpos.feature.settings.SettingsCallbacks
import com.supperpos.feature.settings.SettingsScreenContent
import com.supperpos.feature.settings.SettingsUiState
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

@HiltAndroidTest
class Phase8SyncAndBackupUiTest {

    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val composeRule = createAndroidComposeRule<HiltTestActivity>()

    @Before
    fun setUp() {
        hiltRule.inject()
    }

    @Test
    fun settingsSyncConflictsAndBackupActionsInvokeCallbacks() {
        var syncTriggered = false
        var wifiOnlyToggled: Boolean? = null
        var resolvedPair: Pair<String, Boolean>? = null
        var localBackupTriggered = false

        val conflict = SyncConflictRecord(
            id = "cf-1",
            entityType = "products",
            entityId = "p-rice",
            localPayloadJson = """{"sellingPriceMinor":9000}""",
            serverPayloadJson = """{"sellingPriceMinor":8500}""",
            localUpdatedAt = 2_000L,
            serverUpdatedAt = 2_500L,
            createdAt = 3_000L
        )

        composeRule.setContent {
            SupperPosTheme {
                SettingsScreenContent(
                    state = SettingsUiState(
                        isLoading = false,
                        businessId = "b1",
                        branchId = "br1",
                        shopName = "Bismillah Store",
                        branchName = "Mirpur",
                        syncConnectionState = SyncConnectionState.ONLINE,
                        pendingSyncCount = 3,
                        wifiOnlySync = false,
                        unresolvedConflicts = listOf(conflict)
                    ),
                    callbacks = SettingsCallbacks(
                        onSyncNow = { syncTriggered = true },
                        onToggleWifiOnlySync = { wifiOnlyToggled = it },
                        onResolveConflict = { id, keepLocal -> resolvedPair = id to keepLocal },
                        onCreateLocalBackup = { localBackupTriggered = true }
                    )
                )
            }
        }

        composeRule.onNodeWithTag("settings_list").performScrollToNode(hasTestTag("sync_settings_card"))
        composeRule.onNodeWithTag("sync_settings_card").assertIsDisplayed()
        composeRule.onNodeWithText("Pending outbox items: 3").assertIsDisplayed()

        composeRule.onNodeWithTag("settings_list").performScrollToNode(hasTestTag("btn_sync_now"))
        composeRule.onNodeWithTag("btn_sync_now").performClick()
        assertTrue(syncTriggered)

        composeRule.onNodeWithTag("switch_wifi_only_sync").performClick()
        assertEquals(true, wifiOnlyToggled)

        composeRule.onNodeWithTag("settings_list").performScrollToNode(hasTestTag("btn_keep_local_cf-1"))
        composeRule.onNodeWithTag("btn_keep_local_cf-1").performClick()
        assertEquals("cf-1" to true, resolvedPair)

        composeRule.onNodeWithTag("settings_list").performScrollToNode(hasTestTag("backup_settings_card"))
        composeRule.onNodeWithTag("btn_create_local_backup").performClick()
        assertTrue(localBackupTriggered)
    }
}
