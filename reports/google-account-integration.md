# Google account integration (r16)

Root cause: after Google sign-in the app stored only the identity (name, email, photo) and showed a profile card plus a list of permission rows. Nothing connected the successful sign-in to YouTube: no automatic next step (authorization is a separate grant), no loading of channel / subscriptions / playlists on the Account screen, and no single state that tied sign-in, authorization and data loading together. channels.list?mine=true was not implemented at all.

Changes: `AuthPhase` state machine (core, tested) fed by `AccountSession` (single source of truth); Account screen shows profile, connection status, a "Connect YouTube" card (read-only scope only, user-initiated), then My channel, My subscriptions, My playlists (first 5 each; full paged lists keep their own screens); data wiped on sign-out/disconnect/account change; diagnostics show Google authentication, OAuth, YouTube account state and separate actions (Test YouTube authorization, Load my channel/subscriptions/playlists) that report VERIFIED only after Google answers.

Limits: Google does not distinguish expired from revoked grants (shown as "EXPIRED OR REVOKED"); watch history is not exposed by YouTube Data API v3 and is not shown; no write scope is requested by this flow.

Evidence: AccountPhasesTest 7/7 PASS offline. Android build, UI and real-device behaviour: NOT VERIFIED.
