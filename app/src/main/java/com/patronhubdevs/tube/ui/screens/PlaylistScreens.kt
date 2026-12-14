package com.patronhubdevs.tube.ui.screens

import com.patronhubdevs.tube.ui.components.ButtonIconGap
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RemoveCircleOutline
import androidx.compose.material.icons.filled.Subscriptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.patronhubdevs.tube.AppContainer
import com.patronhubdevs.tube.core.youtube.YouTubeException
import com.patronhubdevs.tube.data.auth.AuthorizationOutcome
import com.patronhubdevs.tube.data.db.LocalPlaylistItemRow
import com.patronhubdevs.tube.data.db.LocalPlaylistWithCount
import com.patronhubdevs.tube.data.repo.AccountState
import com.patronhubdevs.tube.data.youtube.PlaylistEntry
import com.patronhubdevs.tube.data.youtube.PlaylistPrivacy
import com.patronhubdevs.tube.data.youtube.PlaylistSummary
import com.patronhubdevs.tube.data.youtube.SubscriptionInfo
import com.patronhubdevs.tube.data.youtube.VideoSummary
import com.patronhubdevs.tube.ui.actionMessage
import com.patronhubdevs.tube.ui.components.ChannelRow
import com.patronhubdevs.tube.ui.components.ConfirmDialog
import com.patronhubdevs.tube.ui.components.MessageView
import com.patronhubdevs.tube.ui.components.PlaylistRow
import com.patronhubdevs.tube.ui.components.SourceTag
import com.patronhubdevs.tube.ui.components.TubeTopBar
import com.patronhubdevs.tube.ui.components.VideoRow
import com.patronhubdevs.tube.ui.components.YouTubeAttribution
import com.patronhubdevs.tube.ui.components.pagedFooter
import com.patronhubdevs.tube.ui.nav.NavActions
import com.patronhubdevs.tube.ui.nav.Routes
import com.patronhubdevs.tube.ui.paging.PagedState
import com.patronhubdevs.tube.ui.paging.Pager
import com.patronhubdevs.tube.data.youtube.ChannelSummary
import com.patronhubdevs.tube.ui.theme.MetaTextStyle
import com.patronhubdevs.tube.ui.tubeViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

// ---------------------------------------------------------------------------------------------
// Playlists tab: YouTube playlists (account) and Local playlists (device), clearly separated.
// ---------------------------------------------------------------------------------------------

