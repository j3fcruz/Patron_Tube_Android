package com.patronhubdevs.tube.core

import com.patronhubdevs.tube.core.youtube.ApiKeyFormat
import com.patronhubdevs.tube.core.youtube.ApiKeyFormat.Check
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ApiKeyFormatTest {
    private val good = "AIza" + "A".repeat(10) + "b-_" + "9".repeat(22) // 39 chars

    @Test fun acceptsWellFormedKey() {
        assertEquals(39, good.length)
        assertEquals(Check.Valid(good), ApiKeyFormat.check(good))
    }

    @Test fun normalizesWhitespaceAndQuotes() {
        assertEquals(Check.Valid(good), ApiKeyFormat.check("  \"$good\"\n"))
        assertEquals(Check.Valid(good), ApiKeyFormat.check(good.take(20) + " \n" + good.drop(20)))
    }

    @Test fun rejectsEmptyWrongPrefixTruncatedAndOverlong() {
        assertTrue(ApiKeyFormat.check("") is Check.Invalid)
        assertTrue(ApiKeyFormat.check("   ") is Check.Invalid)
        assertTrue(ApiKeyFormat.check("1234567890-abc.apps.googleusercontent.com") is Check.Invalid)
        assertTrue(ApiKeyFormat.check(good.dropLast(1)) is Check.Invalid)
        assertTrue(ApiKeyFormat.check(good + "x") is Check.Invalid)
        assertTrue(ApiKeyFormat.check("AIza" + "!".repeat(35)) is Check.Invalid)
    }

    @Test fun maskNeverRevealsMiddle() {
        val m = ApiKeyFormat.mask(good)
        assertTrue(m.startsWith("AIza") && m.endsWith(good.takeLast(4)))
        assertFalse(m.contains(good.substring(8, 30)))
        assertEquals("••••", ApiKeyFormat.mask("short"))
    }
}
