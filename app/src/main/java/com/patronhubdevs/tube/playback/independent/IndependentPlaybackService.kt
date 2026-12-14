package com.patronhubdevs.tube.playback.independent

import android.app.PendingIntent
import android.content.Intent
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.SettableFuture
import com.patronhubdevs.tube.MainActivity
import com.patronhubdevs.tube.TubeApplication
import com.patronhubdevs.tube.core.playback.GuardResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Media3 session service for INDEPENDENT media only (user-owned local files and user-authorized
 * HTTPS streams). YouTube content never reaches this service:
 *  - Controllers may only reference items by `local:<id>`; URIs supplied by controllers are ignored.
 *  - Each id is resolved from the app database and re-validated by IndependentMediaGuard, which
 *    refuses YouTube-owned hosts.
 */
class IndependentPlaybackService : MediaSessionService() {

    private var session: MediaSession? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var positionJob: Job? = null

    private val container get() = (application as TubeApplication).container

    override fun onCreate() {
        super.onCreate()
        val player = ExoPlayer.Builder(this)
            .setAudioAttributes(
                AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(),
                /* handleAudioFocus = */ true,
            )
            .setHandleAudioBecomingNoisy(true)
            .build()
        player.addListener(PositionListener(player))

        val openApp = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        session = MediaSession.Builder(this, player)
            .setSessionActivity(openApp)
            .setCallback(SessionCallback())
            .build()

        scope.launch {
            player.setPlaybackSpeed(container.settings.settings.first().defaultPlaybackSpeed)
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = session?.player
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0) stopSelf()
    }

    override fun onDestroy() {
        session?.player?.let(::persistPosition)
        scope.cancel()
        session?.run {
            player.release()
            release()
        }
        session = null
        super.onDestroy()
    }

    // ControllerInfo.isTrusted and MediaSession.isMediaNotificationController are @UnstableApi in Media3.
    @OptIn(UnstableApi::class)
    private inner class SessionCallback : MediaSession.Callback {
        override fun onConnect(session: MediaSession, controller: MediaSession.ControllerInfo): MediaSession.ConnectionResult {
            val allowed = controller.packageName == packageName ||
                controller.isTrusted ||
                session.isMediaNotificationController(controller)
            return if (allowed) super.onConnect(session, controller) else MediaSession.ConnectionResult.reject()
        }

        override fun onAddMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>,
        ): ListenableFuture<MutableList<MediaItem>> {
            val future = SettableFuture.create<MutableList<MediaItem>>()
            scope.launch {
                val resolved = mediaItems.mapNotNull { resolve(it.mediaId) }.toMutableList()
                if (resolved.isEmpty()) future.setException(SecurityException("no playable independent media"))
                else future.set(resolved)
            }
            return future
        }
    }

    private suspend fun resolve(mediaId: String): MediaItem? {
        val id = mediaId.removePrefix(MEDIA_ID_PREFIX).takeIf { mediaId.startsWith(MEDIA_ID_PREFIX) }?.toLongOrNull() ?: return null
        val entity = container.library.localMediaById(id) ?: return null
        val media = (container.library.toPlayable(entity) as? GuardResult.Accepted)?.media ?: return null
        val builder = MediaItem.Builder()
            .setMediaId(mediaIdFor(id))
            .setUri(Uri.parse(media.uri))
            .setMediaMetadata(MediaMetadata.Builder().setTitle(media.title).setArtist("PatronHubDevs Tube · Library").build())
        if (media.subtitleUri != null && entity.subtitleMimeType != null) {
            builder.setSubtitleConfigurations(
                listOf(
                    MediaItem.SubtitleConfiguration.Builder(Uri.parse(media.subtitleUri))
                        .setMimeType(entity.subtitleMimeType)
                        .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
                        .build(),
                ),
            )
        }
        return builder.build()
    }

    /** Resume + persistence of playback position for independent media. */
    private inner class PositionListener(private val player: Player) : Player.Listener {
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            val id = mediaItem?.mediaId?.removePrefix(MEDIA_ID_PREFIX)?.toLongOrNull() ?: return
            scope.launch {
                container.library.localMediaById(id)?.let { container.library.recordOpenedLocal(it) }
                if (container.settings.settings.first().resumeIndependentPlayback) {
                    val saved = container.library.position(id)
                    if (saved != null && player.currentMediaItem?.mediaId == mediaItem.mediaId) player.seekTo(saved.positionMs)
                }
            }
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            positionJob?.cancel()
            if (isPlaying) {
                positionJob = scope.launch {
                    while (isActive) {
                        delay(10_000)
                        persistPosition(player)
                    }
                }
            } else {
                persistPosition(player)
            }
        }
    }

    private fun persistPosition(player: Player) {
        val id = player.currentMediaItem?.mediaId?.removePrefix(MEDIA_ID_PREFIX)?.toLongOrNull() ?: return
        val pos = player.currentPosition
        val dur = player.duration.takeIf { it != C.TIME_UNSET } ?: 0L
        container.appScope.launch { container.library.savePosition(id, pos, dur) }
    }

    companion object {
        const val MEDIA_ID_PREFIX = "local:"
        fun mediaIdFor(localMediaId: Long) = "$MEDIA_ID_PREFIX$localMediaId"
    }
}
