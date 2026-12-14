package com.supperpos.core.model.usecase

import com.supperpos.core.common.Money
import com.supperpos.core.model.SaleDetails
import java.math.BigDecimal
import java.math.RoundingMode

data class ReturnLineRequest(val saleItemId: String, val quantity: Double, val restock: Boolean = true)

data class ComputedReturnLine(
    val saleItemId: String,
    val productId: String,
    val variantId: String?,
    val quantity: Double,
    val unitCost: Money,
    val refundAmount: Money,
    val restock: Boolean
)

sealed interface ReturnValidationResult {
    data class Valid(val lines: List<ComputedReturnLine>, val totalRefund: Money) : ReturnValidationResult
    data class Invalid(val reason: String) : ReturnValidationResult
}

/**
 * Pure Kotlin validation for partial or full sale returns: ensures returned quantities never exceed
 * sold quantity minus previously returned quantities, and prorates net line totals accurately.
 */
object ReturnEligibilityCalculator {

    private const val QTY_EPSILON = 0.0001

    fun validateAndCalculate(saleDetails: SaleDetails, requests: List<ReturnLineRequest>): ReturnValidationResult {
        val headerError = validateHeader(saleDetails, requests)
        if (headerError != null) return ReturnValidationResult.Invalid(headerError)

        val itemById = saleDetails.items.associateBy { it.id }
        val outcomes = requests.map { req ->
            computeLineOutcome(req, itemById[req.saleItemId], saleDetails.returnedQtyBySaleItemId)
        }
        val firstError = outcomes.firstNotNullOfOrNull { it.second }
        return if (firstError != null) {
            ReturnValidationResult.Invalid(firstError)
        } else {
            val lines = outcomes.mapNotNull { it.first }
            ReturnValidationResult.Valid(
                lines = lines,
                totalRefund = Money(lines.sumOf { it.refundAmount.minorUnits })
            )
        }
    }

    private fun computeLineOutcome(
        req: ReturnLineRequest,
        item: com.supperpos.core.model.SaleItem?,
        returnedMap: Map<String, Double>
    ): Pair<ComputedReturnLine?, String?> {
        if (item == null) return null to "Sale item not found: ${req.saleItemId}"
        val remaining = item.quantity - (returnedMap[item.id] ?: 0.0)
        val validationError = when {
            req.quantity <= 0.0 -> "Return quantity must be positive for ${item.productName}"
            req.quantity > remaining + QTY_EPSILON ->
                "Cannot return ${req.quantity} of ${item.productName}; only $remaining remaining"
            else -> null
        }
        return if (validationError != null) {
            null to validationError
        } else {
            val ratio = BigDecimal.valueOf(req.quantity)
                .divide(BigDecimal.valueOf(item.quantity), 6, RoundingMode.HALF_UP)
            val refundMinor = BigDecimal.valueOf(item.lineTotal.minorUnits)
                .multiply(ratio)
                .setScale(0, RoundingMode.HALF_UP)
                .longValueExact()
                .coerceAtMost(item.lineTotal.minorUnits)
            val line = ComputedReturnLine(
                saleItemId = item.id,
                productId = item.productId,
                variantId = item.variantId,
                quantity = req.quantity,
                unitCost = item.costPrice,
                refundAmount = Money(refundMinor),
                restock = req.restock
            )
            line to null
        }
    }

    private fun validateHeader(saleDetails: SaleDetails, requests: List<ReturnLineRequest>): String? = when {
        saleDetails.sale.isVoided -> "Cannot process return on a voided sale"
        requests.isEmpty() -> "Select at least one item to return"
        requests.groupBy { it.saleItemId }.any { it.value.size > 1 } -> "Duplicate item in return request"
        else -> null
    }
}
