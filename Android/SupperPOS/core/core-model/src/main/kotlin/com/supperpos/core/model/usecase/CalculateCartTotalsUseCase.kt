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
    val unitPrice: Money,
    val quantity: BigDecimal,
    val lineSubtotal: Money,
    val discount: Money,
    val cartDiscountShare: Money,
    val taxableBase: Money,
    val tax: Money,
    val netAmountExclTax: Money,
    val lineTotal: Money
)

data class CartTotalsResult(
    val lines: List<CalculatedCartLine>,
    val subtotal: Money,
    val itemDiscountTotal: Money,
    val cartDiscountTotal: Money,
    val taxableBaseTotal: Money,
    val taxTotal: Money,
    val serviceCharge: Money,
    val roundingDelta: Money,
    val grandTotal: Money
)

/**
 * Pure Kotlin POS PricingEngine using integer minor units ([Money]) and [BigDecimal].
 * Implements Section 2.2 Canonical Calculation Rules:
 * 1. Line gross = unit price × quantity → rounded to paisa (HALF_UP).
 * 2. Line discount (% or fixed) → rounded to paisa. Clamped to line gross.
 * 3. Line net before cart discount = gross − line discount.
 * 4. Cart discount → total rounded to paisa, then spread across lines in proportion to net amounts
 *    using the **largest-remainder method** (ties go to earlier lines).
 * 5. Line taxable amount = line net − cart discount share.
 * 6. Tax per line, rounded per line:
 *    - Exclusive: tax = taxable × rate / 100
 *    - Inclusive: tax = taxable × rate / (100 + rate), net = taxable − tax
 * 7. Service charge: applied to sum of line taxable amounts (before tax), rounded to paisa.
 * 8. Grand total before rounding = Σ taxable (exclusive) + Σ tax (exclusive only) + service charge.
 * 9. Cash rounding (0.50 / 1.00 / NONE) applied last to grand total. Store roundingAdjustment.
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
                taxableBaseTotal = Money.ZERO,
                taxTotal = Money.ZERO,
                serviceCharge = Money.ZERO,
                roundingDelta = Money.ZERO,
                grandTotal = Money.ZERO
            )
        }

        // 1-3: Line gross, line discount, and net before cart discount
        val rawLines = request.items.map { calculateRawLine(it) }
        val subtotalMinor = rawLines.sumOf { it.grossMinor }
        val itemDiscountMinor = rawLines.sumOf { it.lineDiscountMinor }
        val afterItemNetMinor = (subtotalMinor - itemDiscountMinor).coerceAtLeast(0L)

        // 4: Compute total cart discount and distribute via largest-remainder method
        val totalCartDiscountMinor = computeCartDiscountMinor(
            baseMinor = afterItemNetMinor,
            cartDiscount = request.cartDiscount,
            couponDiscount = request.couponDiscount
        )
        val cartDiscountShares = distributeCartDiscountLargestRemainder(
            lineNets = rawLines.map { it.netBeforeCartDiscountMinor },
            totalCartDiscountMinor = totalCartDiscountMinor
        )

        // 5-6: Line taxable amount, tax per line, and net excl tax
        val finalLines = rawLines.zip(cartDiscountShares).map { (raw, cartShare) ->
            calculateFinalLine(raw, cartShare, request.taxMode)
        }

        val taxableBaseTotalMinor = finalLines.sumOf { it.taxableBase.minorUnits }
        val taxTotalMinor = finalLines.sumOf { it.tax.minorUnits }

        // 7: Service charge applied to total taxable base
        val serviceMinor = if (taxableBaseTotalMinor == 0L) {
            0L
        } else {
            val pctService = Money(taxableBaseTotalMinor).percentageOf(request.serviceChargeRateBasisPoints).minorUnits
            pctService + request.serviceChargeFixed.minorUnits.coerceAtLeast(0L)
        }

        // 8: Grand total before cash rounding
        val totalBeforeRounding = when (request.taxMode) {
            TaxMode.EXCLUSIVE -> taxableBaseTotalMinor + taxTotalMinor + serviceMinor
            TaxMode.INCLUSIVE -> taxableBaseTotalMinor + serviceMinor
        }

        // 9: Cash rounding
        val roundedTotalMinor = applyRounding(totalBeforeRounding, request.roundingMode)
        val roundingDeltaMinor = roundedTotalMinor - totalBeforeRounding

        return CartTotalsResult(
            lines = finalLines,
            subtotal = Money(subtotalMinor),
            itemDiscountTotal = Money(itemDiscountMinor),
            cartDiscountTotal = Money(totalCartDiscountMinor),
            taxableBaseTotal = Money(taxableBaseTotalMinor),
            taxTotal = Money(taxTotalMinor),
            serviceCharge = Money(serviceMinor),
            roundingDelta = Money(roundingDeltaMinor),
            grandTotal = Money(roundedTotalMinor)
        )
    }

    private data class RawLine(
        val input: CartLineInput,
        val grossMinor: Long,
        val lineDiscountMinor: Long,
        val netBeforeCartDiscountMinor: Long
    )

    private fun calculateRawLine(input: CartLineInput): RawLine {
        val qty = input.quantity.max(BigDecimal.ZERO)
        val grossSub = input.unitPrice * qty
        val rawDiscount = when (input.discountType) {
            DiscountType.PERCENTAGE -> {
                val bps = input.discountValue.coerceIn(0L, BASIS_POINTS_DIVISOR).toInt()
                grossSub.percentageOf(bps)
            }
            DiscountType.FIXED_AMOUNT -> Money(input.discountValue.coerceAtLeast(0L))
        }
        val clampedDiscountMinor = rawDiscount.minorUnits.coerceAtMost(grossSub.minorUnits)
        val netBeforeCartMinor = (grossSub.minorUnits - clampedDiscountMinor).coerceAtLeast(0L)
        return RawLine(
            input = input,
            grossMinor = grossSub.minorUnits,
            lineDiscountMinor = clampedDiscountMinor,
            netBeforeCartDiscountMinor = netBeforeCartMinor
        )
    }

    /**
     * Distributes total cart discount across lines in proportion to their net amounts using the
     * largest-remainder method. Ties go to earlier lines.
     */
    fun distributeCartDiscountLargestRemainder(
        lineNets: List<Long>,
        totalCartDiscountMinor: Long
    ): List<Long> {
        val totalNet = lineNets.sum()
        if (totalNet <= 0L || totalCartDiscountMinor <= 0L) {
            return List(lineNets.size) { 0L }
        }

        val totalDiscountBd = BigDecimal.valueOf(totalCartDiscountMinor)
        val totalNetBd = BigDecimal.valueOf(totalNet)

        class LineShareCalc(
            val index: Int,
            val floorShare: Long,
            val remainderNumerator: Long
        )

        val calcs = lineNets.mapIndexed { idx, net ->
            if (net <= 0L) {
                LineShareCalc(idx, 0L, 0L)
            } else {
                val lineNetBd = BigDecimal.valueOf(net)
                val exactProduct = totalDiscountBd.multiply(lineNetBd)
                val floorShare = exactProduct.divide(totalNetBd, 0, RoundingMode.DOWN).longValueExact()
                val remainderNum = exactProduct.remainder(totalNetBd).longValueExact()
                LineShareCalc(idx, floorShare, remainderNum)
            }
        }

        val currentSum = calcs.sumOf { it.floorShare }
        var unassignedPaisa = (totalCartDiscountMinor - currentSum).coerceAtLeast(0L).toInt()

        // Sort by remainderNumerator descending, with tie-breaker by original index ascending
        val sortedIndices = calcs.indices.sortedWith { i1, i2 ->
            val c1 = calcs[i1]
            val c2 = calcs[i2]
            val cmp = c2.remainderNumerator.compareTo(c1.remainderNumerator)
            if (cmp != 0) cmp else c1.index.compareTo(c2.index)
        }

        val shares = calcs.map { it.floorShare }.toMutableList()
        for (idx in sortedIndices) {
            if (unassignedPaisa <= 0) break
            shares[idx] = shares[idx] + 1L
            unassignedPaisa--
        }
        return shares
    }

    private fun calculateFinalLine(
        raw: RawLine,
        cartDiscountShareMinor: Long,
        taxMode: TaxMode
    ): CalculatedCartLine {
        val taxableBaseMinor = (raw.netBeforeCartDiscountMinor - cartDiscountShareMinor).coerceAtLeast(0L)
        val bps = raw.input.taxRateBasisPoints.coerceAtLeast(0)

        val taxMinor: Long
        val netExclTaxMinor: Long
        val lineTotalMinor: Long

        if (taxableBaseMinor == 0L || bps == 0) {
            taxMinor = 0L
            netExclTaxMinor = taxableBaseMinor
            lineTotalMinor = taxableBaseMinor
        } else {
            when (taxMode) {
                TaxMode.EXCLUSIVE -> {
                    taxMinor = Money(taxableBaseMinor).percentageOf(bps).minorUnits
                    netExclTaxMinor = taxableBaseMinor
                    lineTotalMinor = taxableBaseMinor + taxMinor
                }
                TaxMode.INCLUSIVE -> {
                    // tax = taxable * bps / (10000 + bps)
                    taxMinor = BigDecimal.valueOf(taxableBaseMinor)
                        .multiply(BigDecimal.valueOf(bps.toLong()))
                        .divide(BigDecimal.valueOf(BASIS_POINTS_DIVISOR + bps), 0, RoundingMode.HALF_UP)
                        .longValueExact()
                    netExclTaxMinor = taxableBaseMinor - taxMinor
                    lineTotalMinor = taxableBaseMinor
                }
            }
        }

        return CalculatedCartLine(
            key = raw.input.key,
            unitPrice = raw.input.unitPrice,
            quantity = raw.input.quantity,
            lineSubtotal = Money(raw.grossMinor),
            discount = Money(raw.lineDiscountMinor),
            cartDiscountShare = Money(cartDiscountShareMinor),
            taxableBase = Money(taxableBaseMinor),
            tax = Money(taxMinor),
            netAmountExclTax = Money(netExclTaxMinor),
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
