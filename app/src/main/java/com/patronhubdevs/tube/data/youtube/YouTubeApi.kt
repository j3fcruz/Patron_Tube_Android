package com.patronhubdevs.tube.data.youtube

import com.patronhubdevs.tube.data.youtube.dto.ChannelListResponse
import com.patronhubdevs.tube.data.youtube.dto.PlaylistInsertBody
import com.patronhubdevs.tube.data.youtube.dto.PlaylistItemDto
import com.patronhubdevs.tube.data.youtube.dto.PlaylistItemInsertBody
import com.patronhubdevs.tube.data.youtube.dto.PlaylistEntryDto
import com.patronhubdevs.tube.data.youtube.dto.PlaylistItemListResponse
import com.patronhubdevs.tube.data.youtube.dto.PlaylistListResponse
import com.patronhubdevs.tube.data.youtube.dto.SearchListResponse
import com.patronhubdevs.tube.data.youtube.dto.SubscriptionInsertBody
import com.patronhubdevs.tube.data.youtube.dto.SubscriptionItem
import com.patronhubdevs.tube.data.youtube.dto.SubscriptionListResponse
import com.patronhubdevs.tube.data.youtube.dto.VideoCategoryListResponse
import com.patronhubdevs.tube.data.youtube.dto.VideoListResponse
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.Query

/**
 * YouTube Data API v3 — https://developers.google.com/youtube/v3/docs
 * Base URL: https://www.googleapis.com/youtube/v3/
 *
 * Auth: public reads pass `key` (API key); account operations pass `Authorization: Bearer`.
 * Null @Query / @Header values are omitted by Retrofit. Quota costs: see YouTubeOperation.
 */
interface YouTubeApi {

    @GET("search")
    suspend fun search(
        @Query("q") query: String,
        @Query("type") type: String,
        @Query("maxResults") maxResults: Int,
        @Query("pageToken") pageToken: String?,
        @Query("safeSearch") safeSearch: String,
        @Query("regionCode") regionCode: String?,
        @Query("key") key: String?,
        @Query("part") part: String = "snippet",
    ): Response<SearchListResponse>

    @GET("videos")
    suspend fun videosById(
        @Query("id") ids: String,
        @Query("key") key: String?,
        @Query("part") part: String = "snippet,contentDetails,statistics,status",
        @Query("maxResults") maxResults: Int = 50,
    ): Response<VideoListResponse>

    @GET("videos")
    suspend fun mostPopular(
        @Query("regionCode") regionCode: String,
        @Query("videoCategoryId") categoryId: String?,
        @Query("pageToken") pageToken: String?,
        @Query("maxResults") maxResults: Int,
        @Query("key") key: String?,
        @Query("chart") chart: String = "mostPopular",
        @Query("part") part: String = "snippet,contentDetails,statistics",
    ): Response<VideoListResponse>

    @GET("videoCategories")
    suspend fun videoCategories(
        @Query("regionCode") regionCode: String,
        @Query("key") key: String?,
        @Query("part") part: String = "snippet",
    ): Response<VideoCategoryListResponse>

    @GET("channels")
    suspend fun channelsById(
        @Query("id") ids: String,
        @Query("key") key: String?,
        @Query("part") part: String = "snippet,statistics,contentDetails",
    ): Response<ChannelListResponse>

    @GET("playlists")
    suspend fun playlistsOfChannel(
        @Query("channelId") channelId: String,
        @Query("pageToken") pageToken: String?,
        @Query("maxResults") maxResults: Int,
        @Query("key") key: String?,
        @Query("part") part: String = "snippet,contentDetails,status",
    ): Response<PlaylistListResponse>

    @GET("playlistItems")
    suspend fun playlistItems(
        @Query("playlistId") playlistId: String,
        @Query("pageToken") pageToken: String?,
        @Query("maxResults") maxResults: Int,
        @Query("key") key: String?,
        @Header("Authorization") authorization: String?,
        @Query("part") part: String = "snippet,contentDetails,status",
    ): Response<PlaylistItemListResponse>

    // ---- Authorized (OAuth) ------------------------------------------------------------------

    @GET("channels")
    suspend fun myChannel(
        @Header("Authorization") authorization: String,
        @Query("mine") mine: Boolean = true,
        @Query("part") part: String = "snippet,contentDetails,statistics",
    ): Response<ChannelListResponse>

    @GET("subscriptions")
    suspend fun mySubscriptions(
        @Header("Authorization") authorization: String,
        @Query("pageToken") pageToken: String?,
        @Query("maxResults") maxResults: Int,
        @Query("forChannelId") forChannelId: String? = null,
        @Query("order") order: String = "alphabetical",
        @Query("mine") mine: Boolean = true,
        @Query("part") part: String = "snippet",
    ): Response<SubscriptionListResponse>

    @POST("subscriptions")
    suspend fun insertSubscription(
        @Header("Authorization") authorization: String,
        @Body body: SubscriptionInsertBody,
        @Query("part") part: String = "snippet",
    ): Response<SubscriptionItem>

    @DELETE("subscriptions")
    suspend fun deleteSubscription(
        @Header("Authorization") authorization: String,
        @Query("id") subscriptionId: String,
    ): Response<Unit>

    @GET("playlists")
    suspend fun myPlaylists(
        @Header("Authorization") authorization: String,
        @Query("pageToken") pageToken: String?,
        @Query("maxResults") maxResults: Int,
        @Query("mine") mine: Boolean = true,
        @Query("part") part: String = "snippet,contentDetails,status",
    ): Response<PlaylistListResponse>

    @POST("playlists")
    suspend fun insertPlaylist(
        @Header("Authorization") authorization: String,
        @Body body: PlaylistInsertBody,
        @Query("part") part: String = "snippet,status",
    ): Response<PlaylistItemDto>

    @POST("playlistItems")
    suspend fun insertPlaylistItem(
        @Header("Authorization") authorization: String,
        @Body body: PlaylistItemInsertBody,
        @Query("part") part: String = "snippet",
    ): Response<PlaylistEntryDto>

    @DELETE("playlistItems")
    suspend fun deletePlaylistItem(
        @Header("Authorization") authorization: String,
        @Query("id") playlistItemId: String,
    ): Response<Unit>

    companion object {
        const val BASE_URL = "https://www.googleapis.com/youtube/v3/"
        const val PAGE_SIZE = 25
    }
}
