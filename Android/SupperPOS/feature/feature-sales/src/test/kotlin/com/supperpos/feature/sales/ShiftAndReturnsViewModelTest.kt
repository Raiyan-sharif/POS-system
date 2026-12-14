package com.supperpos.feature.sales

import app.cash.turbine.test
import com.supperpos.core.common.Money
import com.supperpos.core.data.repository.BusinessRepository
import com.supperpos.core.data.repository.CatalogRepository
import com.supperpos.core.data.repository.CustomerRepository
import com.supperpos.core.data.repository.SalesRepository
import com.supperpos.core.data.repository.ShiftRepository
import com.supperpos.core.data.repository.StaffRepository
import com.supperpos.core.datastore.AppPreferences
import com.supperpos.core.datastore.AppPreferencesDataSource
import com.supperpos.core.model.Sale
import com.supperpos.core.model.SaleDetails
import com.supperpos.core.model.Shift
import com.supperpos.core.testing.MainDispatcherRule
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class ShiftAndReturnsViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val businessRepository = mockk<BusinessRepository>(relaxed = true)
    private val catalogRepository = mockk<CatalogRepository>(relaxed = true)
    private val customerRepository = mockk<CustomerRepository>(relaxed = true)
    private val shiftRepository = mockk<ShiftRepository>(relaxed = true)
    private val salesRepository = mockk<SalesRepository>(relaxed = true)
    private val staffRepository = mockk<StaffRepository>(relaxed = true)
    private val preferencesDataSource = mockk<AppPreferencesDataSource>(relaxed = true)
    private val coordinator = mockk<SalesActionCoordinator>(relaxed = true)
    private val timeProvider = mockk<com.supperpos.core.common.TimeProvider>(relaxed = true)

    private val prefsFlow = MutableStateFlow(
        AppPreferences(businessId = "b1", branchId = "br1", deviceId = "d1", deviceCode = "D01")
    )

    @Test
    fun `open shift and shift dialog controls`() = runTest {
        every { preferencesDataSource.preferences } returns prefsFlow
        every { catalogRepository.observeProducts("br1") } returns MutableStateFlow(emptyList())
        every { catalogRepository.observeCategories("br1") } returns MutableStateFlow(emptyList())

        val now = System.currentTimeMillis()
        val activeShift = Shift(
            "s1", "b1", "br1", "u1", Money(100_000L), Money.ZERO, null, now, null, false, "", now, now
        )
        every { shiftRepository.observeActiveShift("br1") } returns MutableStateFlow(activeShift)

        val viewModel = SalesViewModel(
            businessRepository = businessRepository,
            catalogRepository = catalogRepository,
            customerRepository = customerRepository,
            shiftRepository = shiftRepository,
            salesRepository = salesRepository,
            staffRepository = staffRepository,
            appPreferencesDataSource = preferencesDataSource,
            coordinator = coordinator,
            timeProvider = timeProvider
        )

        viewModel.uiState.test {
            val initial = awaitItem()
            assertFalse(initial.showOpenShiftDialog)

            every { coordinator.reduceSimpleUiEvent(any(), any()) } answers {
                val state = firstArg<SalesUiState>()
                when (secondArg<SalesUiEvent>()) {
                    is SalesUiEvent.SetOpenShiftVisible -> state.copy(showOpenShiftDialog = true)
                    else -> null
                }
            }

            viewModel.onEvent(SalesUiEvent.SetOpenShiftVisible(true))
            val opened = awaitItem()
            assertTrue(opened.showOpenShiftDialog)

            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `returns dialog controls and sale lookup`() = runTest {
        every { preferencesDataSource.preferences } returns prefsFlow
        every { catalogRepository.observeProducts("br1") } returns MutableStateFlow(emptyList())
        every { catalogRepository.observeCategories("br1") } returns MutableStateFlow(emptyList())

        val now = System.currentTimeMillis()
        val dummySale = Sale(
            "s1", "b1", "br1", "INV-101", "sh1", null, Money(1000L), Money.ZERO, Money.ZERO, Money.ZERO,
            Money.ZERO, Money.ZERO, Money(1000L), Money(1000L), Money.ZERO, Money.ZERO, false, null, "", now, now
        )
        val dummyDetails = SaleDetails(sale = dummySale, items = emptyList(), payments = emptyList())

        coEvery { salesRepository.findSaleByInvoice("br1", "INV-101") } returns dummyDetails

        val viewModel = SalesViewModel(
            businessRepository = businessRepository,
            catalogRepository = catalogRepository,
            customerRepository = customerRepository,
            shiftRepository = shiftRepository,
            salesRepository = salesRepository,
            staffRepository = staffRepository,
            appPreferencesDataSource = preferencesDataSource,
            coordinator = coordinator,
            timeProvider = timeProvider
        )

        every { coordinator.reduceSimpleUiEvent(any(), any()) } answers {
            val state = firstArg<SalesUiState>()
            when (val event = secondArg<SalesUiEvent>()) {
                is SalesUiEvent.SetReturnDialogVisible -> state.copy(showReturnDialog = event.visible)
                else -> null
            }
        }

        viewModel.uiState.test {
            val initial = awaitItem()
            assertFalse(initial.showReturnDialog)

            viewModel.onEvent(SalesUiEvent.SetReturnDialogVisible(true))
            val visibleState = awaitItem()
            assertTrue(visibleState.showReturnDialog)

            cancelAndIgnoreRemainingEvents()
        }
    }
}
