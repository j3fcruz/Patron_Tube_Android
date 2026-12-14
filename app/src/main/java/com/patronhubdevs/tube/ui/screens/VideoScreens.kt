package com.patronhubdevs.tube.ui.screens

import com.patronhubdevs.tube.ui.components.playerSizingModifier
import com.patronhubdevs.tube.ui.components.PlayerSizeActions
import com.patronhubdevs.tube.ui.components.PlayerModeBar
import com.patronhubdevs.tube.ui.components.ImmersiveEffect
import com.patronhubdevs.tube.core.playback.PlayerLayoutPolicy
import com.patronhubdevs.tube.core.playback.PlayerDisplayMode
import androidx.activity.compose.BackHandler
import com.patronhubdevs.tube.ui.components.ActionRow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.ui.semantics.Role
import com.patronhubdevs.tube.ui.components.ButtonIconGap
import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.patronhubdevs.tube.AppContainer
import com.patronhubdevs.tube.core.format.Formatters
import com.patronhubdevs.tube.core.playback.VideoId
import com.patronhubdevs.tube.core.youtube.YouTubeException
import com.patronhubdevs.tube.core.youtube.YouTubeFailure
import com.patronhubdevs.tube.data.auth.AuthorizationOutcome
import com.patronhubdevs.tube.data.repo.AccountState
import com.patronhubdevs.tube.data.youtube.PlaylistPrivacy
import com.patronhubdevs.tube.data.youtube.PlaylistSummary
import com.patronhubdevs.tube.data.youtube.VideoDetails
import com.patronhubdevs.tube.playback.youtube.EmbedEvent
import com.patronhubdevs.tube.playback.youtube.YouTubeEmbed
import com.patronhubdevs.tube.playback.youtube.YouTubeEmbedPlayer
import com.patronhubdevs.tube.ui.Loadable
import com.patronhubdevs.tube.ui.LocalAppContainer
import com.patronhubdevs.tube.ui.LocalPip
import com.patronhubdevs.tube.ui.actionMessage
import com.patronhubdevs.tube.ui.components.FailureView
import com.patronhubdevs.tube.ui.components.LoadingView
import com.patronhubdevs.tube.ui.components.PlaylistRow
import com.patronhubdevs.tube.ui.components.SourceTag
import com.patronhubdevs.tube.ui.components.Thumbnail
import com.patronhubdevs.tube.ui.components.TubeTopBar
import com.patronhubdevs.tube.ui.components.YouTubeAttribution
import com.patronhubdevs.tube.ui.components.pagedFooter
import com.patronhubdevs.tube.ui.loadable
import com.patronhubdevs.tube.ui.nav.NavActions
import com.patronhubdevs.tube.ui.nav.Routes
import com.patronhubdevs.tube.ui.paging.PagedState
import com.patronhubdevs.tube.ui.paging.Pager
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

