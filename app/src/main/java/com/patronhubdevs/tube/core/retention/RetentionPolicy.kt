package com.patronhubdevs.tube.core.retention

import com.patronhubdevs.tube.core.TimeSource
import java.util.concurrent.TimeUnit

/**
 * YouTube API Services Developer Policies: API data (titles, descriptions, thumbnails, channel
 * names, statistics...) may not be stored for more than 30 days without being refreshed, and
 * must be deleted on user request / when authorization can't be confirmed.
 *
 * Policy applied by this app (see YOUTUBE_COMPLIANCE.md §Data retention):
 * - Persisted YouTube metadata carries `metadataFetchedAt`.
 * - Older than [REFRESH_AFTER_MILLIS] and online -> refresh via videos.list (batched, 1 unit/50 IDs).
 * - Older than [MAX_AGE_MILLIS] -> metadata stripped (title/thumbnail/channel set to null); the
 *   user's own bookmark (video ID + user note + timestamps) remains.
 * - Recently-opened YouTube entries older than [MAX_AGE_MILLIS] are deleted outright.
 */
class RetentionPolicy(private val time: TimeSource = TimeSource.System) {

    fun metadataCutoffMillis(): Long = time.nowMillis() - MAX_AGE_MILLIS

    fun refreshCutoffMillis(): Long = time.nowMillis() - REFRESH_AFTER_MILLIS

    fun isExpired(fetchedAtMillis: Long?): Boolean =
        fetchedAtMillis == null || fetchedAtMillis < metadataCutoffMillis()

    fun needsRefresh(fetchedAtMillis: Long?): Boolean =
        fetchedAtMillis != null && fetchedAtMillis < refreshCutoffMillis()

    companion object {
        val MAX_AGE_MILLIS: Long = TimeUnit.DAYS.toMillis(30)
        val REFRESH_AFTER_MILLIS: Long = TimeUnit.DAYS.toMillis(25)
    }
}
