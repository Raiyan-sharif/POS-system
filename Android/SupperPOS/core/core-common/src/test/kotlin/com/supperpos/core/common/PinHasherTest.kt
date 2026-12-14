package com.supperpos.core.common

import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PinHasherTest {

    @Test
    fun `validates 4 to 6 numeric digits only`() {
        assertTrue(PinHasher.isValidPinFormat("1234"))
        assertTrue(PinHasher.isValidPinFormat("123456"))
        assertFalse(PinHasher.isValidPinFormat("123"))
        assertFalse(PinHasher.isValidPinFormat("1234567"))
        assertFalse(PinHasher.isValidPinFormat("12a4"))
    }

    @Test
    fun `hashed pin verifies matching pin and rejects wrong pin`() {
        val hashed = PinHasher.hashPin("4829")
        assertTrue(PinHasher.verifyPin("4829", hashed.hash, hashed.salt))
        assertFalse(PinHasher.verifyPin("4820", hashed.hash, hashed.salt))
        assertFalse(PinHasher.verifyPin("bad", hashed.hash, hashed.salt))
    }

    @Test
    fun `salted hashing produces different hashes for same pin`() {
        val first = PinHasher.hashPin("1234")
        val second = PinHasher.hashPin("1234")
        assertNotEquals(first.salt, second.salt)
        assertNotEquals(first.hash, second.hash)
        assertTrue(PinHasher.verifyPin("1234", first.hash, first.salt))
        assertTrue(PinHasher.verifyPin("1234", second.hash, second.salt))
    }
}
