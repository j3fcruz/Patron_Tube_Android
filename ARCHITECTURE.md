# PatronHubDevs Tube — Architecture

## Product

An independent Android media app with two clearly separated halves:

1. **YouTube discovery** through official APIs: search, Explore (official most-popular chart by region/category), channels, playlists, optional account features (subscriptions, YouTube playlists) and playback in YouTube's official embedded player.
2. **Your own media**: a Library player (Media3) for user-owned files and user-authorized HTTPS streams with background play, picture-in-picture, resume, speed and subtitles, plus local playlists, bookmarks and history that work offline.

What it intentionally does not do (policy, see YOUTUBE_COMPLIANCE.md): YouTube downloads, offline YouTube, background/PiP YouTube playback, ad interference, custom YouTube player controls, scraping, personalized "home feed" (not offered by the API).

## Layers

```
ui/            Compose screens + ViewModels (one file per area), navigation, theme
  paging/      Pager (token pagination; pure Kotlin, unit-tested)
playback/
  youtube/     YouTubeEmbedPlayer — official IFrame Player in system WebView
  independent/ IndependentPlaybackService (Media3 MediaSessionService) + controller connection
data/
  auth/        GoogleSignInManager (identity), YouTubeAuthorizer (scopes/tokens), KeystoreCipher, AccountStore
  youtube/     Retrofit API, DTOs, mapper, YouTubeRemote (the only gateway to the API)
  repo/        YouTubeRepository, LibraryRepository, AccountRepository
  db/          Room (search history, bookmarks, recent, local media, local playlists, positions)
  prefs/       DataStore settings, quota estimate store
  local/       LocalMediaImporter (Storage Access Framework)
  net/         OkHttp factory, NetworkMonitor
core/          Pure Kotlin, no Android imports (compiled & tested on a plain JVM):
               quota, retry, dedup, rate limiting, TTL cache, error mapping, retention,
               playback isolation types, formatters, failure copy
nativecore/    CoreEngine interface + JNI bridge to rust/tube-core
rust/tube-core Deterministic parsers (see "Rust boundary")
```

Dependency direction: `ui → data/playback → core ← nativecore`. `core` never depends on Android.

Dependency injection: a single explicit `AppContainer` (manual DI). Rationale: ~20 objects, no scoping needs beyond app lifetime + ViewModel; avoids Hilt's annotation processing and build time. ViewModels are created with `viewModelFactory { initializer { … } }` via `tubeViewModel {}`.

## Authentication vs authorization

```
Sign in (identity)                          YouTube authorization (separate, incremental)
──────────────────                          ─────────────────────────────────────────────
Credential Manager                          Google Identity Services AuthorizationClient
GetSignInWithGoogleOption(webClientId)      authorize(scopes, account)
 → GoogleIdTokenCredential                   → token (silent) or PendingIntent (consent UI)
 → AccountProfile(email, name, photo)          MainActivity launches the PendingIntent
   encrypted in DataStore (Keystore AES-GCM)    (ConsentRequest flow, 5-minute timeout)
 ID token discarded (no backend)            Tokens: memory only, reused ≤ 45 min, cleared on 401
                                            revokeAccess() on "Disconnect"
```

- No WebView OAuth, no password fields, no credentials in source.
- `youtube` (manage) satisfies `youtube.readonly`; if already granted, reads request `youtube` silently instead of prompting again (`YouTubeScopes.toRequest`).
- Signed-out users can use everything except account features.

## YouTube API gateway (`YouTubeRemote`)

`publicRead` / `authorizedRead` / `authorizedWrite` → configuration check → `QuotaTracker.tryReserve` → `RateLimiter.acquire` → `RequestDeduplicator` (reads) → request with `RetryPolicy` (reads only) → `YouTubeErrorMapper`. A 401 on OAuth calls invalidates the token and retries exactly once. `lastFailure` feeds Diagnostics (operation + failure kind only).

## Playback provider isolation

Enforced three ways:

1. **Types** — `PlayableItem` is sealed: `YouTubeVideo(VideoId)` or `IndependentMedia`. `IndependentMedia` has a private constructor; the only factory is its nested `Guard`, which rejects YouTube-owned hosts (classified by Rust), cleartext, `file:`/`javascript:`/`data:` and credentials-in-URL, and fails closed if the native core is missing. `IndependentPlayerConnection.play()` accepts only `IndependentMedia`.
2. **Service boundary** — `IndependentPlaybackService.onAddMediaItems` ignores any URI a controller sends; it accepts only `local:<id>`, loads the row from Room and re-runs the guard. External controllers are limited to this app, trusted system controllers and the media notification.
3. **UI** — the YouTube screen sets PiP-eligible = false and pauses on background; `ProviderCapabilities` tells the UI what each provider may offer.

## Rust boundary (`rust/tube-core`)

Kept narrow on purpose: deterministic, security-relevant parsing of untrusted input, written once and tested natively and through JNI.

| Function | Why it is in Rust |
|---|---|
| `extract_video_id` | Parses untrusted shared text/links from other apps; strict host/ID rules, userinfo rejection, size limits |
| `is_youtube_host` | Single source of truth for the isolation guard |
| `parse_iso8601_seconds` | Overflow-checked parser for API durations |
| `normalize_query` / `query_key` | Strips control/bidi characters; stable dedup key for cache/history |
| `sniff` | Container signature check of user-selected files before Media3 |

Not in Rust (by design): Android lifecycle, UI, OAuth, permissions, Media3, networking. JNI surface: 7 static functions; every entry point uses `catch_unwind`, bounds inputs, and maps failures to safe "reject" values. The Kotlin side has **no duplicate implementation**; JVM unit tests use a table-driven fake, and `tools/jvm-verify/NativeContractCheck.kt` verifies the real JNI contract.

Build: `cargo-ndk` via the `buildRustCore` Gradle task (arm64-v8a, armeabi-v7a, x86_64, API 26).

## Offline-first (without unauthorized downloads)

Offline: settings, Library (local files), local playlists, bookmarks (IDs + metadata ≤ 30 days), search history, app history. YouTube features show an offline state. An offline banner reflects `NetworkMonitor`.

## Material decisions and deviations from the brief

| Topic | Decision | Reason |
|---|---|---|
| YouTube playback | IFrame Player API in system WebView | The Android Player API was retired (removed from policies Jan 2025); IFrame embed is the supported path. RMF Referer requirement met via `loadDataWithBaseURL`. |
| "Keystore-backed credential storage" | Account profile encrypted with Keystore AES-GCM; **access tokens are not persisted at all** | Play services caches grants; persisting tokens adds risk with no benefit. |
| Hilt | Not used; manual `AppContainer` | Small graph; brief allows "lightweight DI where justified". |
| Search-as-you-type | Not done; submit-only + local history filtering (debounced) | `search.list` costs 100 units. |
| Local playlists | Independent media only | Keeps the Media3 queue provider-pure; YouTube collections use bookmarks or YouTube playlists. |
| Personalized home | Not offered | No official API for a personalized feed / watch history. |
| Subtitle support | User-attached `.srt`/`.vtt` for independent media; speed via Media3 player settings | Uses Media3 built-ins. |
| Backend | None | No demonstrated requirement. |
