package com.patronhubdevs.tube.core

import com.patronhubdevs.tube.core.auth.AccountPhases
import com.patronhubdevs.tube.core.auth.AuthPhase
import com.patronhubdevs.tube.core.auth.OAuthStatus
import com.patronhubdevs.tube.core.auth.YouTubeAccountStatus
import org.junit.Assert.assertEquals
import org.junit.Test

class AccountPhasesTest {
    private fun d(
        signedIn: Boolean = true, signingIn: Boolean = false, canRead: Boolean = true,
        reauth: Boolean = false, status: YouTubeAccountStatus = YouTubeAccountStatus.NOT_LOADED,
    ) = AccountPhases.derive(signedIn, signingIn, canRead, reauth, status)

    @Test fun `signed out`() = assertEquals(AuthPhase.SIGNED_OUT, d(signedIn = false, canRead = false))

    @Test fun `signing in shows authenticating`() {
        assertEquals(AuthPhase.AUTHENTICATING, d(signedIn = false, signingIn = true, canRead = false))
    }

    @Test fun `identity alone is never account ready`() {
        assertEquals(AuthPhase.AUTHORIZATION_REQUIRED, d(canRead = false))
        assertEquals(AuthPhase.AUTHORIZATION_REQUIRED, d(canRead = false, status = YouTubeAccountStatus.AVAILABLE))
    }

    @Test fun `authorized but not loaded yet`() = assertEquals(AuthPhase.AUTHENTICATED, d())

    @Test fun `loading, ready, no channel and error`() {
        assertEquals(AuthPhase.LOADING_ACCOUNT, d(status = YouTubeAccountStatus.LOADING))
        assertEquals(AuthPhase.ACCOUNT_READY, d(status = YouTubeAccountStatus.AVAILABLE))
        assertEquals(AuthPhase.ACCOUNT_READY, d(status = YouTubeAccountStatus.NO_CHANNEL))
        assertEquals(AuthPhase.ERROR, d(status = YouTubeAccountStatus.ERROR))
    }

    @Test fun `an expired or revoked grant requires authorization again`() {
        assertEquals(AuthPhase.AUTHORIZATION_REQUIRED, d(reauth = true, status = YouTubeAccountStatus.AVAILABLE))
    }

    @Test fun `oauth status`() {
        assertEquals(OAuthStatus.NOT_AUTHORIZED, AccountPhases.oauthStatus(false, false))
        assertEquals(OAuthStatus.AUTHORIZED, AccountPhases.oauthStatus(true, false))
        assertEquals(OAuthStatus.EXPIRED_OR_REVOKED, AccountPhases.oauthStatus(true, true))
    }
}
