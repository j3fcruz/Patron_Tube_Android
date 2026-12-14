package com.patronhubdevs.tube.core

import com.patronhubdevs.tube.core.auth.AndroidClientStage
import com.patronhubdevs.tube.core.auth.AuthFailure
import com.patronhubdevs.tube.core.auth.AuthStages
import com.patronhubdevs.tube.core.auth.GmsStatus
import com.patronhubdevs.tube.core.auth.GoogleAuthStage
import com.patronhubdevs.tube.core.quota.YouTubeOperation
import com.patronhubdevs.tube.core.quota.YouTubeScopes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AuthStagesTest {
    @Test fun `google auth stages`() {
        assertEquals(GoogleAuthStage.SIGNED_OUT, AuthStages.googleAuth(false, false, false))
        assertEquals(GoogleAuthStage.AUTHENTICATING, AuthStages.googleAuth(false, true, false))
        assertEquals(GoogleAuthStage.SIGNED_IN, AuthStages.googleAuth(true, false, true))
        assertEquals(GoogleAuthStage.AUTHENTICATION_FAILED, AuthStages.googleAuth(false, false, true))
    }

    @Test fun `android client is verified only after a real sign-in`() {
        assertEquals(AndroidClientStage.NOT_VERIFIED, AuthStages.androidClient(false, false, false))
        assertEquals(AndroidClientStage.CONFIGURATION_PRESENT, AuthStages.androidClient(true, false, false))
        assertEquals(AndroidClientStage.CONFIGURATION_MISMATCH, AuthStages.androidClient(true, false, true))
        assertEquals(AndroidClientStage.AUTHENTICATION_VERIFIED, AuthStages.androidClient(true, true, true))
    }

    @Test fun `developer error is the only mismatch evidence and explains the fix`() {
        val f = GmsStatus.classify(GmsStatus.DEVELOPER_ERROR)
        assertEquals(AuthFailure.Category.CONFIGURATION_MISMATCH, f.category)
        assertTrue(f.message.contains("SHA-1") && f.message.contains("com.patronhubdevs.tube"))
        for (code in listOf(7, 8, 13, 15, 16, 12500, 12501)) {
            assertFalse("code $code", GmsStatus.classify(code).category == AuthFailure.Category.CONFIGURATION_MISMATCH)
        }
    }

    @Test fun `cancellation and network are classified`() {
        assertEquals(AuthFailure.Category.CANCELLED, GmsStatus.classify(GmsStatus.CANCELED).category)
        assertEquals(AuthFailure.Category.CANCELLED, GmsStatus.classify(GmsStatus.SIGN_IN_CANCELLED).category)
        assertEquals(AuthFailure.Category.NETWORK, GmsStatus.classify(GmsStatus.NETWORK_ERROR).category)
    }

    @Test fun `credential manager messages only count with the explicit marker`() {
        assertNull(GmsStatus.classifyMessage("No credentials available"))
        assertNotNull(GmsStatus.classifyMessage("[10] DEVELOPER_ERROR"))
    }

    @Test fun `account data requests use the readonly scope, never the write scope`() {
        assertEquals("https://www.googleapis.com/auth/youtube.readonly", YouTubeScopes.READONLY)
        for (op in listOf(YouTubeOperation.CHANNELS_LIST_MINE, YouTubeOperation.SUBSCRIPTIONS_LIST_MINE, YouTubeOperation.PLAYLISTS_LIST_MINE)) {
            assertEquals(YouTubeScopes.READONLY, op.requiredScope)
        }
        assertEquals(setOf(YouTubeScopes.READONLY), YouTubeScopes.toRequest(emptySet(), setOf(YouTubeScopes.READONLY)))
        assertTrue(YouTubeScopes.satisfies(setOf(YouTubeScopes.MANAGE), YouTubeScopes.READONLY))
        assertFalse(YouTubeScopes.satisfies(emptySet(), YouTubeScopes.READONLY))
    }
}

class SignInTimingTest {
    @Test fun `an instant cancel is flagged as too fast for a person`() {
        assertTrue(com.patronhubdevs.tube.core.auth.SignInTiming.cancelledTooFastForAPerson(300))
        assertTrue(com.patronhubdevs.tube.core.auth.SignInTiming.cancelledTooFastForAPerson(1499))
    }

    @Test fun `a cancel after a normal pause is treated as the user's choice`() {
        assertFalse(com.patronhubdevs.tube.core.auth.SignInTiming.cancelledTooFastForAPerson(1500))
        assertFalse(com.patronhubdevs.tube.core.auth.SignInTiming.cancelledTooFastForAPerson(6000))
    }

    @Test fun `the fast-cancel message names the three things to check`() {
        val m = com.patronhubdevs.tube.core.auth.SignInTiming.quickCancelMessage(320)
        assertTrue(m.contains("320 ms") && m.contains("Web application") && m.contains("SHA-1") && m.contains("Test users"))
    }
}
