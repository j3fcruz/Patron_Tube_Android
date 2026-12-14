package com.patronhubdevs.tube.ui.screens

import com.patronhubdevs.tube.ui.components.ActionRow
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.patronhubdevs.tube.AppContainer
import com.patronhubdevs.tube.core.format.Formatters
import com.patronhubdevs.tube.core.youtube.YouTubeException
import com.patronhubdevs.tube.data.auth.AuthorizationOutcome
import com.patronhubdevs.tube.data.repo.AccountState
import com.patronhubdevs.tube.data.youtube.ChannelDetails
import com.patronhubdevs.tube.data.youtube.PlaylistEntry
import com.patronhubdevs.tube.data.youtube.PlaylistSummary
import com.patronhubdevs.tube.data.youtube.SubscriptionInfo
import com.patronhubdevs.tube.data.youtube.VideoSummary
import com.patronhubdevs.tube.ui.Loadable
import com.patronhubdevs.tube.ui.actionMessage
import com.patronhubdevs.tube.ui.components.Avatar
import com.patronhubdevs.tube.ui.components.ConfirmDialog
import com.patronhubdevs.tube.ui.components.FailureView
import com.patronhubdevs.tube.ui.components.LoadingView
import com.patronhubdevs.tube.ui.components.PlaylistRow
import com.patronhubdevs.tube.ui.components.TubeTopBar
import com.patronhubdevs.tube.ui.components.VideoRow
import com.patronhubdevs.tube.ui.components.YouTubeAttribution
import com.patronhubdevs.tube.ui.components.pagedFooter
import com.patronhubdevs.tube.ui.loadable
import com.patronhubdevs.tube.ui.nav.NavActions
import com.patronhubdevs.tube.ui.nav.Routes
import com.patronhubdevs.tube.ui.paging.Pager
import com.patronhubdevs.tube.ui.theme.MetaTextStyle
import com.patronhubdevs.tube.ui.tubeViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Subscription status: unknown when signed out / not authorized (no guessing). */
sealed interface SubState {
    data object Unknown : SubState
    data object Loading : SubState
    data object NotSubscribed : SubState
    data class Subscribed(val info: SubscriptionInfo) : SubState
}

class ChannelViewModel(private val c: AppContainer, val channelId: String) : ViewModel() {
    val channel = MutableStateFlow<Loadable<ChannelDetails>>(Loadable.Loading)
    val sub = MutableStateFlow<SubState>(SubState.Unknown)
    val account: StateFlow<AccountState> = c.account.state.stateIn(viewModelScope, SharingStarted.Eagerly, AccountState(null))
    val messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    var uploads: Pager<PlaylistEntry>? = null
        private set
    val playlists = Pager<PlaylistSummary>(viewModelScope, { it.id }) { t -> c.youTube.channelPlaylists(channelId, t) }
    val uploadsReady = MutableStateFlow(false)

    init { load() }

    fun load() = viewModelScope.launch {
        channel.value = Loadable.Loading
        val r = loadable { c.youTube.channel(channelId) }
        channel.value = r
        if (r is Loadable.Ready) {
            c.library.recordOpenedChannel(r.value.id, r.value.title, r.value.thumbnailUrl)
            r.value.uploadsPlaylistId?.let { up ->
                uploads = Pager<PlaylistEntry>(viewModelScope, { it.playlistItemId }) { t -> c.youTube.playlistItems(up, t) }.also { it.refresh() }
                uploadsReady.value = true
            }
            playlists.refresh()
            refreshSubscription()
        }
    }

    /** Only queries subscription state if the user already granted YouTube read access (no surprise consent). */
    private suspend fun refreshSubscription() {
        val acct = c.account.state.first()
        if (!acct.canReadYouTube) { sub.value = SubState.Unknown; return }
        sub.value = SubState.Loading
        sub.value = try {
            c.youTube.subscriptionFor(channelId)?.let { SubState.Subscribed(it) } ?: SubState.NotSubscribed
        } catch (_: YouTubeException) {
            SubState.Unknown
        }
    }

    /** Called only after the user confirmed in a dialog. */
    fun subscribe() = viewModelScope.launch {
        if (!authorizeManage()) return@launch
        try {
            sub.value = SubState.Subscribed(c.youTube.subscribe(channelId))
            messages.tryEmit("Subscribed")
        } catch (e: YouTubeException) {
            messages.tryEmit(actionMessage(e, "Couldn't subscribe"))
            refreshSubscription()
        }
    }

    /** Called only after the user confirmed in a dialog. */
    fun unsubscribe() = viewModelScope.launch {
        val s = sub.value as? SubState.Subscribed ?: return@launch
        if (!authorizeManage()) return@launch
        try {
            c.youTube.unsubscribe(s.info.subscriptionId)
            sub.value = SubState.NotSubscribed
            messages.tryEmit("Unsubscribed")
        } catch (e: YouTubeException) {
            messages.tryEmit(actionMessage(e, "Couldn't unsubscribe"))
        }
    }

    fun checkSubscription() = viewModelScope.launch {
        if (c.account.authorizeRead() == AuthorizationOutcome.Granted) refreshSubscription()
        else messages.tryEmit("YouTube permission was not granted.")
    }

