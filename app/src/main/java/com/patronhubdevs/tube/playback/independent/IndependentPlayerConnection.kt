package com.patronhubdevs.tube.playback.independent

import android.content.ComponentName
import android.content.Context
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.patronhubdevs.tube.core.playback.IndependentMedia
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * In-app controller for the independent Media3 session. Its API accepts only [IndependentMedia]
 * (which can only be produced by IndependentMediaGuard), so YouTube items cannot be enqueued.
 */
class IndependentPlayerConnection private constructor(val controller: MediaController) {

    fun play(items: List<IndependentMedia>, startIndex: Int = 0) {
        val mediaItems = items.mapNotNull { m ->
            val id = m.localMediaId ?: return@mapNotNull null
            // Only the id crosses the session boundary; the service resolves the URI itself.
            MediaItem.Builder()
                .setMediaId(IndependentPlaybackService.mediaIdFor(id))
                .setMediaMetadata(MediaMetadata.Builder().setTitle(m.title).build())
                .build()
        }
        if (mediaItems.isEmpty()) return
        controller.setMediaItems(mediaItems, startIndex.coerceIn(0, mediaItems.lastIndex), 0L)
        controller.prepare()
        controller.play()
    }

    fun release() = controller.release()

    companion object {
        suspend fun connect(context: Context): IndependentPlayerConnection {
            val token = SessionToken(context, ComponentName(context, IndependentPlaybackService::class.java))
            val future = MediaController.Builder(context, token).buildAsync()
            val controller = suspendCancellableCoroutine<MediaController> { cont ->
                future.addListener({
                    try {
                        cont.resume(future.get())
                    } catch (e: Exception) {
                        cont.resumeWithException(e)
                    }
                }, ContextCompat.getMainExecutor(context))
                cont.invokeOnCancellation { MediaController.releaseFuture(future) }
            }
            return IndependentPlayerConnection(controller)
        }
    }
}
