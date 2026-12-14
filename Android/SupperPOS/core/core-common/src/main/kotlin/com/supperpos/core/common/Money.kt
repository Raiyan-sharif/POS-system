package com.supperpos.core.common

import java.math.BigDecimal
import java.math.RoundingMode

/**
 * Represents a monetary amount stored as integer minor units (e.g., paisa for BDT, where 100 paisa = 1 BDT).
 * Never uses Float or Double to avoid rounding drift.
 */
@JvmInline
value class Money(val minorUnits: Long) : Comparable<Money> {

    operator fun plus(other: Money): Money = Money(Math.addExact(minorUnits, other.minorUnits))

    operator fun minus(other: Money): Money = Money(Math.subtractExact(minorUnits, other.minorUnits))

    operator fun unaryMinus(): Money = Money(Math.negateExact(minorUnits))

    operator fun times(multiplier: Int): Money = Money(Math.multiplyExact(minorUnits, multiplier.toLong()))

    operator fun times(quantity: BigDecimal): Money {
        val result = BigDecimal.valueOf(minorUnits)
            .multiply(quantity)
            .setScale(0, RoundingMode.HALF_UP)
        return Money(result.longValueExact())
    }

    fun percentageOf(basisPoints: Int): Money {
        val result = BigDecimal.valueOf(minorUnits)
            .multiply(BigDecimal.valueOf(basisPoints.toLong()))
            .divide(BigDecimal.valueOf(BASIS_POINTS_DIVISOR), 0, RoundingMode.HALF_UP)
        return Money(result.longValueExact())
    }

    fun toMajorBigDecimal(): BigDecimal =
        BigDecimal.valueOf(minorUnits).divide(BigDecimal.valueOf(MINOR_UNITS_PER_MAJOR), 2, RoundingMode.HALF_UP)

    override fun compareTo(other: Money): Int = minorUnits.compareTo(other.minorUnits)

    companion object {
        private const val MINOR_UNITS_PER_MAJOR = 100L
        private const val BASIS_POINTS_DIVISOR = 10_000L

        val ZERO: Money = Money(0L)

        fun fromMajor(major: BigDecimal): Money {
            val scaled = major.multiply(BigDecimal.valueOf(MINOR_UNITS_PER_MAJOR))
                .setScale(0, RoundingMode.HALF_UP)
            return Money(scaled.longValueExact())
        }

        fun fromMajor(majorUnits: Long): Money = Money(Math.multiplyExact(majorUnits, MINOR_UNITS_PER_MAJOR))

        fun parseMajorOrNull(raw: String): Money? {
            val cleaned = raw.trim().replace(",", "")
            return cleaned.takeIf { it.isNotEmpty() }
                ?.toBigDecimalOrNull()
                ?.let { runCatching { fromMajor(it) }.getOrNull() }
        }
    }
}
