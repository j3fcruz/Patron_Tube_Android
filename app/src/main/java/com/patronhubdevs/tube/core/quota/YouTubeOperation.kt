package com.patronhubdevs.tube.core.quota

/** OAuth scopes used by the app (minimum necessary; requested incrementally). */
object YouTubeScopes {
    /** Read the signed-in user's subscriptions and playlists. */
    const val READONLY = "https://www.googleapis.com/auth/youtube.readonly"

    /** Subscribe/unsubscribe, create playlists, add/remove playlist items. */
    const val MANAGE = "https://www.googleapis.com/auth/youtube"

    /** `youtube` is a superset of `youtube.readonly`; a MANAGE grant satisfies read operations. */
    fun satisfies(granted: Set<String>, required: String): Boolean =
        required in granted || (required == READONLY && MANAGE in granted)

    /**
     * Scopes to request for [required]: if the user already granted MANAGE, ask for MANAGE again
     * (silently satisfied) instead of a new READONLY consent.
     */
    fun toRequest(previouslyGranted: Set<String>, required: Set<String>): Set<String> =
        required.map { if (it == READONLY && MANAGE in previouslyGranted) MANAGE else it }.toSet()
}

enum class AuthRequirement {
    /** Public data: API key (no user account needed). */
    API_KEY,
    /** User's own data, read-only. */
    OAUTH_READ,
    /** Modifies the user's YouTube account. Always behind explicit user confirmation. */
    OAUTH_WRITE,
}

/**
 * Every YouTube Data API v3 operation the app performs, with its documented quota cost.
 * Single source of truth for quota accounting and for YOUTUBE_COMPLIANCE.md's table.
 * Costs per https://developers.google.com/youtube/v3/determine_quota_cost (verify before release;
 * Google may change them).
 */
enum class YouTubeOperation(val quotaCost: Int, val auth: AuthRequirement) {
    SEARCH_LIST(100, AuthRequirement.API_KEY),
    VIDEOS_LIST(1, AuthRequirement.API_KEY),
    VIDEOS_LIST_MOST_POPULAR(1, AuthRequirement.API_KEY),
    VIDEO_CATEGORIES_LIST(1, AuthRequirement.API_KEY),
    CHANNELS_LIST(1, AuthRequirement.API_KEY),
    PLAYLISTS_LIST_CHANNEL(1, AuthRequirement.API_KEY),
    PLAYLIST_ITEMS_LIST(1, AuthRequirement.API_KEY),
    CHANNELS_LIST_MINE(1, AuthRequirement.OAUTH_READ),
    SUBSCRIPTIONS_LIST_MINE(1, AuthRequirement.OAUTH_READ),
    PLAYLISTS_LIST_MINE(1, AuthRequirement.OAUTH_READ),
    PLAYLIST_ITEMS_LIST_MINE(1, AuthRequirement.OAUTH_READ),
    SUBSCRIPTIONS_INSERT(50, AuthRequirement.OAUTH_WRITE),
    SUBSCRIPTIONS_DELETE(50, AuthRequirement.OAUTH_WRITE),
    PLAYLISTS_INSERT(50, AuthRequirement.OAUTH_WRITE),
    PLAYLIST_ITEMS_INSERT(50, AuthRequirement.OAUTH_WRITE),
    PLAYLIST_ITEMS_DELETE(50, AuthRequirement.OAUTH_WRITE),
    ;

    val requiredScope: String?
        get() = when (auth) {
            AuthRequirement.API_KEY -> null
            AuthRequirement.OAUTH_READ -> YouTubeScopes.READONLY
            AuthRequirement.OAUTH_WRITE -> YouTubeScopes.MANAGE
        }
}
