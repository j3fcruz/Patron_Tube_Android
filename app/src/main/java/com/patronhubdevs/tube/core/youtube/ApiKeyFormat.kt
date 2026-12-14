package com.patronhubdevs.tube.core.youtube

/**
 * Local sanity check for a user-supplied YouTube Data API key. This only catches obvious paste
 * mistakes (wrong credential type, truncated text, stray whitespace). Whether Google accepts the
 * key is decided by a real API call ([YouTubeFailure.NotConfigured] for rejected keys), never by this check.
 */
object ApiKeyFormat {

    sealed interface Check {
        data class Valid(val key: String) : Check
        data class Invalid(val reason: String) : Check
    }

    // Google Cloud API keys: "AIza" followed by 35 URL-safe characters (39 total).
    private val PATTERN = Regex("^AIza[0-9A-Za-z_-]{35}$")

    /** Removes surrounding quotes and any whitespace/newlines picked up while copying. */
    fun normalize(raw: String): String =
        raw.trim().trim('"', '\'', '`').filterNot { it.isWhitespace() }

    fun check(raw: String): Check {
        val key = normalize(raw)
        return when {
            key.isEmpty() -> Check.Invalid("Paste your API key first.")
            !key.startsWith("AIza") ->
                Check.Invalid("This doesn't look like a Google API key. Keys start with “AIza”. OAuth client IDs and secrets can't be used here.")
            !PATTERN.matches(key) ->
                Check.Invalid("The key looks incomplete or has extra characters. A Google API key is 39 characters long.")
            else -> Check.Valid(key)
        }
    }

    /** Safe-to-display form: first 4 and last 4 characters only. */
    fun mask(key: String): String =
        if (key.length <= 12) "••••" else "${key.take(4)}••••••••${key.takeLast(4)}"
}
