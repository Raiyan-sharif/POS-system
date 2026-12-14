package com.supperpos.core.model.usecase

import com.supperpos.core.model.Product
import com.supperpos.core.model.ProductBatch
import com.supperpos.core.model.StockMovement

data class BatchAllocation(val batch: ProductBatch, val quantityTaken: Double)

data class FefoAllocationResult(val allocations: List<BatchAllocation>, val remainingShortfall: Double)

object StockCalculator {

    fun calculateCurrentStock(movements: List<StockMovement>): Double = movements.sumOf { it.quantityDelta }

    fun calculateStockByProduct(movements: List<StockMovement>): Map<String, Double> =
        movements.groupBy { it.productId }.mapValues { (_, list) -> list.sumOf { it.quantityDelta } }

    fun selectBatchesFefo(batches: List<ProductBatch>, requestedQuantity: Double): FefoAllocationResult {
        if (requestedQuantity <= 0.0) {
            return FefoAllocationResult(allocations = emptyList(), remainingShortfall = 0.0)
        }
        val sorted = batches
            .filter { it.quantityRemaining > 0.0 }
            .sortedWith(
                compareBy<ProductBatch> { it.expiryDateMillis ?: Long.MAX_VALUE }
                    .thenBy { it.createdAt }
            )
        var remaining = requestedQuantity
        val allocations = mutableListOf<BatchAllocation>()
        for (batch in sorted) {
            if (remaining <= 0.0) break
            val take = minOf(batch.quantityRemaining, remaining)
            allocations += BatchAllocation(batch = batch, quantityTaken = take)
            remaining -= take
        }
        return FefoAllocationResult(
            allocations = allocations,
            remainingShortfall = remaining.coerceAtLeast(0.0)
        )
    }

    fun findLowStockProducts(products: List<Product>): List<Product> =
        products.filter { it.trackStock && it.currentStock > 0.0 && it.currentStock <= it.lowStockAlertLevel }

    fun findOutOfStockProducts(products: List<Product>): List<Product> =
        products.filter { it.trackStock && it.currentStock <= 0.0 }

    fun suggestReorderQuantity(product: Product): Double {
        val target = maxOf(product.lowStockAlertLevel * 2.0, 5.0)
        return (target - product.currentStock).coerceAtLeast(0.0)
    }
}
