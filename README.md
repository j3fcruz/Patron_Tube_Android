# PatronHubDevs Tube

**Watch. Discover. Enjoy.** — an independent Android media app by PatronHubDevs IT Services (https://patronhubdevs.com).

- Application ID: `com.patronhubdevs.tube` · minSdk 26 · targetSdk 35 · v1.0.0 (build 1)
- Kotlin + Jetpack Compose (Material 3) · Media3 · Room · DataStore · Retrofit/OkHttp
- Narrow Rust core (`rust/tube-core`) for untrusted-input parsing via JNI
- Official Google sign-in (Credential Manager) and YouTube authorization (AuthorizationClient)
- YouTube Data API v3 + official YouTube IFrame player

This app uses YouTube API Services. YouTube Terms of Service: https://www.youtube.com/t/terms · Google Privacy Policy: https://policies.google.com/privacy

## Features

| Area | What works |
|---|---|
| Home | Search entry, quick actions, recently opened (YouTube + your media, labelled), saved videos |
| Search | Videos / channels / playlists, pagination, local search history (toggle + clear), SafeSearch |
| Explore | YouTube's official most-popular chart by region and category |
| Video | Details, Play (in-app official player; "Open in YouTube" only if embedding is disallowed or the player fails), Save (bookmark), Save to YouTube playlist, Share |
| Player sizes | Compact / Standard / Expanded / Fullscreen for both players (size menu, fullscreen button, Back steps out of Expanded/Fullscreen first); no miniplayer yet |
| Channel | Info (hidden subscriber counts respected), uploads, playlists, subscribe/unsubscribe with confirmation |
| Playlists | Your YouTube playlists (create, open, remove items) and separate on-device playlists |
| Library | Import your own audio/video (system picker), add authorized HTTPS streams, subtitles, bookmarks, history |
| Library player | Media3: background play (setting), picture-in-picture, notification/lock-screen controls, resume, speed, subtitles, offline for local files |
| Account | Optional Google sign-in, separate step-by-step YouTube permissions, sign out, disconnect & revoke |
| Settings | Theme, search/SafeSearch/region, playback, caches, delete-all, diagnostics, licenses, About signature |

Not available by design (policy): YouTube downloads/offline, background or PiP playback of YouTube videos, ad blocking, custom YouTube controls, personalized YouTube feed. See YOUTUBE_COMPLIANCE.md.

## Quick start

1. Read BUILD.md (Google Cloud setup, `local.properties`, Rust/NDK toolchain, wrapper checksum).
2. `.\gradlew.bat assembleDebug`
3. `.\gradlew.bat testDebugUnitTest connectedDebugAndroidTest`

## Repository map

```
app/                         Android app (see ARCHITECTURE.md for packages)
rust/tube-core/              Rust core + JNI bridge (cargo test / clippy)
tools/jvm-verify/run.sh      Offline verification for SDK-less environments
README.md ARCHITECTURE.md SECURITY.md PRIVACY.md YOUTUBE_COMPLIANCE.md BUILD.md TESTING.md THIRD_PARTY_LICENSES.md
```

## Status

See TESTING.md for exactly what has and has not been verified. Summary at authoring time: Rust core and the Android-independent Kotlin domain layer are verified by executed tests; the Android app has **not yet been compiled or run** (no Android SDK/Maven access in the authoring environment).

© PatronHubDevs IT Services. All rights reserved.
