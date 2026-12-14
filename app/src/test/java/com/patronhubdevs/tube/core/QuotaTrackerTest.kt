package com.patronhubdevs.tube.core

import com.patronhubdevs.tube.core.quota.QuotaDecision
import com.patronhubdevs.tube.core.quota.QuotaStore
import com.patronhubdevs.tube.core.quota.QuotaTracker
import com.patronhubdevs.tube.core.quota.YouTubeOperation
import com.patronhubdevs.tube.testing.FakeTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZonedDateTime

class QuotaTrackerTest {
    // 2026-12-13 10:00 Pacific
    private val start = ZonedDateTime.of(2026, 12, 13, 10, 0, 0, 0, QuotaTracker.PACIFIC).toInstant().toEpochMilli()

    @Test
    fun reservesUntilBudgetThenDenies() {
        val tracker = QuotaTracker(dailyBudget = 250, time = FakeTime(start))
        assertEquals(QuotaDecision.Allowed, tracker.tryReserve(YouTubeOperation.SEARCH_LIST))
        assertEquals(QuotaDecision.Allowed, tracker.tryReserve(YouTubeOperation.SEARCH_LIST))
        val denied = tracker.tryReserve(YouTubeOperation.SEARCH_LIST)
        assertTrue(denied is QuotaDecision.Denied && denied.reason == QuotaDecision.Reason.LOCAL_BUDGET)
        // Cheap calls still fit.
        assertEquals(QuotaDecision.Allowed, tracker.tryReserve(YouTubeOperation.VIDEOS_LIST))
        assertEquals(49, tracker.remainingUnits())
    }

    @Test
    fun resetsAtPacificMidnight() {
        val time = FakeTime(start)
        val tracker = QuotaTracker(dailyBudget = 100, time = time)
        tracker.tryReserve(YouTubeOperation.SEARCH_LIST)
        assertEquals(0, tracker.remainingUnits())
        val reset = tracker.nextResetMillis()
        assertEquals(ZonedDateTime.of(2026, 12, 14, 0, 0, 0, 0, QuotaTracker.PACIFIC).toInstant().toEpochMilli(), reset)
        time.now = reset - 1
        assertEquals(0, tracker.remainingUnits())
        time.now = reset
        assertEquals(100, tracker.remainingUnits())
    }

    @Test
    fun serverExhaustionBlocksUntilReset() {
        val time = FakeTime(start)
        val tracker = QuotaTracker(dailyBudget = 10_000, time = time)
        tracker.markExhausted()
        val d = tracker.tryReserve(YouTubeOperation.VIDEOS_LIST)
        assertTrue(d is QuotaDecision.Denied && d.reason == QuotaDecision.Reason.SERVER_EXHAUSTED)
        time.now = tracker.nextResetMillis()
        assertEquals(QuotaDecision.Allowed, tracker.tryReserve(YouTubeOperation.VIDEOS_LIST))
    }

    @Test
    fun persistsAndRestoresSameDayOnly() {
        val time = FakeTime(start)
        val store = QuotaStore.InMemory()
        QuotaTracker(1000, time, store).tryReserve(YouTubeOperation.SEARCH_LIST)
        assertEquals(900, QuotaTracker(1000, time, store).remainingUnits())
        time.advance(24L * 3600 * 1000)
        assertEquals(1000, QuotaTracker(1000, time, store).remainingUnits())
    }
}

class ScopePolicyTest {
    private val r = com.patronhubdevs.tube.core.quota.YouTubeScopes.READONLY
    private val m = com.patronhubdevs.tube.core.quota.YouTubeScopes.MANAGE

    @Test
    fun manageSatisfiesReadButNotViceVersa() {
        val s = com.patronhubdevs.tube.core.quota.YouTubeScopes
        assertTrue(s.satisfies(setOf(m), r))
        assertTrue(s.satisfies(setOf(r), r))
        assertTrue(!s.satisfies(setOf(r), m))
        assertTrue(!s.satisfies(emptySet(), r))
    }

    @Test
    fun avoidsSecondConsentWhenManageAlreadyGranted() {
        val s = com.patronhubdevs.tube.core.quota.YouTubeScopes
        assertEquals(setOf(m), s.toRequest(setOf(m), setOf(r)))
        assertEquals(setOf(r), s.toRequest(emptySet(), setOf(r)))
        assertEquals(setOf(m), s.toRequest(setOf(r), setOf(m)))
    }

    @Test
    fun everyOperationDeclaresScopeMatchingItsAuthLevel() {
        for (op in YouTubeOperation.entries) {
            when (op.auth) {
                com.patronhubdevs.tube.core.quota.AuthRequirement.API_KEY -> assertEquals(null, op.requiredScope)
                com.patronhubdevs.tube.core.quota.AuthRequirement.OAUTH_READ -> assertEquals(r, op.requiredScope)
                com.patronhubdevs.tube.core.quota.AuthRequirement.OAUTH_WRITE -> {
                    assertEquals(m, op.requiredScope)
                    assertTrue("writes cost >= 50 units: $op", op.quotaCost >= 50)
                }
            }
        }
    }
}
