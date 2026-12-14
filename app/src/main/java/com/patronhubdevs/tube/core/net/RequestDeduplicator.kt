package com.patronhubdevs.tube.core.net

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Coalesces concurrent identical requests: while a request for [K] is in flight, other
 * callers await the same result instead of spending quota again.
 *
 * If the owning caller is cancelled, waiters are not cancelled; they re-issue the request.
 */
class RequestDeduplicator<K : Any, V> {
    private val mutex = Mutex()
    private val inFlight = HashMap<K, CompletableDeferred<V>>()

    private class OwnerCancelled : Exception()

    suspend fun run(key: K, block: suspend () -> V): V {
        val (deferred, isOwner) = mutex.withLock {
            val existing = inFlight[key]
            if (existing != null) existing to false
            else CompletableDeferred<V>().also { inFlight[key] = it } to true
        }
        if (!isOwner) {
            return try {
                deferred.await()
            } catch (_: OwnerCancelled) {
                run(key, block)
            }
        }
        try {
            val value = block()
            deferred.complete(value)
            return value
        } catch (c: CancellationException) {
            deferred.completeExceptionally(OwnerCancelled())
            throw c
        } catch (t: Throwable) {
            deferred.completeExceptionally(t)
            throw t
        } finally {
            mutex.withLock { if (inFlight[key] === deferred) inFlight.remove(key) }
        }
    }

    suspend fun inFlightCount(): Int = mutex.withLock { inFlight.size }
}
