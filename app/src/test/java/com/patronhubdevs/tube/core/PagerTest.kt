package com.patronhubdevs.tube.core

import com.patronhubdevs.tube.core.youtube.FailureMessages
import com.patronhubdevs.tube.core.youtube.YouTubeException
import com.patronhubdevs.tube.core.youtube.YouTubeFailure
import com.patronhubdevs.tube.data.youtube.Page
import com.patronhubdevs.tube.ui.paging.Pager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PagerTest {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)

    private val pages = mapOf(
        null to Page(listOf("a", "b"), "t2"),
        "t2" to Page(listOf("b", "c"), "t3"), // "b" duplicated across pages
        "t3" to Page(listOf("d"), null),
    )

    @Test
    fun appendsPagesDeduplicatesAndStops() {
        val requested = mutableListOf<String?>()
        val pager = Pager<String>(scope, { it }) { t -> requested += t; pages.getValue(t) }
        pager.refresh()
        assertEquals(listOf("a", "b"), pager.state.value.items)
        pager.loadMore()
        assertEquals(listOf("a", "b", "c"), pager.state.value.items)
        pager.loadMore()
        assertEquals(listOf("a", "b", "c", "d"), pager.state.value.items)
        assertTrue(pager.state.value.endReached)
        assertFalse(pager.state.value.canLoadMore)
        pager.loadMore() // no-op at end
        assertEquals(listOf(null, "t2", "t3"), requested)
    }

    @Test
    fun failureThenRetryResumesFromSamePage() {
        var failNext = false
        val pager = Pager<String>(scope, { it }) { t ->
            if (failNext && t == "t2") { failNext = false; throw YouTubeException(YouTubeFailure.Offline) }
            pages.getValue(t)
        }
        pager.refresh()
        failNext = true
        pager.loadMore()
        assertEquals(YouTubeFailure.Offline, pager.state.value.failure)
        assertEquals(listOf("a", "b"), pager.state.value.items)
        assertFalse(pager.state.value.canLoadMore)
        pager.retry()
        assertNull(pager.state.value.failure)
        assertEquals(listOf("a", "b", "c"), pager.state.value.items)
    }

    @Test
    fun repeatedTokenDoesNotLoopForever() {
        val pager = Pager<String>(scope, { it }) { t -> Page(listOf("x$t"), "same") }
        pager.refresh()
        pager.loadMore()
        assertTrue(pager.state.value.endReached)
    }

    @Test
    fun emptyResultIsDistinctFromFailure() {
        val pager = Pager<String>(scope, { it }) { Page(emptyList(), null) }
        pager.refresh()
        assertTrue(pager.state.value.isEmpty)
        assertNull(pager.state.value.failure)
    }

    @Test
    fun failureCopyOffersTheRightAction() {
        assertEquals(FailureMessages.Action.AUTHORIZE, FailureMessages.of(YouTubeFailure.AuthorizationRequired).action)
        assertEquals(FailureMessages.Action.OPEN_DIAGNOSTICS, FailureMessages.of(YouTubeFailure.NotConfigured("x")).action)
        assertNull(FailureMessages.of(YouTubeFailure.QuotaExceeded(0L)).action) // never invite retry on quota
        assertEquals(FailureMessages.Action.RETRY, FailureMessages.of(YouTubeFailure.Offline).action)
    }
}
