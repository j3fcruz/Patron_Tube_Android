package com.patronhubdevs.tube.data.youtube

import com.patronhubdevs.tube.data.youtube.dto.ChannelItem
import com.patronhubdevs.tube.data.youtube.dto.PlaylistEntryDto
import com.patronhubdevs.tube.data.youtube.dto.PlaylistItemDto
import com.patronhubdevs.tube.data.youtube.dto.SearchItem
import com.patronhubdevs.tube.data.youtube.dto.SubscriptionItem
import com.patronhubdevs.tube.data.youtube.dto.Thumbnails
import com.patronhubdevs.tube.data.youtube.dto.VideoCategoryItem
import com.patronhubdevs.tube.data.youtube.dto.VideoItem
import com.patronhubdevs.tube.nativecore.CoreEngine

/** DTO -> domain. Drops items with missing/invalid IDs rather than inventing data. */
class YouTubeMapper(private val engine: CoreEngine) {

    fun bestThumbnail(t: Thumbnails?): String? =
        listOf(t?.high, t?.medium, t?.standard, t?.default)
            .firstNotNullOfOrNull { it?.url?.takeIf(::isHttpsUrl) }

    private fun isHttpsUrl(url: String) = url.startsWith("https://")

    fun searchItem(item: SearchItem): SearchResult? {
        val s = item.snippet ?: return null
        val id = item.id ?: return null
        return when (id.kind) {
            "youtube#video" -> id.videoId?.takeIf(engine::isValidVideoId)?.let {
                SearchResult.Video(
                    VideoSummary(
                        id = it,
                        title = s.title.orEmpty(),
                        channelId = s.channelId,
                        channelTitle = s.channelTitle,
                        thumbnailUrl = bestThumbnail(s.thumbnails),
                        publishedAt = s.publishedAt,
                        isLive = s.liveBroadcastContent == "live",
                    ),
                )
            }
            "youtube#channel" -> id.channelId?.let {
                SearchResult.Channel(ChannelSummary(it, s.channelTitle ?: s.title.orEmpty(), s.description, bestThumbnail(s.thumbnails)))
            }
            "youtube#playlist" -> id.playlistId?.let {
                SearchResult.Playlist(PlaylistSummary(it, s.title.orEmpty(), s.description, bestThumbnail(s.thumbnails), s.channelTitle, null, null))
            }
            else -> null
        }
    }

    fun video(item: VideoItem): VideoDetails? {
        if (!engine.isValidVideoId(item.id)) return null
        val s = item.snippet
        return VideoDetails(
            summary = VideoSummary(
                id = item.id,
                title = s?.title.orEmpty(),
                channelId = s?.channelId,
                channelTitle = s?.channelTitle,
                thumbnailUrl = bestThumbnail(s?.thumbnails),
                publishedAt = s?.publishedAt,
                isLive = s?.liveBroadcastContent == "live",
            ),
            description = s?.description.orEmpty(),
            durationSeconds = item.contentDetails?.duration?.let(engine::parseDurationSeconds),
            viewCount = item.statistics?.viewCount?.toLongOrNull(),
            likeCount = item.statistics?.likeCount?.toLongOrNull(),
            // Unknown embeddability is treated as embeddable; the player reports errors 101/150 if not.
            embeddable = item.status?.embeddable ?: true,
            privacyStatus = item.status?.privacyStatus,
            madeForKids = item.status?.madeForKids,
        )
    }

    fun channel(item: ChannelItem): ChannelDetails {
        val st = item.statistics
        return ChannelDetails(
            id = item.id,
            title = item.snippet?.title.orEmpty(),
            description = item.snippet?.description.orEmpty(),
            thumbnailUrl = bestThumbnail(item.snippet?.thumbnails),
            customUrl = item.snippet?.customUrl,
            subscriberCount = if (st?.hiddenSubscriberCount == true) null else st?.subscriberCount?.toLongOrNull(),
            videoCount = st?.videoCount?.toLongOrNull(),
            uploadsPlaylistId = item.contentDetails?.relatedPlaylists?.uploads,
        )
    }

    fun playlist(item: PlaylistItemDto) = PlaylistSummary(
        id = item.id,
        title = item.snippet?.title.orEmpty(),
        description = item.snippet?.description,
        thumbnailUrl = bestThumbnail(item.snippet?.thumbnails),
        channelTitle = item.snippet?.channelTitle,
        itemCount = item.contentDetails?.itemCount,
        privacyStatus = item.status?.privacyStatus,
    )

    fun playlistEntry(item: PlaylistEntryDto): PlaylistEntry {
        val videoId = (item.contentDetails?.videoId ?: item.snippet?.resourceId?.videoId)?.takeIf(engine::isValidVideoId)
        return PlaylistEntry(
            playlistItemId = item.id,
            videoId = videoId,
            title = item.snippet?.title.orEmpty(),
            channelTitle = item.snippet?.videoOwnerChannelTitle,
            thumbnailUrl = bestThumbnail(item.snippet?.thumbnails),
            position = item.snippet?.position,
        )
    }

    fun subscription(item: SubscriptionItem): SubscriptionInfo? {
        val s = item.snippet ?: return null
        val channelId = s.resourceId?.channelId ?: return null
        return SubscriptionInfo(item.id, channelId, s.title.orEmpty(), s.description, bestThumbnail(s.thumbnails))
    }

    fun category(item: VideoCategoryItem): VideoCategory? =
        item.snippet?.takeIf { it.assignable != false }?.title?.let { VideoCategory(item.id, it) }
}
