# Google OAuth completion (r13)

Root cause of "MISSING — set GOOGLE_WEB_CLIENT_ID": no OAuth Web client ID was supplied at build time (BuildConfig field blank) and the app had no way to enter one. No credential was invented or substituted.

Implemented: build-time value validated (malformed fails the build; empty allowed); in-app "Google sign-in setup" screen (format check, client secret / API key refused, removable); diagnostics with CONFIGURED/MISSING/INVALID, Android OAuth client NOT VERIFIED until a real sign-in, Play services AVAILABLE/UNAVAILABLE, ONLINE/OFFLINE; separate tests: network, API key (1 unit), OAuth config (local, free), Google sign-in, authorized request (1 unit, skipped unless signed in with read access; never requests permissions).

Google Cloud requirements: same project as the API key; YouTube Data API v3 enabled; OAuth consent screen with your account as Test user; Web application client (ID only, no secret in app); Android client with package com.patronhubdevs.tube + SHA-1 per signing certificate (debug CD:BD:A3:1F:5E:FF:89:D4:29:EC:CB:16:52:DC:C1:06:32:3D:A4:F2; release SHA-1 separately).

Evidence: OAuthClientIdFormatTest 6/6 PASS (offline verifier). Android compile, lint, UI and real Google sign-in: NOT VERIFIED (no SDK here).
