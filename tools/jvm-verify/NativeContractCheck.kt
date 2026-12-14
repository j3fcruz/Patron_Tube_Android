// Verifies the Kotlin <-> Rust JNI contract end-to-end on a desktop JVM: loads the host build of
// rust/tube-core (`cargo build --release --features android`) through the real NativeBridge /
// NativeCoreEngine classes and checks every entry point, including fail-closed behaviour.
import com.patronhubdevs.tube.core.playback.GuardResult
import com.patronhubdevs.tube.core.playback.IndependentMediaGuard
import com.patronhubdevs.tube.nativecore.MediaKind
import com.patronhubdevs.tube.nativecore.NativeCoreEngine
import kotlin.system.exitProcess

private var failures = 0
private var checks = 0

private fun check(name: String, ok: Boolean) {
    checks++
    if (ok) println("PASS  $name") else { failures++; println("FAIL  $name") }
}

fun main(args: Array<String>) {
    val libPath = args.single()
    val engine = NativeCoreEngine(loader = { System.load(libPath) })
    check("native library loads", engine.isAvailable)
    check("core version reported", engine.version == "1.0.0")

    check("extract id from share text", engine.extractVideoId("Watch https://youtu.be/dQw4w9WgXcQ?si=x now") == "dQw4w9WgXcQ")
    check("reject spoofed userinfo link", engine.extractVideoId("https://youtube.com@evil.example/watch?v=dQw4w9WgXcQ") == null)
    check("bare id valid", engine.isValidVideoId("dQw4w9WgXcQ"))
    check("bare id invalid", !engine.isValidVideoId("dQw4w9WgXc!"))
    check("unicode input safe", engine.extractVideoId("日本語 テキスト 🎬") == null)
    check("youtube host", engine.isYouTubeHost("rr5---sn-x.googlevideo.com"))
    check("non-youtube host", !engine.isYouTubeHost("archive.org"))
    check("duration PT1H2M3S", engine.parseDurationSeconds("PT1H2M3S") == 3723L)
    check("duration invalid -> null", engine.parseDurationSeconds("P1Y") == null)
    check("normalize query", engine.normalizeQuery("  lo-fi \t beats ​ ") == "lo-fi beats")
    check("query key", engine.queryKey(" Kotlin  COMPOSE ") == "kotlin compose")
    check("sniff mp4", engine.sniffMedia("\u0000\u0000\u0000 ftypisom\u0000\u0000".toByteArray(Charsets.ISO_8859_1)) == MediaKind.Mp4)
    check("sniff zip rejected", engine.sniffMedia(byteArrayOf(0x50, 0x4B, 0x03, 0x04)) == MediaKind.Unknown)
    check("sniff empty", engine.sniffMedia(ByteArray(0)) == MediaKind.Unknown)
    check("sniff large buffer bounded", engine.sniffMedia(ByteArray(10_000_000)) == MediaKind.Unknown)
    check("oversized string rejected", engine.extractVideoId("a".repeat(5000) + " https://youtu.be/dQw4w9WgXcQ") == null)

    val guard = IndependentMediaGuard(engine)
    check("guard blocks googlevideo via native", (guard.check("https://r1---sn.googlevideo.com/videoplayback", "x") as? GuardResult.Rejected)?.reason == GuardResult.Reason.YOUTUBE_CONTENT)
    check("guard allows archive.org via native", guard.check("https://archive.org/download/a/a.mp4", "x") is GuardResult.Accepted)

    val broken = NativeCoreEngine(loader = { throw UnsatisfiedLinkError("simulated") })
    check("missing lib: unavailable", !broken.isAvailable)
    check("missing lib: host check fails closed", broken.isYouTubeHost("archive.org"))
    check("missing lib: no id extraction", broken.extractVideoId("dQw4w9WgXcQ") == null)
    check("missing lib: guard refuses", guard.let { IndependentMediaGuard(broken).check("content://x/1", "t") is GuardResult.Rejected })

    println("\n${checks - failures} passed, $failures failed")
    if (failures > 0) exitProcess(1)
}
