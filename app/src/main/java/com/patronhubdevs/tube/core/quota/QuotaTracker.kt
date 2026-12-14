package com.patronhubdevs.tube.core.quota

import com.patronhubdevs.tube.core.TimeSource
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Client-side quota guard. YouTube Data API quota resets at midnight Pacific Time.
 *
 * This is an *estimate* used to avoid burning the project's quota from one device; the
 * server remains authoritative. When the server reports `quotaExceeded`, [markExhausted]
 * blocks further non-essential calls until the next reset.
 *
 * Note: quota is per Google Cloud project (shared by all installs), so the per-device
 * budget ([dailyBudget]) should be set well below the project allocation.
 */
class QuotaTracker(
    private val dailyBudget: Int,
    private val time: TimeSource = TimeSource.System,
    private val store: QuotaStore = QuotaStore.InMemory(),
) {
    init {
        require(dailyBudget > 0) { "dailyBudget must be positive" }
    }

    private val lock = Any()
    private var state: QuotaSnapshot = store.load()?.takeIf { it.quotaDay == currentDay() } ?: fresh()

    fun snapshot(): QuotaSnapshot = synchronized(lock) { rollIfNeeded(); state }

    /** Reserves [operation]'s cost. Returns false (and reserves nothing) if it would exceed budget. */
    fun tryReserve(operation: YouTubeOperation): QuotaDecision = synchronized(lock) {
        rollIfNeeded()
        when {
            state.serverExhausted -> QuotaDecision.Denied(QuotaDecision.Reason.SERVER_EXHAUSTED, nextResetMillis())
            state.unitsUsed + operation.quotaCost > dailyBudget ->
                QuotaDecision.Denied(QuotaDecision.Reason.LOCAL_BUDGET, nextResetMillis())
            else -> {
                state = state.copy(unitsUsed = state.unitsUsed + operation.quotaCost)
                store.save(state)
                QuotaDecision.Allowed
            }
        }
    }

    /** Server rejected with quotaExceeded/dailyLimitExceeded. */
    fun markExhausted() = synchronized(lock) {
        rollIfNeeded()
        state = state.copy(serverExhausted = true)
        store.save(state)
    }

    fun remainingUnits(): Int = synchronized(lock) { rollIfNeeded(); (dailyBudget - state.unitsUsed).coerceAtLeast(0) }

    val budget: Int get() = dailyBudget

    fun nextResetMillis(): Long {
        val tomorrow = currentDay().plusDays(1)
        return tomorrow.atStartOfDay(PACIFIC).toInstant().toEpochMilli()
    }

    private fun rollIfNeeded() {
        val today = currentDay()
        if (state.quotaDay != today) {
            state = fresh()
            store.save(state)
        }
    }

    private fun fresh() = QuotaSnapshot(quotaDay = currentDay(), unitsUsed = 0, serverExhausted = false)

    private fun currentDay(): LocalDate = Instant.ofEpochMilli(time.nowMillis()).atZone(PACIFIC).toLocalDate()

    companion object {
        val PACIFIC: ZoneId = ZoneId.of("America/Los_Angeles")
    }
}

data class QuotaSnapshot(val quotaDay: LocalDate, val unitsUsed: Int, val serverExhausted: Boolean)

sealed interface QuotaDecision {
    data object Allowed : QuotaDecision
    data class Denied(val reason: Reason, val resetAtMillis: Long) : QuotaDecision
    enum class Reason { LOCAL_BUDGET, SERVER_EXHAUSTED }
}

interface QuotaStore {
    fun load(): QuotaSnapshot?
    fun save(snapshot: QuotaSnapshot)

    class InMemory : QuotaStore {
        @Volatile private var value: QuotaSnapshot? = null
        override fun load() = value
        override fun save(snapshot: QuotaSnapshot) { value = snapshot }
    }
}
