package com.patronhubdevs.tube.data.auth

import android.accounts.Account
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.ClearTokenRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.auth.api.identity.RevokeAccessRequest
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.Scope
import com.patronhubdevs.tube.core.TimeSource
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.MutableStateFlow
import com.patronhubdevs.tube.core.auth.GmsStatus
import com.patronhubdevs.tube.core.auth.AuthorizationStage
import com.patronhubdevs.tube.core.auth.AuthFailure
import com.patronhubdevs.tube.core.quota.YouTubeScopes
import com.patronhubdevs.tube.core.youtube.YouTubeException
import com.patronhubdevs.tube.core.youtube.YouTubeFailure
import com.patronhubdevs.tube.data.youtube.AccessTokenProvider
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.TimeUnit

/** A consent screen Google needs to show; MainActivity launches it and reports the result. */
class ConsentRequest internal constructor(
    val pendingIntent: PendingIntent,
    internal val result: CompletableDeferred<Intent?>,
)

/**
 * YouTube AUTHORIZATION (separate from sign-in identity), via Google Identity Services
 * AuthorizationClient. Scopes are requested incrementally and only when a feature needs them:
 * youtube.readonly for subscriptions/playlists, youtube for account changes.
 *
 * Tokens: kept in memory only, never logged or persisted. Play services caches grants; a
 * silent authorize() returns a fresh token without UI when the user already consented.
 */
