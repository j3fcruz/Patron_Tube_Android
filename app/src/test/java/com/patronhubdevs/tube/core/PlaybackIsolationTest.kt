package com.patronhubdevs.tube.core

import com.patronhubdevs.tube.core.playback.GuardResult
import com.patronhubdevs.tube.core.playback.IndependentMedia
import com.patronhubdevs.tube.core.playback.IndependentMediaGuard
import com.patronhubdevs.tube.core.playback.PlaybackRoute
import com.patronhubdevs.tube.core.playback.PlaybackRouter
import com.patronhubdevs.tube.core.playback.ProviderCapabilities
import com.patronhubdevs.tube.core.playback.VideoId
import com.patronhubdevs.tube.core.playback.YouTubeVideo
import com.patronhubdevs.tube.testing.FakeCoreEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackIsolationTest {
    private val engine = FakeCoreEngine()
    private val guard = IndependentMediaGuard(engine)

    private fun reason(uri: String) = (guard.check(uri, "t") as? GuardResult.Rejected)?.reason

    @Test
    fun youtubeHostsNeverBecomeIndependentMedia() {
        assertEquals(GuardResult.Reason.YOUTUBE_CONTENT, reason("https://www.youtube.com/watch?v=dQw4w9WgXcQ"))
        assertEquals(GuardResult.Reason.YOUTUBE_CONTENT, reason("https://youtu.be/dQw4w9WgXcQ"))
        assertEquals(GuardResult.Reason.YOUTUBE_CONTENT, reason("https://RR1---SN.googlevideo.com/videoplayback?x=1"))
    }

    @Test
    fun rejectsUnsafeSchemesAndUrls() {
        assertEquals(GuardResult.Reason.CLEARTEXT, reason("http://example.org/a.mp4"))
        assertEquals(GuardResult.Reason.UNSUPPORTED_SCHEME, reason("file:///sdcard/a.mp4"))
        assertEquals(GuardResult.Reason.UNSUPPORTED_SCHEME, reason("javascript:alert(1)"))
        assertEquals(GuardResult.Reason.UNSUPPORTED_SCHEME, reason("data:video/mp4;base64,AAAA"))
        assertEquals(GuardResult.Reason.CREDENTIALS_IN_URL, reason("https://user:pw@example.org/a.mp4"))
        assertEquals(GuardResult.Reason.MALFORMED, reason("https://exa mple.org/a.mp4"))
        assertEquals(GuardResult.Reason.MALFORMED, reason("no-scheme"))
    }

    @Test
    fun rejectsYouTubeSubtitleSource() {
        val r = guard.check("content://media/1", "t", subtitleUri = "https://www.youtube.com/api/timedtext?v=x")
        assertEquals(GuardResult.Reason.YOUTUBE_CONTENT, (r as GuardResult.Rejected).reason)
    }

    @Test
    fun failsClosedWhenNativeCoreUnavailable() {
        val r = IndependentMediaGuard(FakeCoreEngine(isAvailable = false)).check("content://media/1", "t")
        assertEquals(GuardResult.Reason.NATIVE_CORE_UNAVAILABLE, (r as GuardResult.Rejected).reason)
    }

    @Test
    fun acceptsLocalDocumentsAndAuthorizedHttps() {
        val local = guard.check("content://com.android.providers.media.documents/document/video%3A1", "Clip", localMediaId = 1)
        assertEquals(IndependentMedia.Origin.LOCAL_DOCUMENT, (local as GuardResult.Accepted).media.origin)
        val remote = guard.check("https://archive.org/download/x/x.mp4", "PD film")
        assertEquals(IndependentMedia.Origin.AUTHORIZED_REMOTE, (remote as GuardResult.Accepted).media.origin)
    }

    @Test
    fun routerSendsEachKindToItsOwnProvider() {
        val vid = VideoId.of("dQw4w9WgXcQ", engine)
        assertNotNull(vid)
        assertTrue(PlaybackRouter.route(YouTubeVideo(vid!!)) is PlaybackRoute.YouTubeEmbedded)
        val media = (guard.check("content://x/1", "t") as GuardResult.Accepted).media
        assertTrue(PlaybackRouter.route(media) is PlaybackRoute.Media3)
    }

    @Test
    fun invalidVideoIdsAreRejected() {
        assertNull(VideoId.of("not-an-id", engine))
        assertNull(VideoId.of("dQw4w9WgXcQ&list=x", engine))
    }

    @Test
    fun youtubeProviderHasNoBackgroundOfflineOrPip() {
        val caps = ProviderCapabilities.YOUTUBE
        assertFalse(caps.backgroundPlayback)
        assertFalse(caps.offline)
        assertFalse(caps.pictureInPicture)
        assertFalse(caps.customControls)
    }

    @Test
    fun independentMediaToStringDoesNotLeakUri() {
        val media = (guard.check("content://private.provider/secret-name.mp4", "t") as GuardResult.Accepted).media
        assertFalse(media.toString().contains("secret-name"))
    }
}
