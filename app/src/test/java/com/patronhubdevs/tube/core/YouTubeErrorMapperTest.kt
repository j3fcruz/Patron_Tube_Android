package com.patronhubdevs.tube.core

import com.patronhubdevs.tube.core.youtube.GoogleErrorInfo
import com.patronhubdevs.tube.core.youtube.GoogleErrorParser
import com.patronhubdevs.tube.core.youtube.YouTubeErrorMapper
import com.patronhubdevs.tube.core.youtube.YouTubeFailure
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class YouTubeErrorMapperTest {

    private fun body(code: Int, reason: String) =
        """{"error":{"code":$code,"message":"m","errors":[{"message":"m","domain":"youtube.quota","reason":"$reason"}]}}"""

    private fun map(code: Int, reason: String, retryAfter: String? = null) =
        YouTubeErrorMapper.map(code, GoogleErrorParser.parse(body(code, reason)), retryAfter, 123L)

    @Test
    fun parsesGoogleErrorEnvelope() {
        val info = GoogleErrorParser.parse(body(403, "quotaExceeded"))
        assertEquals(403, info.code)
        assertEquals(listOf("quotaExceeded"), info.reasons)
    }

    @Test
    fun parsesV2StyleDetails() {
        val v2 = """{"error":{"code":403,"status":"PERMISSION_DENIED","details":[{"@type":"x","reason":"ACCESS_TOKEN_SCOPE_INSUFFICIENT"}]}}"""
        assertEquals(YouTubeFailure.InsufficientScope, YouTubeErrorMapper.map(403, GoogleErrorParser.parse(v2), null, null))
    }

    @Test
    fun malformedBodiesAreSafe() {
        for (b in listOf(null, "", "not json", "[]", "{\"error\":42}", "{".repeat(10))) {
            assertEquals(emptyList<String>(), GoogleErrorParser.parse(b).reasons)
        }
        assertTrue(YouTubeErrorMapper.map(500, GoogleErrorInfo(null, null, emptyList(), null), null, null) is YouTubeFailure.Server)
    }

    @Test
    fun mapsQuotaRateAuthAndConfig() {
        assertEquals(YouTubeFailure.QuotaExceeded(123L), map(403, "quotaExceeded"))
        assertEquals(YouTubeFailure.QuotaExceeded(123L), map(403, "dailyLimitExceeded"))
        assertEquals(YouTubeFailure.RateLimited(30), map(403, "rateLimitExceeded", "30"))
        assertEquals(YouTubeFailure.RateLimited(null), map(429, "unknown"))
        assertEquals(YouTubeFailure.InsufficientScope, map(403, "insufficientPermissions"))
        assertEquals(YouTubeFailure.AuthorizationRequired, map(401, "authError"))
        assertEquals(YouTubeFailure.NotConfigured("keyInvalid"), map(400, "keyInvalid"))
        assertEquals(YouTubeFailure.NotConfigured("accessNotConfigured"), map(403, "accessNotConfigured"))
        assertEquals(YouTubeFailure.NotConfigured("ipRefererBlocked"), map(403, "ipRefererBlocked"))
    }

    @Test
    fun mapsResourceErrors() {
        assertEquals(YouTubeFailure.NotFound("videoNotFound"), map(404, "videoNotFound"))
        assertEquals(YouTubeFailure.Conflict("subscriptionDuplicate"), map(400, "subscriptionDuplicate"))
        assertEquals(YouTubeFailure.Forbidden("subscriptionForbidden"), map(403, "subscriptionForbidden"))
        assertEquals(YouTubeFailure.BadRequest("invalidValue"), map(400, "invalidValue"))
        assertEquals(YouTubeFailure.Server(503), map(503, "backendError"))
    }

    @Test
    fun retryAfterIsClamped() {
        assertEquals(YouTubeFailure.RateLimited(3600), map(429, "x", "999999"))
        assertEquals(YouTubeFailure.RateLimited(null), map(429, "x", "Wed, 21 Oct 2015 07:28:00 GMT"))
    }
}
