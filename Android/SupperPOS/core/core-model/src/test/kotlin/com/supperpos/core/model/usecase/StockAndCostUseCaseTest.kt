package com.supperpos.core.model.usecase

import com.supperpos.core.common.Money
import com.supperpos.core.model.CostingMethod
import com.supperpos.core.model.Product
import com.supperpos.core.model.ProductBatch
import com.supperpos.core.model.StockMovement
import com.supperpos.core.model.StockMovementType
import org.junit.Assert.assertEquals
import org.junit.Test

class StockAndCostUseCaseTest {

    @Test
    fun calculateCurrentStockAlwaysEqualsSumOfMovements() {
        val movements = listOf(
            StockMovement(
                "m1", "b1", "br1", "p1", null, null, StockMovementType.OPENING, 20.0,
                Money.fromMajor(
                    50
                ),
                "", "", 1L
            ),
            StockMovement(
                "m2", "b1", "br1", "p1", null, null, StockMovementType.PURCHASE, 15.0,
                Money.fromMajor(
                    55
                ),
                "", "", 2L
            ),
            StockMovement(
                "m3", "b1", "br1", "p1", null, null, StockMovementType.SALE, -7.5,
                Money.fromMajor(
                    55
                ),
                "", "", 3L
            ),
            StockMovement(
                "m4", "b1", "br1", "p1", null, null, StockMovementType.RETURN, 1.5,
                Money.fromMajor(
                    55
                ),
                "", "", 4L
            ),
            StockMovement(
                "m5", "b1", "br1", "p1", null, null, StockMovementType.DAMAGE, -2.0,
                Money.fromMajor(
                    55
                ),
                "", "", 5L
            ),
            StockMovement(
                "m6", "b1", "br1", "p1", null, null, StockMovementType.TRANSFER_OUT, -3.0,
                Money.fromMajor(
                    55
                ),
                "", "", 6L
            )
        )

        assertEquals(24.0, StockCalculator.calculateCurrentStock(movements), 0.0001)
    }

    @Test
    fun selectBatchesFefoAllocatesEarliestExpiryFirstAndLeavesShortfall() {
        val batches = listOf(
            ProductBatch("b-later", "biz", "br1", "p1", null, "B2", 2000L, 4.0, Money.fromMajor(100), 1L, 1L),
            ProductBatch("b-none", "biz", "br1", "p1", null, "B3", null, 5.0, Money.fromMajor(100), 2L, 2L),
            ProductBatch("b-soon", "biz", "br1", "p1", null, "B1", 1000L, 3.0, Money.fromMajor(100), 3L, 3L)
        )

        val result = StockCalculator.selectBatchesFefo(batches, requestedQuantity = 10.0)

        assertEquals(listOf("b-soon", "b-later", "b-none"), result.allocations.map { it.batch.id })
        assertEquals(listOf(3.0, 4.0, 3.0), result.allocations.map { it.quantityTaken })
        assertEquals(0.0, result.remainingShortfall, 0.0001)

        val shortResult = StockCalculator.selectBatchesFefo(batches, requestedQuantity = 15.0)
        assertEquals(3.0, shortResult.remainingShortfall, 0.0001)
    }

    @Test
    fun lowAndOutOfStockHelpersIdentifyReorderNeeds() {
        val products = listOf(
            Product(
                id = "p1",
                businessId = "b1",
                branchId = "br1",
                nameEn = "Rice",
                sku = "R1",
                costPrice = Money.fromMajor(50),
                sellingPrice = Money.fromMajor(70),
                lowStockAlertLevel = 10.0,
                currentStock = 4.0,
                createdAt = 1L,
                updatedAt = 1L
            ),
            Product(
                id = "p2",
                businessId = "b1",
                branchId = "br1",
                nameEn = "Oil",
                sku = "O1",
                costPrice = Money.fromMajor(100),
                sellingPrice = Money.fromMajor(120),
                lowStockAlertLevel = 5.0,
                currentStock = 0.0,
                createdAt = 1L,
                updatedAt = 1L
            ),
            Product(
                id = "p3",
                businessId = "b1",
                branchId = "br1",
                nameEn = "Sugar",
                sku = "S1",
                costPrice = Money.fromMajor(80),
                sellingPrice = Money.fromMajor(95),
                lowStockAlertLevel = 5.0,
                currentStock = 25.0,
                createdAt = 1L,
                updatedAt = 1L
            )
        )

        assertEquals(listOf("p1"), StockCalculator.findLowStockProducts(products).map { it.id })
        assertEquals(listOf("p2"), StockCalculator.findOutOfStockProducts(products).map { it.id })
        assertEquals(16.0, StockCalculator.suggestReorderQuantity(products[0]), 0.0001)
    }

    @Test
    fun weightedAverageCostAndLastCostComputeExactPaisa() {
        // 10 units @ 100.00 + 10 units @ 120.00 = 110.00
        val avg = WeightedAverageCostUseCase.calculateNewUnitCost(
            existingStock = 10.0,
            existingUnitCost = Money.fromMajor(100),
            incomingQuantity = 10.0,
            incomingUnitCost = Money.fromMajor(120),
            method = CostingMethod.WEIGHTED_AVERAGE
        )
        assertEquals(Money.fromMajor(110), avg)

        // Zero/negative existing stock adopts incoming unit cost cleanly
        val reset = WeightedAverageCostUseCase.calculateNewUnitCost(
            existingStock = -2.0,
            existingUnitCost = Money.fromMajor(80),
            incomingQuantity = 5.0,
            incomingUnitCost = Money.fromMajor(150),
            method = CostingMethod.WEIGHTED_AVERAGE
        )
        assertEquals(Money.fromMajor(150), reset)

        // LAST_COST uses incoming unit cost even with positive stock
        val last = WeightedAverageCostUseCase.calculateNewUnitCost(
            existingStock = 10.0,
            existingUnitCost = Money.fromMajor(100),
            incomingQuantity = 10.0,
            incomingUnitCost = Money.fromMajor(135),
            method = CostingMethod.LAST_COST
        )
        assertEquals(Money.fromMajor(135), last)
    }
}
