package com.patronhubdevs.tube.data.repo

import android.app.Activity
import com.patronhubdevs.tube.core.quota.YouTubeScopes
import com.patronhubdevs.tube.data.auth.AccountProfile
import com.patronhubdevs.tube.data.auth.AccountStore
import com.patronhubdevs.tube.data.auth.AuthTrace
import com.patronhubdevs.tube.data.auth.AuthorizationOutcome
import com.patronhubdevs.tube.data.auth.GoogleSignInManager
import com.patronhubdevs.tube.data.auth.SignInResult
import com.patronhubdevs.tube.data.auth.YouTubeAuthorizer
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

data class AccountState(
    val profile: AccountProfile?,
) {
    val isSignedIn get() = profile != null
    val canReadYouTube get() = profile?.grantedScopes?.let { YouTubeScopes.satisfies(it, YouTubeScopes.READONLY) } == true
    val canManageYouTube get() = profile?.grantedScopes?.contains(YouTubeScopes.MANAGE) == true
}

/**
 * Orchestrates identity (sign-in) and YouTube authorization lifecycles:
 * - signIn: identity only; no YouTube scopes requested.
 * - authorizeRead / authorizeManage: incremental YouTube consent when a feature needs it.
 * - signOut: forget local account + tokens (Google grant remains; user can re-sign-in silently).
 * - disconnect: revoke all YouTube grants at Google, then sign out and clear cached API data.
 */
class AccountRepository(
    private val signIn: GoogleSignInManager,
    private val authorizer: YouTubeAuthorizer,
    private val store: AccountStore,
    private val youTube: YouTubeRepository,
) {
    val state: Flow<AccountState> = store.profile.map(::AccountState)

    val isSignInConfigured: Flow<Boolean> get() = signIn.isConfigured
    fun isPlayServicesAvailable() = signIn.isPlayServicesAvailable()

    val signingIn get() = signIn.signingIn
    val signInFailure get() = signIn.lastFailure
    val signInAttempt get() = signIn.lastAttempt
    val authorizationStage get() = authorizer.stage
    val authorizationFailure get() = authorizer.lastFailure

    suspend fun signIn(activity: Activity): SignInResult {
        AuthTrace.log("AccountRepository.signIn entered")
        val result = signIn.signIn(activity)
        if (result is SignInResult.Success) {
            authorizer.forgetTokens()
            store.save(result.profile)
        }
        return result
    }

    suspend fun authorizeRead(): AuthorizationOutcome = authorizer.ensureAuthorized(setOf(YouTubeScopes.READONLY))

    suspend fun authorizeManage(): AuthorizationOutcome = authorizer.ensureAuthorized(setOf(YouTubeScopes.MANAGE))

    suspend fun signOut() {
        authorizer.forgetTokens()
        youTube.clearCache()
        signIn.clearCredentialState()
        store.clear()
    }

    /** Returns true if Google confirmed the revocation. Local sign-out happens regardless. */
    suspend fun disconnect(): Boolean {
        val revoked = authorizer.revokeAll()
        signOut()
        return revoked
    }
}
