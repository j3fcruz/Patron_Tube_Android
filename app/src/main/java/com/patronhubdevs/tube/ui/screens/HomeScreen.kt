package com.patronhubdevs.tube.ui.screens

import com.patronhubdevs.tube.ui.components.ActionRow
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Subscriptions
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.patronhubdevs.tube.AppContainer
import com.patronhubdevs.tube.data.db.BookmarkEntity
import com.patronhubdevs.tube.data.db.RecentItemEntity
import com.patronhubdevs.tube.data.db.RecentKind
import com.patronhubdevs.tube.data.repo.AccountState
import com.patronhubdevs.tube.data.youtube.VideoSummary
import com.patronhubdevs.tube.ui.components.MessageView
import com.patronhubdevs.tube.ui.components.SectionHeader
import com.patronhubdevs.tube.ui.components.SourceTag
import com.patronhubdevs.tube.ui.components.VideoRow
import com.patronhubdevs.tube.ui.nav.NavActions
import com.patronhubdevs.tube.ui.nav.Routes
import com.patronhubdevs.tube.ui.tubeViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

class HomeViewModel(c: AppContainer) : ViewModel() {
    val recent: StateFlow<List<RecentItemEntity>> = c.library.recentItems().map { it.take(10) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val bookmarks: StateFlow<List<BookmarkEntity>> = c.library.bookmarks().map { it.take(10) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val account: StateFlow<AccountState> = c.account.state
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AccountState(null))
}

fun BookmarkEntity.toSummary() = VideoSummary(
    id = videoId,
    title = title ?: "Saved video (details refresh when online)",
    channelId = null,
    channelTitle = channelTitle,
    thumbnailUrl = thumbnailUrl,
    publishedAt = null,
    isLive = false,
)

fun recentRoute(item: RecentItemEntity): String = when (item.kind) {
    RecentKind.YOUTUBE_VIDEO -> Routes.video(item.refId)
    RecentKind.YOUTUBE_CHANNEL -> Routes.channel(item.refId)
    RecentKind.YOUTUBE_PLAYLIST -> Routes.ytPlaylist(item.refId, mine = false, title = item.title.orEmpty())
    RecentKind.LOCAL_MEDIA -> Routes.independentMedia(item.refId.toLongOrNull() ?: -1)
}

@Composable
fun HomeScreen(nav: NavActions) {
    val vm = tubeViewModel { HomeViewModel(it) }
    val recent by vm.recent.collectAsStateWithLifecycle()
    val bookmarks by vm.bookmarks.collectAsStateWithLifecycle()
    val account by vm.account.collectAsStateWithLifecycle()

    LazyColumn(Modifier.fillMaxSize()) {
        item("header") {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                Text("PatronHubDevs Tube", style = MaterialTheme.typography.headlineSmall)
                Text("Watch. Discover. Enjoy.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.height(12.dp))
                Surface(
                    shape = MaterialTheme.shapes.extraLarge,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { nav.tab(Routes.SEARCH) },
                ) {
                    Row(Modifier.padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Search, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.width(12.dp))
                        Text("Search YouTube videos, channels, playlists", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Spacer(Modifier.height(12.dp))
                ActionRow {
                    AssistChip(onClick = { nav.tab(Routes.EXPLORE) }, label = { Text("Trending") }, leadingIcon = { Icon(Icons.Filled.Explore, null, Modifier.size(18.dp)) })
                    AssistChip(
                        onClick = { if (account.isSignedIn) nav.open(Routes.SUBSCRIPTIONS) else nav.tab(Routes.ACCOUNT) },
                        label = { Text("Subscriptions") },
                        leadingIcon = { Icon(Icons.Filled.Subscriptions, null, Modifier.size(18.dp)) },
                    )
                    AssistChip(onClick = { nav.tab(Routes.LIBRARY) }, label = { Text("My media") }, leadingIcon = { Icon(Icons.Filled.VideoLibrary, null, Modifier.size(18.dp)) })
                }
            }
        }

        item("recent-h") { SectionHeader("Recently opened") }
        if (recent.isEmpty()) {
            item("recent-empty") { MessageView(Icons.Filled.History, "Nothing opened yet", "Videos, channels and your own media you open will appear here.") }
        } else {
            items(recent, key = { "r:" + it.key }) { item ->
                val isYouTube = item.kind != RecentKind.LOCAL_MEDIA
                    VideoRow(
                        video = VideoSummary(item.refId, item.title ?: "Untitled", null, null, item.thumbnailUrl, null, false),
                        meta = when (item.kind) {
                            RecentKind.YOUTUBE_VIDEO -> "YouTube video"
                            RecentKind.YOUTUBE_CHANNEL -> "YouTube channel"
                            RecentKind.YOUTUBE_PLAYLIST -> "YouTube playlist"
                            RecentKind.LOCAL_MEDIA -> "Your media"
                        },
                        onClick = { nav.open(recentRoute(item)) },
                        footer = { SourceTag(if (isYouTube) "YouTube" else "Library", isYouTube) },
                    )
            }
        }

        item("saved-h") { SectionHeader("Saved videos") }
        if (bookmarks.isEmpty()) {
            item("saved-empty") { MessageView(Icons.Filled.Bookmarks, "No saved videos", "Tap Save on any video to keep it here, even offline.") }
        } else {
            items(bookmarks, key = { "b:" + it.videoId }) { b ->
                VideoRow(b.toSummary(), onClick = { nav.open(Routes.video(b.videoId)) })
            }
        }
        item("bottom") { Spacer(Modifier.height(16.dp)) }
    }
}
