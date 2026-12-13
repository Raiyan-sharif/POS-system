package com.supperpos.core.common

import java.security.SecureRandom
import java.util.UUID

/**
 * Generates RFC 9562 time-ordered UUID v7 strings on-device so offline records
 * have globally unique, chronologically sortable identifiers.
 */
object UuidV7 {
    private val random = SecureRandom()

    fun generate(timestampMillis: Long = System.currentTimeMillis()): String {
        val value = ByteArray(UUID_BYTE_COUNT)
        random.nextBytes(value)

        // 48-bit big-endian Unix timestamp in milliseconds
        value[0] = ((timestampMillis ushr 40) and 0xFF).toByte()
        value[1] = ((timestampMillis ushr 32) and 0xFF).toByte()
        value[2] = ((timestampMillis ushr 24) and 0xFF).toByte()
        value[3] = ((timestampMillis ushr 16) and 0xFF).toByte()
        value[4] = ((timestampMillis ushr 8) and 0xFF).toByte()
        value[5] = (timestampMillis and 0xFF).toByte()

        // Version 7 (0111xxxx)
        value[6] = ((value[6].toInt() and 0x0F) or 0x70).toByte()
        // Variant RFC 4122/9562 (10xxxxxx)
        value[8] = ((value[8].toInt() and 0x3F) or 0x80).toByte()

        var msb = 0L
        for (i in 0 until 8) {
            msb = (msb shl 8) or (value[i].toLong() and 0xFF)
        }
        var lsb = 0L
        for (i in 8 until 16) {
            lsb = (lsb shl 8) or (value[i].toLong() and 0xFF)
        }
        return UUID(msb, lsb).toString()
    }

    private const val UUID_BYTE_COUNT = 16
}
