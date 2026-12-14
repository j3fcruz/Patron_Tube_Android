package com.patronhubdevs.tube.ui.screens

import com.patronhubdevs.tube.ui.components.TubeFilterChip
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.patronhubdevs.tube.AppContainer
import com.patronhubdevs.tube.core.format.Formatters
import com.patronhubdevs.tube.core.youtube.YouTubeException
import com.patronhubdevs.tube.data.youtube.VideoCategory
import com.patronhubdevs.tube.data.youtube.VideoDetails
import com.patronhubdevs.tube.ui.components.TubeTopBar
import com.patronhubdevs.tube.ui.components.VideoRow
import com.patronhubdevs.tube.ui.components.YouTubeAttribution
import com.patronhubdevs.tube.ui.components.pagedFooter
import com.patronhubdevs.tube.ui.nav.NavActions
import com.patronhubdevs.tube.ui.nav.Routes
import com.patronhubdevs.tube.ui.paging.PagedState
import com.patronhubdevs.tube.ui.paging.Pager
import com.patronhubdevs.tube.ui.tubeViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Explore = YouTube's official most-popular chart per region and category (videos.list, 1 unit). */
@OptIn(ExperimentalCoroutinesApi::class)
class ExploreViewModel(private val c: AppContainer) : ViewModel() {
    val region: StateFlow<String?> = c.settings.settings.map { it.regionCode }.distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val categories = MutableStateFlow<List<VideoCategory>>(emptyList())
    val selected = MutableStateFlow<String?>(null)
    private val pager = MutableStateFlow<Pager<VideoDetails>?>(null)
    val videos: StateFlow<PagedState<VideoDetails>?> = pager.flatMapLatest { it?.state ?: flowOf(null) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    init {
        viewModelScope.launch {
            region.collect { r ->
                if (r == null) return@collect
                selected.value = null
                categories.value = try { c.youTube.categories(r) } catch (_: YouTubeException) { emptyList() }
                load()
            }
        }
    }

    fun select(categoryId: String?) {
        if (selected.value == categoryId) return
        selected.value = categoryId
        load()
    }

    private fun load() {
        val r = region.value ?: return
        val cat = selected.value
        pager.value = Pager<VideoDetails>(viewModelScope, keyOf = { it.summary.id }) { token -> c.youTube.mostPopular(r, cat, token) }
            .also { it.refresh() }
    }

    fun loadMore() = pager.value?.loadMore()
    fun retry() = pager.value?.retry() ?: load()
}

@Composable
fun ExploreScreen(nav: NavActions) {
    val vm = tubeViewModel { ExploreViewModel(it) }
    val region by vm.region.collectAsStateWithLifecycle()
    val categories by vm.categories.collectAsStateWithLifecycle()
    val selected by vm.selected.collectAsStateWithLifecycle()
    val state by vm.videos.collectAsStateWithLifecycle()

    Column(Modifier.fillMaxSize()) {
        TubeTopBar("Explore · ${region ?: ""}")
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            item { TubeFilterChip(selected = selected == null, onClick = { vm.select(null) }, label = "Trending") }
            items(categories, key = { it.id }) { cat ->
                TubeFilterChip(selected = selected == cat.id, onClick = { vm.select(cat.id) }, label = cat.title)
            }
        }
        val s = state
        LazyColumn(Modifier.fillMaxSize()) {
            if (s != null) {
                items(s.items, key = { it.summary.id }) { v ->
                    VideoRow(
                        v.summary,
                        onClick = { nav.open(Routes.video(v.summary.id)) },
                        badge = Formatters.duration(v.durationSeconds),
                        meta = listOfNotNull(Formatters.compactCount(v.viewCount)?.let { "$it views" }, Formatters.publishedDate(v.summary.publishedAt)).joinToString(" · "),
                    )
                }
                pagedFooter(
                    s, onLoadMore = { vm.loadMore() }, onRetry = { vm.retry() },
                    onDiagnostics = { nav.open(Routes.API_KEY) },
                    emptyTitle = "Nothing trending here",
                    emptyBody = "YouTube has no chart for this category in your region. Change region in Settings.",
                )
                if (s.items.isNotEmpty()) item("attr") { YouTubeAttribution() }
            }
        }
    }
}