    private suspend fun authorizeManage(): Boolean = when (c.account.authorizeManage()) {
        AuthorizationOutcome.Granted -> true
        AuthorizationOutcome.NotSignedIn -> { messages.tryEmit("Sign in on the Account tab first."); false }
        else -> { messages.tryEmit("YouTube permission was not granted."); false }
    }
}

@Composable
fun ChannelScreen(channelId: String, nav: NavActions) {
    val vm = tubeViewModel(key = "channel:$channelId") { ChannelViewModel(it, channelId) }
    val channel by vm.channel.collectAsStateWithLifecycle()
    val sub by vm.sub.collectAsStateWithLifecycle()
    val account by vm.account.collectAsStateWithLifecycle()
    val uploadsReady by vm.uploadsReady.collectAsStateWithLifecycle()
    val playlistsState by vm.playlists.state.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var confirm by remember { mutableStateOf<String?>(null) }
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(Unit) { vm.messages.collect { snackbar.showSnackbar(it) } }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            TubeTopBar("Channel", onBack = nav::back)
            when (val ch = channel) {
                Loadable.Loading -> LoadingView()
                is Loadable.Failed -> FailureView(ch.failure, onRetry = { vm.load() }, onDiagnostics = { nav.open(Routes.API_KEY) })
                is Loadable.Ready -> {
                    val d = ch.value
                    LazyColumn(Modifier.fillMaxSize()) {
                        item("head") {
                            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                Avatar(d.thumbnailUrl, 72)
                                Column(Modifier.weight(1f)) {
                                    Text(d.title, style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        listOfNotNull(
                                            d.customUrl,
                                            d.subscriberCount?.let { "${Formatters.compactCount(it)} subscribers" },
                                            d.videoCount?.let { "${Formatters.compactCount(it)} videos" },
                                        ).joinToString(" · "),
                                        style = MetaTextStyle,
                                    )
                                }
                            }
                            ActionRow(Modifier.padding(horizontal = 16.dp)) {
                                when (val s = sub) {
                                    is SubState.Subscribed -> OutlinedButton(onClick = { confirm = "unsub" }) { Text("Subscribed") }
                                    SubState.NotSubscribed -> Button(onClick = { confirm = "sub" }) { Text("Subscribe") }
                                    SubState.Loading -> OutlinedButton(onClick = {}, enabled = false) { Text("Checking…") }
                                    SubState.Unknown -> if (account.isSignedIn) {
                                        OutlinedButton(onClick = { vm.checkSubscription() }) { Text("Check subscription") }
                                    } else {
                                        OutlinedButton(onClick = { nav.tab(Routes.ACCOUNT) }) { Text("Sign in to subscribe") }
                                    }
                                }
                            }
                            if (d.description.isNotBlank()) {
                                Text(d.description, style = MaterialTheme.typography.bodyMedium, maxLines = 4, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(16.dp))
                            }
                            TabRow(selectedTabIndex = tab) {
                                Tab(tab == 0, { tab = 0 }, text = { Text("Uploads") })
                                Tab(tab == 1, { tab = 1 }, text = { Text("Playlists") })
                            }
                        }
                        if (tab == 0) {
                            val up = vm.uploads
                            if (uploadsReady && up != null) uploadsSection(up, nav)
                            else item("noup") { Text("This channel has no public uploads list.", style = MetaTextStyle, modifier = Modifier.padding(16.dp)) }
                        } else {
                            items(playlistsState.items, key = { "pl:" + it.id }) { p ->
                                PlaylistRow(p, onClick = { nav.open(Routes.ytPlaylist(p.id, false, p.title)) })
                            }
                            pagedFooter(playlistsState, { vm.playlists.loadMore() }, { vm.playlists.retry() }, emptyTitle = "No public playlists")
                        }
                        item("attr") { YouTubeAttribution() }
                    }
                }
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
    }

    when (confirm) {
        "sub" -> ConfirmDialog(
            "Subscribe on YouTube?",
            "This subscribes your YouTube account to this channel. You can unsubscribe any time.",
            "Subscribe",
            onConfirm = { vm.subscribe() },
            onDismiss = { confirm = null },
        )
        "unsub" -> ConfirmDialog(
            "Unsubscribe on YouTube?",
            "This removes the subscription from your YouTube account.",
            "Unsubscribe",
            onConfirm = { vm.unsubscribe() },
            onDismiss = { confirm = null },
        )
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.uploadsSection(pager: Pager<PlaylistEntry>, nav: NavActions) {
    item("uploads") {
        val s by pager.state.collectAsStateWithLifecycle()
        Column {
            s.items.forEach { e ->
                val id = e.videoId ?: return@forEach
                VideoRow(VideoSummary(id, e.title, null, e.channelTitle, e.thumbnailUrl, null, false), onClick = { nav.open(Routes.video(id)) })
            }
            when {
                s.isLoadingInitial || s.isLoadingMore -> LoadingView()
                s.failure != null -> FailureView(s.failure!!, onRetry = { pager.retry() })
                s.canLoadMore -> OutlinedButton(onClick = { pager.loadMore() }, modifier = Modifier.padding(16.dp)) { Text("Load more") }
            }
        }
    }
}
