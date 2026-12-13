package com.supperpos.core.common

import kotlin.math.abs

enum class CurrencyGrouping {
    SOUTH_ASIAN,
    INTERNATIONAL
}

data class MoneyFormatConfig(
    val currencySymbol: String = "৳",
    val grouping: CurrencyGrouping = CurrencyGrouping.SOUTH_ASIAN,
    val useBanglaDigits: Boolean = false,
    val showDecimalsWhenZero: Boolean = true
)

/**
 * Deterministic formatter for [Money] supporting BDT Lakh/Crore grouping and Bangla numerals.
 */
object MoneyFormatter {
    private const val MINOR_UNITS_PER_MAJOR = 100L
    private val BANGLA_DIGITS = charArrayOf('০', '১', '২', '৩', '৪', '৫', '৬', '৭', '৮', '৯')

    fun format(money: Money, config: MoneyFormatConfig = MoneyFormatConfig()): String {
        val isNegative = money.minorUnits < 0L
        val absoluteMinor = abs(money.minorUnits)
        val majorPart = absoluteMinor / MINOR_UNITS_PER_MAJOR
        val minorPart = (absoluteMinor % MINOR_UNITS_PER_MAJOR).toInt()

        val groupedMajor = when (config.grouping) {
            CurrencyGrouping.SOUTH_ASIAN -> formatSouthAsian(majorPart.toString())
            CurrencyGrouping.INTERNATIONAL -> formatInternational(majorPart.toString())
        }

        val decimalSuffix = if (minorPart == 0 && !config.showDecimalsWhenZero) {
            ""
        } else {
            ".${minorPart.toString().padStart(2, '0')}"
        }

        val numericBody = "$groupedMajor$decimalSuffix"
        val localizedDigits = if (config.useBanglaDigits) toBanglaDigits(numericBody) else numericBody
        val sign = if (isNegative) "-" else ""
        val symbolPrefix = if (config.currencySymbol.isNotEmpty()) "${config.currencySymbol} " else ""
        return "$sign$symbolPrefix$localizedDigits"
    }

    fun toBanglaDigits(input: String): String = buildString(input.length) {
        for (ch in input) {
            if (ch in '0'..'9') {
                append(BANGLA_DIGITS[ch - '0'])
            } else {
                append(ch)
            }
        }
    }

    private fun formatSouthAsian(digits: String): String {
        if (digits.length <= 3) return digits
        val lastThree = digits.takeLast(3)
        val prefix = digits.dropLast(3)
        val groupedPrefix = prefix.reversed().chunked(2).joinToString(",").reversed()
        return "$groupedPrefix,$lastThree"
    }

    private fun formatInternational(digits: String): String {
        if (digits.length <= 3) return digits
        return digits.reversed().chunked(3).joinToString(",").reversed()
    }
}
