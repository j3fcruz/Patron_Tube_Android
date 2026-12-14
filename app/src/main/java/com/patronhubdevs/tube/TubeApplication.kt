package com.patronhubdevs.tube

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import com.patronhubdevs.tube.core.retention.RetentionPolicy
import com.patronhubdevs.tube.core.youtube.YouTubeException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class TubeApplication : Application(), ImageLoaderFactory {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        rotateThumbnailCacheIfDue()
        container = AppContainer(this)
        enforceRetention()
    }

    /**
     * Thumbnails are YouTube API data. The image disk cache is wiped whenever it is older than the
     * refresh window (25 days), so no cached thumbnail can outlive the 30-day retention limit.
     */
    private fun rotateThumbnailCacheIfDue() {
        val prefs = getSharedPreferences("thumb_cache", MODE_PRIVATE)
        val now = System.currentTimeMillis()
        val createdAt = prefs.getLong("created_at", 0L)
        if (createdAt == 0L || now - createdAt > RetentionPolicy.REFRESH_AFTER_MILLIS || now < createdAt) {
            cacheDir.resolve(THUMB_CACHE_DIR).deleteRecursively()
            prefs.edit().putLong("created_at", now).apply()
        }
    }

    override fun newImageLoader(): ImageLoader =
        ImageLoader.Builder(this)
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve(THUMB_CACHE_DIR))
                    .maxSizeBytes(64L * 1024 * 1024)
                    .build()
            }
            .respectCacheHeaders(true)
            .build()

    /**
     * YouTube API data retention: strip anything older than 30 days, then (if online and
     * configured) refresh bookmark metadata nearing expiry. Runs on every cold start; the
     * Library screen triggers the strip step again when opened.
     */
    fun enforceRetention() {
        val c = container
        c.appScope.launch {
            c.library.applyRetention()
            if (!c.network.isOnline.value || !c.youTubeRemote.isApiKeyConfigured()) return@launch
            if (c.settings.settings.first().privacyAcceptedVersion == 0) return@launch
            val ids = c.library.bookmarkIdsNeedingRefresh()
            if (ids.isEmpty()) return@launch
            try {
                val fresh = c.youTube.videosByIds(ids).map { it.summary }
                c.library.applyBookmarkRefresh(ids, fresh)
            } catch (_: YouTubeException) {
                // Leave as-is; the next sweep strips metadata if it reaches the 30-day limit.
            }
        }
    }

    companion object {
        const val THUMB_CACHE_DIR = "thumbnails"
    }
}
