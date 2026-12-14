package com.patronhubdevs.tube.core.auth

/**
 * Format check for a Google OAuth *client ID* (the public identifier, e.g. `1234567890-abc….apps.googleusercontent.com`).
 * It only proves the string is shaped like a client ID; whether Google accepts it is confirmed solely by a successful
 * sign-in. It also refuses values that are clearly something else, above all a client *secret*, which must never be put
 * in an Android app.
 */
object OAuthClientIdFormat {
    sealed interface Check {
        data class Valid(val id: String) : Check
        data class Invalid(val reason: String) : Check
    }

    private val CLIENT_ID = Regex("^[0-9]{6,}-[a-z0-9_-]{16,}\\.apps\\.googleusercontent\\.com$")
    const val SUFFIX = ".apps.googleusercontent.com"

    fun normalize(raw: String): String = raw.trim().trim('"', '\'').filterNot { it.isWhitespace() }

    fun check(raw: String): Check {
        val id = normalize(raw)
        return when {
            id.isEmpty() -> Check.Invalid("Enter the OAuth Web client ID.")
            id.startsWith("GOCSPX-") || id.contains("client_secret", ignoreCase = true) ->
                Check.Invalid("That looks like a client secret. Never put a client secret in an app. You need the client ID, which ends in $SUFFIX.")
            id.startsWith("AIza") ->
                Check.Invalid("That looks like an API key. API keys go under Settings › YouTube API key. Here you need the OAuth client ID ending in $SUFFIX.")
            id.length > 200 -> Check.Invalid("That is too long to be a client ID.")
            !id.endsWith(SUFFIX) -> Check.Invalid("A client ID ends with $SUFFIX.")
            !CLIENT_ID.matches(id) -> Check.Invalid("That doesn't look like a client ID. Expected something like 123456789012-abcdefghijklmnop$SUFFIX.")
            else -> Check.Valid(id)
        }
    }
}
