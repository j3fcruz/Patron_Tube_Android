package com.patronhubdevs.tube.data.auth

import kotlinx.coroutines.flow.map
import com.patronhubdevs.tube.core.auth.AuthFailure
import com.patronhubdevs.tube.core.auth.GmsStatus
import com.patronhubdevs.tube.core.auth.SignInTiming
import android.os.SystemClock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.Flow
import android.app.Activity
import android.content.Context
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.ClearCredentialException
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException

sealed interface SignInResult {
    data class Success(val profile: AccountProfile) : SignInResult
    data object Cancelled : SignInResult
    /** Google closed the chooser almost instantly: probably a rejected app setup rather than a user cancel. */
    data class RejectedQuickly(val elapsedMs: Long) : SignInResult
    data object NoGoogleAccount : SignInResult
    data object PlayServicesUnavailable : SignInResult
    data object NotConfigured : SignInResult
    data class Failed(val reason: String, val detail: String? = null) : SignInResult
}

/**
 * IDENTITY only: "Sign in with Google" through Android Credential Manager (system UI — no
 * WebView, no password entry in this app). The returned ID token is not stored or sent anywhere;
 * this app has no backend. YouTube access is a separate step: [YouTubeAuthorizer].
 */
class GoogleSignInManager(private val appContext: Context, private val clients: OAuthClientStore) {

    private val credentialManager = CredentialManager.create(appContext)

    fun isPlayServicesAvailable(): Boolean =
        GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(appContext) == ConnectionResult.SUCCESS

    /** True while a valid Web client ID is available (entered in the app or built in). Does not prove Google accepts it. */
    val isConfigured: Flow<Boolean> = clients.effective.map { it.isNotBlank() }

    private val _signingIn = MutableStateFlow(false)
    val signingIn: StateFlow<Boolean> = _signingIn.asStateFlow()
    private val _lastFailure = MutableStateFlow<AuthFailure?>(null)
    /** Most recent sign-in failure (null after a success, cancellation or sign-out). */
    val lastFailure: StateFlow<AuthFailure?> = _lastFailure.asStateFlow()

    /** What the last Credential Manager call did, for diagnostics (no tokens, no e-mail). */
    data class Attempt(val outcome: String, val elapsedMs: Long, val exceptionClass: String?, val message: String?)
    private val _lastAttempt = MutableStateFlow<Attempt?>(null)
    val lastAttempt: StateFlow<Attempt?> = _lastAttempt.asStateFlow()
    private var lastExceptionClass: String? = null
    private var lastExceptionMessage: String? = null

    suspend fun signIn(activity: Activity): SignInResult {
        _signingIn.value = true
        AuthTrace.begin("sign-in started")
        lastExceptionClass = null
        lastExceptionMessage = null
        val started = SystemClock.elapsedRealtime()
        val raw = try { signInInternal(activity) } finally { _signingIn.value = false }
        val elapsed = SystemClock.elapsedRealtime() - started
        AuthTrace.log("sign-in result: ${raw.javaClass.simpleName} after $elapsed ms exception=${lastExceptionClass ?: "none"}")
        _lastAttempt.value = Attempt(raw.javaClass.simpleName, elapsed, lastExceptionClass, lastExceptionMessage)
        val result = if (raw is SignInResult.Cancelled && SignInTiming.cancelledTooFastForAPerson(elapsed)) SignInResult.RejectedQuickly(elapsed) else raw
        _lastFailure.value = when (result) {
            is SignInResult.RejectedQuickly -> AuthFailure(AuthFailure.Category.OTHER, SignInTiming.quickCancelMessage(elapsed))
            is SignInResult.Failed -> GmsStatus.classifyMessage(result.detail)
                ?: AuthFailure(AuthFailure.Category.OTHER, "Google sign-in failed (${result.reason}).")
            SignInResult.NotConfigured -> AuthFailure(AuthFailure.Category.OTHER, "No valid OAuth Web client ID is set.")
            else -> null
        }
        return result
    }

    private suspend fun signInInternal(activity: Activity): SignInResult {
        val webClientId = clients.effectiveId()
        if (webClientId.isBlank()) return SignInResult.NotConfigured
        if (!isPlayServicesAvailable()) return SignInResult.PlayServicesUnavailable
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(GetSignInWithGoogleOption.Builder(webClientId).build())
            .build()
        return try {
            AuthTrace.log("Credential Manager invoked (server client ID set=true, activity=${activity.javaClass.simpleName})")
            val credential = credentialManager.getCredential(activity, request).credential
            AuthTrace.log("credential response received: type=${credential.type}")
            if (credential is CustomCredential && credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val google = GoogleIdTokenCredential.createFrom(credential.data)
                AuthTrace.log("Google ID token present=${google.idToken.isNotBlank()}")
                if (google.idToken.isBlank() || google.id.isBlank()) return SignInResult.Failed("empty_id_token")
                SignInResult.Success(
                    AccountProfile(
                        email = google.id,
                        displayName = google.displayName,
                        photoUrl = google.profilePictureUri?.toString()?.takeIf { it.startsWith("https://") },
                    ),
                )
            } else {
                SignInResult.Failed("unexpected_credential_type")
            }
        } catch (e: GetCredentialCancellationException) {
            note(e)
            SignInResult.Cancelled
        } catch (e: NoCredentialException) {
            note(e)
            SignInResult.NoGoogleAccount
        } catch (e: GetCredentialException) {
            note(e)
            SignInResult.Failed(e.type, e.message?.take(160))
        } catch (e: GoogleIdTokenParsingException) {
            note(e)
            SignInResult.Failed("token_parse")
        }
    }

    private fun note(e: Exception) {
        lastExceptionClass = e.javaClass.simpleName
        lastExceptionMessage = e.message?.take(160)
        AuthTrace.log("Credential Manager exception: ${e.javaClass.simpleName} message=${e.message?.take(160)}")
    }

    /** Clears Credential Manager's state so the next sign-in shows the account chooser. */
    suspend fun clearCredentialState() {
        try {
            credentialManager.clearCredentialState(ClearCredentialStateRequest())
            _lastFailure.value = null
        } catch (_: ClearCredentialException) {
            // Nothing else to clear locally; ignore.
        }
    }
}
