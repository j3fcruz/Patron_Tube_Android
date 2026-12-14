package com.patronhubdevs.tube.data.repo

import com.patronhubdevs.tube.core.net.TtlCache
import com.patronhubdevs.tube.core.quota.YouTubeOperation
import com.patronhubdevs.tube.core.youtube.YouTubeException
import com.patronhubdevs.tube.core.youtube.YouTubeFailure
import com.patronhubdevs.tube.data.youtube.ChannelDetails
import com.patronhubdevs.tube.data.youtube.Page
import com.patronhubdevs.tube.data.youtube.PlaylistEntry
import com.patronhubdevs.tube.data.youtube.PlaylistPrivacy
import com.patronhubdevs.tube.data.youtube.PlaylistSummary
import com.patronhubdevs.tube.data.youtube.SafeSearch
import com.patronhubdevs.tube.data.youtube.SearchResult
import com.patronhubdevs.tube.data.youtube.SearchType
import com.patronhubdevs.tube.data.youtube.SubscriptionInfo
import com.patronhubdevs.tube.data.youtube.VideoCategory
import com.patronhubdevs.tube.data.youtube.VideoDetails
import com.patronhubdevs.tube.data.youtube.VideoSummary
import com.patronhubdevs.tube.data.youtube.YouTubeApi
import com.patronhubdevs.tube.data.youtube.YouTubeMapper
import com.patronhubdevs.tube.data.youtube.YouTubeRemote
import com.patronhubdevs.tube.data.youtube.dto.PlaylistInsertBody
import com.patronhubdevs.tube.data.youtube.dto.PlaylistInsertSnippet
import com.patronhubdevs.tube.data.youtube.dto.PlaylistItemInsertBody
import com.patronhubdevs.tube.data.youtube.dto.PlaylistItemInsertSnippet
import com.patronhubdevs.tube.data.youtube.dto.PlaylistStatus
import com.patronhubdevs.tube.data.youtube.dto.ResourceId
import com.patronhubdevs.tube.data.youtube.dto.SubscriptionInsertBody
import com.patronhubdevs.tube.data.youtube.dto.SubscriptionInsertSnippet
import com.patronhubdevs.tube.nativecore.CoreEngine
import java.util.concurrent.TimeUnit

/**
 * YouTube operations exposed to ViewModels. All results are real API data — nothing is
 * fabricated, and there is no fallback "demo" data. Short-lived memory cache only.
 */
