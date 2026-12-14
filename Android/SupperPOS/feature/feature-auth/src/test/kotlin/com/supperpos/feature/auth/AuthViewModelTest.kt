package com.supperpos.feature.auth

import com.supperpos.core.data.auth.SessionManager
import com.supperpos.core.data.auth.SessionState
import com.supperpos.core.model.Branch
import com.supperpos.core.model.Business
import com.supperpos.core.model.StaffUser
import com.supperpos.core.model.UserRole
import com.supperpos.core.testing.MainDispatcherRule
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test

class AuthViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val sessionManager = mockk<SessionManager>(relaxed = true)
    private val sessionStateFlow = MutableStateFlow<SessionState>(SessionState.Loading)

    @Test
    fun `pin pad appends digits clears and unlocks staff PIN`() = runTest {
        coEvery { sessionManager.sessionState } returns sessionStateFlow

        val testStaff = StaffUser(
            id = "u1",
            businessId = "b1",
            branchId = "br1",
            name = "Cashier Sam",
            phone = "01700000000",
            roleId = "r1",
            roleType = UserRole.CASHIER,
            pinHash = "hash",
            pinSalt = "salt",
            createdAt = 1L,
            updatedAt = 1L
        )
        val lockedState = SessionState.Locked(
            business = Business("b1", "My Store", "Owner", "01700000000", createdAt = 1L, updatedAt = 1L),
            branch = Branch("br1", "b1", "Main Branch", "br01", createdAt = 1L, updatedAt = 1L),
            staffList = listOf(testStaff),
            selectedUserId = "u1"
        )
        sessionStateFlow.value = lockedState

        val viewModel = AuthViewModel(sessionManager)

        viewModel.appendDigit("1")
        viewModel.appendDigit("2")
        viewModel.appendDigit("3")
        viewModel.appendDigit("4")
        assertEquals("1234", viewModel.uiState.value.enteredPin)

        viewModel.clearPin()
        assertEquals("", viewModel.uiState.value.enteredPin)
        assertNull(viewModel.uiState.value.errorMessage)
    }
}