@OptIn(ExperimentalCoroutinesApi::class)
class VideoDetailsViewModel(private val c: AppContainer, rawId: String) : ViewModel() {
    val videoId: VideoId? = VideoId.of(rawId, c.engine)
    val details = MutableStateFlow<Loadable<VideoDetails>>(Loadable.Loading)
    val isBookmarked: StateFlow<Boolean> = (videoId?.let { c.library.isBookmarked(it.value) } ?: flowOf(false))
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)
    val account: StateFlow<AccountState> = c.account.state.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AccountState(null))
    val messages = MutableSharedFlow<String>(extraBufferCapacity = 4)

    private val playlistPager = MutableStateFlow<Pager<PlaylistSummary>?>(null)
    val myPlaylists: StateFlow<PagedState<PlaylistSummary>?> = playlistPager.flatMapLatest { it?.state ?: flowOf(null) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    init { load() }

    fun load() {
        val id = videoId ?: run { details.value = Loadable.Failed(YouTubeFailure.BadRequest("invalid video link")); return }
        details.value = Loadable.Loading
        viewModelScope.launch {
            val r = loadable { c.youTube.videoDetails(id.value) }
            details.value = r
            if (r is Loadable.Ready) c.library.recordOpenedVideo(r.value.summary)
        }
    }

    fun toggleBookmark() {
        val d = (details.value as? Loadable.Ready)?.value ?: return
        viewModelScope.launch {
            if (isBookmarked.value) c.library.removeBookmark(d.summary.id) else c.library.addBookmark(d.summary)
        }
    }

    /** Opens the "save to YouTube playlist" picker after obtaining YouTube account permission. */
    fun startAddToPlaylist(onReady: () -> Unit) = viewModelScope.launch {
        if (!account.value.isSignedIn) { messages.tryEmit("Sign in on the Account tab to use YouTube playlists."); return@launch }
        when (c.account.authorizeManage()) {
            AuthorizationOutcome.Granted -> {
                playlistPager.value = Pager<PlaylistSummary>(viewModelScope, { it.id }) { t -> c.youTube.myPlaylists(t) }.also { it.refresh() }
                onReady()
            }
            AuthorizationOutcome.Denied, AuthorizationOutcome.Cancelled -> messages.tryEmit("YouTube permission was not granted.")
            AuthorizationOutcome.NotSignedIn -> messages.tryEmit("Sign in on the Account tab first.")
            is AuthorizationOutcome.Failed -> messages.tryEmit("Couldn't get YouTube permission. Check Settings › API diagnostics.")
        }
    }

    fun loadMorePlaylists() = playlistPager.value?.loadMore()

    fun addTo(playlist: PlaylistSummary) = viewModelScope.launch {
        val id = videoId ?: return@launch
        try {
            c.youTube.addToPlaylist(playlist.id, id.value)
            messages.tryEmit("Added to “${playlist.title}”")
        } catch (e: YouTubeException) {
            messages.tryEmit(actionMessage(e, "Couldn't add to playlist"))
        }
    }

    fun createAndAdd(title: String, privacy: PlaylistPrivacy) = viewModelScope.launch {
        try {
            val p = c.youTube.createPlaylist(title, "", privacy)
            addTo(p)
        } catch (e: YouTubeException) {
            messages.tryEmit(actionMessage(e, "Couldn't create playlist"))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VideoDetailsScreen(rawVideoId: String, nav: NavActions) {
    val vm = tubeViewModel(key = "video:$rawVideoId") { VideoDetailsViewModel(it, rawVideoId) }
    val details by vm.details.collectAsStateWithLifecycle()
    val bookmarked by vm.isBookmarked.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }
    var showPicker by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) { vm.messages.collect { snackbar.showSnackbar(it) } }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            TubeTopBar("Video", onBack = nav::back)
            when (val d = details) {
                Loadable.Loading -> LoadingView()
                is Loadable.Failed -> FailureView(d.failure, onRetry = vm::load, onDiagnostics = { nav.open(Routes.API_KEY) })
                is Loadable.Ready -> {
                    val v = d.value
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        Box(Modifier.padding(horizontal = 16.dp).clickable(enabled = v.embeddable, onClickLabel = "Play video", role = Role.Button) { nav.open(Routes.player(v.summary.id)) }) {
                            Thumbnail(v.summary.thumbnailUrl, Modifier.fillMaxWidth(), badge = Formatters.duration(v.durationSeconds), contentDescription = v.summary.title)
                        }
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            SourceTag("YouTube", youtube = true)
                            Text(v.summary.title, style = MaterialTheme.typography.titleLarge)
                            v.summary.channelTitle?.let { ch ->
                                Box(
                                    Modifier
                                        .defaultMinSize(minHeight = 48.dp)
                                        .clickable(enabled = v.summary.channelId != null, onClickLabel = "Open channel", role = Role.Button) {
                                            v.summary.channelId?.let { nav.open(Routes.channel(it)) }
                                        },
                                    contentAlignment = Alignment.CenterStart,
                                ) {
                                    Text(ch, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                                }
                            }
                            Text(
                                listOfNotNull(
                                    Formatters.compactCount(v.viewCount)?.let { "$it views" },
                                    Formatters.compactCount(v.likeCount)?.let { "$it likes" },
                                    Formatters.publishedDate(v.summary.publishedAt),
                                ).joinToString(" · "),
                                style = MetaTextStyle,
                            )
                            Spacer(Modifier.height(8.dp))
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (v.embeddable) {
                                    Button(onClick = { nav.open(Routes.player(v.summary.id)) }) {
                                        Icon(Icons.Filled.PlayArrow, null); ButtonIconGap(); Text("Play")
                                    }
                                }
                                if (!v.embeddable) {
                                    FilledTonalButton(onClick = { YouTubeEmbed.openExternally(context, YouTubeEmbed.watchUrl(vm.videoId!!)) }) {
                                        Icon(Icons.AutoMirrored.Filled.OpenInNew, null); ButtonIconGap(); Text("Open in YouTube")
                                    }
                                }
                                OutlinedButton(onClick = vm::toggleBookmark) {
                                    Icon(if (bookmarked) Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder, null)
                                    ButtonIconGap(); Text(if (bookmarked) "Saved" else "Save")
                                }
                                OutlinedButton(onClick = { vm.startAddToPlaylist { showPicker = true } }) {
                                    Icon(Icons.AutoMirrored.Filled.PlaylistAdd, null); ButtonIconGap(); Text("Add to YouTube playlist")
                                }
                                OutlinedButton(onClick = {
                                    val send = android.content.Intent(android.content.Intent.ACTION_SEND)
                                        .setType("text/plain")
                                        .putExtra(android.content.Intent.EXTRA_TEXT, YouTubeEmbed.watchUrl(vm.videoId!!).toString())
                                    context.startActivity(android.content.Intent.createChooser(send, "Share video"))
                                }) { Icon(Icons.Filled.Share, null); ButtonIconGap(); Text("Share") }
                            }
                            if (!v.embeddable) {
                                Text("The owner doesn't allow this video to play outside YouTube. Use “Open in YouTube”.", style = MetaTextStyle)
                            }
                            if (v.description.isNotBlank()) {
                                Spacer(Modifier.height(8.dp))
                                Text("Description", style = MaterialTheme.typography.titleSmall)
                                Text(v.description, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                        YouTubeAttribution()
                        Spacer(Modifier.navigationBarsPadding())
                    }
                }
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
    }

    if (showPicker) AddToYouTubePlaylistDialog(vm, onDismiss = { showPicker = false })
}

@Composable
private fun AddToYouTubePlaylistDialog(vm: VideoDetailsViewModel, onDismiss: () -> Unit) {
    val state by vm.myPlaylists.collectAsStateWithLifecycle()
    var creating by remember { mutableStateOf(false) }
    var newTitle by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (creating) "New YouTube playlist" else "Save to YouTube playlist") },
        text = {
            if (creating) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(newTitle, { newTitle = it.take(150) }, label = { Text("Title") }, singleLine = true)
                    Text("Created as Private on your YouTube account.", style = MetaTextStyle)
                }
            } else {
                val s = state
                LazyColumn(Modifier.heightIn(max = 360.dp)) {
                    if (s != null) {
                        items(s.items, key = { it.id }) { p -> PlaylistRow(p, onClick = { vm.addTo(p); onDismiss() }) }
                        pagedFooter(s, onLoadMore = { vm.loadMorePlaylists() }, onRetry = { vm.loadMorePlaylists() }, emptyTitle = "No playlists yet", emptyBody = "Create one below.")
                    }
                }
            }
        },
        confirmButton = {
            if (creating) {
                Button(enabled = newTitle.isNotBlank(), onClick = { vm.createAndAdd(newTitle, PlaylistPrivacy.PRIVATE); onDismiss() }) { Text("Create and add") }
            } else {
                TextButton(onClick = { creating = true }) { Text("New playlist") }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/**
 * YouTube playback screen. Uses ONLY the official embedded player; nothing is drawn over it.
 * Picture-in-picture is explicitly disabled here and playback stops when the screen leaves the
 * foreground (handled inside YouTubeEmbedPlayer).
 */
@Composable
fun YouTubePlayerScreen(rawVideoId: String, nav: NavActions) {
    val container = LocalAppContainer.current
    val context = LocalContext.current
    val pip = LocalPip.current
    val videoId = remember(rawVideoId) { VideoId.of(rawVideoId, container.engine) }
    var error by remember { mutableStateOf<String?>(null) }
    var attempt by remember { mutableStateOf(0) }
    val detailsVm = tubeViewModel(key = "video:$rawVideoId") { VideoDetailsViewModel(it, rawVideoId) }
    val details by detailsVm.details.collectAsStateWithLifecycle()
    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    var mode by rememberSaveable { mutableStateOf(PlayerDisplayMode.NORMAL) }
    val spec = PlayerLayoutPolicy.spec(mode, landscape)

    DisposableEffect(Unit) {
        pip.eligible = false
        onDispose { pip.eligible = false }
    }

    // Back first leaves expanded/fullscreen instead of leaving the video.
    ImmersiveEffect(spec.hideSystemBars, spec.lockLandscape)
    BackHandler(enabled = PlayerLayoutPolicy.backTarget(mode) != null) { mode = PlayerDisplayMode.NORMAL }

    Column(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .then(if (spec.hideSystemBars) Modifier else Modifier.statusBarsPadding().navigationBarsPadding()),
    ) {
        if (spec.showTopBar) TubeTopBar("YouTube player", onBack = nav::back) { PlayerSizeActions(mode) { mode = it } }
        if (videoId == null) {
            FailureView(YouTubeFailure.BadRequest("invalid video id"), onRetry = nav::back)
            return@Column
        }
        // The same player call site is used in every mode, so resizing never recreates the WebView or restarts the video.
        YouTubeEmbedPlayer(videoId, playerSizingModifier(spec.sizing), reloadKey = attempt) { event ->
            when (event) {
                is EmbedEvent.Error -> error = YouTubeEmbed.errorMessage(event.code)
                EmbedEvent.RendererCrashed -> error = "The player stopped unexpectedly."
                else -> Unit
            }
        }
        if (spec.showModeBar) PlayerModeBar(mode, { mode = it }, onBack = nav::back)
        // Information and actions are placed BELOW the player, never over it.
        if (spec.showInfo || error != null) Column(
            Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            (details as? Loadable.Ready)?.value?.let { v ->
                Text(v.summary.title, style = MaterialTheme.typography.titleMedium)
                v.summary.channelTitle?.let { Text(it, style = MetaTextStyle) }
            }
            error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }
            // The video always plays inside the app. External YouTube is offered only after the embedded player failed.
            if (error != null) {
                ActionRow {
                    Button(onClick = { error = null; attempt++ }) {
                        Icon(Icons.Filled.Refresh, null); ButtonIconGap(); Text("Retry")
                    }
                    FilledTonalButton(onClick = { YouTubeEmbed.openExternally(context, YouTubeEmbed.watchUrl(videoId)) }) {
                        Icon(Icons.AutoMirrored.Filled.OpenInNew, null); ButtonIconGap(); Text("Open in YouTube")
                    }
                }
            }
            if (spec.showInfo) {
                Text(
                    "YouTube videos play in YouTube's official player while this screen is open. Background play, downloads and picture-in-picture aren't available for YouTube content.",
                    style = MetaTextStyle,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
