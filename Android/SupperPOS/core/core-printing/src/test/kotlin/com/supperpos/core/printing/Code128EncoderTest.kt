package com.supperpos.core.printing

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Code128EncoderTest {

    @Test
    fun `encode produces valid Code 128 module bit pattern with quiet zones and bars`() {
        val modules = Code128Encoder.encode("8901234567890")
        assertTrue(modules.size > 100)
        // Leading quiet zone (10 modules = false)
        assertFalse(modules[0])
        assertFalse(modules[9])
        // Start Code B begins with bar
        assertTrue(modules[10])
        // Trailing quiet zone ends with white space
        assertFalse(modules[modules.lastIndex])
    }

    @Test
    fun `encode sanitizes empty or non-ASCII text safely`() {
        val modules = Code128Encoder.encode("মিনিকেট")
        assertTrue(modules.any { it })
        assertTrue(modules.size > 40)
    }
}
