package com.supperpos.core.common

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

data class HashedPin(val hash: String, val salt: String)

/**
 * Hashes and verifies 4-6 digit staff PINs using PBKDF2WithHmacSHA256 with a random 16-byte salt
 * and constant-time equality check so PINs are never stored in plain text.
 */
object PinHasher {
    private const val ALGORITHM = "PBKDF2WithHmacSHA256"
    private const val ITERATIONS = 10_000
    private const val KEY_LENGTH_BITS = 256
    private const val SALT_BYTES = 16
    private val PIN_REGEX = Regex("^\\d{4,6}$")
    private val random = SecureRandom()

    fun isValidPinFormat(pin: String): Boolean = PIN_REGEX.matches(pin)

    fun hashPin(pin: String): HashedPin {
        require(isValidPinFormat(pin)) { "PIN must be 4 to 6 numeric digits" }
        val saltBytes = ByteArray(SALT_BYTES).also { random.nextBytes(it) }
        val hashBytes = deriveKey(pin, saltBytes)
        return HashedPin(
            hash = Base64.getEncoder().encodeToString(hashBytes),
            salt = Base64.getEncoder().encodeToString(saltBytes)
        )
    }

    fun verifyPin(pin: String, storedHash: String, storedSalt: String): Boolean {
        if (!isValidPinFormat(pin) || storedHash.isBlank() || storedSalt.isBlank()) return false
        return runCatching {
            val saltBytes = Base64.getDecoder().decode(storedSalt)
            val expectedHash = Base64.getDecoder().decode(storedHash)
            val actualHash = deriveKey(pin, saltBytes)
            MessageDigest.isEqual(expectedHash, actualHash)
        }.getOrDefault(false)
    }

    private fun deriveKey(pin: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(pin.toCharArray(), salt, ITERATIONS, KEY_LENGTH_BITS)
        return try {
            SecretKeyFactory.getInstance(ALGORITHM).generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }
}
