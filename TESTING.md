# Testing — PatronHubDevs Tube

Status labels: **VERIFIED** (executed, passed, evidence below) · **IMPLEMENTED** (code + tests written, not executed) · **NOT VERIFIED** · **BLOCKED**.

## 1. What was actually executed (authoring environment, 2026-12-13)

Environment: Linux, JDK 21, Rust 1.97 / cargo 1.97, Kotlin compiler 2.0.21 (bundled with the authoring environment's Gradle 8.14.3). **No Android SDK**; Google Maven / Maven Central / Gradle plugin portal unreachable. Full log: `reports/verification-log.txt` (reproduce with `tools/jvm-verify/run.sh`).

| Suite | Scope | Result |
|---|---|---|
| `cargo test --locked` (rust/tube-core) | link/ID parsing & spoofing, host classification, ISO-8601 durations incl. overflow, query normalization, media sniffing incl. 600-buffer no-panic sweep | **VERIFIED — 18/18 passed** |
| `cargo clippy --all-targets --features android -D warnings` | incl. JNI bridge; `unwrap/expect/panic` denied | **VERIFIED — 0 warnings** |
| `cargo build --release --features android` (host) | JNI symbols exported | **VERIFIED — 7 `Java_com_patronhubdevs_tube_nativecore_NativeBridge_*` symbols** |
| `cargo audit --deny warnings` (cargo-audit 0.23.0, 1 641 advisories) | 31 crates in Cargo.lock | **VERIFIED — 0 advisories** |
| Kotlin JVM unit tests (`app/src/test/.../core/*`) run via `tools/jvm-verify` (JUnit-4 shim + reflective runner) | QuotaTracker (budget, Pacific reset, server exhaustion, persistence), scopes, RetryPolicy, RequestDeduplicator (coalescing, errors, owner cancellation), RateLimiter, TtlCache, error parsing/mapping, playback isolation guard/router/capabilities, retention, formatters, Pager (pagination, dedup, retry, loop guard), failure copy | **VERIFIED — 41/41 passed** |
| JNI contract (`tools/jvm-verify/NativeContractCheck.kt`) | Real `NativeBridge`/`NativeCoreEngine` → host `libtube_core.so`; every entry point; fail-closed when the library is missing; guard using the native host classifier | **VERIFIED — 24/24 passed** |

The shim only replaces `org.junit.Test`/`Assert`; test sources are the same files Gradle runs.

## 2. Written but not executed (require the Android toolchain)

| Suite | Location | Status |
|---|---|---|
| MockWebServer API tests: fixture serialization/mapping, invalid-ID dropping, non-HTTPS thumbnail rejection, request params/headers, quotaExceeded latching (no further network), read retry on 503, writes never retried, 401 → invalidate + single retry with fresh token, API key never sent with OAuth, missing key → no network, 5 concurrent identical searches → 1 request, subscribe body + 50-unit accounting | `app/src/test/.../data/YouTubeApiIntegrationTest.kt` | IMPLEMENTED · NOT RUN |
| Native library loads on device + parsing + guard | `androidTest/InstrumentedTests.kt › NativeCoreOnDeviceTest` | IMPLEMENTED · NOT RUN |
| Keystore AES-GCM round trip, tamper detection, random IV | `› KeystoreCipherTest` | IMPLEMENTED · NOT RUN |
| Room: retention strip/delete, case-insensitive history dedup, cascade cleanup, stored YouTube URL rejected at play time | `› LibraryDatabaseTest` | IMPLEMENTED · NOT RUN |
| Release posture: cleartext disabled, only 2 exported app components, backup disabled, no storage/location/contacts/accounts permissions | `› ReleaseSecurityPostureTest` | IMPLEMENTED · NOT RUN |

Run: `.\gradlew.bat testDebugUnitTest` and `.\gradlew.bat connectedDebugAndroidTest`.

## 3. Manual verification checklist (live Google services — cannot be automated honestly)

Mocked tests are **not** evidence of live Google behaviour. Record device, Android version, build and result for each:

1. Fresh install → consent gate blocks the app until accepted; policy readable offline.
2. Search/Explore/channel/playlist with a restricted API key → results; Diagnostics shows "Configured" and the right SHA-1.
3. Sign in with Google (account chooser), cancel path, no-account path, device without Play services.
4. Open Subscriptions → consent for `youtube.readonly` only; deny path; grant path.
5. Subscribe → confirmation dialog → consent for `youtube` → subscription visible on youtube.com; unsubscribe.
6. Create playlist (private), add a video, remove it (confirmation).
7. Disconnect & revoke → app access gone from https://myaccount.google.com/permissions.
8. YouTube player: plays with native controls and ads; **no error 153**; fullscreen works; Home/lock → playback stops; no PiP offered; YouTube logo opens the YouTube app.
9. Embedding-disabled video → message + "Open in YouTube". A player error shows Retry and "Open in YouTube"; a working video never shows "Open in YouTube" on the player screen.
10. Library: import MP4/MKV/MP3 via picker; non-media file rejected; HTTPS stream added; YouTube URL rejected; play offline (airplane mode); background play + notification; setting off → pauses in background; PiP; resume position; attach .srt; speed.
11. Share a YouTube link from another app → opens the video page; text without a link → message.
12. Quota: Diagnostics counter increases (search +100); simulated exhaustion shows the quota state without retries.
13. Delete all data → library/history/bookmarks/account cleared.

## 4. Not implemented

- In-app APK Integrity manifest import (PatronHubDevs standard 2.2) — out of this brief's scope; not started.
- Compose UI tests for screens (only logic/DB/security instrumented tests exist).
- Automated live-Google tests (intentionally not faked).

## Player size modes (device checklist — NOT yet run)

Applies to the YouTube player and the Library (Media3) player. Modes: Compact, Standard, Expanded, Fullscreen (no miniplayer).
1. Standard → Expanded → Fullscreen → back: playback never restarts, position unchanged (check with the YouTube/Media3 seek bar and audio staying continuous).
2. Fullscreen: status and navigation bars hidden, forced landscape, swipe from the edge shows bars transiently; "Exit fullscreen" and system Back both return to Standard, portrait orientation restored.
3. Expanded: top bar and details hidden, strip below the video with Back / Restore size / size menu / Fullscreen; nothing drawn over the video.
4. Compact vs Standard: shorter player box, video letterboxed, never stretched.
5. Rotate in every mode: no restart, correct layout, mode kept; landscape Standard/Compact/Expanded all use the full window.
6. Back gesture in Expanded/Fullscreen first returns to Standard; a second Back leaves the screen.
7. Library player: PiP still works; entering PiP while Expanded/Fullscreen shows only the video.
8. YouTube's own fullscreen button inside the embed still works (it opens the platform fullscreen view).
9. Tablet and small phone (≤360dp wide): strip buttons don't clip.
