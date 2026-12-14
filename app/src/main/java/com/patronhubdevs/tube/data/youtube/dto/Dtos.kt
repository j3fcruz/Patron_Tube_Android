package com.patronhubdevs.tube.data.youtube.dto

import kotlinx.serialization.Serializable

// Wire models for YouTube Data API v3 (only the fields the app uses; unknown keys ignored).
// Numeric statistics are returned by the API as strings.

@Serializable data class PageInfo(val totalResults: Int? = null, val resultsPerPage: Int? = null)

@Serializable data class Thumbnail(val url: String? = null, val width: Int? = null, val height: Int? = null)

@Serializable data class Thumbnails(
    val default: Thumbnail? = null,
    val medium: Thumbnail? = null,
    val high: Thumbnail? = null,
    val standard: Thumbnail? = null,
)

@Serializable data class ResourceId(
    val kind: String? = null,
    val videoId: String? = null,
    val channelId: String? = null,
    val playlistId: String? = null,
)

@Serializable data class Snippet(
    val publishedAt: String? = null,
    val channelId: String? = null,
    val title: String? = null,
    val description: String? = null,
    val thumbnails: Thumbnails? = null,
    val channelTitle: String? = null,
    val liveBroadcastContent: String? = null,
    val customUrl: String? = null,
    val playlistId: String? = null,
    val position: Int? = null,
    val resourceId: ResourceId? = null,
    val videoOwnerChannelTitle: String? = null,
    val assignable: Boolean? = null,
    val categoryId: String? = null,
)

// search.list
@Serializable data class SearchListResponse(
    val nextPageToken: String? = null,
    val pageInfo: PageInfo? = null,
    val items: List<SearchItem> = emptyList(),
)
@Serializable data class SearchItem(val id: ResourceId? = null, val snippet: Snippet? = null)

// videos.list
@Serializable data class VideoListResponse(
    val nextPageToken: String? = null,
    val pageInfo: PageInfo? = null,
    val items: List<VideoItem> = emptyList(),
)
@Serializable data class VideoItem(
    val id: String,
    val snippet: Snippet? = null,
    val contentDetails: VideoContentDetails? = null,
    val statistics: VideoStatistics? = null,
    val status: VideoStatus? = null,
)
@Serializable data class VideoContentDetails(val duration: String? = null)
@Serializable data class VideoStatistics(
    val viewCount: String? = null,
    val likeCount: String? = null,
    val commentCount: String? = null,
)
@Serializable data class VideoStatus(
    val privacyStatus: String? = null,
    val embeddable: Boolean? = null,
    val madeForKids: Boolean? = null,
    val uploadStatus: String? = null,
)

// videoCategories.list
@Serializable data class VideoCategoryListResponse(val items: List<VideoCategoryItem> = emptyList())
@Serializable data class VideoCategoryItem(val id: String, val snippet: Snippet? = null)

// channels.list
@Serializable data class ChannelListResponse(val items: List<ChannelItem> = emptyList())
@Serializable data class ChannelItem(
    val id: String,
    val snippet: Snippet? = null,
    val statistics: ChannelStatistics? = null,
    val contentDetails: ChannelContentDetails? = null,
)
@Serializable data class ChannelStatistics(
    val subscriberCount: String? = null,
    val hiddenSubscriberCount: Boolean? = null,
    val videoCount: String? = null,
)
@Serializable data class ChannelContentDetails(val relatedPlaylists: RelatedPlaylists? = null)
@Serializable data class RelatedPlaylists(val uploads: String? = null)

// subscriptions
@Serializable data class SubscriptionListResponse(
    val nextPageToken: String? = null,
    val pageInfo: PageInfo? = null,
    val items: List<SubscriptionItem> = emptyList(),
)
@Serializable data class SubscriptionItem(val id: String, val snippet: Snippet? = null)
@Serializable data class SubscriptionInsertBody(val snippet: SubscriptionInsertSnippet)
@Serializable data class SubscriptionInsertSnippet(val resourceId: ResourceId)

// playlists
@Serializable data class PlaylistListResponse(
    val nextPageToken: String? = null,
    val pageInfo: PageInfo? = null,
    val items: List<PlaylistItemDto> = emptyList(),
)
@Serializable data class PlaylistItemDto(
    val id: String,
    val snippet: Snippet? = null,
    val contentDetails: PlaylistContentDetails? = null,
    val status: PlaylistStatus? = null,
)
@Serializable data class PlaylistContentDetails(val itemCount: Int? = null)
@Serializable data class PlaylistStatus(val privacyStatus: String? = null)
@Serializable data class PlaylistInsertBody(val snippet: PlaylistInsertSnippet, val status: PlaylistStatus)
@Serializable data class PlaylistInsertSnippet(val title: String, val description: String = "")

// playlistItems
@Serializable data class PlaylistItemListResponse(
    val nextPageToken: String? = null,
    val pageInfo: PageInfo? = null,
    val items: List<PlaylistEntryDto> = emptyList(),
)
@Serializable data class PlaylistEntryDto(
    val id: String,
    val snippet: Snippet? = null,
    val contentDetails: PlaylistEntryContentDetails? = null,
    val status: PlaylistStatus? = null,
)
@Serializable data class PlaylistEntryContentDetails(val videoId: String? = null, val videoPublishedAt: String? = null)
@Serializable data class PlaylistItemInsertBody(val snippet: PlaylistItemInsertSnippet)
@Serializable data class PlaylistItemInsertSnippet(val playlistId: String, val resourceId: ResourceId)
