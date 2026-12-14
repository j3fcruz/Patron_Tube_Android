package com.patronhubdevs.tube.ui.screens

import com.patronhubdevs.tube.ui.theme.Dimens
import com.patronhubdevs.tube.ui.components.ActionRow
import com.patronhubdevs.tube.ui.components.TubeFilterChip
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.patronhubdevs.tube.AppContainer
import com.patronhubdevs.tube.data.db.SearchHistoryEntity
import com.patronhubdevs.tube.data.youtube.SearchResult
import com.patronhubdevs.tube.data.youtube.SearchType
import com.patronhubdevs.tube.ui.components.ChannelRow
import com.patronhubdevs.tube.ui.components.PlaylistRow
import com.patronhubdevs.tube.ui.components.VideoRow
import com.patronhubdevs.tube.ui.components.YouTubeAttribution
import com.patronhubdevs.tube.ui.components.pagedFooter
import com.patronhubdevs.tube.ui.nav.NavActions
import com.patronhubdevs.tube.ui.nav.Routes
import com.patronhubdevs.tube.ui.paging.PagedState
import com.patronhubdevs.tube.ui.paging.Pager
import com.patronhubdevs.tube.ui.tubeViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * Quota-conscious search: search.list costs 100 units, so the API is called only on explicit
 * submit (never per keystroke). Typing filters local history (debounced, free). Repeat submits
 * of the same normalized query/type within a short window are ignored; identical requests are
 * also coalesced and cached for 5 minutes by YouTubeRepository/YouTubeRemote.
 */
@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
class SearchViewModel(private val c: AppContainer) : ViewModel() {
    val input = MutableStateFlow("")
    val type = MutableStateFlow(SearchType.VIDEO)
    private val pager = MutableStateFlow<Pager<SearchResult>?>(null)
    private var lastSubmit: Pair<String, SearchType>? = null
    private var lastSubmitAt = 0L

    val results: StateFlow<PagedState<SearchResult>?> = pager
        .flatMapLatest { it?.state ?: flowOf(null) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val history: StateFlow<List<SearchHistoryEntity>> = combine(c.library.searchHistory(), input.debounce(250)) { list, q ->
        val key = c.engine.queryKey(q)
        if (key.isEmpty()) list else list.filter { it.queryKey.contains(key) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun submit(text: String = input.value) {
        val normalized = c.engine.normalizeQuery(text)
        if (normalized.length < MIN_QUERY_CHARS) return
        val key = c.engine.queryKey(normalized) to type.value
        val now = System.currentTimeMillis()
        if (key == lastSubmit && now - lastSubmitAt < SUBMIT_DEBOUNCE_MS) return
        lastSubmit = key
        lastSubmitAt = now
        input.value = normalized
        viewModelScope.launch {
            val settings = c.settings.settings.first()
            if (settings.searchHistoryEnabled) c.library.recordSearch(normalized)
            val searchType = type.value
            val p = Pager<SearchResult>(viewModelScope, keyOf = ::resultKey) { token ->
                c.youTube.search(normalized, searchType, settings.safeSearch, settings.regionCode, token)
            }
            pager.value = p
            p.refresh()
        }
    }

    fun setType(t: SearchType) {
        if (type.value == t) return
        type.value = t
        if (pager.value != null) submit()
    }

    fun loadMore() = pager.value?.loadMore()
    fun retry() = pager.value?.retry()
    fun clearResults() { pager.value = null; lastSubmit = null }
    fun deleteHistory(id: Long) = viewModelScope.launch { c.library.deleteSearch(id) }
    fun clearHistory() = viewModelScope.launch { c.library.clearSearchHistory() }

    companion object {
        const val MIN_QUERY_CHARS = 2
        const val SUBMIT_DEBOUNCE_MS = 1_500L
        fun resultKey(r: SearchResult): Any = when (r) {
            is SearchResult.Video -> "v:" + r.video.id
            is SearchResult.Channel -> "c:" + r.channel.id
            is SearchResult.Playlist -> "p:" + r.playlist.id
        }
    }
}

@Composable
fun SearchScreen(nav: NavActions) {
    val vm = tubeViewModel { SearchViewModel(it) }
    val input by vm.input.collectAsStateWithLifecycle()
    val type by vm.type.collectAsStateWithLifecycle()
    val results by vm.results.collectAsStateWithLifecycle()
    val history by vm.history.collectAsStateWithLifecycle()
    val focus = LocalFocusManager.current

    Column(Modifier.fillMaxSize()) {
        OutlinedTextField(
            value = input,
            onValueChange = { vm.input.value = it.take(300) },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            placeholder = { Text("Search YouTube") },
            leadingIcon = { Icon(Icons.Filled.Search, null) },
            trailingIcon = {
                if (input.isNotEmpty()) IconButton(onClick = { vm.input.value = ""; vm.clearResults() }) { Icon(Icons.Filled.Clear, "Clear search text") }
            },
            singleLine = true,
            shape = MaterialTheme.shapes.extraLarge,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { vm.submit(); focus.clearFocus() }),
        )
        ActionRow(Modifier.padding(horizontal = 16.dp)) {
            SearchType.entries.forEach { t ->
                TubeFilterChip(
                    selected = t == type,
                    onClick = { vm.setType(t) },
                    label = t.name.lowercase().replaceFirstChar(Char::uppercase) + "s",
                )
            }
        }

        val state = results
        LazyColumn(Modifier.fillMaxSize()) {
            if (state == null) {
                if (history.isNotEmpty()) {
                    item("hh") {
                        Row(Modifier.fillMaxWidth().padding(start = Dimens.Screen, end = Dimens.ButtonEdgeInset, top = Dimens.ItemGap), verticalAlignment = Alignment.CenterVertically) {
                            Text("Recent searches", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                            TextButton(onClick = { vm.clearHistory() }) { Text("Clear search history") }
                        }
                    }
                    items(history, key = { "h:" + it.id }) { h ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable { vm.submit(h.queryText) }
                                .padding(start = 16.dp, end = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Filled.History, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(h.queryText, modifier = Modifier.weight(1f).padding(horizontal = Dimens.ContentGap, vertical = 14.dp))
                            IconButton(onClick = { vm.deleteHistory(h.id) }) { Icon(Icons.Filled.Close, "Remove ${h.queryText} from search history") }
                        }
                    }
                }
            } else {
                items(state.items, key = { SearchViewModel.resultKey(it).toString() }) { r ->
                    when (r) {
                        is SearchResult.Video -> VideoRow(r.video, onClick = { nav.open(Routes.video(r.video.id)) })
                        is SearchResult.Channel -> ChannelRow(r.channel, onClick = { nav.open(Routes.channel(r.channel.id)) })
                        is SearchResult.Playlist -> PlaylistRow(r.playlist, onClick = { nav.open(Routes.ytPlaylist(r.playlist.id, false, r.playlist.title)) })
                    }
                }
                pagedFooter(
                    state,
                    onLoadMore = { vm.loadMore() },
                    onRetry = { vm.retry() },
                    onDiagnostics = { nav.open(Routes.API_KEY) },
                    emptyTitle = "No results",
                    emptyBody = "Try different words or another result type.",
                )
                if (state.loadedOnce && state.items.isNotEmpty()) item("attr") { YouTubeAttribution() }
            }
        }
    }
}
