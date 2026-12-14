package com.patronhubdevs.tube.ui.screens

import com.patronhubdevs.tube.ui.theme.Dimens
import com.patronhubdevs.tube.ui.components.ActionRow
import com.patronhubdevs.tube.ui.components.ButtonIconGap
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.selection.toggleable
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.ClosedCaption
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.VideoFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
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
import com.patronhubdevs.tube.data.db.BookmarkEntity
import com.patronhubdevs.tube.data.db.LocalMediaEntity
import com.patronhubdevs.tube.data.db.LocalPlaylistWithCount
import com.patronhubdevs.tube.data.db.MediaOrigin
import com.patronhubdevs.tube.data.db.RecentItemEntity
import com.patronhubdevs.tube.data.db.RecentKind
import com.patronhubdevs.tube.data.local.ImportResult
import com.patronhubdevs.tube.data.youtube.VideoSummary
import com.patronhubdevs.tube.ui.components.ConfirmDialog
import com.patronhubdevs.tube.ui.components.MessageView
import com.patronhubdevs.tube.ui.components.SourceTag
import com.patronhubdevs.tube.ui.components.TubeTopBar
import com.patronhubdevs.tube.ui.components.VideoRow
import com.patronhubdevs.tube.ui.nav.NavActions
import com.patronhubdevs.tube.ui.nav.Routes
import com.patronhubdevs.tube.ui.theme.MetaTextStyle
import com.patronhubdevs.tube.ui.tubeViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class LibraryViewModel(private val c: AppContainer) : ViewModel() {
    val media: StateFlow<List<LocalMediaEntity>> = c.library.localMedia().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val bookmarks: StateFlow<List<BookmarkEntity>> = c.library.bookmarks().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val recent: StateFlow<List<RecentItemEntity>> = c.library.recentItems().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val playlists: StateFlow<List<LocalPlaylistWithCount>> = c.library.localPlaylists().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val messages = MutableSharedFlow<String>(extraBufferCapacity = 8)

    init {
        // Re-apply YouTube data retention whenever the library is opened.
        viewModelScope.launch { c.library.applyRetention() }
    }

    fun import(uris: List<Uri>) = viewModelScope.launch {
        var added = 0
        for (u in uris.take(100)) {
            when (val r = c.importer.importDocument(u)) {
                is ImportResult.Imported -> added++
                is ImportResult.AlreadyInLibrary -> Unit
                is ImportResult.Rejected -> messages.tryEmit(r.reason)
            }
        }
        if (added > 0) messages.tryEmit(if (added == 1) "Added 1 item" else "Added $added items")
    }

    fun addRemote(url: String, title: String, attest: Boolean) = viewModelScope.launch {
        when (val r = c.importer.addAuthorizedRemote(url, title, attest)) {
            is ImportResult.Imported -> messages.tryEmit("Stream added")
            is ImportResult.AlreadyInLibrary -> messages.tryEmit("Already in your library")
            is ImportResult.Rejected -> messages.tryEmit(r.reason)
        }
    }

    fun attachSubtitle(mediaId: Long, uri: Uri) = viewModelScope.launch {
        when (val r = c.importer.attachSubtitle(mediaId, uri)) {
            is ImportResult.Rejected -> messages.tryEmit(r.reason)
            else -> messages.tryEmit("Subtitles attached")
        }
    }

    fun delete(m: LocalMediaEntity) = viewModelScope.launch {
        c.library.deleteLocalMedia(m.id)
        if (m.origin == MediaOrigin.LOCAL_DOCUMENT) c.importer.releasePersistedGrant(m.uri)
        m.subtitleUri?.let(c.importer::releasePersistedGrant)
    }

    fun addToPlaylist(mediaId: Long, playlistId: Long) = viewModelScope.launch {
        c.library.addToLocalPlaylist(playlistId, mediaId); messages.tryEmit("Added to playlist")
    }

    fun createPlaylistAndAdd(name: String, mediaId: Long) = viewModelScope.launch {
        val id = c.library.createLocalPlaylist(name)
        c.library.addToLocalPlaylist(id, mediaId)
        messages.tryEmit("Added to “$name”")
    }

    fun removeBookmark(id: String) = viewModelScope.launch { c.library.removeBookmark(id) }
    fun removeRecent(key: String) = viewModelScope.launch { c.library.removeRecent(key) }
    fun clearRecent() = viewModelScope.launch { c.library.clearRecent() }
}

