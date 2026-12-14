# PatronHubDevs Tube — Privacy Policy

Version 1 · Effective 2026-12-13 · Publisher: PatronHubDevs IT Services (https://patronhubdevs.com)

PatronHubDevs Tube ("the app") is an independent Android app for discovering YouTube content and playing your own media. It is not made, endorsed or sponsored by YouTube or Google.

## Summary

- No advertising, tracking or analytics SDKs. No usage data is collected by PatronHubDevs.
- There is no PatronHubDevs server. Data the app keeps is stored on your device only.
- Signing in with Google is optional. YouTube account access is requested only when you use a feature that needs it.
- You can delete everything the app stores, and revoke its access to your Google account, at any time.

## YouTube API Services and Google

The app uses YouTube API Services. By using its YouTube features you agree to be bound by the YouTube Terms of Service: https://www.youtube.com/t/terms

When you use YouTube features, Google processes your requests under the Google Privacy Policy: https://policies.google.com/privacy

Videos are played with YouTube's official embedded player, which is provided and operated by YouTube.

## What the app accesses, and why

| Data | When | Purpose | Where it is kept |
|---|---|---|---|
| Search text, video/channel/playlist IDs | When you search or open items | Sent to the YouTube Data API to get results | Not kept by PatronHubDevs |
| Google account name, email and profile picture URL | Only if you sign in | Shown in the Account tab | On your device, encrypted with an Android Keystore key |
| Your own Google OAuth Web client ID | Only if you add one in the app | Lets Sign in with Google identify this app to Google | On your device as plain text (it is a public identifier, not a secret); removable in the app. A client secret is refused and never stored |
| Your own YouTube API key | Only if you add one in Settings | Used to call the YouTube Data API for you | On your device, encrypted with an Android Keystore key; sent only to Google's YouTube API; removable in Settings |
| YouTube subscriptions and playlists (read) | Only after you grant "Read" access | Shown in Subscriptions / Playlists | Short-lived memory cache only (minutes) |
| Changes to subscriptions and playlists (write) | Only after you grant "Manage" access and confirm each change | Subscribe/unsubscribe, create playlists, add/remove items | Performed on your YouTube account |
| Access tokens | While you use account features | Authorize the requests above | In memory only; never written to storage or logs |
| Your bookmarks, search history, app history, local playlists | When you use those features | Library features | On your device |
| Your media files and stream links | When you add them | Playback in the Library player | On your device (the app stores a reference, not a copy) |

The app does not request your Google password, does not use your data for advertising, does not sell or share it, and does not track you across apps.

## Data retention

YouTube data saved with a bookmark or in app history (titles, channel names, thumbnails) is refreshed from YouTube or removed after at most 30 days. Cached thumbnails are cleared at least every 25 days. Your own data (bookmarks of video IDs, notes, local playlists, search history) stays until you delete it.

## Your controls

- Settings › Storage & privacy: clear caches, clear history, clear search history, or delete all data on this device.
- Settings › Search & discovery: turn off search history.
- Account › Sign out: forget the account on this device.
- Account › Disconnect & revoke: revoke the app's YouTube access at Google, then sign out.
- You can also revoke access at any time from your Google Account security settings: https://security.google.com/settings/security/permissions
- Uninstalling the app deletes all data it stored. Cloud backup of app data is disabled.

## Children

The app is not directed at children under 13. YouTube SafeSearch defaults to "Moderate" and can be set to "Strict".

## Security

Network traffic uses HTTPS only. Stored account information is encrypted with a key held in the Android Keystore. See SECURITY.md in the source repository for details.

## Changes

If this policy changes materially, the app asks you to review and accept the new version before continuing.

## Contact

PatronHubDevs IT Services — https://patronhubdevs.com

## Advertising

PatronHubDevs Tube contains no advertising SDKs, no ad placements, no sponsored content and no analytics or attribution libraries, and it never reads the Android advertising ID (the related permissions are explicitly removed from the merged manifest). This is enforced by an automated check (`NoAdsPolicyTest`). It applies to what PatronHubDevs controls: YouTube videos play in YouTube's official embedded player, which may show YouTube's own advertising. This app does not block, skip or hide it, and does not claim YouTube playback is ad-free.
