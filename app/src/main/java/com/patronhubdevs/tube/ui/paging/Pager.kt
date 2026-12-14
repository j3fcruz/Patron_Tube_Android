package com.patronhubdevs.tube.ui.paging

import com.patronhubdevs.tube.core.youtube.YouTubeException
import com.patronhubdevs.tube.core.youtube.YouTubeFailure
import com.patronhubdevs.tube.data.youtube.Page
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class PagedState<T>(
    val items: List<T> = emptyList(),
    val nextPageToken: String? = null,
    val isLoadingInitial: Boolean = false,
    val isLoadingMore: Boolean = false,
    val failure: YouTubeFailure? = null,
    val loadedOnce: Boolean = false,
) {
    val endReached: Boolean get() = loadedOnce && nextPageToken == null
    val canLoadMore: Boolean get() = loadedOnce && nextPageToken != null && !isLoadingMore && !isLoadingInitial && failure == null
    val isEmpty: Boolean get() = loadedOnce && items.isEmpty() && failure == null
}

/**
 * Token-based pagination for YouTube list endpoints. One request at a time; a refresh cancels
 * an in-flight load. Items with the same key are not duplicated across pages.
 */
class Pager<T>(
    private val scope: CoroutineScope,
    private val keyOf: (T) -> Any,
    private val load: suspend (pageToken: String?) -> Page<T>,
) {
    private val _state = MutableStateFlow(PagedState<T>())
    val state: StateFlow<PagedState<T>> = _state.asStateFlow()
    private var job: Job? = null

    fun refresh() {
        job?.cancel()
        _state.value = PagedState(isLoadingInitial = true)
        job = scope.launch { fetch(token = null, append = false) }
    }

    fun loadMore() {
        val s = _state.value
        if (!s.canLoadMore) return
        _state.update { it.copy(isLoadingMore = true) }
        job = scope.launch { fetch(token = s.nextPageToken, append = true) }
    }

    /** Retry after a failure: re-fetches the page that failed. */
    fun retry() {
        val s = _state.value
        if (!s.loadedOnce || s.items.isEmpty()) refresh()
        else {
            _state.update { it.copy(failure = null, isLoadingMore = true) }
            job = scope.launch { fetch(token = s.nextPageToken, append = true) }
        }
    }

    /** Local optimistic removal (e.g. after deleting a playlist item). */
    fun removeWhere(predicate: (T) -> Boolean) = _state.update { it.copy(items = it.items.filterNot(predicate)) }

    private suspend fun fetch(token: String?, append: Boolean) {
        try {
            val page = load(token)
            _state.update { prev ->
                val merged = if (append) {
                    val seen = prev.items.mapTo(HashSet(), keyOf)
                    prev.items + page.items.filter { seen.add(keyOf(it)) }
                } else {
                    page.items.distinctBy(keyOf)
                }
                // Guard against an API returning the same token forever.
                val next = page.nextPageToken?.takeIf { it != token }
                PagedState(items = merged, nextPageToken = next, loadedOnce = true)
            }
        } catch (c: CancellationException) {
            throw c
        } catch (e: YouTubeException) {
            _state.update { it.copy(isLoadingInitial = false, isLoadingMore = false, failure = e.failure, loadedOnce = true) }
        }
    }
}