@Composable
fun LibraryScreen(nav: NavActions) {
    val vm = tubeViewModel { LibraryViewModel(it) }
    val media by vm.media.collectAsStateWithLifecycle()
    val bookmarks by vm.bookmarks.collectAsStateWithLifecycle()
    val recent by vm.recent.collectAsStateWithLifecycle()
    val playlists by vm.playlists.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var showRemote by remember { mutableStateOf(false) }
    var addToPlaylistFor by remember { mutableStateOf<LocalMediaEntity?>(null) }
    var deleteTarget by remember { mutableStateOf<LocalMediaEntity?>(null) }
    var subtitleTarget by remember { mutableStateOf<Long?>(null) }
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(Unit) { vm.messages.collect { snackbar.showSnackbar(it) } }

    val pickMedia = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris -> if (uris.isNotEmpty()) vm.import(uris) }
    val pickSubtitle = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val id = subtitleTarget
        if (uri != null && id != null) vm.attachSubtitle(id, uri)
        subtitleTarget = null
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            TubeTopBar("Library")
            TabRow(selectedTabIndex = tab) {
                Tab(tab == 0, { tab = 0 }, text = { Text("My media") })
                Tab(tab == 1, { tab = 1 }, text = { Text("Saved") })
                Tab(tab == 2, { tab = 2 }, text = { Text("History") })
            }
            LazyColumn(Modifier.fillMaxSize()) {
                when (tab) {
                    0 -> {
                        item("actions") {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                ActionRow {
                                    FilledTonalButton(onClick = { pickMedia.launch(arrayOf("video/*", "audio/*")) }) {
                                        Icon(Icons.Filled.FileOpen, null); ButtonIconGap(); Text("Add files")
                                    }
                                    OutlinedButton(onClick = { showRemote = true }) {
                                        Icon(Icons.Filled.Link, null); ButtonIconGap(); Text("Add stream link")
                                    }
                                }
                                Text(
                                    "Your own or properly licensed media. Plays offline (files), in the background and picture-in-picture. YouTube videos can't be added here.",
                                    style = MetaTextStyle,
                                )
                            }
                        }
                        if (media.isEmpty()) item { MessageView(Icons.Filled.VideoFile, "No media yet", "Add video or audio files from your device.") }
                        items(media, key = { "m:" + it.id }) { m ->
                            MediaRow(
                                m,
                                onPlay = { nav.open(Routes.independentMedia(m.id)) },
                                onAddToPlaylist = { addToPlaylistFor = m },
                                onSubtitles = { subtitleTarget = m.id; pickSubtitle.launch(arrayOf("*/*")) },
                                onDelete = { deleteTarget = m },
                            )
                        }
                    }
                    1 -> {
                        if (bookmarks.isEmpty()) item { MessageView(Icons.Filled.Bookmarks, "No saved videos", "Save YouTube videos to find them quickly later.") }
                        items(bookmarks, key = { "b:" + it.videoId }) { b ->
                            Row(Modifier.padding(end = Dimens.ButtonEdgeInset), verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.weight(1f)) { VideoRow(b.toSummary(), onClick = { nav.open(Routes.video(b.videoId)) }) }
                                IconButton(onClick = { vm.removeBookmark(b.videoId) }) { Icon(Icons.Filled.Delete, "Remove ${b.title ?: "video"} from saved videos") }
                            }
                        }
                    }
                    else -> {
                        if (recent.isEmpty()) item { MessageView(Icons.Filled.History, "No history", "Items you open in this app appear here. This is app history, not your YouTube watch history.") }
                        else item("clear") {
                            Row(Modifier.fillMaxWidth().padding(horizontal = Dimens.ButtonEdgeInset), horizontalArrangement = Arrangement.End) {
                                TextButton(onClick = { vm.clearRecent() }) { Text("Clear history") }
                            }
                        }
                        items(recent, key = { "r:" + it.key }) { r ->
                            Row(Modifier.padding(end = Dimens.ButtonEdgeInset), verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.weight(1f)) {
                                    VideoRow(
                                        VideoSummary(r.refId, r.title ?: "Untitled", null, null, r.thumbnailUrl, null, false),
                                        meta = if (r.kind == RecentKind.LOCAL_MEDIA) "Your media" else "YouTube",
                                        onClick = { nav.open(recentRoute(r)) },
                                    )
                                }
                                IconButton(onClick = { vm.removeRecent(r.key) }) { Icon(Icons.Filled.Delete, "Remove ${r.title ?: "item"} from history") }
                            }
                        }
                    }
                }
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
    }

    if (showRemote) RemoteMediaDialog(onDismiss = { showRemote = false }, onAdd = vm::addRemote)
    addToPlaylistFor?.let { m ->
        LocalPlaylistPicker(
            playlists = playlists,
            onPick = { vm.addToPlaylist(m.id, it) },
            onCreate = { vm.createPlaylistAndAdd(it, m.id) },
            onDismiss = { addToPlaylistFor = null },
        )
    }
    deleteTarget?.let { m ->
        ConfirmDialog(
            "Remove “${m.displayName}”?",
            "It is removed from the library and any local playlists. The original file on your device is not deleted.",
            "Remove",
            onConfirm = { vm.delete(m) },
            onDismiss = { deleteTarget = null },
        )
    }
}

