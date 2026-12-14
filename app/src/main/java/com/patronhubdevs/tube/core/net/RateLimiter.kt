package com.patronhubdevs.tube.core.net

import com.patronhubdevs.tube.core.TimeSource
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Token-bucket limiter so UI bursts (fast scrolling/paging) can't hammer the API. */
class RateLimiter(
    private val capacity: Int = 5,
    private val refillPerSecond: Double = 2.0,
    private val time: TimeSource = TimeSource.System,
    private val sleep: suspend (Long) -> Unit = { delay(it) },
) {
    init {
        require(capacity > 0 && refillPerSecond > 0)
    }

    private val mutex = Mutex()
    private var tokens = capacity.toDouble()
    private var lastRefill = time.nowMillis()

    suspend fun acquire() {
        while (true) {
            val waitMs = mutex.withLock {
                refill()
                if (tokens >= 1.0) {
                    tokens -= 1.0
                    return
                }
                (((1.0 - tokens) / refillPerSecond) * 1000).toLong().coerceAtLeast(1)
            }
            sleep(waitMs)
        }
    }

    private fun refill() {
        val now = time.nowMillis()
        val elapsed = (now - lastRefill).coerceAtLeast(0)
        if (elapsed > 0) {
            tokens = (tokens + elapsed / 1000.0 * refillPerSecond).coerceAtMost(capacity.toDouble())
            lastRefill = now
        }
    }
}
