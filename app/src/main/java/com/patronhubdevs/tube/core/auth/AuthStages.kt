package com.patronhubdevs.tube.core.auth

enum class GoogleAuthStage { SIGNED_OUT, AUTHENTICATING, SIGNED_IN, AUTHENTICATION_FAILED }

enum class AuthorizationStage {
    NOT_REQUESTED, REQUESTING_CONSENT, CONSENT_REQUIRED, AUTHORIZED,
    AUTHORIZATION_CANCELLED, AUTHORIZATION_FAILED, ACCESS_TOKEN_INVALID,
}

enum class AndroidClientStage { CONFIGURATION_PRESENT, AUTHENTICATION_VERIFIED, CONFIGURATION_MISMATCH, NOT_VERIFIED }

/** A classified authorization/sign-in failure, safe to show and to log (never contains tokens). */
data class AuthFailure(val category: Category, val message: String, val statusCode: Int? = null) {
    enum class Category { CANCELLED, NETWORK, CONFIGURATION_MISMATCH, OTHER }
}

object AuthStages {
    fun googleAuth(signedIn: Boolean, signingIn: Boolean, signInFailed: Boolean): GoogleAuthStage = when {
        signingIn -> GoogleAuthStage.AUTHENTICATING
        signedIn -> GoogleAuthStage.SIGNED_IN
        signInFailed -> GoogleAuthStage.AUTHENTICATION_FAILED
        else -> GoogleAuthStage.SIGNED_OUT
    }

    /**
     * AUTHENTICATION_VERIFIED only once a real Google sign-in has succeeded on this device.
     * CONFIGURATION_MISMATCH only on evidence (Google's own DEVELOPER_ERROR). A present Web client ID is
     * merely CONFIGURATION_PRESENT: it says nothing about the Android client (package + SHA-1).
     */
    fun androidClient(webClientPresent: Boolean, signedIn: Boolean, mismatchEvidence: Boolean): AndroidClientStage = when {
        signedIn -> AndroidClientStage.AUTHENTICATION_VERIFIED
        mismatchEvidence -> AndroidClientStage.CONFIGURATION_MISMATCH
        webClientPresent -> AndroidClientStage.CONFIGURATION_PRESENT
        else -> AndroidClientStage.NOT_VERIFIED
    }
}

/** Maps Google Play services status codes (ApiException.statusCode) to an actionable explanation. */
object GmsStatus {
    const val SIGN_IN_REQUIRED = 4
    const val NETWORK_ERROR = 7
    const val INTERNAL_ERROR = 8
    const val DEVELOPER_ERROR = 10
    const val ERROR = 13
    const val TIMEOUT = 15
    const val CANCELED = 16
    const val API_NOT_CONNECTED = 17
    const val SIGN_IN_FAILED = 12500
    const val SIGN_IN_CANCELLED = 12501
    const val SIGN_IN_IN_PROGRESS = 12502

    fun classify(code: Int): AuthFailure = when (code) {
        CANCELED, SIGN_IN_CANCELLED -> AuthFailure(AuthFailure.Category.CANCELLED, "You cancelled the Google request.", code)
        NETWORK_ERROR, TIMEOUT -> AuthFailure(AuthFailure.Category.NETWORK, "Google couldn't be reached (status $code). Check the connection and try again.", code)
        DEVELOPER_ERROR -> AuthFailure(
            AuthFailure.Category.CONFIGURATION_MISMATCH,
            "Google rejected this app's identity (DEVELOPER_ERROR, status 10). Check the Google Cloud project: an Android OAuth client with package com.patronhubdevs.tube and this build's SHA-1 must exist in the same project as the Web client, the YouTube Data API v3 must be enabled, and your account must be a Test user.",
            code,
        )
        SIGN_IN_REQUIRED -> AuthFailure(AuthFailure.Category.OTHER, "Google needs you to sign in again (status 4).", code)
        SIGN_IN_FAILED -> AuthFailure(AuthFailure.Category.OTHER, "Google sign-in failed (status 12500).", code)
        SIGN_IN_IN_PROGRESS -> AuthFailure(AuthFailure.Category.OTHER, "A Google request is already in progress (status 12502).", code)
        INTERNAL_ERROR, ERROR, API_NOT_CONNECTED -> AuthFailure(AuthFailure.Category.OTHER, "Google Play services reported an internal error (status $code). Update Google Play services and retry.", code)
        else -> AuthFailure(AuthFailure.Category.OTHER, "Google reported status $code.", code)
    }

    /** Credential Manager does not expose status codes; only its explicit marker counts as evidence of a mismatch. */
    fun classifyMessage(message: String?): AuthFailure? =
        if (message != null && message.contains("DEVELOPER_ERROR")) classify(DEVELOPER_ERROR) else null
}
