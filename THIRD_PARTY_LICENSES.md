PatronHubDevs Tube — Third-party software
==========================================

This product includes the following third-party components. Versions are those pinned in
gradle/libs.versions.toml and rust/tube-core/Cargo.lock. Full license texts:
Apache-2.0: https://www.apache.org/licenses/LICENSE-2.0
MIT: https://opensource.org/license/mit
Unlicense: https://unlicense.org
Unicode-3.0: https://www.unicode.org/license.txt

ANDROID / KOTLIN (Apache-2.0 unless noted)
------------------------------------------
- Kotlin standard library, kotlinx.coroutines 1.10.1, kotlinx.serialization 1.8.0 — JetBrains s.r.o. — Apache-2.0
- AndroidX: core-ktx 1.15.0, activity-compose 1.10.0, lifecycle 2.8.7, navigation-compose 2.8.7,
  Compose (BOM 2025.02.00: ui, material3, material-icons-extended), Room 2.6.1,
  DataStore 1.1.2, webkit 1.12.1, credentials 1.5.0 — The Android Open Source Project — Apache-2.0
- AndroidX Media3 1.5.1 (exoplayer, session, ui) — The Android Open Source Project — Apache-2.0
- Guava (transitive via Media3) — Google LLC — Apache-2.0
- Retrofit 2.11.0 + kotlinx-serialization converter — Square, Inc. — Apache-2.0
- OkHttp 4.12.0, Okio — Square, Inc. — Apache-2.0
- Coil 2.7.0 — Coil Contributors — Apache-2.0
- Google Identity Services: googleid 1.1.1 — Google LLC — Apache-2.0
- Google Play services auth 21.4.0 (and transitive play-services-base/basement/tasks) —
  Google LLC — Android Software Development Kit License / Google APIs Terms of Service
  (proprietary; distributed under Google's terms)

RUST (rust/tube-core, linked into libtube_core.so)
--------------------------------------------------
- jni 0.21.1 — MIT OR Apache-2.0
- jni-sys 0.3.1 / 0.4.1, jni-sys-macros 0.4.1 — MIT OR Apache-2.0
- cesu8 1.1.0 — Apache-2.0 OR MIT
- combine 4.6.10 — MIT
- bytes 1.12.2 — MIT
- memchr 2.8.4 — Unlicense OR MIT
- log 0.4.35 — MIT OR Apache-2.0
- cfg-if 1.0.5 — MIT OR Apache-2.0
- thiserror 1.0.69, thiserror-impl 1.0.69 — MIT OR Apache-2.0
- Build-time only (proc-macros, not shipped as code): syn 2.0.119, quote 1.0.47,
  proc-macro2 1.0.107, unicode-ident 1.0.27 ((MIT OR Apache-2.0) AND Unicode-3.0)

TEST-ONLY (not shipped)
-----------------------
- JUnit 4.13.2 — EPL-1.0
- AndroidX Test (runner, ext-junit, espresso), Compose UI test — Apache-2.0
- OkHttp MockWebServer 4.12.0 — Apache-2.0

SERVICES
--------
YouTube API Services (https://www.youtube.com/t/terms) and Google Sign-In are used under
Google's terms. YouTube and the YouTube logo are trademarks of Google LLC. PatronHubDevs Tube is
not affiliated with or endorsed by YouTube or Google.

This list must be regenerated from `./gradlew app:dependencies` and `cargo tree` before each
release (BUILD.md §8).
