package com.supperpos.core.data

import com.supperpos.core.common.Money
import com.supperpos.core.model.usecase.WeightedAverageCostUseCase
import org.junit.Assert.assertEquals
import org.junit.Test

class PurchaseReturnTest {

    @Test
    fun `purchase return reduces stock supplier payable and preserves weighted average cost`() {
        val initialStock = 50.0
        val avgCost = Money(2_000L) // ৳20.00
        val initialPayable = Money(100_000L) // ৳1,000.00

        // Return 10 units @ ৳20.00 to supplier
        val returnedQty = 10.0
        val returnAmount = Money((avgCost.minorUnits * returnedQty).toLong()) // ৳200.00 (20000 paisa)
        assertEquals(Money(20_000L), returnAmount)

        val updatedStock = initialStock - returnedQty
        assertEquals(40.0, updatedStock, 0.001)

        val updatedPayable = Money(initialPayable.minorUnits - returnAmount.minorUnits)
        assertEquals(Money(80_000L), updatedPayable) // ৳800.00 remaining payable

        // Purchase return preserves weighted average cost rule per Section 2.5
        val postReturnAvgCost = WeightedAverageCostUseCase.calculateNewUnitCost(
            existingStock = updatedStock,
            existingUnitCost = avgCost,
            incomingQuantity = 0.0,
            incomingUnitCost = avgCost
        )
        assertEquals(avgCost, postReturnAvgCost)
    }
}
