package com.patronhubdevs.tube.data.youtube

// Domain models shown in the UI. Every YouTube-sourced model is clearly YouTube API data and is
// subject to the 30-day retention policy when persisted (see RetentionPolicy).

data class Page<T>(val items: List<T>, val nextPageToken: String?, val totalResults: Int? = null)

enum class SearchType(val apiValue: String) { VIDEO("video"), CHANNEL("channel"), PLAYLIST("playlist") }

enum class SafeSearch(val apiValue: String) { NONE("none"), MODERATE("moderate"), STRICT("strict") }

enum class PlaylistPrivacy(val apiValue: String) { PRIVATE("private"), UNLISTED("unlisted"), PUBLIC("public") }

data class VideoSummary(
    val id: String,
    val title: String,
    val channelId: String?,
    val channelTitle: String?,
    val thumbnailUrl: String?,
    val publishedAt: String?,
    val isLive: Boolean,
)

data class VideoDetails(
    val summary: VideoSummary,
    val description: String,
    val durationSeconds: Long?,
    val viewCount: Long?,
    val likeCount: Long?,
    val embeddable: Boolean,
    val privacyStatus: String?,
    val madeForKids: Boolean?,
)

data class ChannelSummary(val id: String, val title: String, val description: String?, val thumbnailUrl: String?)

data class ChannelDetails(
    val id: String,
    val title: String,
    val description: String,
    val thumbnailUrl: String?,
    val customUrl: String?,
    /** null when the channel hides its subscriber count (must not be shown). */
    val subscriberCount: Long?,
    val videoCount: Long?,
    val uploadsPlaylistId: String?,
)

data class PlaylistSummary(
    val id: String,
    val title: String,
    val description: String?,
    val thumbnailUrl: String?,
    val channelTitle: String?,
    val itemCount: Int?,
    val privacyStatus: String?,
)

data class PlaylistEntry(
    val playlistItemId: String,
    val videoId: String?,
    val title: String,
    val channelTitle: String?,
    val thumbnailUrl: String?,
    val position: Int?,
)

data class SubscriptionInfo(
    val subscriptionId: String,
    val channelId: String,
    val title: String,
    val description: String?,
    val thumbnailUrl: String?,
)

data class VideoCategory(val id: String, val title: String)

sealed interface SearchResult {
    data class Video(val video: VideoSummary) : SearchResult
    data class Channel(val channel: ChannelSummary) : SearchResult
    data class Playlist(val playlist: PlaylistSummary) : SearchResult
}
