package com.supperpos.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.supperpos.core.common.Money
import com.supperpos.core.designsystem.theme.SupperPosTheme
import com.supperpos.core.model.DiningOrderType
import com.supperpos.core.model.MenuModifier
import com.supperpos.core.model.Product
import com.supperpos.core.model.RestaurantOrder
import com.supperpos.core.model.RestaurantOrderItem
import com.supperpos.core.model.RestaurantTable
import com.supperpos.core.model.RestaurantTableStatus
import com.supperpos.core.printing.EscPosEncoder
import com.supperpos.core.printing.ReceiptRenderer
import com.supperpos.feature.restaurant.RestaurantAction
import com.supperpos.feature.restaurant.RestaurantCallbacks
import com.supperpos.feature.restaurant.RestaurantScreenContent
import com.supperpos.feature.restaurant.RestaurantUiState
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

@HiltAndroidTest
class Phase10RestaurantUiTest {

    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val composeRule = createAndroidComposeRule<HiltTestActivity>()

    @Before
    fun setUp() {
        hiltRule.inject()
    }

    @Test
    fun restaurantScreenTogglesModifierAddsDishAndTriggersKotAndSettle() {
        val actions = mutableListOf<RestaurantAction>()
        val t1 = RestaurantTable("t1", "b1", "br1", "T1", 4, RestaurantTableStatus.OCCUPIED, "ord-1")
        val t2 = RestaurantTable("t2", "b1", "br1", "T2", 2, RestaurantTableStatus.AVAILABLE)
        val mod = MenuModifier("m1", "b1", "br1", "Extra Cheese", Money.fromMajor(30))
        val burger = Product(
            id = "p1",
            businessId = "b1",
            branchId = "br1",
            nameEn = "Chicken Burger",
            sku = "CB-1",
            costPrice = Money.fromMajor(120),
            sellingPrice = Money.fromMajor(220),
            wholesalePrice = Money.fromMajor(200),
            mrp = Money.fromMajor(220),
            createdAt = 1L,
            updatedAt = 1L
        )
        val openOrder = RestaurantOrder(
            id = "ord-1",
            businessId = "b1",
            branchId = "br1",
            tableId = "t1",
            tableLabel = "T1",
            orderType = DiningOrderType.DINE_IN,
            serviceChargeRateBps = 500,
            items = listOf(
                RestaurantOrderItem(
                    id = "oi-1",
                    orderId = "ord-1",
                    productId = "p1",
                    productName = "Chicken Burger",
                    quantity = 1.0,
                    unitPrice = Money.fromMajor(220),
                    modifiersSummary = "Extra Cheese",
                    modifiersDeltaPerUnit = Money.fromMajor(30)
                )
            )
        )

        composeRule.setContent {
            SupperPosTheme {
                RestaurantScreenContent(
                    state = RestaurantUiState(
                        isLoading = false,
                        tables = listOf(t1, t2),
                        modifiers = listOf(mod),
                        openOrders = listOf(openOrder),
                        menuProducts = listOf(burger),
                        selectedOrderId = "ord-1"
                    ),
                    callbacks = RestaurantCallbacks(onAction = { actions += it })
                )
            }
        }

        composeRule.onNodeWithTag("restaurant_tables_card").assertIsDisplayed()
        composeRule.onNodeWithText("T1 (DINE_IN)").assertIsDisplayed()

        composeRule.onNodeWithTag("chip_modifier_Extra Cheese").performClick()
        assertTrue(actions.any { it is RestaurantAction.ToggleModifier })

        composeRule.onNodeWithTag("btn_add_dish_Chicken Burger").performClick()
        assertTrue(actions.any { it is RestaurantAction.AddDishToOrder })

        composeRule.onNodeWithTag("btn_send_kot").performClick()
        assertTrue(actions.contains(RestaurantAction.SendKot))

        composeRule.onNodeWithTag("btn_settle_order").performClick()
        assertTrue(actions.contains(RestaurantAction.SettleSelectedOrder))
    }

    @Test
    fun kotRendererProducesValidEscPosBytes() {
        val doc = ReceiptRenderer.renderKitchenOrderTicket(
            shopName = "Bismillah Cafe",
            branchName = "Dhanmondi",
            tableLabel = "T1",
            orderTypeLabel = "DINE_IN",
            guestCount = 3,
            ticketNumber = "KOT-001",
            items = listOf("2x Chicken Burger" to "Extra Cheese"),
            timestampMillis = 1_765_699_200_000L,
            paperWidthMm = 80
        )
        val encoded = EscPosEncoder.encode(doc).decodeToString()
        assertTrue(encoded.contains("KITCHEN ORDER TICKET"))
        assertTrue(encoded.contains("Chicken Burger"))
        assertTrue(encoded.contains("Extra Cheese"))
    }
}