@OptIn(ExperimentalCoroutinesApi::class)
class PlaylistsViewModel(private val c: AppContainer) : ViewModel() {
    val account: StateFlow<AccountState> = c.account.state.stateIn(viewModelScope, SharingStarted.Eagerly, AccountState(null))
    private val ytPager = MutableStateFlow<Pager<PlaylistSummary>?>(null)
    val youTube: StateFlow<PagedState<PlaylistSummary>?> = ytPager.flatMapLatest { it?.state ?: flowOf(null) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val local: StateFlow<List<LocalPlaylistWithCount>> = c.library.localPlaylists()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val messages = MutableSharedFlow<String>(extraBufferCapacity = 4)

    /** Loads YouTube playlists only if the user already granted access (no surprise consent prompt). */
    fun loadYouTubeIfAuthorized() {
        if (ytPager.value != null || !account.value.canReadYouTube) return
        ytPager.value = Pager<PlaylistSummary>(viewModelScope, { it.id }) { t -> c.youTube.myPlaylists(t) }.also { it.refresh() }
    }

    fun connectYouTube() = viewModelScope.launch {
        when (val outcome = c.account.authorizeRead()) {
            AuthorizationOutcome.Granted -> { ytPager.value = null; loadYouTubeIfAuthorizedAfterGrant() }
            AuthorizationOutcome.NotSignedIn -> messages.tryEmit("Sign in on the Account tab first.")
            is AuthorizationOutcome.Failed -> messages.tryEmit(outcome.reason)
            else -> messages.tryEmit("YouTube permission was not granted.")
        }
    }

    private fun loadYouTubeIfAuthorizedAfterGrant() {
        ytPager.value = Pager<PlaylistSummary>(viewModelScope, { it.id }) { t -> c.youTube.myPlaylists(t) }.also { it.refresh() }
    }

    fun loadMore() = ytPager.value?.loadMore()
    fun retry() = ytPager.value?.retry()

    fun createYouTubePlaylist(title: String, privacy: PlaylistPrivacy) = viewModelScope.launch {
        if (c.account.authorizeManage() != AuthorizationOutcome.Granted) { messages.tryEmit("YouTube permission was not granted."); return@launch }
        try {
            c.youTube.createPlaylist(title, "", privacy)
            messages.tryEmit("Playlist created on YouTube")
            loadYouTubeIfAuthorizedAfterGrant()
        } catch (e: YouTubeException) {
            messages.tryEmit(actionMessage(e, "Couldn't create playlist"))
        }
    }

    fun createLocal(name: String) = viewModelScope.launch { c.library.createLocalPlaylist(name) }
    fun deleteLocal(id: Long) = viewModelScope.launch { c.library.deleteLocalPlaylist(id) }
    fun renameLocal(id: Long, name: String) = viewModelScope.launch { c.library.renameLocalPlaylist(id, name) }
}

@Composable
fun PlaylistsScreen(nav: NavActions) {
    val vm = tubeViewModel { PlaylistsViewModel(it) }
    val account by vm.account.collectAsStateWithLifecycle()
    val yt by vm.youTube.collectAsStateWithLifecycle()
    val local by vm.local.collectAsStateWithLifecycle()
    var segment by rememberSaveable { mutableIntStateOf(0) }
    var createDialog by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<LocalPlaylistWithCount?>(null) }
    var deleteTarget by remember { mutableStateOf<LocalPlaylistWithCount?>(null) }
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(Unit) { vm.messages.collect { snackbar.showSnackbar(it) } }
    LaunchedEffect(account.canReadYouTube) { vm.loadYouTubeIfAuthorized() }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            TubeTopBar("Playlists")
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                SegmentedButton(segment == 0, { segment = 0 }, SegmentedButtonDefaults.itemShape(0, 2)) { Text("YouTube") }
                SegmentedButton(segment == 1, { segment = 1 }, SegmentedButtonDefaults.itemShape(1, 2)) { Text("On this device") }
            }
            LazyColumn(Modifier.fillMaxSize()) {
                if (segment == 0) {
                    when {
                        !account.isSignedIn -> item { MessageView(Icons.Filled.Lock, "Sign in to see your YouTube playlists", "Signing in is optional; everything else works without it.", actionLabel = "Go to Account", onAction = { nav.tab(Routes.ACCOUNT) }) }
                        !account.canReadYouTube -> item { MessageView(Icons.AutoMirrored.Filled.PlaylistPlay, "Connect YouTube", "Allow read access to list your YouTube playlists.", actionLabel = "Connect", onAction = { vm.connectYouTube() }) }
                        else -> {
                            item { Row(Modifier.padding(16.dp)) { SourceTag("Your YouTube account", true) } }
                            yt?.let { s ->
                                items(s.items, key = { it.id }) { p -> PlaylistRow(p, onClick = { nav.open(Routes.ytPlaylist(p.id, true, p.title)) }) }
                                pagedFooter(s, { vm.loadMore() }, { vm.retry() }, onAuthorize = { vm.connectYouTube() }, emptyTitle = "No YouTube playlists", emptyBody = "Create one with the button below.")
                            }
                            item { YouTubeAttribution() }
                        }
                    }
                } else {
                    item { Row(Modifier.padding(16.dp)) { SourceTag("Stored only on this device", false) } }
                    if (local.isEmpty()) {
                        item { MessageView(Icons.AutoMirrored.Filled.PlaylistPlay, "No local playlists", "Group your own media into playlists that work offline.") }
                    }
                    items(local, key = { "l:" + it.id }) { p ->
                        Row(
                            Modifier.fillMaxWidth().clickable { nav.open(Routes.localPlaylist(p.id)) }.padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.AutoMirrored.Filled.PlaylistPlay, null, tint = MaterialTheme.colorScheme.tertiary)
                            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                                Text(p.name, style = MaterialTheme.typography.titleSmall)
                                Text("${p.itemCount} items", style = MetaTextStyle)
                            }
                            IconButton(onClick = { renameTarget = p }) { Icon(Icons.Filled.Edit, "Rename ${p.name}") }
                            IconButton(onClick = { deleteTarget = p }) { Icon(Icons.Filled.Delete, "Delete ${p.name}") }
                        }
                    }
                }
            }
        }
        val canCreate = segment == 1 || account.canReadYouTube
        if (canCreate) {
            ExtendedFloatingActionButton(
                onClick = { createDialog = true },
                icon = { Icon(Icons.Filled.Add, null) },
                text = { Text("New playlist") },
                modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
            )
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
    }

    if (createDialog) {
        NameDialog(
            title = if (segment == 0) "New YouTube playlist (private)" else "New local playlist",
            confirm = "Create",
            onDismiss = { createDialog = false },
        ) { name -> if (segment == 0) vm.createYouTubePlaylist(name, PlaylistPrivacy.PRIVATE) else vm.createLocal(name) }
    }
    renameTarget?.let { t -> NameDialog("Rename playlist", "Save", initial = t.name, onDismiss = { renameTarget = null }) { vm.renameLocal(t.id, it) } }
    deleteTarget?.let { t ->
        ConfirmDialog("Delete “${t.name}”?", "The playlist is removed from this device. Your media files are not deleted.", "Delete", onConfirm = { vm.deleteLocal(t.id) }, onDismiss = { deleteTarget = null })
    }
}

