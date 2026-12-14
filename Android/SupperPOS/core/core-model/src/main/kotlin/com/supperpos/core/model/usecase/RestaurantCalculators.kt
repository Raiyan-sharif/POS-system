package com.supperpos.core.model.usecase

import com.supperpos.core.common.Money
import com.supperpos.core.model.RestaurantOrderItem
import java.math.BigDecimal
import java.math.RoundingMode
import kotlin.math.roundToLong

data class RestaurantBillSummary(
    val itemsSubtotal: Money,
    val modifiersTotal: Money,
    val serviceCharge: Money,
    val grandTotal: Money
)

object RestaurantCalculators {

    fun calculateBill(items: List<RestaurantOrderItem>, serviceChargeRateBps: Int): RestaurantBillSummary {
        var baseMinor = 0L
        var modMinor = 0L
        items.forEach { item ->
            baseMinor += (item.unitPrice.minorUnits.toDouble() * item.quantity).roundToLong()
            modMinor += (item.modifiersDeltaPerUnit.minorUnits.toDouble() * item.quantity).roundToLong()
        }
        val netMinor = (baseMinor + modMinor).coerceAtLeast(0L)
        val serviceMinor = if (serviceChargeRateBps > 0 && netMinor > 0L) {
            BigDecimal(netMinor)
                .multiply(BigDecimal(serviceChargeRateBps))
                .divide(BigDecimal(10_000), 0, RoundingMode.HALF_UP)
                .toLong()
        } else {
            0L
        }
        return RestaurantBillSummary(
            itemsSubtotal = Money(baseMinor),
            modifiersTotal = Money(modMinor),
            serviceCharge = Money(serviceMinor),
            grandTotal = Money(netMinor + serviceMinor)
        )
    }

    fun splitEvenly(grandTotal: Money, ways: Int): List<Money> {
        val count = ways.coerceAtLeast(1)
        val base = grandTotal.minorUnits / count
        val remainder = (grandTotal.minorUnits % count).toInt()
        return List(count) { idx ->
            Money(base + if (idx < remainder) 1L else 0L)
        }
    }

    fun extractPendingKotItems(items: List<RestaurantOrderItem>): List<RestaurantOrderItem> =
        items.filter { it.pendingKotQty > 0.0001 }
}
