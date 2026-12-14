package com.patronhubdevs.tube.core

import com.patronhubdevs.tube.core.net.RateLimiter
import com.patronhubdevs.tube.core.net.RequestDeduplicator
import com.patronhubdevs.tube.core.net.RetryPolicy
import com.patronhubdevs.tube.core.net.TtlCache
import com.patronhubdevs.tube.core.net.execute
import com.patronhubdevs.tube.core.youtube.YouTubeException
import com.patronhubdevs.tube.core.youtube.YouTubeFailure
import com.patronhubdevs.tube.testing.FakeTime
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger
import kotlin.random.Random

class NetworkPolicyTest {

    @Test
    fun retriesTransientFailuresUpToMax() = runBlocking {
        val sleeps = mutableListOf<Long>()
        val calls = AtomicInteger()
        try {
            RetryPolicy(maxAttempts = 3).execute(Random(1), sleep = { sleeps += it }) {
                calls.incrementAndGet()
                throw YouTubeException(YouTubeFailure.Server(503))
            }
            fail("expected exception")
        } catch (e: YouTubeException) {
            assertEquals(YouTubeFailure.Server(503), e.failure)
        }
        assertEquals(3, calls.get())
        assertEquals(2, sleeps.size)
        assertTrue(sleeps.all { it in 250..8_000 })
    }

    @Test
    fun neverRetriesQuotaAuthOrClientErrors() = runBlocking {
        val nonRetryable = listOf(
            YouTubeFailure.QuotaExceeded(null),
            YouTubeFailure.AuthorizationRequired,
            YouTubeFailure.InsufficientScope,
            YouTubeFailure.BadRequest("invalid"),
            YouTubeFailure.NotConfigured("keyInvalid"),
            YouTubeFailure.Forbidden("forbidden"),
        )
        for (f in nonRetryable) {
            val calls = AtomicInteger()
            try {
                RetryPolicy(maxAttempts = 5).execute(sleep = { fail("must not sleep for $f") }) {
                    calls.incrementAndGet(); throw YouTubeException(f)
                }
            } catch (_: YouTubeException) { }
            assertEquals("attempts for $f", 1, calls.get())
        }
    }

    @Test
    fun honoursShortRetryAfterAndSucceeds() = runBlocking {
        val sleeps = mutableListOf<Long>()
        val result = RetryPolicy(maxAttempts = 3).execute(sleep = { sleeps += it }) { attempt ->
            if (attempt == 1) throw YouTubeException(YouTubeFailure.RateLimited(2)) else "ok"
        }
        assertEquals("ok", result)
        assertEquals(listOf(2000L), sleeps)
    }

    @Test
    fun backoffIsBounded() {
        val p = RetryPolicy(maxAttempts = 6, baseDelayMillis = 500, maxDelayMillis = 4000)
        for (attempt in 2..6) {
            val d = p.backoffMillis(attempt, Random(attempt))
            assertTrue("attempt $attempt delay $d", d in 250..4000)
        }
    }

    @Test
    fun dedupCoalescesConcurrentIdenticalRequests() = runBlocking {
        val dedup = RequestDeduplicator<String, Int>()
        val executions = AtomicInteger()
        val gate = CompletableDeferred<Unit>()
        coroutineScope {
            val a = async { dedup.run("q") { executions.incrementAndGet(); gate.await(); 42 } }
            yield()
            val b = async { dedup.run("q") { executions.incrementAndGet(); 7 } }
            val c = async { dedup.run("other") { executions.incrementAndGet(); 9 } }
            yield()
            gate.complete(Unit)
            assertEquals(42, a.await())
            assertEquals(42, b.await())
            assertEquals(9, c.await())
        }
        assertEquals(2, executions.get())
        assertEquals(0, dedup.inFlightCount())
    }

    @Test
    fun dedupPropagatesErrorsToWaiters() = runBlocking {
        val dedup = RequestDeduplicator<String, Int>()
        val gate = CompletableDeferred<Unit>()
        coroutineScope {
            val a = async { runCatching { dedup.run("k") { gate.await(); throw YouTubeException(YouTubeFailure.Offline) } } }
            yield()
            val b = async { runCatching { dedup.run("k") { 1 } } }
            yield()
            gate.complete(Unit)
            assertTrue(a.await().exceptionOrNull() is YouTubeException)
            assertTrue(b.await().exceptionOrNull() is YouTubeException)
        }
    }

    @Test
    fun dedupWaiterRerunsWhenOwnerCancelled() = runBlocking {
        val dedup = RequestDeduplicator<String, Int>()
        val started = CompletableDeferred<Unit>()
        coroutineScope {
            val owner = async { dedup.run("k") { started.complete(Unit); CompletableDeferred<Int>().await() } }
            started.await()
            val waiter = async { dedup.run("k") { 5 } }
            yield()
            owner.cancel()
            assertEquals(5, waiter.await())
        }
    }

    @Test
    fun rateLimiterAllowsBurstThenWaits() = runBlocking {
        val time = FakeTime(0)
        val sleeps = mutableListOf<Long>()
        val limiter = RateLimiter(capacity = 2, refillPerSecond = 2.0, time = time, sleep = { sleeps += it; time.advance(it) })
        limiter.acquire(); limiter.acquire()
        assertTrue(sleeps.isEmpty())
        limiter.acquire()
        assertEquals(listOf(500L), sleeps)
    }

    @Test
    fun ttlCacheExpiresAndEvicts() {
        val time = FakeTime(0)
        val cache = TtlCache<String, String>(maxEntries = 2, ttlMillis = 1000, time = time)
        cache.put("a", "1"); cache.put("b", "2")
        assertEquals("1", cache.get("a")) // a is now most recent
        cache.put("c", "3")              // evicts b (LRU)
        assertNull(cache.get("b"))
        time.advance(1001)
        assertNull(cache.get("a"))
        assertNull(cache.get("c"))
        assertEquals(0, cache.size())
    }
}
