package com.patronhubdevs.tube.data.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/** User's own search history (not YouTube API data). Can be disabled and cleared in Settings. */
@Entity(tableName = "search_history", indices = [Index(value = ["queryKey"], unique = true)])
data class SearchHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val queryKey: String,
    val queryText: String,
    val lastUsedAt: Long,
)

/**
 * User bookmark of a YouTube video. The user's own data is [videoId], [note], [createdAt].
 * title/channelTitle/thumbnailUrl are YouTube API data: refreshed or stripped per RetentionPolicy.
 */
@Entity(tableName = "bookmarks")
data class BookmarkEntity(
    @PrimaryKey val videoId: String,
    val title: String?,
    val channelTitle: String?,
    val thumbnailUrl: String?,
    val metadataFetchedAt: Long?,
    val createdAt: Long,
    val note: String? = null,
)

enum class RecentKind { YOUTUBE_VIDEO, YOUTUBE_CHANNEL, YOUTUBE_PLAYLIST, LOCAL_MEDIA }

/** Recently opened items inside this app (app history, not YouTube watch history). */
@Entity(tableName = "recent_items", indices = [Index(value = ["openedAt"])])
data class RecentItemEntity(
    @PrimaryKey val key: String,
    val kind: RecentKind,
    val refId: String,
    val title: String?,
    val thumbnailUrl: String?,
    val metadataFetchedAt: Long?,
    val openedAt: Long,
)

enum class MediaOrigin { LOCAL_DOCUMENT, AUTHORIZED_REMOTE }

/** Independent (non-YouTube) media the user imported. Played only by the Media3 provider. */
@Entity(tableName = "local_media", indices = [Index(value = ["uri"], unique = true)])
data class LocalMediaEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val uri: String,
    val displayName: String,
    val mimeType: String?,
    val sizeBytes: Long?,
    val mediaKindCode: Int,
    val isVideo: Boolean,
    val origin: MediaOrigin,
    val subtitleUri: String? = null,
    val subtitleMimeType: String? = null,
    val addedAt: Long,
)

/** App-local playlists of independent media. Kept separate from YouTube playlists. */
@Entity(tableName = "local_playlists")
data class LocalPlaylistEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val createdAt: Long,
    val updatedAt: Long,
)

@Entity(
    tableName = "local_playlist_entries",
    foreignKeys = [
        ForeignKey(entity = LocalPlaylistEntity::class, parentColumns = ["id"], childColumns = ["playlistId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = LocalMediaEntity::class, parentColumns = ["id"], childColumns = ["mediaId"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("playlistId"), Index("mediaId")],
)
data class LocalPlaylistEntryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val playlistId: Long,
    val mediaId: Long,
    val position: Int,
)

@Entity(
    tableName = "playback_positions",
    foreignKeys = [ForeignKey(entity = LocalMediaEntity::class, parentColumns = ["id"], childColumns = ["mediaId"], onDelete = ForeignKey.CASCADE)],
)
data class PlaybackPositionEntity(
    @PrimaryKey val mediaId: Long,
    val positionMs: Long,
    val durationMs: Long,
    val updatedAt: Long,
)

/** Row for "local playlist with its media" queries. */
data class LocalPlaylistItemRow(
    val entryId: Long,
    val position: Int,
    val mediaId: Long,
    val displayName: String,
    val uri: String,
    val isVideo: Boolean,
    val origin: MediaOrigin,
    val subtitleUri: String?,
    val subtitleMimeType: String?,
)

data class LocalPlaylistWithCount(
    val id: Long,
    val name: String,
    val updatedAt: Long,
    val itemCount: Int,
)
