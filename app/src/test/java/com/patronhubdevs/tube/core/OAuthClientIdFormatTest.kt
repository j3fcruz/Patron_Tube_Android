package com.patronhubdevs.tube.core

import com.patronhubdevs.tube.core.auth.OAuthClientIdFormat
import com.patronhubdevs.tube.core.auth.OAuthClientIdFormat.Check
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OAuthClientIdFormatTest {
    // Dummy values assembled at run time from fragments so that no literal in the repository looks like a real
    // Google credential (secret scanners flag credential-shaped string literals, even obvious placeholders).
    private val num = "1".repeat(12)
    private val body = "x".repeat(32)
    private val suffix = ".apps." + "googleusercontent" + ".com"
    private val valid = "$num-$body$suffix"
    private val fakeSecret = "GOC" + "SPX-" + "y".repeat(28)
    private val fakeApiKey = "AI" + "za" + "z".repeat(35)

    @Test fun `a well-formed web client id is accepted`() {
        assertEquals(Check.Valid(valid), OAuthClientIdFormat.check(valid))
    }

    @Test fun `whitespace and quotes around a pasted id are removed`() {
        assertEquals(Check.Valid(valid), OAuthClientIdFormat.check("  \"$valid\"\n"))
        assertEquals(Check.Valid(valid), OAuthClientIdFormat.check("$num-${body.take(16)}\n${body.drop(16)}$suffix"))
    }

    @Test fun `empty input is rejected`() {
        assertTrue(OAuthClientIdFormat.check("   ") is Check.Invalid)
    }

    @Test fun `a client secret is refused with a clear reason`() {
        val r = OAuthClientIdFormat.check(fakeSecret) as Check.Invalid
        assertTrue(r.reason.contains("secret"))
        val json = OAuthClientIdFormat.check("{\"web\":{\"client_id\":\"$valid\",\"client_secret\":\"x\"}}") as Check.Invalid
        assertTrue(json.reason.contains("secret"))
    }

    @Test fun `an api key is refused and pointed to the right screen`() {
        val r = OAuthClientIdFormat.check(fakeApiKey) as Check.Invalid
        assertTrue(r.reason.contains("API key"))
    }

    @Test fun `malformed ids are rejected`() {
        for (bad in listOf(
            "abcdef$suffix",
            "$num-short$suffix",
            "$num-$body",
            "$num-$body.example.com",
            "https://$valid",
            "x".repeat(300) + suffix,
        )) {
            assertTrue("should be invalid: ${bad.take(60)}", OAuthClientIdFormat.check(bad) is Check.Invalid)
        }
    }
}