@Composable
fun NameDialog(title: String, confirm: String, initial: String = "", onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var text by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { OutlinedTextField(text, { text = it.take(150) }, singleLine = true, label = { Text("Name") }) },
        confirmButton = { Button(enabled = text.isNotBlank(), onClick = { onConfirm(text.trim()); onDismiss() }) { Text(confirm) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

// ---------------------------------------------------------------------------------------------
// YouTube playlist detail (public via API key, or the user's own via OAuth).
// ---------------------------------------------------------------------------------------------

class YouTubePlaylistViewModel(private val c: AppContainer, val playlistId: String, val mine: Boolean) : ViewModel() {
    val pager = Pager<PlaylistEntry>(viewModelScope, { it.playlistItemId }) { t ->
        if (mine) c.youTube.myPlaylistItems(playlistId, t) else c.youTube.playlistItems(playlistId, t)
    }.also { it.refresh() }
    val messages = MutableSharedFlow<String>(extraBufferCapacity = 4)

    /** Called only after explicit confirmation. */
    fun remove(entry: PlaylistEntry) = viewModelScope.launch {
        if (c.account.authorizeManage() != AuthorizationOutcome.Granted) { messages.tryEmit("YouTube permission was not granted."); return@launch }
        try {
            c.youTube.removeFromPlaylist(entry.playlistItemId)
            pager.removeWhere { it.playlistItemId == entry.playlistItemId }
            messages.tryEmit("Removed from playlist")
        } catch (e: YouTubeException) {
            messages.tryEmit(actionMessage(e, "Couldn't remove"))
        }
    }

    fun authorize() = viewModelScope.launch {
        if (c.account.authorizeRead() == AuthorizationOutcome.Granted) pager.refresh()
    }
}

@Composable
fun YouTubePlaylistScreen(playlistId: String, mine: Boolean, title: String, nav: NavActions) {
    val vm = tubeViewModel(key = "ytpl:$playlistId:$mine") { YouTubePlaylistViewModel(it, playlistId, mine) }
    val state by vm.pager.state.collectAsStateWithLifecycle()
    var removeTarget by remember { mutableStateOf<PlaylistEntry?>(null) }
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(Unit) { vm.messages.collect { snackbar.showSnackbar(it) } }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            TubeTopBar(title.ifBlank { "Playlist" }, onBack = nav::back)
            LazyColumn(Modifier.fillMaxSize()) {
                items(state.items, key = { it.playlistItemId }) { e ->
                    val id = e.videoId
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f)) {
                            VideoRow(
                                VideoSummary(id ?: "", e.title.ifBlank { "Unavailable video" }, null, e.channelTitle, e.thumbnailUrl, null, false),
                                onClick = { if (id != null) nav.open(Routes.video(id)) },
                            )
                        }
                        if (mine) IconButton(onClick = { removeTarget = e }) { Icon(Icons.Filled.RemoveCircleOutline, "Remove ${e.title.ifBlank { "video" }} from playlist") }
                    }
                }
                pagedFooter(state, { vm.pager.loadMore() }, { vm.pager.retry() }, onAuthorize = { vm.authorize() }, emptyTitle = "This playlist is empty")
                item { YouTubeAttribution() }
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
    }
    removeTarget?.let { e ->
        ConfirmDialog("Remove from YouTube playlist?", "“${e.title}” will be removed from this playlist on your YouTube account.", "Remove", onConfirm = { vm.remove(e) }, onDismiss = { removeTarget = null })
    }
}

// ---------------------------------------------------------------------------------------------
// Subscriptions (OAuth youtube.readonly).
// ---------------------------------------------------------------------------------------------

