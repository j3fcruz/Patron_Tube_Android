package com.patronhubdevs.tube.core

import com.patronhubdevs.tube.core.auth.OAuthClientIdFormat
import com.patronhubdevs.tube.core.auth.OAuthClientIdFormat.Check
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OAuthClientIdFormatTest {
    private val valid = "123456789012-abcdefghijklmnopqrstuvwxyz012345.apps.googleusercontent.com"

    @Test fun `a well-formed web client id is accepted`() {
        assertEquals(Check.Valid(valid), OAuthClientIdFormat.check(valid))
    }

    @Test fun `whitespace and quotes around a pasted id are removed`() {
        assertEquals(Check.Valid(valid), OAuthClientIdFormat.check("  \"$valid\"\n"))
        assertEquals(Check.Valid(valid), OAuthClientIdFormat.check("123456789012-abcdefghijklmnop\nqrstuvwxyz012345.apps.googleusercontent.com"))
    }

    @Test fun `empty input is rejected`() {
        assertTrue(OAuthClientIdFormat.check("   ") is Check.Invalid)
    }

    @Test fun `a client secret is refused with a clear reason`() {
        val r = OAuthClientIdFormat.check("GOCSPX-abcdefghijklmnopqrstuvwxyz12") as Check.Invalid
        assertTrue(r.reason.contains("secret"))
        val json = OAuthClientIdFormat.check("{\"web\":{\"client_id\":\"$valid\",\"client_secret\":\"x\"}}") as Check.Invalid
        assertTrue(json.reason.contains("secret"))
    }

    @Test fun `an api key is refused and pointed to the right screen`() {
        val r = OAuthClientIdFormat.check("AIzaSyA1234567890abcdefghijklmnopqrstuv") as Check.Invalid
        assertTrue(r.reason.contains("API key"))
    }

    @Test fun `malformed ids are rejected`() {
        for (bad in listOf(
            "abcdef.apps.googleusercontent.com",
            "123456789012-short.apps.googleusercontent.com",
            "123456789012-abcdefghijklmnopqrstuvwxyz012345",
            "123456789012-abcdefghijklmnopqrstuvwxyz012345.example.com",
            "https://$valid",
            "x".repeat(300) + ".apps.googleusercontent.com",
        )) {
            assertTrue("should be invalid: ${bad.take(60)}", OAuthClientIdFormat.check(bad) is Check.Invalid)
        }
    }
}
