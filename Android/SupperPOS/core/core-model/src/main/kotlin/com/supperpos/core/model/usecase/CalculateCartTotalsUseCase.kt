package com.supperpos.core.model.usecase

import com.supperpos.core.common.Money
import com.supperpos.core.model.DiscountType
import com.supperpos.core.model.RoundingModeOption
import com.supperpos.core.model.TaxMode
import java.math.BigDecimal
import java.math.RoundingMode

data class CartLineInput(
    val key: String,
    val unitPrice: Money,
    val quantity: BigDecimal,
    val discountType: DiscountType = DiscountType.FIXED_AMOUNT,
    val discountValue: Long = 0L,
    val taxRateBasisPoints: Int = 0
)

data class CartDiscountInput(val type: DiscountType = DiscountType.FIXED_AMOUNT, val value: Long = 0L)

data class CartCalculationRequest(
    val items: List<CartLineInput>,
    val cartDiscount: CartDiscountInput = CartDiscountInput(),
    val couponDiscount: CartDiscountInput = CartDiscountInput(),
    val taxMode: TaxMode = TaxMode.EXCLUSIVE,
    val serviceChargeRateBasisPoints: Int = 0,
    val serviceChargeFixed: Money = Money.ZERO,
    val roundingMode: RoundingModeOption = RoundingModeOption.NONE
)

data class CalculatedCartLine(
    val key: String,
    val lineSubtotal: Money,
    val discount: Money,
    val taxableBase: Money,
    val tax: Money,
    val lineTotal: Money
)

data class CartTotalsResult(
    val lines: List<CalculatedCartLine>,
    val subtotal: Money,
    val itemDiscountTotal: Money,
    val cartDiscountTotal: Money,
    val taxTotal: Money,
    val serviceCharge: Money,
    val roundingDelta: Money,
    val grandTotal: Money
)

/**
 * Pure Kotlin POS cart calculator using integer minor units ([Money]) and [BigDecimal].
 * Guarantees deterministic totals across offline devices and handles inclusive/exclusive tax,
 * decimal quantities, item & cart discounts, service charges, and rounding.
 */
object CalculateCartTotalsUseCase {

    private const val BASIS_POINTS_DIVISOR = 10_000L
    private const val HALF_TAKA_MINOR = 50L
    private const val ONE_TAKA_MINOR = 100L

    fun calculate(request: CartCalculationRequest): CartTotalsResult {
        if (request.items.isEmpty()) {
            return CartTotalsResult(
                lines = emptyList(),
                subtotal = Money.ZERO,
                itemDiscountTotal = Money.ZERO,
                cartDiscountTotal = Money.ZERO,
                taxTotal = Money.ZERO,
                serviceCharge = Money.ZERO,
                roundingDelta = Money.ZERO,
                grandTotal = Money.ZERO
            )
        }

        val prelimLines = request.items.map { calculatePrelimLine(it, request.taxMode) }
        val subtotalMinor = prelimLines.sumOf { it.lineSubtotal.minorUnits }
        val itemDiscountMinor = prelimLines.sumOf { it.discount.minorUnits }
        val afterItemNetMinor = (subtotalMinor - itemDiscountMinor).coerceAtLeast(0L)

        val cartDiscountMinor = computeCartDiscountMinor(
            baseMinor = afterItemNetMinor,
            cartDiscount = request.cartDiscount,
            couponDiscount = request.couponDiscount
        )
        val discountedNetMinor = (afterItemNetMinor - cartDiscountMinor).coerceAtLeast(0L)

        val preCartTaxMinor = prelimLines.sumOf { it.tax.minorUnits }
        val adjustedTaxMinor = if (afterItemNetMinor == 0L || discountedNetMinor == 0L) {
            0L
        } else if (cartDiscountMinor == 0L) {
            preCartTaxMinor
        } else {
            BigDecimal.valueOf(preCartTaxMinor)
                .multiply(BigDecimal.valueOf(discountedNetMinor))
                .divide(BigDecimal.valueOf(afterItemNetMinor), 0, RoundingMode.HALF_UP)
                .longValueExact()
        }

        val totalBeforeService = when (request.taxMode) {
            TaxMode.EXCLUSIVE -> discountedNetMinor + adjustedTaxMinor
            TaxMode.INCLUSIVE -> discountedNetMinor
        }

        val serviceMinor = if (discountedNetMinor == 0L) {
            0L
        } else {
            val pctService = Money(discountedNetMinor).percentageOf(request.serviceChargeRateBasisPoints).minorUnits
            pctService + request.serviceChargeFixed.minorUnits.coerceAtLeast(0L)
        }

        val unroundedTotal = (totalBeforeService + serviceMinor).coerceAtLeast(0L)
        val roundedTotal = applyRounding(unroundedTotal, request.roundingMode)
        val roundingDelta = roundedTotal - unroundedTotal

        return CartTotalsResult(
            lines = prelimLines,
            subtotal = Money(subtotalMinor),
            itemDiscountTotal = Money(itemDiscountMinor),
            cartDiscountTotal = Money(cartDiscountMinor),
            taxTotal = Money(adjustedTaxMinor),
            serviceCharge = Money(serviceMinor),
            roundingDelta = Money(roundingDelta),
            grandTotal = Money(roundedTotal)
        )
    }

