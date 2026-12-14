package com.supperpos.core.model.usecase

import com.supperpos.core.common.Money
import java.math.BigDecimal
import java.math.RoundingMode

enum class WeightedBarcodeMode {
    WEIGHT_GRAMS,
    PRICE_MINOR_UNITS
}

data class WeightedBarcodeConfig(
    val prefixes: Map<String, WeightedBarcodeMode> = DEFAULT_PREFIXES,
    val itemCodeLength: Int = 5,
    val valueLength: Int = 5
) {
    companion object {
        val DEFAULT_PREFIXES: Map<String, WeightedBarcodeMode> = mapOf(
            "2" to WeightedBarcodeMode.WEIGHT_GRAMS,
            "20" to WeightedBarcodeMode.WEIGHT_GRAMS,
            "21" to WeightedBarcodeMode.WEIGHT_GRAMS,
            "22" to WeightedBarcodeMode.WEIGHT_GRAMS,
            "23" to WeightedBarcodeMode.WEIGHT_GRAMS,
            "24" to WeightedBarcodeMode.WEIGHT_GRAMS,
            "25" to WeightedBarcodeMode.PRICE_MINOR_UNITS,
            "26" to WeightedBarcodeMode.PRICE_MINOR_UNITS,
            "27" to WeightedBarcodeMode.PRICE_MINOR_UNITS,
            "28" to WeightedBarcodeMode.PRICE_MINOR_UNITS,
            "29" to WeightedBarcodeMode.PRICE_MINOR_UNITS
        )
    }
}

data class WeightedBarcodeParseResult(
    val rawBarcode: String,
    val prefix: String,
    val itemCode: String,
    val mode: WeightedBarcodeMode,
    val weightKg: BigDecimal? = null,
    val embeddedPrice: Money? = null
)

/**
 * Parses EAN-13 weighted/price-embedded barcodes (e.g. `2 IIIII WWWWW C` or `20 IIIII WWWWW C`)
 * for loose items weighed on supermarket scales (fruits, vegetables, meat, fish).
 */
object WeightedBarcodeParser {

    private const val EAN13_LENGTH = 13
    private const val GRAMS_PER_KG = 1000L

    fun parse(barcode: String, config: WeightedBarcodeConfig = WeightedBarcodeConfig()): WeightedBarcodeParseResult? {
        val digits = barcode.trim()
        val isFormatValid = digits.length == EAN13_LENGTH &&
            digits.all { it.isDigit() } &&
            isValidEan13CheckDigit(digits)

        val prefixEntry = if (isFormatValid) {
            config.prefixes.entries
                .sortedByDescending { it.key.length }
                .firstOrNull { digits.startsWith(it.key) }
        } else {
            null
        }

        return if (prefixEntry != null) {
            buildParseResult(digits, prefixEntry, config)
        } else {
            null
        }
    }

    private fun buildParseResult(
        digits: String,
        prefixEntry: Map.Entry<String, WeightedBarcodeMode>,
        config: WeightedBarcodeConfig
    ): WeightedBarcodeParseResult? {
        val prefix = prefixEntry.key
        val mode = prefixEntry.value
        val prefixLength = prefix.length
        val itemEnd = prefixLength + config.itemCodeLength
        val valueEnd = itemEnd + config.valueLength

        if (valueEnd > EAN13_LENGTH - 1) return null

        val itemCode = digits.substring(prefixLength, itemEnd)
        val rawValue = digits.substring(itemEnd, valueEnd).toLongOrNull() ?: 0L

        return when (mode) {
            WeightedBarcodeMode.WEIGHT_GRAMS -> WeightedBarcodeParseResult(
                rawBarcode = digits,
                prefix = prefix,
                itemCode = itemCode,
                mode = mode,
                weightKg = BigDecimal.valueOf(rawValue)
                    .divide(BigDecimal.valueOf(GRAMS_PER_KG), 3, RoundingMode.HALF_UP)
            )
            WeightedBarcodeMode.PRICE_MINOR_UNITS -> WeightedBarcodeParseResult(
                rawBarcode = digits,
                prefix = prefix,
                itemCode = itemCode,
                mode = mode,
                embeddedPrice = Money(rawValue)
            )
        }
    }

    fun computeEan13CheckDigit(firstTwelveDigits: String): Char {
        require(firstTwelveDigits.length == 12 && firstTwelveDigits.all { it.isDigit() }) {
            "Expected 12 numeric digits for EAN-13 check digit"
        }
        val sum = firstTwelveDigits.mapIndexed { idx, ch ->
            val digit = ch - '0'
            if (idx % 2 == 0) digit else digit * 3
        }.sum()
        val check = (10 - (sum % 10)) % 10
        return ('0'.code + check).toChar()
    }

    private fun isValidEan13CheckDigit(ean13: String): Boolean =
        computeEan13CheckDigit(ean13.substring(0, 12)) == ean13[12]
}
