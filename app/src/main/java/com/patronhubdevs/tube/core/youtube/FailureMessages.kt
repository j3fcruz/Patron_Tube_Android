package com.patronhubdevs.tube.core.youtube

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** User-facing copy for each failure. Honest and actionable; never shows tokens or raw URLs. */
object FailureMessages {

    data class Copy(val title: String, val body: String, val action: Action?)

    enum class Action { RETRY, AUTHORIZE, OPEN_DIAGNOSTICS }

    fun of(f: YouTubeFailure, zone: ZoneId = ZoneId.systemDefault()): Copy = when (f) {
        is YouTubeFailure.NotConfigured -> Copy(
            "YouTube isn't configured",
            "YouTube needs an API key (${f.detail}). Add your own free key in Settings › YouTube API key.",
            Action.OPEN_DIAGNOSTICS,
        )
        YouTubeFailure.Offline -> Copy("You're offline", "Connect to the internet to load YouTube content. Your library and local media still work.", Action.RETRY)
        YouTubeFailure.Timeout -> Copy("Request timed out", "YouTube took too long to respond.", Action.RETRY)
        is YouTubeFailure.QuotaExceeded -> Copy(
            "Daily YouTube limit reached",
            "The app's YouTube API quota is used up" + (f.resetAtMillis?.let { " until ${time(it, zone)}" } ?: "") +
                ". Library, bookmarks and local media keep working.",
            null,
        )
        is YouTubeFailure.RateLimited -> Copy("Too many requests", "Please wait a moment and try again.", Action.RETRY)
        YouTubeFailure.AuthorizationRequired -> Copy("Connect your YouTube account", "Allow PatronHubDevs Tube to access your YouTube account to continue.", Action.AUTHORIZE)
        YouTubeFailure.InsufficientScope -> Copy("More permission needed", "This action needs additional YouTube permission.", Action.AUTHORIZE)
        is YouTubeFailure.Forbidden -> Copy("Not allowed", "YouTube refused this request (${f.reason}).", null)
        is YouTubeFailure.NotFound -> Copy("Not found", "This item is unavailable, private or was removed.", null)
        is YouTubeFailure.Conflict -> Copy("Already done", "YouTube reports this change was already made.", null)
        is YouTubeFailure.BadRequest -> Copy("Request not accepted", "YouTube rejected the request (${f.reason}).", null)
        is YouTubeFailure.Server -> Copy("YouTube is having trouble", "Server error ${f.httpStatus}. Try again shortly.", Action.RETRY)
        is YouTubeFailure.Unexpected -> Copy("Something went wrong", "Unexpected response (${f.detail}).", Action.RETRY)
    }

    private fun time(millis: Long, zone: ZoneId): String =
        DateTimeFormatter.ofPattern("MMM d, h:mm a", Locale.getDefault()).format(Instant.ofEpochMilli(millis).atZone(zone))
}
