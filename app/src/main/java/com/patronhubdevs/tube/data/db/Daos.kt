package com.patronhubdevs.tube.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface SearchHistoryDao {
    @Query("SELECT * FROM search_history ORDER BY lastUsedAt DESC LIMIT :limit")
    fun recent(limit: Int = 20): Flow<List<SearchHistoryEntity>>

    @Query("SELECT * FROM search_history WHERE queryKey = :key LIMIT 1")
    suspend fun byKey(key: String): SearchHistoryEntity?

    @Upsert
    suspend fun upsert(entry: SearchHistoryEntity)

    @Query("DELETE FROM search_history WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM search_history")
    suspend fun clear()

    /** Keep the table bounded. */
    @Query("DELETE FROM search_history WHERE id NOT IN (SELECT id FROM search_history ORDER BY lastUsedAt DESC LIMIT :keep)")
    suspend fun trim(keep: Int = 100)
}

@Dao
interface BookmarkDao {
    @Query("SELECT * FROM bookmarks ORDER BY createdAt DESC")
    fun all(): Flow<List<BookmarkEntity>>

    @Query("SELECT EXISTS(SELECT 1 FROM bookmarks WHERE videoId = :videoId)")
    fun isBookmarked(videoId: String): Flow<Boolean>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(bookmark: BookmarkEntity)

    @Query("DELETE FROM bookmarks WHERE videoId = :videoId")
    suspend fun delete(videoId: String)

    @Query("DELETE FROM bookmarks")
    suspend fun clear()

    @Query("SELECT videoId FROM bookmarks WHERE metadataFetchedAt IS NULL OR metadataFetchedAt < :refreshCutoff")
    suspend fun idsNeedingRefresh(refreshCutoff: Long): List<String>

    @Query("UPDATE bookmarks SET title = :title, channelTitle = :channelTitle, thumbnailUrl = :thumbnailUrl, metadataFetchedAt = :fetchedAt WHERE videoId = :videoId")
    suspend fun updateMetadata(videoId: String, title: String?, channelTitle: String?, thumbnailUrl: String?, fetchedAt: Long?)

    /** Retention: strip expired YouTube metadata, keep the user's bookmark. Returns rows changed. */
    @Query("UPDATE bookmarks SET title = NULL, channelTitle = NULL, thumbnailUrl = NULL, metadataFetchedAt = NULL WHERE metadataFetchedAt IS NOT NULL AND metadataFetchedAt < :cutoff")
    suspend fun stripExpiredMetadata(cutoff: Long): Int
}

@Dao
interface RecentItemDao {
    @Query("SELECT * FROM recent_items ORDER BY openedAt DESC LIMIT :limit")
    fun recent(limit: Int = 30): Flow<List<RecentItemEntity>>

    @Upsert
    suspend fun upsert(item: RecentItemEntity)

    @Query("DELETE FROM recent_items WHERE `key` = :key")
    suspend fun delete(key: String)

    @Query("DELETE FROM recent_items")
    suspend fun clear()

    /** Retention: YouTube entries older than the cutoff are removed entirely. */
    @Query("DELETE FROM recent_items WHERE kind != 'LOCAL_MEDIA' AND (metadataFetchedAt IS NULL OR metadataFetchedAt < :cutoff)")
    suspend fun deleteExpiredYouTube(cutoff: Long): Int

    @Query("DELETE FROM recent_items WHERE `key` NOT IN (SELECT `key` FROM recent_items ORDER BY openedAt DESC LIMIT :keep)")
    suspend fun trim(keep: Int = 200)
}

@Dao
interface LocalMediaDao {
    @Query("SELECT * FROM local_media ORDER BY addedAt DESC")
    fun all(): Flow<List<LocalMediaEntity>>

    @Query("SELECT * FROM local_media WHERE id = :id")
    suspend fun byId(id: Long): LocalMediaEntity?

    @Query("SELECT * FROM local_media WHERE uri = :uri LIMIT 1")
    suspend fun byUri(uri: String): LocalMediaEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(media: LocalMediaEntity): Long

    @Query("UPDATE local_media SET subtitleUri = :subtitleUri, subtitleMimeType = :mime WHERE id = :id")
    suspend fun setSubtitle(id: Long, subtitleUri: String?, mime: String?)

    @Query("UPDATE local_media SET displayName = :name WHERE id = :id")
    suspend fun rename(id: Long, name: String)

    @Query("DELETE FROM local_media WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM local_media")
    suspend fun clear()
}

@Dao
abstract class LocalPlaylistDao {
    @Query(
        """SELECT p.id AS id, p.name AS name, p.updatedAt AS updatedAt,
           (SELECT COUNT(*) FROM local_playlist_entries e WHERE e.playlistId = p.id) AS itemCount
           FROM local_playlists p ORDER BY p.updatedAt DESC""",
    )
    abstract fun allWithCounts(): Flow<List<LocalPlaylistWithCount>>

    @Query("SELECT * FROM local_playlists WHERE id = :id")
    abstract fun byId(id: Long): Flow<LocalPlaylistEntity?>

    @Insert
    abstract suspend fun insert(playlist: LocalPlaylistEntity): Long

    @Query("UPDATE local_playlists SET name = :name, updatedAt = :now WHERE id = :id")
    abstract suspend fun rename(id: Long, name: String, now: Long)

    @Query("UPDATE local_playlists SET updatedAt = :now WHERE id = :id")
    abstract suspend fun touch(id: Long, now: Long)

    @Query("DELETE FROM local_playlists WHERE id = :id")
    abstract suspend fun delete(id: Long)

    @Query(
        """SELECT e.id AS entryId, e.position AS position, m.id AS mediaId, m.displayName AS displayName,
           m.uri AS uri, m.isVideo AS isVideo, m.origin AS origin, m.subtitleUri AS subtitleUri,
           m.subtitleMimeType AS subtitleMimeType
           FROM local_playlist_entries e JOIN local_media m ON m.id = e.mediaId
           WHERE e.playlistId = :playlistId ORDER BY e.position ASC""",
    )
    abstract fun items(playlistId: Long): Flow<List<LocalPlaylistItemRow>>

    @Query("SELECT COALESCE(MAX(position), -1) FROM local_playlist_entries WHERE playlistId = :playlistId")
    abstract suspend fun maxPosition(playlistId: Long): Int

    @Insert
    abstract suspend fun insertEntry(entry: LocalPlaylistEntryEntity): Long

    @Query("DELETE FROM local_playlist_entries WHERE id = :entryId")
    abstract suspend fun deleteEntry(entryId: Long)

    @Query("DELETE FROM local_playlist_entries WHERE mediaId = :mediaId")
    abstract suspend fun deleteEntriesForMedia(mediaId: Long)

    @Transaction
    open suspend fun append(playlistId: Long, mediaId: Long, now: Long) {
        insertEntry(LocalPlaylistEntryEntity(playlistId = playlistId, mediaId = mediaId, position = maxPosition(playlistId) + 1))
        touch(playlistId, now)
    }
}

@Dao
interface PlaybackPositionDao {
    @Query("SELECT * FROM playback_positions WHERE mediaId = :mediaId")
    suspend fun get(mediaId: Long): PlaybackPositionEntity?

    @Upsert
    suspend fun upsert(position: PlaybackPositionEntity)

    @Query("DELETE FROM playback_positions WHERE mediaId = :mediaId")
    suspend fun delete(mediaId: Long)

    @Query("DELETE FROM playback_positions")
    suspend fun clear()
}
