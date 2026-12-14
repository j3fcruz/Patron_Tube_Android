package com.patronhubdevs.tube.core.net

import com.patronhubdevs.tube.core.youtube.YouTubeException
import com.patronhubdevs.tube.core.youtube.YouTubeFailure
import kotlinx.coroutines.delay
import kotlin.math.min
import kotlin.random.Random

/**
 * Bounded exponential backoff with full jitter. Never retries quota, auth, scope, 4xx,
 * or configuration failures — only transient network/server/rate-limit failures.
 */
data class RetryPolicy(
    val maxAttempts: Int = 3,
    val baseDelayMillis: Long = 500,
    val maxDelayMillis: Long = 8_000,
) {
    init {
        require(maxAttempts in 1..6) { "maxAttempts must be 1..6" }
        require(baseDelayMillis in 1..maxDelayMillis)
    }

    /** Delay before attempt [attempt] (2-based: the first retry). */
    fun backoffMillis(attempt: Int, random: Random = Random.Default): Long {
        val exp = min(maxDelayMillis, baseDelayMillis shl (attempt - 2).coerceIn(0, 20))
        return random.nextLong(exp / 2, exp + 1) // "equal jitter": [exp/2, exp]
    }

    fun isRetryable(t: Throwable): Boolean {
        val failure = (t as? YouTubeException)?.failure ?: return false
        return when (failure) {
            is YouTubeFailure.RateLimited -> (failure.retryAfterSeconds ?: 0) <= MAX_HONORED_RETRY_AFTER_S
            else -> failure.isTransient
        }
    }

    companion object {
        const val MAX_HONORED_RETRY_AFTER_S = 10L
        val NONE = RetryPolicy(maxAttempts = 1)
    }
}

suspend fun <T> RetryPolicy.execute(
    random: Random = Random.Default,
    sleep: suspend (Long) -> Unit = { delay(it) },
    block: suspend (attempt: Int) -> T,
): T {
    var attempt = 1
    while (true) {
        try {
            return block(attempt)
        } catch (t: Throwable) {
            if (t is kotlinx.coroutines.CancellationException) throw t
            if (attempt >= maxAttempts || !isRetryable(t)) throw t
            attempt++
            val retryAfter = ((t as? YouTubeException)?.failure as? YouTubeFailure.RateLimited)?.retryAfterSeconds
            val wait = retryAfter?.let { min(it * 1000, maxDelayMillis) } ?: backoffMillis(attempt, random)
            sleep(wait)
        }
    }
}
