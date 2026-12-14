package com.patronhubdevs.tube.core.auth

/** The single user-visible lifecycle of the Google account integration. */
enum class AuthPhase {
    SIGNED_OUT,
    AUTHENTICATING,
    AUTHENTICATED,
    AUTHORIZATION_REQUIRED,
    LOADING_ACCOUNT,
    ACCOUNT_READY,
    ERROR,
}

/** Whether the YouTube account data (channel, subscriptions, playlists) has been loaded. */
enum class YouTubeAccountStatus { NOT_LOADED, LOADING, AVAILABLE, NO_CHANNEL, ERROR }

/** What is known about the OAuth grant. Google does not let an app tell an expired grant from a revoked one. */
enum class OAuthStatus { NOT_AUTHORIZED, AUTHORIZED, EXPIRED_OR_REVOKED }

object AccountPhases {
    /**
     * Derives the phase from the facts the app holds. Signing in alone never yields ACCOUNT_READY:
     * that needs YouTube authorization (a separate grant) AND a successful load of the account data.
     */
    fun derive(
        signedIn: Boolean,
        signingIn: Boolean,
        canReadYouTube: Boolean,
        reauthorizationNeeded: Boolean,
        status: YouTubeAccountStatus,
    ): AuthPhase = when {
        signingIn -> AuthPhase.AUTHENTICATING
        !signedIn -> AuthPhase.SIGNED_OUT
        reauthorizationNeeded || !canReadYouTube -> AuthPhase.AUTHORIZATION_REQUIRED
        else -> when (status) {
            YouTubeAccountStatus.NOT_LOADED -> AuthPhase.AUTHENTICATED
            YouTubeAccountStatus.LOADING -> AuthPhase.LOADING_ACCOUNT
            YouTubeAccountStatus.AVAILABLE, YouTubeAccountStatus.NO_CHANNEL -> AuthPhase.ACCOUNT_READY
            YouTubeAccountStatus.ERROR -> AuthPhase.ERROR
        }
    }

    fun oauthStatus(canReadYouTube: Boolean, reauthorizationNeeded: Boolean): OAuthStatus = when {
        reauthorizationNeeded -> OAuthStatus.EXPIRED_OR_REVOKED
        canReadYouTube -> OAuthStatus.AUTHORIZED
        else -> OAuthStatus.NOT_AUTHORIZED
    }
}