@Composable
private fun MediaRow(m: LocalMediaEntity, onPlay: () -> Unit, onAddToPlaylist: () -> Unit, onSubtitles: () -> Unit, onDelete: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onPlay).padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(if (m.isVideo) Icons.Filled.VideoFile else Icons.Filled.AudioFile, null, tint = MaterialTheme.colorScheme.tertiary)
        Column(Modifier.weight(1f).padding(horizontal = Dimens.ContentGap)) {
            Text(m.displayName, style = MaterialTheme.typography.titleSmall, maxLines = 2)
            Row(horizontalArrangement = Arrangement.spacedBy(Dimens.ItemGap), verticalAlignment = Alignment.CenterVertically) {
                SourceTag(if (m.origin == MediaOrigin.LOCAL_DOCUMENT) "On device" else "Authorized stream", youtube = false)
                if (m.subtitleUri != null) Text("Subtitles", style = MetaTextStyle)
                m.sizeBytes?.let { Text("%.1f MB".format(it / 1_048_576.0), style = MetaTextStyle) }
            }
        }
        Box {
            IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, "More options for ${m.displayName}") }
            DropdownMenu(menu, { menu = false }) {
                DropdownMenuItem(text = { Text("Add to playlist") }, leadingIcon = { Icon(Icons.AutoMirrored.Filled.PlaylistAdd, null) }, onClick = { menu = false; onAddToPlaylist() })
                if (m.isVideo) DropdownMenuItem(text = { Text("Attach subtitles (.srt/.vtt)") }, leadingIcon = { Icon(Icons.Filled.ClosedCaption, null) }, onClick = { menu = false; onSubtitles() })
                DropdownMenuItem(text = { Text("Remove") }, leadingIcon = { Icon(Icons.Filled.Delete, null) }, onClick = { menu = false; onDelete() })
            }
        }
    }
}

@Composable
private fun RemoteMediaDialog(onDismiss: () -> Unit, onAdd: (String, String, Boolean) -> Unit) {
    var url by remember { mutableStateOf("") }
    var title by remember { mutableStateOf("") }
    var attest by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add stream link") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(url, { url = it.take(2048) }, label = { Text("https:// link to a media file or stream") }, singleLine = true)
                OutlinedTextField(title, { title = it.take(200) }, label = { Text("Title") }, singleLine = true)
                Row(Modifier.toggleable(value = attest, role = Role.Checkbox, onValueChange = { attest = it }), verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(attest, null)
                    Text("I own this media, it is properly licensed to me, or it is in the public domain.", style = MaterialTheme.typography.bodySmall)
                }
                Text("YouTube links are not accepted here; open them with the YouTube player instead.", style = MetaTextStyle)
            }
        },
        confirmButton = { Button(enabled = url.isNotBlank() && attest, onClick = { onAdd(url, title, attest); onDismiss() }) { Text("Add") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun LocalPlaylistPicker(playlists: List<LocalPlaylistWithCount>, onPick: (Long) -> Unit, onCreate: (String) -> Unit, onDismiss: () -> Unit) {
    var creating by remember { mutableStateOf(playlists.isEmpty()) }
    if (creating) {
        NameDialog("New local playlist", "Create and add", onDismiss = onDismiss, onConfirm = onCreate)
        return
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add to local playlist") },
        text = {
            LazyColumn(Modifier.heightIn(max = 320.dp)) {
                items(playlists, key = { it.id }) { p ->
                    Text(
                        "${p.name}  ·  ${p.itemCount}",
                        modifier = Modifier.fillMaxWidth().clickable { onPick(p.id); onDismiss() }.padding(vertical = 12.dp),
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = { creating = true }) { Text("New playlist") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
