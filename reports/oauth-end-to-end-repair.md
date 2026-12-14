# Google OAuth end-to-end repair (r17)

## What the code trace shows (static, no device)
| Step | Finding |
|---|---|
| Credential Manager sign-in | Called by `GoogleSignInManager.signIn`; success saves the profile; failures were mapped to a bare type string. |
| Connect YouTube | `AccountViewModel.authorize` → `YouTubeAuthorizer.ensureAuthorized`. |
| AuthorizationClient.authorize | Correct API, scope `youtube.readonly`, account taken from the stored sign-in. **Defect:** `authorizeRaw` converted every `ApiException` into `YouTubeFailure.AuthorizationRequired`, so Google's status code was discarded. The UI then showed "Authorization failed (AuthorizationRequired)" or just offered Connect again, whatever the real cause (DEVELOPER_ERROR from a missing/mismatched Android OAuth client or SHA-1, network, cancel). |
| PendingIntent / activity result | Wired correctly: authorizer emits `ConsentRequest`, `MainActivity` launches it with `StartIntentSenderForResult` and completes it with `RESULT_OK` data or null. **Defects:** cancel, timeout (no activity took the request) and "granted a different scope set" were not distinguishable (all "Denied"); a second tap could start a second consent flow. |
| Access token → API | `Authorization: Bearer <access token>` only; ID token is never sent. 401 → token cleared, one silent retry. |
| Account load → UI | `AccountSession.load` only publishes ACCOUNT_READY after real responses. |

Exact failing stage on your phone: NOT determinable from here. The previous build hid it. This build records and shows it (below).

## Changes
- Real Google status codes are preserved and classified (`GmsStatus`): DEVELOPER_ERROR (10) = configuration mismatch with an explicit remedy; cancel, network, other are separate.
- `AuthorizationOutcome.Cancelled` is separate from `Denied` and `Failed(reason, statusCode)`; failures carry a user-readable reason instead of "AuthorizationRequired".
- Only one interactive authorization at a time (no duplicate consent flows).
- Missing access token after "success" is reported as a failure.
- Diagnostics stages as specified: Google authentication, YouTube authorization, Android OAuth client (VERIFIED only after a real sign-in; MISMATCH only on Google's DEVELOPER_ERROR), YouTube account (LOAD_FAILED), plus the last problem text.
- Debug-only `AuthTrace` with a correlation id (flow start, scopes, consent launched, activity result code, authorization result booleans, API request / HTTP code / failure category, phase changes). Never tokens, secrets or e-mail. No-op in release; shown in Diagnostics only in debug builds.
- Playlists/Subscriptions "Connect" now show the real failure reason.

## Evidence
Offline: AuthStagesTest 6/6, AccountPhasesTest 7/7, error-mapper 401/403/quota tests already present. Not covered offline (need Android / real Google): AuthorizationClient calls, consent PendingIntent, activity result, token issuance, real API responses, account switching, sign-out cleanup. Those remain NOT VERIFIED until a device test.

## r18 — sign-in root-cause repair (device evidence: "Test Google sign-in" returned CANCELLED)
- Evidence: the device diagnostics showed Google authentication SIGNED_OUT and the sign-in test CANCELLED. Credential Manager reports a rejected setup and a user cancel with the same exception.
- Defect found in code: `AccountViewModel.signIn` handled `Cancelled` with `Unit`, so a tap that ended in a cancel produced no message and no state change, i.e. "nothing happens". A null activity was also ignored silently.
- Fix: the elapsed time of the Credential Manager call is measured. A cancel under 1.5 s (too fast for a person to have chosen) is reported as `RejectedQuickly` with the three things to check (Web vs Android client ID, Android client package + SHA-1 in the same project, Test user). A slower cancel is still treated as a user cancel. The Account screen now shows a message in both unexpected cases. Diagnostics show "Last Google sign-in call" (outcome, ms, exception class, sanitized message) in every build, and debug builds trace each boundary (button click, repository entry, Credential Manager invocation, credential type, token presence, exception).
- Limit: this is timing evidence, not proof of the cause. The real cause is found by the exception text or by checking the Google Cloud setup.
