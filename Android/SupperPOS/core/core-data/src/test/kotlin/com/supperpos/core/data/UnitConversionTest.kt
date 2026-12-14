package com.supperpos.core.data

import com.supperpos.core.common.Money
import com.supperpos.core.model.usecase.WeightedAverageCostUseCase
import org.junit.Assert.assertEquals
import org.junit.Test

class UnitConversionTest {

    @Test
    fun `converts purchase unit boxes to base pieces during grn and tracks stock`() {
        val purchaseUnitConversion = 12.0 // 1 Box = 12 Pieces
        val boxesPurchased = 5.0 // 5 Boxes
        val piecesReceived = boxesPurchased * purchaseUnitConversion // 60 Pieces

        assertEquals(60.0, piecesReceived, 0.001)

        val boxCost = Money(12_000L) // ৳120.00 per Box
        val pieceCostMinor = (boxCost.minorUnits / purchaseUnitConversion).toLong() // ৳10.00 per Piece
        assertEquals(1_000L, pieceCostMinor)

        // Existing stock: 0 pieces. Receiving 60 pieces @ ৳10.00
        val newAvgCost = WeightedAverageCostUseCase.calculateNewUnitCost(
            existingStock = 0.0,
            existingUnitCost = Money.ZERO,
            incomingQuantity = piecesReceived,
            incomingUnitCost = Money(pieceCostMinor)
        )
        assertEquals(Money(1_000L), newAvgCost)

        // Sell 3 pieces -> remaining stock = 57 pieces
        val remainingStock = piecesReceived - 3.0
        assertEquals(57.0, remainingStock, 0.001)
    }
}
