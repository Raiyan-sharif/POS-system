package com.supperpos.core.printing

/**
 * Pure Kotlin Code 128 Set B encoder producing a module array where `true` represents a black bar
 * and `false` represents a white space. Supports ASCII characters 32..126 cleanly.
 */
object Code128Encoder {

    private const val START_CODE_B = 104
    private const val CHECKSUM_MODULO = 103
    private const val STOP_PATTERN = "1100011101011"
    private const val QUIET_ZONE_MODULES = 10
    private const val MIN_ASCII = 32
    private const val MAX_ASCII = 126

    fun encode(content: String): BooleanArray {
        val sanitized = sanitizeAscii(content)
        val codes = mutableListOf(START_CODE_B)
        var checksum = START_CODE_B

        sanitized.forEachIndexed { index, ch ->
            val value = ch.code - MIN_ASCII
            codes += value
            checksum += value * (index + 1)
        }
        codes += checksum % CHECKSUM_MODULO

        val pattern = buildString {
            repeat(QUIET_ZONE_MODULES) { append('0') }
            codes.forEach { append(PATTERNS[it]) }
            append(STOP_PATTERN)
            repeat(QUIET_ZONE_MODULES) { append('0') }
        }
        return BooleanArray(pattern.length) { i -> pattern[i] == '1' }
    }

    private fun sanitizeAscii(content: String): String {
        val filtered = content.trim().filter { it.code in MIN_ASCII..MAX_ASCII }
        return filtered.ifEmpty { "0000" }
    }

    // Standard ISO/IEC 15417 Code 128 bar/space bit patterns (indices 0..105), 11 modules each
    private val PATTERNS = arrayOf(
        "11011001100", "11001101100", "11001100110", "10010011000", "10010001100",
        "10001001100", "10011001000", "10011000100", "10001100100", "11001001000",
        "11001000100", "11000100100", "10110011100", "10011011100", "10011001110",
        "10111001100", "10011101100", "10011100110", "11001110010", "11001011100",
        "11001001110", "11011100100", "11001110100", "11101101110", "11101001100",
        "11100101100", "11100100110", "11101100100", "11100110100", "11100110010",
        "11011011000", "11011000110", "11000110110", "10100011000", "10001011000",
        "10001000110", "10110001000", "10001101000", "10001100010", "11010001000",
        "11000101000", "11000100010", "10110111000", "10110001110", "10001101110",
        "10111011000", "10111000110", "10001110110", "11101110110", "11010001110",
        "11000101110", "11011101000", "11011100010", "11011101110", "11101011000",
        "11101000110", "11100010110", "11101101000", "11101100010", "11100011010",
        "11101111010", "11001000010", "11110001010", "10100110000", "10100001100",
        "10010110000", "10010000110", "10000101100", "10000100110", "10110010000",
        "10110000100", "10011010000", "10011000010", "10000110100", "10000110010",
        "11000010010", "11001010000", "11110111010", "11000010100", "10001111010",
        "10100111100", "10010111100", "10010011110", "10111100100", "10011110100",
        "10011110010", "11110100100", "11110010100", "11110010010", "11011011110",
        "11011110110", "11110110110", "10101111000", "10100011110", "10001011110",
        "10111101000", "10111100010", "11110101000", "11110100010", "10111011110",
        "10111101110", "11101011110", "11110101110", "11010000100", "11010010000",
        "11010011100"
    )
}