class SubscriptionsViewModel(private val c: AppContainer) : ViewModel() {
    val pager = Pager<SubscriptionInfo>(viewModelScope, { it.subscriptionId }) { t -> c.youTube.mySubscriptions(t) }
    val account: StateFlow<AccountState> = c.account.state.stateIn(viewModelScope, SharingStarted.Eagerly, AccountState(null))
    val messages = MutableSharedFlow<String>(extraBufferCapacity = 4)

    fun start() {
        if (account.value.canReadYouTube) pager.refresh()
    }

    fun connect() = viewModelScope.launch {
        when (val outcome = c.account.authorizeRead()) {
            AuthorizationOutcome.Granted -> pager.refresh()
            AuthorizationOutcome.NotSignedIn -> messages.tryEmit("Sign in on the Account tab first.")
            is AuthorizationOutcome.Failed -> messages.tryEmit(outcome.reason)
            else -> messages.tryEmit("YouTube permission was not granted.")
        }
    }
}

@Composable
fun SubscriptionsScreen(nav: NavActions) {
    val vm = tubeViewModel { SubscriptionsViewModel(it) }
    val account by vm.account.collectAsStateWithLifecycle()
    val state by vm.pager.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(Unit) { vm.messages.collect { snackbar.showSnackbar(it) } }
    LaunchedEffect(account.canReadYouTube) { if (!state.loadedOnce) vm.start() }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            TubeTopBar("Subscriptions", onBack = nav::back)
            LazyColumn(Modifier.fillMaxSize()) {
                when {
                    !account.isSignedIn -> item { MessageView(Icons.Filled.Subscriptions, "Sign in to see subscriptions", "Your YouTube subscriptions appear here after you sign in and allow access.", actionLabel = "Go to Account", onAction = { nav.tab(Routes.ACCOUNT) }) }
                    !account.canReadYouTube && !state.loadedOnce -> item { MessageView(Icons.Filled.Subscriptions, "Connect YouTube", "Allow read-only access to list the channels you subscribe to.", actionLabel = "Connect", onAction = { vm.connect() }) }
                    else -> {
                        items(state.items, key = { it.subscriptionId }) { s ->
                            ChannelRow(ChannelSummary(s.channelId, s.title, s.description, s.thumbnailUrl), onClick = { nav.open(Routes.channel(s.channelId)) })
                        }
                        pagedFooter(state, { vm.pager.loadMore() }, { vm.pager.retry() }, onAuthorize = { vm.connect() }, emptyTitle = "No subscriptions", emptyBody = "Channels you subscribe to on YouTube appear here.")
                        item { YouTubeAttribution() }
                    }
                }
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
    }
}

// ---------------------------------------------------------------------------------------------
// Local playlist detail (independent media only).
// ---------------------------------------------------------------------------------------------

class LocalPlaylistViewModel(private val c: AppContainer, val id: Long) : ViewModel() {
    val playlist = c.library.localPlaylist(id).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val items: StateFlow<List<LocalPlaylistItemRow>> = c.library.localPlaylistItems(id)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    fun remove(entryId: Long) = viewModelScope.launch { c.library.removeLocalPlaylistEntry(entryId) }
}

@Composable
fun LocalPlaylistScreen(id: Long, nav: NavActions) {
    val vm = tubeViewModel(key = "lpl:$id") { LocalPlaylistViewModel(it, id) }
    val playlist by vm.playlist.collectAsStateWithLifecycle()
    val rows by vm.items.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxSize()) {
        TubeTopBar(playlist?.name ?: "Playlist", onBack = nav::back)
        if (rows.isNotEmpty()) {
            FilledTonalButton(onClick = { nav.open(Routes.independentPlaylist(id, 0)) }, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                Icon(Icons.Filled.PlayArrow, null); ButtonIconGap(); Text("Play all")
            }
        }
        LazyColumn(Modifier.fillMaxSize()) {
            if (rows.isEmpty()) item { MessageView(Icons.AutoMirrored.Filled.PlaylistPlay, "Empty playlist", "Add media from the Library tab.") }
            items(rows.withIndex().toList(), key = { it.value.entryId }) { (index, row) ->
                Row(
                    Modifier.fillMaxWidth().clickable { nav.open(Routes.independentPlaylist(id, index)) }.padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text("${index + 1}", style = MetaTextStyle)
                    Column(Modifier.weight(1f)) {
                        Text(row.displayName, style = MaterialTheme.typography.titleSmall)
                        Text(if (row.isVideo) "Video" else "Audio", style = MetaTextStyle)
                    }
                    IconButton(onClick = { vm.remove(row.entryId) }) { Icon(Icons.Filled.RemoveCircleOutline, "Remove ${row.displayName} from playlist") }
                }
            }
        }
    }
}
