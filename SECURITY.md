# PatronHubDevs Tube — Security

## Threat model (summary)

| Asset | Threats | Controls |
|---|---|---|
| Google account access | Token theft, over-privilege, phishing | System Credential Manager / GIS consent only (no WebView OAuth, no password fields); minimum incremental scopes; tokens memory-only; 401 → clear token; one-tap revoke |
| Local account profile | Device file extraction, backup leakage | AES-256-GCM, non-exportable Android Keystore key, alias bound as AAD; `allowBackup=false` + data-extraction rules exclude everything |
| App integrity / API key | Key reuse by other apps | Key must be restricted to package + release SHA-1 and to YouTube Data API v3; app sends `X-Android-Package`/`X-Android-Cert`. The key is not secret once shipped — restriction is the control. |
| Untrusted input (shared links, files, stream URLs, API responses) | Spoofed hosts, injection, parser bugs, YouTube stream smuggling | Rust parsers with size limits and strict grammars; userinfo rejection; guard on add **and** on every play; Media3 service resolves IDs itself; API IDs validated before use; non-HTTPS thumbnails dropped |
| WebView (player) | XSS bridge abuse, navigation hijack | No `@JavascriptInterface`; `addWebMessageListener` restricted to `https://com.patronhubdevs.tube` main frame; file/content access off; no multiple windows; mixed content never; Safe Browsing on; top-level navigations leave the app; renderer crash handled |
| Network | MITM, downgrade | `cleartextTrafficPermitted=false`, system CAs only (no user CAs), HTTPS-only interceptor, no redirects followed, bounded timeouts |
| Exported components | Intent spoofing | Exported: `MainActivity` (launcher, `text/plain` SEND only) and the Media3 service (connections filtered in `onConnect`). Shared text is length-bounded and parsed by Rust. |

## Logging

No HTTP logging interceptor exists in any build type. The app does not log tokens, account identifiers, URIs or queries. `IndependentMedia.toString()` omits URIs (tested). Release R8 rules strip `Log.v/d/i`.

## Release hardening checklist (status at authoring)

| Item | Status |
|---|---|
| `isDebuggable=false`, `isJniDebuggable=false`, R8 minify + resource shrink | Configured (NOT VERIFIED — no build in authoring environment) |
| v2/v3 signing only (minSdk 26) | Configured |
| Signing keys/passwords outside VCS (`keystore.properties`, gitignored) | Configured |
| Gradle wrapper `distributionSha256Sum` | **NOT SET** — must be added from https://gradle.org/release-checksums/ (PatronHubDevs standard 2.1); could not be verified offline |
| Dependency vulnerability review (Android) | **NOT RUN** — Maven repositories unreachable during authoring; run OWASP Dependency-Check or `./gradlew dependencyUpdates` + GitHub advisories on the build machine |
| Dependency vulnerability review (Rust) | See TESTING.md (cargo audit result) |
| Exported component / permission / backup / cleartext checks | Automated in `ReleaseSecurityPostureTest` (instrumented; NOT RUN here) |
| Native library | `catch_unwind` at every JNI entry; `#![deny(clippy::unwrap_used, expect_used, panic)]`; stripped release `.so`; `--locked` builds |

## Findings from the authoring review

| Severity | Finding | Resolution |
|---|---|---|
| High (fixed) | `IndependentMedia` factory was module-`internal`, letting any code bypass the guard | Guard nested in the class; constructor private |
| Medium (fixed) | Media3 session default `onAddMediaItems` would accept controller-supplied URIs | Custom `onAddMediaItems` resolves `local:<id>` only and re-validates |
| Medium (fixed) | WebView JS bridge reachable from the youtube.com iframe if `addJavascriptInterface` were used | Origin-restricted `addWebMessageListener`, main frame only |
| Medium (fixed) | Thumbnail disk cache could retain API images > 30 days | Cache rotated every 25 days |
| Low (fixed) | Room FK cascade as sole cleanup path | Explicit deletes added |
| Info (open) | `AuthorizationRequest.Builder.setAccount` and Media3 `ControllerInfo.isTrusted` usage not compile-verified | Verify at first build |
| Info | User-supplied API key (Settings › YouTube API key) | Format-checked, verified with one 1-unit API call, stored AES-256-GCM under a non-exportable Keystore key (separate alias), never logged or displayed in full (first/last 4 characters only), sent only as the `key` parameter to googleapis.com. Removal deletes the stored value. |
| Info | User-supplied OAuth Web client ID (Account › API diagnostics) | Format-checked locally (shape `<digits>-<id>.apps.googleusercontent.com`; client secrets and API keys are refused with an explanation), stored as plain text because it is public, never treated as VERIFIED until a real sign-in succeeds. Build-time `GOOGLE_WEB_CLIENT_ID` is validated and a malformed value fails the build. No client secret exists anywhere in the app. |
| Info (open) | API key is extractable from any APK | Mitigated by key restrictions; documented in BUILD.md |

## Reporting

Report vulnerabilities privately to PatronHubDevs IT Services via https://patronhubdevs.com. Do not open public issues for security reports.
