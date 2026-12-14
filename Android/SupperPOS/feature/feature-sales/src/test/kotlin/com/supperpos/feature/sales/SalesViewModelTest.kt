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
import com.supperpos.core.model.Product
import com.supperpos.core.testing.MainDispatcherRule
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class SalesViewModelTest {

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
    fun `cart line management adds product updates search and clears cart`() = runTest {
        every { preferencesDataSource.preferences } returns prefsFlow
        every { catalogRepository.observeProducts("br1") } returns MutableStateFlow(emptyList())
        every { catalogRepository.observeCategories("br1") } returns MutableStateFlow(emptyList())

        every { coordinator.reduceSimpleUiEvent(any(), any()) } answers {
            val state = firstArg<SalesUiState>()
            val event = secondArg<SalesUiEvent>()
            when (event) {
                is SalesUiEvent.SearchQueryChanged -> state.copy(searchQuery = event.query)
                is SalesUiEvent.TapProduct -> {
                    val lines = SalesCartLogic.addOrIncrementProduct(state.cartLines, event.product, emptyList())
                    state.copy(cartLines = lines)
                }
                is SalesUiEvent.ClearCart -> state.copy(cartLines = emptyList(), resumedHeldCartId = null)
                else -> null
            }
        }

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

        val product = Product(
            id = "p1",
            businessId = "b1",
            branchId = "br1",
            nameEn = "Miniket Rice",
            sku = "RICE-1",
            costPrice = Money(5_000L),
            sellingPrice = Money(8_000L),
            createdAt = 1L,
            updatedAt = 1L
        )

        viewModel.uiState.test {
            val initial = awaitItem()
            assertEquals("", initial.searchQuery)

            viewModel.onEvent(SalesUiEvent.SearchQueryChanged("Rice"))
            val searched = awaitItem()
            assertEquals("Rice", searched.searchQuery)

            viewModel.onEvent(SalesUiEvent.TapProduct(product))
            val withProduct = awaitItem()
            assertEquals(1, withProduct.cartLines.size)
            assertEquals("Miniket Rice", withProduct.cartLines.first().name)

            viewModel.onEvent(SalesUiEvent.ClearCart)
            val cleared = awaitItem()
            assertEquals(0, cleared.cartLines.size)

            cancelAndIgnoreRemainingEvents()
        }
    }
}
