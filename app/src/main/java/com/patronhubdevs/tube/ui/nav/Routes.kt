package com.patronhubdevs.tube.ui.nav

import android.net.Uri
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.ui.graphics.vector.ImageVector

object Routes {
    const val HOME = "home"
    const val SEARCH = "search"
    const val EXPLORE = "explore"
    const val PLAYLISTS = "playlists"
    const val LIBRARY = "library"
    const val ACCOUNT = "account"

    const val VIDEO = "video/{videoId}"
    const val PLAYER = "player/{videoId}"
    const val CHANNEL = "channel/{channelId}"
    const val YT_PLAYLIST = "ytplaylist/{playlistId}?mine={mine}&title={title}"
    const val SUBSCRIPTIONS = "subscriptions"
    const val LOCAL_PLAYLIST = "localplaylist/{id}"
    const val INDEPENDENT = "independent?media={media}&playlist={playlist}&index={index}"
    const val SETTINGS = "settings"
    const val DIAGNOSTICS = "diagnostics"
    const val API_KEY = "apikey"
    const val OAUTH_CLIENT = "oauthclient"
    const val ABOUT = "about"
    const val LICENSES = "licenses"
    const val PRIVACY = "privacy"

    private fun e(s: String) = Uri.encode(s)
    fun video(id: String) = "video/${e(id)}"
    fun player(id: String) = "player/${e(id)}"
    fun channel(id: String) = "channel/${e(id)}"
    fun ytPlaylist(id: String, mine: Boolean, title: String) = "ytplaylist/${e(id)}?mine=$mine&title=${e(title.take(120))}"
    fun localPlaylist(id: Long) = "localplaylist/$id"
    fun independentMedia(mediaId: Long) = "independent?media=$mediaId&playlist=-1&index=0"
    fun independentPlaylist(playlistId: Long, index: Int) = "independent?media=-1&playlist=$playlistId&index=$index"

    /** Screens that show a player take the whole window (no bottom bar). */
    val fullscreen = setOf(PLAYER, INDEPENDENT)
}

enum class TopTab(val route: String, val label: String, val icon: ImageVector) {
    Home(Routes.HOME, "Home", Icons.Filled.Home),
    Search(Routes.SEARCH, "Search", Icons.Filled.Search),
    Explore(Routes.EXPLORE, "Explore", Icons.Filled.Explore),
    Playlists(Routes.PLAYLISTS, "Playlists", Icons.AutoMirrored.Filled.PlaylistPlay),
    Library(Routes.LIBRARY, "Library", Icons.Filled.VideoLibrary),
    Account(Routes.ACCOUNT, "Account", Icons.Filled.AccountCircle),
}
