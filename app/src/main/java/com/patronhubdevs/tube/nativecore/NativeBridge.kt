package com.patronhubdevs.tube.nativecore

/**
 * Raw JNI declarations. Symbol names must match rust/tube-core/src/jni_bridge.rs
 * (`Java_com_patronhubdevs_tube_nativecore_NativeBridge_<name>`). Kept by R8 (proguard-rules.pro).
 */
object NativeBridge {
    @JvmStatic external fun nativeExtractVideoId(input: String): String?
    @JvmStatic external fun nativeIsYouTubeHost(host: String): Boolean
    @JvmStatic external fun nativeParseDurationSeconds(input: String): Long
    @JvmStatic external fun nativeNormalizeQuery(input: String): String?
    @JvmStatic external fun nativeQueryKey(input: String): String?
    @JvmStatic external fun nativeSniffMedia(header: ByteArray): Int
    @JvmStatic external fun nativeCoreVersion(): String?
}

/**
 * Production [CoreEngine]. Loads `libtube_core.so` once. If loading fails (e.g. a build made
 * with `tube.skipRust=true`), every operation fails closed and Diagnostics reports it.
 */
class NativeCoreEngine(
    loader: () -> Unit = { System.loadLibrary("tube_core") },
) : CoreEngine {

    private val loadError: Throwable? = try {
        loader()
        null
    } catch (t: UnsatisfiedLinkError) {
        t
    } catch (t: SecurityException) {
        t
    }

    override val isAvailable: Boolean = loadError == null

    val loadFailureReason: String? get() = loadError?.javaClass?.simpleName

    override val version: String? = if (isAvailable) safe(null) { NativeBridge.nativeCoreVersion() } else null

    override fun extractVideoId(text: String): String? =
        if (!isAvailable) null else safe(null) { NativeBridge.nativeExtractVideoId(text) }

    override fun isYouTubeHost(host: String): Boolean =
        if (!isAvailable) true else safe(true) { NativeBridge.nativeIsYouTubeHost(host) }

    override fun parseDurationSeconds(iso8601: String): Long? =
        if (!isAvailable) null else safe(-1L) { NativeBridge.nativeParseDurationSeconds(iso8601) }.takeIf { it >= 0 }

    override fun normalizeQuery(query: String): String =
        if (!isAvailable) "" else safe(null) { NativeBridge.nativeNormalizeQuery(query) } ?: ""

    override fun queryKey(query: String): String =
        if (!isAvailable) "" else safe(null) { NativeBridge.nativeQueryKey(query) } ?: ""

    override fun sniffMedia(header: ByteArray): MediaKind =
        if (!isAvailable) MediaKind.Unknown else MediaKind.fromCode(safe(0) { NativeBridge.nativeSniffMedia(header) })

    private inline fun <T> safe(fallback: T, block: () -> T): T =
        try {
            block()
        } catch (_: UnsatisfiedLinkError) {
            fallback
        }
}
