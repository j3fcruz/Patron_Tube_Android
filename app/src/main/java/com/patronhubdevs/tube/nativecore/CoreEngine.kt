package com.patronhubdevs.tube.nativecore

/**
 * Kotlin view of the Rust `tube-core` library. The production implementation is
 * [NativeCoreEngine]; JVM unit tests use a fake. There is deliberately NO Kotlin
 * re-implementation of these parsers (single source of truth: rust/tube-core).
 *
 * Every function is fail-closed: if the native library is unavailable the engine
 * refuses (null / false / Unknown) rather than guessing.
 */
interface CoreEngine {
    val isAvailable: Boolean
    val version: String?

    /** First valid YouTube video ID in untrusted text, or null. */
    fun extractVideoId(text: String): String?

    /** True when host is YouTube-owned (fail-closed: true when unavailable). */
    fun isYouTubeHost(host: String): Boolean

    /** ISO-8601 duration -> seconds, or null when malformed. */
    fun parseDurationSeconds(iso8601: String): Long?

    /** Query text to send to search.list. */
    fun normalizeQuery(query: String): String

    /** Case-insensitive de-dup/history key. */
    fun queryKey(query: String): String

    fun sniffMedia(header: ByteArray): MediaKind

    /** True when [raw] is itself a syntactically valid YouTube video ID. */
    fun isValidVideoId(raw: String): Boolean = extractVideoId(raw) == raw
}

/** Codes mirror `MediaKind` in rust/tube-core/src/sniff.rs. Never renumber. */
enum class MediaKind(val code: Int, val isVideoContainer: Boolean) {
    Unknown(0, false),
    Mp4(1, true),
    Matroska(2, true),
    Mp3(3, false),
    Flac(4, false),
    Ogg(5, false),
    Wav(6, false),
    Avi(7, true),
    MpegTs(8, true),
    Aac(9, false),
    Amr(10, false);

    val isPlayable: Boolean get() = this != Unknown

    companion object {
        fun fromCode(code: Int): MediaKind = entries.firstOrNull { it.code == code } ?: Unknown
    }
}
