package com.patronhubdevs.tube.core.net

import com.patronhubdevs.tube.core.TimeSource

/**
 * Small in-memory LRU with time-to-live, used to reuse very recent API responses
 * (back navigation, rotation) without spending quota. Memory only, minutes-scale TTL —
 * far inside the 30-day YouTube API data retention limit; cleared on sign-out.
 */
class TtlCache<K : Any, V : Any>(
    private val maxEntries: Int,
    private val ttlMillis: Long,
    private val time: TimeSource = TimeSource.System,
) {
    init {
        require(maxEntries > 0 && ttlMillis > 0)
    }

    private data class Entry<V>(val value: V, val storedAt: Long)

    private val map = object : LinkedHashMap<K, Entry<V>>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<K, Entry<V>>?): Boolean = size > maxEntries
    }

    @Synchronized
    fun get(key: K): V? {
        val e = map[key] ?: return null
        if (time.nowMillis() - e.storedAt > ttlMillis) {
            map.remove(key)
            return null
        }
        return e.value
    }

    @Synchronized
    fun put(key: K, value: V) {
        map[key] = Entry(value, time.nowMillis())
    }

    @Synchronized
    fun clear() = map.clear()

    @Synchronized
    fun size(): Int = map.size
}
