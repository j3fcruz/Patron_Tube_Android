package com.patronhubdevs.tube.testing

import com.patronhubdevs.tube.core.TimeSource
import com.patronhubdevs.tube.nativecore.CoreEngine
import com.patronhubdevs.tube.nativecore.MediaKind

/** Manually advanced clock. */
class FakeTime(var now: Long) : TimeSource {
    override fun nowMillis(): Long = now
    fun advance(ms: Long) { now += ms }
}

/**
 * Table-driven CoreEngine for JVM tests. It is NOT a parser: it answers from fixed tables so
 * tests exercise Kotlin logic only. The real parsers are tested in rust/tube-core (cargo test)
 * and through JNI in tools/jvm-verify (NativeContractCheck).
 */
class FakeCoreEngine(
    override val isAvailable: Boolean = true,
    private val youtubeHosts: Set<String> = setOf("youtube.com", "www.youtube.com", "youtu.be", "rr1---sn.googlevideo.com"),
    private val validIds: Set<String> = setOf("dQw4w9WgXcQ", "abcdefghijk"),
) : CoreEngine {
    override val version: String? = if (isAvailable) "fake" else null
    override fun extractVideoId(text: String): String? = validIds.firstOrNull { text.contains(it) }.takeIf { isAvailable }
    override fun isYouTubeHost(host: String): Boolean = !isAvailable || host.lowercase() in youtubeHosts
    override fun parseDurationSeconds(iso8601: String): Long? = mapOf("PT1M" to 60L, "PT1H" to 3600L)[iso8601]
    override fun normalizeQuery(query: String): String = query.trim()
    override fun queryKey(query: String): String = query.trim().lowercase()
    override fun sniffMedia(header: ByteArray): MediaKind = if (header.isNotEmpty()) MediaKind.Mp4 else MediaKind.Unknown
}
