package com.supperpos.core.model.usecase

import com.supperpos.core.common.Money
import com.supperpos.core.model.CostingMethod
import java.math.BigDecimal
import java.math.RoundingMode

object WeightedAverageCostUseCase {

    /**
     * Computes updated unit cost (in minor units / paisa) using exact BigDecimal arithmetic.
     * Supports [CostingMethod.WEIGHTED_AVERAGE] and [CostingMethod.LAST_COST].
     */
    fun calculateNewUnitCost(
        existingStock: Double,
        existingUnitCost: Money,
        incomingQuantity: Double,
        incomingUnitCost: Money,
        method: CostingMethod = CostingMethod.WEIGHTED_AVERAGE
    ): Money = when {
        incomingQuantity <= 0.0 -> existingUnitCost
        method == CostingMethod.LAST_COST || existingStock <= 0.0 -> incomingUnitCost
        else -> {
            val existingQtyBd = BigDecimal.valueOf(existingStock)
            val incomingQtyBd = BigDecimal.valueOf(incomingQuantity)
            val totalQty = existingQtyBd.add(incomingQtyBd)
            if (totalQty <= BigDecimal.ZERO) {
                incomingUnitCost
            } else {
                val existingValue = existingQtyBd.multiply(BigDecimal.valueOf(existingUnitCost.minorUnits))
                val incomingValue = incomingQtyBd.multiply(BigDecimal.valueOf(incomingUnitCost.minorUnits))
                val averageMinor = existingValue.add(incomingValue)
                    .divide(totalQty, 0, RoundingMode.HALF_UP)
                    .longValueExact()
                Money(averageMinor)
            }
        }
    }
}
