package com.patronhubdevs.tube.data.repo

import com.patronhubdevs.tube.core.TimeSource
import com.patronhubdevs.tube.core.playback.GuardResult
import com.patronhubdevs.tube.core.playback.IndependentMedia
import com.patronhubdevs.tube.core.playback.IndependentMediaGuard
import com.patronhubdevs.tube.core.retention.RetentionPolicy
import com.patronhubdevs.tube.data.db.BookmarkEntity
import com.patronhubdevs.tube.data.db.LocalMediaEntity
import com.patronhubdevs.tube.data.db.LocalPlaylistEntity
import com.patronhubdevs.tube.data.db.LocalPlaylistItemRow
import com.patronhubdevs.tube.data.db.PlaybackPositionEntity
import com.patronhubdevs.tube.data.db.RecentItemEntity
import com.patronhubdevs.tube.data.db.RecentKind
import com.patronhubdevs.tube.data.db.SearchHistoryEntity
import com.patronhubdevs.tube.data.db.TubeDatabase
import com.patronhubdevs.tube.data.youtube.VideoSummary
import com.patronhubdevs.tube.nativecore.CoreEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

/** Everything stored on-device. Works fully offline. */
class LibraryRepository(
    private val db: TubeDatabase,
    private val engine: CoreEngine,
    private val guard: IndependentMediaGuard,
    private val retention: RetentionPolicy,
    private val time: TimeSource = TimeSource.System,
) {
    // ---------- Search history ----------
    fun searchHistory(): Flow<List<SearchHistoryEntity>> = db.searchHistory().recent()

    suspend fun recordSearch(rawQuery: String) {
        val text = engine.normalizeQuery(rawQuery)
        val key = engine.queryKey(rawQuery)
        if (text.isBlank() || key.isBlank()) return
        val existing = db.searchHistory().byKey(key)
        db.searchHistory().upsert(SearchHistoryEntity(id = existing?.id ?: 0, queryKey = key, queryText = text, lastUsedAt = time.nowMillis()))
        db.searchHistory().trim()
    }

    suspend fun deleteSearch(id: Long) = db.searchHistory().delete(id)
    suspend fun clearSearchHistory() = db.searchHistory().clear()

    // ---------- Bookmarks (YouTube) ----------
    fun bookmarks(): Flow<List<BookmarkEntity>> = db.bookmarks().all()
    fun isBookmarked(videoId: String): Flow<Boolean> = db.bookmarks().isBookmarked(videoId)

    suspend fun addBookmark(video: VideoSummary) {
        if (!engine.isValidVideoId(video.id)) return
        val now = time.nowMillis()
        db.bookmarks().insert(BookmarkEntity(video.id, video.title, video.channelTitle, video.thumbnailUrl, now, now))
    }

    suspend fun removeBookmark(videoId: String) = db.bookmarks().delete(videoId)

    // ---------- Recently opened ----------
    fun recentItems(): Flow<List<RecentItemEntity>> = db.recentItems().recent()

    suspend fun recordOpenedVideo(video: VideoSummary) = recordRecent(RecentKind.YOUTUBE_VIDEO, video.id, video.title, video.thumbnailUrl, isYouTube = true)
    suspend fun recordOpenedChannel(id: String, title: String, thumb: String?) = recordRecent(RecentKind.YOUTUBE_CHANNEL, id, title, thumb, isYouTube = true)
    suspend fun recordOpenedLocal(media: LocalMediaEntity) = recordRecent(RecentKind.LOCAL_MEDIA, media.id.toString(), media.displayName, null, isYouTube = false)

    private suspend fun recordRecent(kind: RecentKind, refId: String, title: String?, thumb: String?, isYouTube: Boolean) {
        val now = time.nowMillis()
        db.recentItems().upsert(
            RecentItemEntity("${kind.name}:$refId", kind, refId, title, thumb, if (isYouTube) now else null, now),
        )
        db.recentItems().trim()
    }

    suspend fun removeRecent(key: String) = db.recentItems().delete(key)
    suspend fun clearRecent() = db.recentItems().clear()

    // ---------- Retention (YouTube API data, 30 days) ----------
    data class SweepResult(val bookmarksStripped: Int, val recentsDeleted: Int)

    suspend fun applyRetention(): SweepResult {
        val cutoff = retention.metadataCutoffMillis()
        return SweepResult(db.bookmarks().stripExpiredMetadata(cutoff), db.recentItems().deleteExpiredYouTube(cutoff))
    }

    /** Bookmarks whose metadata should be refreshed from the API (online). */
    suspend fun bookmarkIdsNeedingRefresh(): List<String> = db.bookmarks().idsNeedingRefresh(retention.refreshCutoffMillis())

    /** Applies refreshed metadata; IDs missing from the API response (deleted/private) are stripped. */
    suspend fun applyBookmarkRefresh(requested: List<String>, fresh: List<VideoSummary>) {
        val now = time.nowMillis()
        val byId = fresh.associateBy { it.id }
        for (id in requested) {
            val v = byId[id]
            if (v != null) db.bookmarks().updateMetadata(id, v.title, v.channelTitle, v.thumbnailUrl, now)
            else db.bookmarks().updateMetadata(id, null, null, null, null)
        }
    }

    // ---------- Independent (local / authorized) media ----------
    fun localMedia(): Flow<List<LocalMediaEntity>> = db.localMedia().all()
    suspend fun localMediaById(id: Long): LocalMediaEntity? = db.localMedia().byId(id)
    suspend fun localMediaByUri(uri: String): LocalMediaEntity? = db.localMedia().byUri(uri)
    suspend fun insertLocalMedia(entity: LocalMediaEntity): Long = db.localMedia().insert(entity)
    suspend fun renameLocalMedia(id: Long, name: String) = db.localMedia().rename(id, name.trim().take(200).ifEmpty { "Untitled" })
    suspend fun setSubtitle(id: Long, uri: String?, mime: String?) = db.localMedia().setSubtitle(id, uri, mime)
    suspend fun deleteLocalMedia(id: Long) {
        // Explicit cleanup in addition to FK cascades (defence in depth).
        db.localPlaylists().deleteEntriesForMedia(id)
        db.playbackPositions().delete(id)
        db.localMedia().delete(id)
        db.recentItems().delete("${RecentKind.LOCAL_MEDIA.name}:$id")
    }

    /** Re-validates a stored row through the guard every time it is played (defence in depth). */
    fun toPlayable(entity: LocalMediaEntity): GuardResult =
        guard.check(entity.uri, entity.displayName, entity.id, entity.subtitleUri)

    fun toPlayable(row: LocalPlaylistItemRow): GuardResult =
        guard.check(row.uri, row.displayName, row.mediaId, row.subtitleUri)

    fun playableOrNull(entity: LocalMediaEntity): IndependentMedia? = (toPlayable(entity) as? GuardResult.Accepted)?.media

    // ---------- Local playlists ----------
    fun localPlaylists() = db.localPlaylists().allWithCounts()
    fun localPlaylist(id: Long) = db.localPlaylists().byId(id)
    fun localPlaylistItems(id: Long) = db.localPlaylists().items(id)

    suspend fun createLocalPlaylist(name: String): Long {
        val now = time.nowMillis()
        return db.localPlaylists().insert(LocalPlaylistEntity(name = name.trim().take(100).ifEmpty { "New playlist" }, createdAt = now, updatedAt = now))
    }

    suspend fun renameLocalPlaylist(id: Long, name: String) =
        db.localPlaylists().rename(id, name.trim().take(100).ifEmpty { "Playlist" }, time.nowMillis())

    suspend fun deleteLocalPlaylist(id: Long) = db.localPlaylists().delete(id)
    suspend fun addToLocalPlaylist(playlistId: Long, mediaId: Long) = db.localPlaylists().append(playlistId, mediaId, time.nowMillis())
    suspend fun removeLocalPlaylistEntry(entryId: Long) = db.localPlaylists().deleteEntry(entryId)

    // ---------- Playback positions (independent media only) ----------
    suspend fun position(mediaId: Long): PlaybackPositionEntity? = db.playbackPositions().get(mediaId)

    suspend fun savePosition(mediaId: Long, positionMs: Long, durationMs: Long) {
        // Finished (or nearly) -> forget, so next play starts at the beginning.
        if (durationMs > 0 && positionMs >= durationMs - 5_000) db.playbackPositions().delete(mediaId)
        else if (positionMs > 5_000) db.playbackPositions().upsert(PlaybackPositionEntity(mediaId, positionMs, durationMs, time.nowMillis()))
    }

    // ---------- Privacy: delete everything ----------
    suspend fun deleteAllLocalData() = withContext(Dispatchers.IO) {
        db.clearAllTables()
    }
}