    private fun calculatePrelimLine(input: CartLineInput, taxMode: TaxMode): CalculatedCartLine {
        val qty = input.quantity.max(BigDecimal.ZERO)
        val lineSub = input.unitPrice * qty
        val rawDiscount = when (input.discountType) {
            DiscountType.PERCENTAGE -> {
                val bps = input.discountValue.coerceIn(0L, BASIS_POINTS_DIVISOR).toInt()
                lineSub.percentageOf(bps)
            }
            DiscountType.FIXED_AMOUNT -> Money(input.discountValue.coerceAtLeast(0L))
        }
        val clampedDiscount = Money(rawDiscount.minorUnits.coerceAtMost(lineSub.minorUnits))
        val netMinor = (lineSub.minorUnits - clampedDiscount.minorUnits).coerceAtLeast(0L)
        val bps = input.taxRateBasisPoints.coerceAtLeast(0)

        val taxMinor = when {
            netMinor == 0L || bps == 0 -> 0L
            taxMode == TaxMode.EXCLUSIVE -> Money(netMinor).percentageOf(bps).minorUnits
            else -> {
                // Inclusive VAT formula: net * rate / (10000 + rate)
                BigDecimal.valueOf(netMinor)
                    .multiply(BigDecimal.valueOf(bps.toLong()))
                    .divide(BigDecimal.valueOf(BASIS_POINTS_DIVISOR + bps), 0, RoundingMode.HALF_UP)
                    .longValueExact()
            }
        }
        val lineTotalMinor = when (taxMode) {
            TaxMode.EXCLUSIVE -> netMinor + taxMinor
            TaxMode.INCLUSIVE -> netMinor
        }
        return CalculatedCartLine(
            key = input.key,
            lineSubtotal = lineSub,
            discount = clampedDiscount,
            taxableBase = Money(netMinor),
            tax = Money(taxMinor),
            lineTotal = Money(lineTotalMinor)
        )
    }

    private fun computeCartDiscountMinor(
        baseMinor: Long,
        cartDiscount: CartDiscountInput,
        couponDiscount: CartDiscountInput
    ): Long {
        val d1 = resolveDiscountMinor(baseMinor, cartDiscount)
        val remaining = (baseMinor - d1).coerceAtLeast(0L)
        val d2 = resolveDiscountMinor(remaining, couponDiscount)
        return (d1 + d2).coerceAtMost(baseMinor)
    }

    private fun resolveDiscountMinor(baseMinor: Long, input: CartDiscountInput): Long = when (input.type) {
        DiscountType.PERCENTAGE -> {
            val bps = input.value.coerceIn(0L, BASIS_POINTS_DIVISOR).toInt()
            Money(baseMinor).percentageOf(bps).minorUnits
        }
        DiscountType.FIXED_AMOUNT -> input.value.coerceIn(0L, baseMinor)
    }

    private fun applyRounding(minorUnits: Long, mode: RoundingModeOption): Long {
        val step = when (mode) {
            RoundingModeOption.NONE -> return minorUnits
            RoundingModeOption.NEAREST_HALF_TAKA -> HALF_TAKA_MINOR
            RoundingModeOption.NEAREST_ONE_TAKA -> ONE_TAKA_MINOR
        }
        val remainder = minorUnits % step
        return if (remainder * 2 >= step) minorUnits - remainder + step else minorUnits - remainder
    }
}
