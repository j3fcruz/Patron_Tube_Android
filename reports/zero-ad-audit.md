# Zero-ad policy audit (static)

Scope: Gradle files, version catalog, manifest, resources, all Kotlin sources, ProGuard rules, Rust crate. Method: dependency-catalog review, case-insensitive string search for ~30 ad/analytics/attribution identifiers, manifest permission review, endpoint inventory in code. **The resolved Android dependency graph was not produced** (no Android toolchain here); transitive dependencies of play-services-auth / credentials / media3 / coil were not inspected at the artifact level.

| Item | Result |
|---|---|
| Advertising SDKs found | None (AdMob, Mobile Ads, AppLovin, Unity Ads, Audience Network, IronSource/LevelPlay, mediation: all absent from catalog, build files, source) |
| Analytics / attribution / crash SDKs found | None (Firebase, Crashlytics, Play measurement, AppsFlyer, Adjust, Mixpanel, Amplitude, Sentry, Segment, Branch, Kochava, Install Referrer, AppSet) |
| Ad UI | None. Only "banner" in the code is the offline-status bar. No sponsored cards, interstitials, ad routes or placeholders. |
| Permissions | INTERNET, ACCESS_NETWORK_STATE, FOREGROUND_SERVICE(+MEDIA_PLAYBACK). No AD_ID. Manifest now also **removes** AD_ID and the three ACCESS_ADSERVICES_* permissions so a transitive library cannot add them. |
| Network endpoints in PatronTube code | googleapis.com (YouTube Data API, user-supplied key), youtube.com iframe API (official embed), image hosts via Coil for thumbnails, user-initiated links (terms, privacy, Cloud console), diagnostics probe (user-triggered). No ad, tracking or remote-config endpoints. |
| Playback | Independent media: Media3 only, no ad insertion code. YouTube: official embed untouched; YouTube's own ads are not blocked, hidden or skipped. |
| Wording | Consent screen said "No ads, no trackers, no analytics", which could read as promising ad-free YouTube playback. Reworded; PRIVACY.md gained an Advertising section with the same caveat. |

## Changes
- `AndroidManifest.xml`: four `tools:node="remove"` permission entries.
- New `NoAdsPolicyTest` (2 tests): fails if any listed ad/tracking identifier appears in Gradle files, manifest, resources or sources, or if the manifest requests anything beyond the four audited permissions. Verified to fail when an `applovin` line is added to the catalog (then reverted).
- `ConsentScreens.kt` wording, `PRIVACY.md` section.
- No dependencies removed (none were present).

## Status
- IMPLEMENTED: all of the above. VERIFIED (ran): NoAdsPolicyTest 2/2 pass in the offline verifier; full offline suite 47 Kotlin + 24 JNI + 18 Rust pass.
- NOT VERIFIED: resolved dependency tree (`.\gradlew.bat :app:dependencies`), merged manifest of the built APK, runtime network capture, release build. To check locally: `.\gradlew.bat :app:processReleaseMainManifest` then inspect `app\build\intermediates\merged_manifests\release\...\AndroidManifest.xml` for `AD_ID`; and `.\gradlew.bat :app:dependencies --configuration releaseRuntimeClasspath | findstr /i "ads firebase measurement"` should print nothing.
- Not claimed: that content from YouTube or other external providers is ad-free.
