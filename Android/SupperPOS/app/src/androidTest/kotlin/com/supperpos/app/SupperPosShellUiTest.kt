package com.supperpos.app

import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.supperpos.app.ui.SupperPosAppShell
import com.supperpos.core.designsystem.theme.SupperPosTheme
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import org.junit.Before
import org.junit.Rule
import org.junit.Test

@HiltAndroidTest
class SupperPosShellUiTest {

    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val composeRule = createAndroidComposeRule<HiltTestActivity>()

    @Before
    fun setUp() {
        hiltRule.inject()
    }

    @Test
    fun compactShellDisplaysPrimaryNavigationAndNavigates() {
        composeRule.setContent {
            SupperPosTheme {
                SupperPosAppShell(widthSizeClass = WindowWidthSizeClass.Compact)
            }
        }

        composeRule.onNodeWithText("SupperPOS").assertIsDisplayed()
        composeRule.onNodeWithText("POS Checkout").assertIsDisplayed()

        composeRule.onNodeWithText("Products").performClick()
        composeRule.onNodeWithText("Products & Categories").assertIsDisplayed()

        composeRule.onNodeWithText("Reports").performClick()
        composeRule.onNodeWithText("Reports & Analytics").assertIsDisplayed()

        composeRule.onNodeWithText("More").performClick()
        composeRule.onNodeWithText("More Modules").assertIsDisplayed()
    }

    @Test
    fun expandedShellDisplaysNavigationRailAndNavigatesToDashboard() {
        composeRule.setContent {
            SupperPosTheme {
                SupperPosAppShell(widthSizeClass = WindowWidthSizeClass.Expanded)
            }
        }

        composeRule.onNodeWithText("Dashboard").performClick()
        composeRule.onNodeWithText("Daily sales summary, profit, cash drawer, and stock alerts").assertIsDisplayed()
    }
}
