package com.patronhubdevs.tube.core.playback

import com.patronhubdevs.tube.nativecore.CoreEngine
import java.net.URI

/**
 * Provider isolation, enforced in the type system:
 *
 * - [YouTubeVideo] can only be routed to the YouTube embedded (IFrame) provider.
 * - [IndependentMedia] can only be constructed through [IndependentMediaGuard], which refuses
 *   every YouTube-owned host and any non-`content:`/`https:` scheme. The Media3 controller API
 *   accepts only [IndependentMedia], so a YouTube item cannot reach the Media3 pipeline.
 */
sealed interface PlayableItem

@JvmInline
value class VideoId private constructor(val value: String) {
    companion object {
        fun of(raw: String, engine: CoreEngine): VideoId? = if (engine.isValidVideoId(raw)) VideoId(raw) else null
    }
}

data class YouTubeVideo(val id: VideoId) : PlayableItem

class IndependentMedia private constructor(
    val uri: String,
    val title: String,
    val origin: Origin,
    val localMediaId: Long?,
    val subtitleUri: String?,
) : PlayableItem {
    enum class Origin { LOCAL_DOCUMENT, AUTHORIZED_REMOTE }

    override fun equals(other: Any?) = other is IndependentMedia && other.uri == uri && other.subtitleUri == subtitleUri
    override fun hashCode() = uri.hashCode() * 31 + (subtitleUri?.hashCode() ?: 0)
    override fun toString() = "IndependentMedia(origin=$origin, id=$localMediaId)" // never log URIs

    /**
     * The ONLY way to obtain an [IndependentMedia]. Nested so it alone can call the private
     * constructor.
     */
    class Guard(private val engine: CoreEngine) {

        fun check(
            uri: String,
            title: String,
            localMediaId: Long? = null,
            subtitleUri: String? = null,
        ): GuardResult {
            if (!engine.isAvailable) return GuardResult.Rejected(GuardResult.Reason.NATIVE_CORE_UNAVAILABLE)
            val primary = classify(uri) ?: return GuardResult.Rejected(GuardResult.Reason.MALFORMED)
            if (primary is Verdict.Bad) return GuardResult.Rejected(primary.reason)
            if (subtitleUri != null) {
                val sub = classify(subtitleUri) ?: return GuardResult.Rejected(GuardResult.Reason.MALFORMED)
                if (sub is Verdict.Bad) return GuardResult.Rejected(sub.reason)
            }
            val origin = (primary as Verdict.Ok).origin
            return GuardResult.Accepted(IndependentMedia(uri, title.take(300), origin, localMediaId, subtitleUri))
        }

        private sealed interface Verdict {
            data class Ok(val origin: IndependentMedia.Origin) : Verdict
            data class Bad(val reason: GuardResult.Reason) : Verdict
        }

        private fun classify(raw: String): Verdict? {
            if (raw.length > 8192 || raw.any { it.isWhitespace() || it.isISOControl() }) return null
            val parsed = try { URI(raw) } catch (_: Exception) { return null }
            return when (parsed.scheme?.lowercase()) {
                "content" -> Verdict.Ok(IndependentMedia.Origin.LOCAL_DOCUMENT)
                "https" -> {
                    val host = parsed.host ?: return null
                    when {
                        parsed.rawUserInfo != null -> Verdict.Bad(GuardResult.Reason.CREDENTIALS_IN_URL)
                        engine.isYouTubeHost(host) -> Verdict.Bad(GuardResult.Reason.YOUTUBE_CONTENT)
                        else -> Verdict.Ok(IndependentMedia.Origin.AUTHORIZED_REMOTE)
                    }
                }
                "http" -> Verdict.Bad(GuardResult.Reason.CLEARTEXT)
                null -> null
                else -> Verdict.Bad(GuardResult.Reason.UNSUPPORTED_SCHEME)
            }
        }
    }
}

typealias IndependentMediaGuard = IndependentMedia.Guard

sealed interface GuardResult {
    data class Accepted(val media: IndependentMedia) : GuardResult
    data class Rejected(val reason: Reason) : GuardResult
    enum class Reason { MALFORMED, UNSUPPORTED_SCHEME, CLEARTEXT, YOUTUBE_CONTENT, CREDENTIALS_IN_URL, NATIVE_CORE_UNAVAILABLE }
}

/** Which provider plays an item. Exhaustive `when`: adding a provider forces a decision here. */
sealed interface PlaybackRoute {
    data class YouTubeEmbedded(val videoId: VideoId) : PlaybackRoute
    data class Media3(val media: IndependentMedia) : PlaybackRoute
}

object PlaybackRouter {
    fun route(item: PlayableItem): PlaybackRoute = when (item) {
        is YouTubeVideo -> PlaybackRoute.YouTubeEmbedded(item.id)
        is IndependentMedia -> PlaybackRoute.Media3(item)
    }
}

/** What each provider is allowed to do. Read by UI to show/hide controls honestly. */
data class ProviderCapabilities(
    val backgroundPlayback: Boolean,
    val pictureInPicture: Boolean,
    val offline: Boolean,
    val customControls: Boolean,
) {
    companion object {
        /** YouTube content: official embedded player only; no background, no offline, no PiP, no custom controls. */
        val YOUTUBE = ProviderCapabilities(backgroundPlayback = false, pictureInPicture = false, offline = false, customControls = false)
        val INDEPENDENT = ProviderCapabilities(backgroundPlayback = true, pictureInPicture = true, offline = true, customControls = true)

        fun of(route: PlaybackRoute) = when (route) {
            is PlaybackRoute.YouTubeEmbedded -> YOUTUBE
            is PlaybackRoute.Media3 -> INDEPENDENT
        }
    }
}