class YouTubeRepository(
    private val api: YouTubeApi,
    private val remote: YouTubeRemote,
    private val mapper: YouTubeMapper,
    private val engine: CoreEngine,
) {
    private val cache = TtlCache<String, Any>(maxEntries = 200, ttlMillis = TimeUnit.MINUTES.toMillis(5))

    fun clearCache() = cache.clear()

    @Suppress("UNCHECKED_CAST")
    private suspend fun <T : Any> cached(key: String, load: suspend () -> T): T =
        (cache.get(key) as T?) ?: load().also { cache.put(key, it) }

    // ---------------- Public data (API key) ----------------

    suspend fun search(
        rawQuery: String,
        type: SearchType,
        safeSearch: SafeSearch,
        regionCode: String?,
        pageToken: String?,
    ): Page<SearchResult> {
        val q = engine.normalizeQuery(rawQuery)
        if (q.isBlank()) throw YouTubeException(YouTubeFailure.BadRequest("empty query"))
        val key = "search|${engine.queryKey(q)}|$type|$safeSearch|$regionCode|$pageToken"
        return cached(key) {
            val r = remote.publicRead(YouTubeOperation.SEARCH_LIST, key) { apiKey ->
                api.search(q, type.apiValue, YouTubeApi.PAGE_SIZE, pageToken, safeSearch.apiValue, regionCode, apiKey)
            }
            Page(r.items.mapNotNull(mapper::searchItem), r.nextPageToken, r.pageInfo?.totalResults)
        }
    }

    suspend fun videoDetails(videoId: String): VideoDetails {
        if (!engine.isValidVideoId(videoId)) throw YouTubeException(YouTubeFailure.BadRequest("invalid video id"))
        return cached("video|$videoId") {
            videosByIds(listOf(videoId)).firstOrNull()
                ?: throw YouTubeException(YouTubeFailure.NotFound("videoNotFound"))
        }
    }

    /** Batch lookup (≤50 IDs per request, 1 unit each request). Missing IDs are simply absent. */
    suspend fun videosByIds(ids: List<String>): List<VideoDetails> {
        val valid = ids.filter(engine::isValidVideoId).distinct()
        return valid.chunked(50).flatMap { chunk ->
            val joined = chunk.joinToString(",")
            remote.publicRead(YouTubeOperation.VIDEOS_LIST, joined) { key -> api.videosById(joined, key) }
                .items.mapNotNull(mapper::video)
        }
    }

    suspend fun mostPopular(regionCode: String, categoryId: String?, pageToken: String?): Page<VideoDetails> {
        val key = "popular|$regionCode|$categoryId|$pageToken"
        return cached(key) {
            val r = remote.publicRead(YouTubeOperation.VIDEOS_LIST_MOST_POPULAR, key) { apiKey ->
                api.mostPopular(regionCode, categoryId, pageToken, YouTubeApi.PAGE_SIZE, apiKey)
            }
            Page(r.items.mapNotNull(mapper::video), r.nextPageToken, r.pageInfo?.totalResults)
        }
    }

    /**
     * Verifies a candidate API key with one cheap read (videoCategories, 1 quota unit). Throws
     * [YouTubeException] when Google rejects the key or the call cannot be completed.
     */
    suspend fun checkApiKey(candidate: String) {
        remote.publicReadWithKey(candidate, YouTubeOperation.VIDEO_CATEGORIES_LIST, "keycheck|${candidate.hashCode()}") { key ->
            api.videoCategories("US", key)
        }
    }

    suspend fun categories(regionCode: String): List<VideoCategory> = cached("categories|$regionCode") {
        remote.publicRead(YouTubeOperation.VIDEO_CATEGORIES_LIST, regionCode) { key -> api.videoCategories(regionCode, key) }
            .items.mapNotNull(mapper::category)
    }

    suspend fun channel(channelId: String): ChannelDetails = cached("channel|$channelId") {
        remote.publicRead(YouTubeOperation.CHANNELS_LIST, channelId) { key -> api.channelsById(channelId, key) }
            .items.firstOrNull()?.let(mapper::channel)
            ?: throw YouTubeException(YouTubeFailure.NotFound("channelNotFound"))
    }

    suspend fun channelPlaylists(channelId: String, pageToken: String?): Page<PlaylistSummary> {
        val key = "chpl|$channelId|$pageToken"
        return cached(key) {
            val r = remote.publicRead(YouTubeOperation.PLAYLISTS_LIST_CHANNEL, key) { apiKey ->
                api.playlistsOfChannel(channelId, pageToken, YouTubeApi.PAGE_SIZE, apiKey)
            }
            Page(r.items.map(mapper::playlist), r.nextPageToken, r.pageInfo?.totalResults)
        }
    }

    /** Public playlist (incl. a channel's uploads playlist) via API key. */
    suspend fun playlistItems(playlistId: String, pageToken: String?): Page<PlaylistEntry> {
        val key = "pli|$playlistId|$pageToken"
        return cached(key) {
            val r = remote.publicRead(YouTubeOperation.PLAYLIST_ITEMS_LIST, key) { apiKey ->
                api.playlistItems(playlistId, pageToken, YouTubeApi.PAGE_SIZE, apiKey, authorization = null)
            }
            Page(r.items.map(mapper::playlistEntry), r.nextPageToken, r.pageInfo?.totalResults)
        }
    }

    // ---------------- User data (OAuth youtube.readonly) ----------------

    /** The signed-in user's own channel (youtube.readonly), or null when the account has no YouTube channel. Never cached. */
    suspend fun myChannel(): ChannelDetails? =
        remote.authorizedRead(YouTubeOperation.CHANNELS_LIST_MINE, "mine") { auth -> api.myChannel(auth) }
            .items.firstOrNull()?.let(mapper::channel)

    suspend fun mySubscriptions(pageToken: String?): Page<SubscriptionInfo> {
        val r = remote.authorizedRead(YouTubeOperation.SUBSCRIPTIONS_LIST_MINE, "subs|$pageToken") { auth ->
            api.mySubscriptions(auth, pageToken, YouTubeApi.PAGE_SIZE)
        }
        return Page(r.items.mapNotNull(mapper::subscription), r.nextPageToken, r.pageInfo?.totalResults)
    }

    /** The user's subscription to [channelId], or null if not subscribed. */
    suspend fun subscriptionFor(channelId: String): SubscriptionInfo? =
        remote.authorizedRead(YouTubeOperation.SUBSCRIPTIONS_LIST_MINE, "subfor|$channelId") { auth ->
            api.mySubscriptions(auth, pageToken = null, maxResults = 1, forChannelId = channelId)
        }.items.firstNotNullOfOrNull(mapper::subscription)

    suspend fun myPlaylists(pageToken: String?): Page<PlaylistSummary> {
        val r = remote.authorizedRead(YouTubeOperation.PLAYLISTS_LIST_MINE, "mypl|$pageToken") { auth ->
            api.myPlaylists(auth, pageToken, YouTubeApi.PAGE_SIZE)
        }
        return Page(r.items.map(mapper::playlist), r.nextPageToken, r.pageInfo?.totalResults)
    }

    /** Items of the user's own (possibly private) playlist. */
    suspend fun myPlaylistItems(playlistId: String, pageToken: String?): Page<PlaylistEntry> {
        val r = remote.authorizedRead(YouTubeOperation.PLAYLIST_ITEMS_LIST_MINE, "mypli|$playlistId|$pageToken") { auth ->
            api.playlistItems(playlistId, pageToken, YouTubeApi.PAGE_SIZE, key = null, authorization = auth)
        }
        return Page(r.items.map(mapper::playlistEntry), r.nextPageToken, r.pageInfo?.totalResults)
    }

    // ---------------- Account changes (OAuth youtube) — explicit user confirmation required ----------------

    suspend fun subscribe(channelId: String): SubscriptionInfo {
        val body = SubscriptionInsertBody(SubscriptionInsertSnippet(ResourceId(kind = "youtube#channel", channelId = channelId)))
        val created = remote.authorizedWrite(YouTubeOperation.SUBSCRIPTIONS_INSERT) { auth -> api.insertSubscription(auth, body) }
        clearCache()
        return mapper.subscription(created) ?: SubscriptionInfo(created.id, channelId, "", null, null)
    }

    suspend fun unsubscribe(subscriptionId: String) {
        remote.authorizedWrite(YouTubeOperation.SUBSCRIPTIONS_DELETE) { auth -> api.deleteSubscription(auth, subscriptionId) }
        clearCache()
    }

    suspend fun createPlaylist(title: String, description: String, privacy: PlaylistPrivacy): PlaylistSummary {
        val cleanTitle = title.trim().take(150)
        if (cleanTitle.isEmpty()) throw YouTubeException(YouTubeFailure.BadRequest("title required"))
        val body = PlaylistInsertBody(PlaylistInsertSnippet(cleanTitle, description.trim().take(5000)), PlaylistStatus(privacy.apiValue))
        return mapper.playlist(remote.authorizedWrite(YouTubeOperation.PLAYLISTS_INSERT) { auth -> api.insertPlaylist(auth, body) })
    }

    suspend fun addToPlaylist(playlistId: String, videoId: String) {
        if (!engine.isValidVideoId(videoId)) throw YouTubeException(YouTubeFailure.BadRequest("invalid video id"))
        val body = PlaylistItemInsertBody(PlaylistItemInsertSnippet(playlistId, ResourceId(kind = "youtube#video", videoId = videoId)))
        remote.authorizedWrite(YouTubeOperation.PLAYLIST_ITEMS_INSERT) { auth -> api.insertPlaylistItem(auth, body) }
    }

    suspend fun removeFromPlaylist(playlistItemId: String) {
        remote.authorizedWrite(YouTubeOperation.PLAYLIST_ITEMS_DELETE) { auth -> api.deletePlaylistItem(auth, playlistItemId) }
    }

    fun summaryOf(details: VideoDetails): VideoSummary = details.summary
}