class YouTubeAuthorizer(
    private val appContext: Context,
    private val accountStore: AccountStore,
    private val time: TimeSource = TimeSource.System,
) : AccessTokenProvider {

    private data class CachedToken(val token: String, val scopes: Set<String>, val obtainedAt: Long)

    private val mutex = Mutex()
    @Volatile private var cached: CachedToken? = null

    private val _stage = MutableStateFlow(AuthorizationStage.NOT_REQUESTED)
    /** Where the most recent authorization attempt stands. */
    val stage: StateFlow<AuthorizationStage> = _stage.asStateFlow()
    private val _lastFailure = MutableStateFlow<AuthFailure?>(null)
    /** Why the most recent authorization attempt failed (null if it hasn't, or after a success). */
    val lastFailure: StateFlow<AuthFailure?> = _lastFailure.asStateFlow()
    private val interactive = Mutex()

    private val _consentRequests = MutableSharedFlow<ConsentRequest>(extraBufferCapacity = 1)
    /** Collected by MainActivity, which launches the consent PendingIntent. */
    val consentRequests: SharedFlow<ConsentRequest> = _consentRequests.asSharedFlow()

    private val client get() = Identity.getAuthorizationClient(appContext)

    private suspend fun account(): Account? =
        accountStore.profile.first()?.let { Account(it.email, "com.google") }

    /** Non-interactive: used by API calls. Throws AuthorizationRequired if consent UI is needed. */
    override suspend fun accessToken(scope: String): String = mutex.withLock {
        cached?.takeIf { YouTubeScopes.satisfies(it.scopes, scope) && time.nowMillis() - it.obtainedAt < TOKEN_REUSE_MILLIS }
            ?.let { return it.token }
        val result = try {
            authorizeRaw(setOf(scope))
        } catch (e: ApiException) {
            recordFailure(GmsStatus.classify(e.statusCode))
            throw YouTubeException(YouTubeFailure.AuthorizationRequired, e)
        }
        AuthTrace.log("silent authorize: hasResolution=${result.hasResolution()} accessTokenPresent=${result.accessToken != null}")
        if (result.hasResolution()) {
            _stage.value = AuthorizationStage.CONSENT_REQUIRED
            throw YouTubeException(YouTubeFailure.AuthorizationRequired)
        }
        store(result) ?: throw YouTubeException(YouTubeFailure.AuthorizationRequired)
    }

    override suspend fun invalidate(token: String) {
        mutex.withLock {
            if (cached?.token == token) cached = null
            _stage.value = AuthorizationStage.ACCESS_TOKEN_INVALID
            AuthTrace.log("access token rejected by the API; cleared from cache")
            runCatching { client.clearToken(ClearTokenRequest.builder().setToken(token).build()).await() }
        }
    }

    /**
     * Interactive: shows Google's consent screen if required (user-initiated actions only).
     * Returns true when [scopes] are granted.
     */
    suspend fun ensureAuthorized(scopes: Set<String>): AuthorizationOutcome {
        if (account() == null) return AuthorizationOutcome.NotSignedIn
        if (!interactive.tryLock()) {
            AuthTrace.log("authorization already in progress; ignoring duplicate request")
            return AuthorizationOutcome.Failed("already_in_progress")
        }
        return try {
            AuthTrace.begin("authorization started; scopes=${scopes.joinToString { it.substringAfterLast('/') }}")
            AuthTrace.log("account selected (from stored sign-in)")
            _stage.value = AuthorizationStage.REQUESTING_CONSENT
            _lastFailure.value = null
            val first = mutex.withLock { authorizeRaw(scopes) }
            AuthTrace.log("authorize() returned: hasResolution=${first.hasResolution()} accessTokenPresent=${first.accessToken != null}")
            val result = if (first.hasResolution()) {
                val pi = first.pendingIntent ?: return failed(AuthFailure(AuthFailure.Category.OTHER, "Google asked for consent but gave no consent screen to show."))
                val deferred = CompletableDeferred<Intent?>()
                AuthTrace.log("consent resolution requested; handing PendingIntent to the activity")
                _consentRequests.emit(ConsentRequest(pi, deferred))
                // If no Activity picks the request up (app backgrounded), give up rather than hang.
                var answered = false
                val data = withTimeoutOrNull(CONSENT_TIMEOUT_MILLIS) { deferred.await().also { answered = true } }
                if (!answered) return failed(AuthFailure(AuthFailure.Category.OTHER, "The Google consent screen was not shown or not completed in time. Keep the app in the foreground and try again."))
                if (data == null) {
                    AuthTrace.log("consent screen closed without a result (cancelled)")
                    _stage.value = AuthorizationStage.AUTHORIZATION_CANCELLED
                    return AuthorizationOutcome.Cancelled
                }
                client.getAuthorizationResultFromIntent(data)
            } else {
                first
            }
            AuthTrace.log("authorization result received: accessTokenPresent=${result.accessToken != null} grantedScopes=${result.grantedScopes.joinToString { it.substringAfterLast('/') }}")
            if (result.accessToken == null) return failed(AuthFailure(AuthFailure.Category.OTHER, "Google reported success but returned no access token."))
            mutex.withLock { store(result) }
            val granted = result.grantedScopes.toSet()
            if (scopes.all { YouTubeScopes.satisfies(granted, it) }) {
                AuthorizationOutcome.Granted
            } else {
                _stage.value = AuthorizationStage.AUTHORIZATION_CANCELLED
                AuthorizationOutcome.Denied
            }
        } catch (e: ApiException) {
            val f = GmsStatus.classify(e.statusCode)
            AuthTrace.log("authorization ApiException status=${e.statusCode} category=${f.category}")
            if (f.category == AuthFailure.Category.CANCELLED) {
                _stage.value = AuthorizationStage.AUTHORIZATION_CANCELLED
                AuthorizationOutcome.Cancelled
            } else {
                failed(f)
            }
        } finally {
            interactive.unlock()
        }
    }

    private fun failed(f: AuthFailure): AuthorizationOutcome.Failed {
        recordFailure(f)
        return AuthorizationOutcome.Failed(f.message, f.statusCode)
    }

    private fun recordFailure(f: AuthFailure) {
        _lastFailure.value = f
        _stage.value = AuthorizationStage.AUTHORIZATION_FAILED
        AuthTrace.log("authorization failed: category=${f.category} status=${f.statusCode}")
    }

    /** Revokes ALL scopes granted to this app for the signed-in account and forgets tokens. */
    suspend fun revokeAll(): Boolean {
        val account = account()
        val scopes = accountStore.profile.first()?.grantedScopes.orEmpty()
            .ifEmpty { setOf(YouTubeScopes.READONLY, YouTubeScopes.MANAGE) }
        mutex.withLock {
            cached?.token?.let { t -> runCatching { client.clearToken(ClearTokenRequest.builder().setToken(t).build()).await() } }
            cached = null
        }
        if (account == null) return true
        return runCatching {
            client.revokeAccess(
                RevokeAccessRequest.builder().setAccount(account).setScopes(scopes.map(::Scope)).build(),
            ).await()
        }.isSuccess.also { ok ->
            if (ok) accountStore.profile.first()?.let { accountStore.save(it.copy(grantedScopes = emptySet())) }
        }
    }

    fun forgetTokens() {
        cached = null
        _stage.value = AuthorizationStage.NOT_REQUESTED
        _lastFailure.value = null
    }

    private suspend fun authorizeRaw(scopes: Set<String>): AuthorizationResult {
        val previously = accountStore.profile.first()?.grantedScopes.orEmpty()
        val requested = YouTubeScopes.toRequest(previously, scopes)
        val builder = AuthorizationRequest.builder().setRequestedScopes(requested.map(::Scope))
        account()?.let { builder.setAccount(it) }
        // ApiException propagates unchanged: its status code is the only clue to what Google rejected.
        return client.authorize(builder.build()).await()
    }

    /** Must be called with [mutex] held. */
    private suspend fun store(result: AuthorizationResult): String? {
        val token = result.accessToken ?: return null
        val granted = result.grantedScopes.toSet()
        cached = CachedToken(token, granted, time.nowMillis())
        _stage.value = AuthorizationStage.AUTHORIZED
        _lastFailure.value = null
        accountStore.profile.first()?.let { p ->
            if (p.grantedScopes != granted) accountStore.save(p.copy(grantedScopes = p.grantedScopes + granted))
        }
        return token
    }

    companion object {
        /** Google access tokens last ~60 min; refresh silently well before that. */
        val TOKEN_REUSE_MILLIS: Long = TimeUnit.MINUTES.toMillis(45)
        val CONSENT_TIMEOUT_MILLIS: Long = TimeUnit.MINUTES.toMillis(5)
    }
}

sealed interface AuthorizationOutcome {
    data object Granted : AuthorizationOutcome
    data object Denied : AuthorizationOutcome
    data object NotSignedIn : AuthorizationOutcome
    /** The user closed the consent screen / chooser. Not an error. */
    data object Cancelled : AuthorizationOutcome
    data class Failed(val reason: String, val statusCode: Int? = null) : AuthorizationOutcome
}

/** Completes a pending consent request with the Activity result data (null = cancelled). */
fun ConsentRequest.complete(data: Intent?) {
    result.complete(data)
}
