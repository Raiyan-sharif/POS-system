package com.supperpos.core.model.usecase

import com.supperpos.core.common.Money
import com.supperpos.core.model.RestaurantOrderItem
import org.junit.Assert.assertEquals
import org.junit.Test

class RestaurantCalculatorsTest {

    @Test
    fun calculateBillComputesModifiersAndServiceCharge() {
        val items = listOf(
            RestaurantOrderItem(
                id = "i-1",
                orderId = "o-1",
                productId = "p-burger",
                productName = "Burger",
                quantity = 2.0,
                unitPrice = Money.fromMajor(200),
                modifiersSummary = "Extra Cheese",
                modifiersDeltaPerUnit = Money.fromMajor(30),
                sentToKitchenQty = 0.0
            ),
            RestaurantOrderItem(
                id = "i-2",
                orderId = "o-1",
                productId = "p-fries",
                productName = "Fries",
                quantity = 1.0,
                unitPrice = Money.fromMajor(100),
                sentToKitchenQty = 1.0
            )
        )

        val bill = RestaurantCalculators.calculateBill(items = items, serviceChargeRateBps = 500)
        // Base = 2*200 + 1*100 = 500; Modifiers = 2*30 = 60; Net = 560; 5% SC = 28; Grand = 588
        assertEquals(Money.fromMajor(500), bill.itemsSubtotal)
        assertEquals(Money.fromMajor(60), bill.modifiersTotal)
        assertEquals(Money.fromMajor(28), bill.serviceCharge)
        assertEquals(Money.fromMajor(588), bill.grandTotal)

        val pendingKot = RestaurantCalculators.extractPendingKotItems(items)
        assertEquals(1, pendingKot.size)
        assertEquals("i-1", pendingKot.first().id)
    }

    @Test
    fun splitEvenlyDistributesRemainderPaisaDeterministically() {
        val splits = RestaurantCalculators.splitEvenly(grandTotal = Money(1_000L), ways = 3)
        assertEquals(listOf(Money(334L), Money(333L), Money(333L)), splits)
        assertEquals(1_000L, splits.sumOf { it.minorUnits })
    }
}
