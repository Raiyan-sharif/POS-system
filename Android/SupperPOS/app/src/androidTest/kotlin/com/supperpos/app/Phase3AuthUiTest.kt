package com.supperpos.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.supperpos.core.common.PinHasher
import com.supperpos.core.designsystem.theme.SupperPosTheme
import com.supperpos.core.model.Role
import com.supperpos.core.model.RolePresets
import com.supperpos.core.model.StaffUser
import com.supperpos.core.model.UserRole
import com.supperpos.core.ui.component.ManagerOverrideDialog
import com.supperpos.feature.auth.PinLockContent
import com.supperpos.feature.auth.PinLockUiState
import com.supperpos.feature.onboarding.OnboardingUiState
import com.supperpos.feature.onboarding.OnboardingWizardContent
import com.supperpos.feature.staff.StaffScreenContent
import com.supperpos.feature.staff.StaffUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class Phase3AuthUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun pinLockPadCollectsPinAndTriggersUnlock() {
        val hash = PinHasher.hashPin("5678")
        val cashier = StaffUser(
            id = "u-cashier",
            businessId = "b1",
            branchId = "br1",
            name = "Karim",
            roleId = "r-cashier",
            roleType = UserRole.CASHIER,
            pinHash = hash.hash,
            pinSalt = hash.salt,
            createdAt = 1L,
            updatedAt = 1L
        )
        var currentPin = ""
        var unlockedCalled = false

        composeRule.setContent {
            val state = androidx.compose.runtime.remember {
                androidx.compose.runtime.mutableStateOf(
                    PinLockUiState(
                        businessName = "Dhaka Mart",
                        branchName = "DHK1",
                        staffList = listOf(cashier),
                        selectedUserId = cashier.id
                    )
                )
            }
            SupperPosTheme {
                PinLockContent(
                    state = state.value,
                    onSelectStaff = {},
                    onDigit = { d ->
                        currentPin += d
                        state.value = state.value.copy(enteredPin = currentPin)
                    },
                    onBackspace = {
                        currentPin = currentPin.dropLast(1)
                        state.value = state.value.copy(enteredPin = currentPin)
                    },
                    onClear = {
                        currentPin = ""
                        state.value = state.value.copy(enteredPin = "")
                    },
                    onUnlock = { unlockedCalled = true }
                )
            }
        }

        composeRule.onNodeWithText("Dhaka Mart").assertIsDisplayed()
        composeRule.onNodeWithText("Karim (CASHIER)").assertIsDisplayed()
        composeRule.onNodeWithText("5").performClick()
        composeRule.onNodeWithText("6").performClick()
        composeRule.onNodeWithText("7").performClick()
        composeRule.onNodeWithText("8").performClick()
        composeRule.onNodeWithText("Unlock POS").performClick()

        assertEquals("5678", currentPin)
        assertTrue(unlockedCalled)
    }

    @Test
    fun onboardingWizardDisplaysStepsAndFinishAction() {
        var finished = false
        composeRule.setContent {
            SupperPosTheme {
                OnboardingWizardContent(
                    state = OnboardingUiState(step = 2, ownerPin = "1234", confirmPin = "1234"),
                    onUpdateBusiness = { _, _, _, _, _, _, _ -> },
                    onOtpCodeChange = {},
                    onSendOtp = {},
                    onVerifyOtp = {},
                    onUpdateProfile = { _, _, _, _, _, _, _ -> },
                    onUpdateSecurity = { _, _, _ -> },
                    onNext = {},
                    onBack = {},
                    onSubmit = { finished = true }
                )
            }
        }

        composeRule.onNodeWithText("Step 3 of 3").assertIsDisplayed()
        composeRule.onNodeWithText("Finish Setup").performClick()
        assertTrue(finished)
    }

    @Test
    fun staffScreenAndManagerOverrideDialogWork() {
        val ownerRole = Role(
            id = "r1",
            businessId = "b1",
            name = "Owner",
            baseRole = UserRole.OWNER,
            permissions = RolePresets.permissionsFor(UserRole.OWNER),
            createdAt = 1L,
            updatedAt = 1L
        )
        val owner = StaffUser(
            id = "u1",
            businessId = "b1",
            branchId = "br1",
            name = "Rahim",
            roleId = "r1",
            roleType = UserRole.OWNER,
            pinHash = "h",
            pinSalt = "s",
            createdAt = 1L,
            updatedAt = 1L
        )
        var verifiedPin = ""
        composeRule.setContent {
            SupperPosTheme {
                StaffScreenContent(
                    state = StaffUiState(
                        currentUser = owner,
                        currentRole = ownerRole,
                        staffList = listOf(owner),
                        roles = listOf(ownerRole)
                    ),
                    onAddStaff = {},
                    onEditStaff = {},
                    onAddRole = {},
                    onLockNow = {}
                )
                ManagerOverrideDialog(
                    actionTitle = "50% Discount",
                    reason = "Exceeds cashier limit",
                    errorMessage = null,
                    onVerifyPin = { verifiedPin = it },
                    onDismiss = {}
                )
            }
        }

        composeRule.onNodeWithText("Manager Approval Required").assertIsDisplayed()
        composeRule.onNodeWithText("Manager / Owner PIN (4–6 digits)").performTextInput("9988")
        composeRule.onNodeWithText("Approve").performClick()
        assertEquals("9988", verifiedPin)
    }
}
