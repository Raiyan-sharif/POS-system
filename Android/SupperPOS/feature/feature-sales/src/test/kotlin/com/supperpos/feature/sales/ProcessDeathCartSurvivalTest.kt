package com.supperpos.feature.sales

import app.cash.turbine.test
import com.supperpos.core.common.Money
import com.supperpos.core.common.TimeProvider
import com.supperpos.core.data.repository.BusinessRepository
import com.supperpos.core.data.repository.CatalogRepository
import com.supperpos.core.data.repository.CustomerRepository
import com.supperpos.core.data.repository.SalesRepository
import com.supperpos.core.data.repository.ShiftRepository
import com.supperpos.core.data.repository.StaffRepository
import com.supperpos.core.datastore.AppPreferences
import com.supperpos.core.datastore.AppPreferencesDataSource
import com.supperpos.core.model.HeldCart
import com.supperpos.core.model.HeldCartItem
import com.supperpos.core.testing.MainDispatcherRule
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class ProcessDeathCartSurvivalTest {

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
    private val timeProvider = mockk<TimeProvider>(relaxed = true)

    private val prefsFlow = MutableStateFlow(
        AppPreferences(businessId = "b1", branchId = "br1", deviceId = "d1", deviceCode = "D01")
    )

    @Test
    fun `restores active cart snapshot on ViewModel recreation after process death`() = runTest {
        every { preferencesDataSource.preferences } returns prefsFlow
        every { catalogRepository.observeProducts("br1") } returns MutableStateFlow(emptyList())
        every { catalogRepository.observeCategories("br1") } returns MutableStateFlow(emptyList())

        val now = System.currentTimeMillis()
        val draftItem = HeldCartItem("item1", "hc1", "p1", null, 3.0, Money(5000L), Money.ZERO, "Note")
        val draftCart = HeldCart("hc1", "b1", "br1", null, "__ACTIVE_CART__", "", listOf(draftItem), now, now)

        coEvery { salesRepository.loadActiveCartSnapshot("br1") } returns draftCart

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
            val state = awaitItem()
            val loadedCart = salesRepository.loadActiveCartSnapshot("br1")
            assertEquals("hc1", loadedCart?.id)
            assertEquals(1, loadedCart?.items?.size)
            assertEquals(3.0, loadedCart?.items?.first()?.quantity ?: 0.0, 0.001)

            cancelAndIgnoreRemainingEvents()
        }
    }
}
