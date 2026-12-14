# YouTube API Services — Compliance Record

Product: PatronHubDevs Tube (`com.patronhubdevs.tube`) · Publisher: PatronHubDevs IT Services
Reviewed against (2026-12-13): YouTube API Services Terms of Service, Developer Policies, Developer Policies Guide, Required Minimum Functionality (RMF), IFrame Player API revision history.

> This is an engineering record, not legal advice. Items marked **NEEDS HUMAN REVIEW** must be confirmed by the publisher (and, where noted, through YouTube's API Compliance Audit) before public release.

References:
- https://developers.google.com/youtube/terms/api-services-terms-of-service
- https://developers.google.com/youtube/terms/developer-policies
- https://developers.google.com/youtube/terms/developer-policies-guide
- https://developers.google.com/youtube/terms/required-minimum-functionality
- https://developers.google.com/youtube/v3/docs
- https://www.youtube.com/t/terms · https://policies.google.com/privacy

## 1. Mandatory restrictions → implementation

| # | Restriction | How it is met | Evidence |
|---|---|---|---|
| 1 | Use official YouTube API services for API data | All YouTube data comes from YouTube Data API v3 via `YouTubeApi` (Retrofit) through the single gateway `YouTubeRemote`. | `data/youtube/YouTubeApi.kt`, `YouTubeRemote.kt`; `YouTubeApiIntegrationTest` |
| 2 | No scraping of YouTube/Google apps | No HTML fetching/parsing of YouTube pages; the only YouTube hosts contacted by app code are `www.googleapis.com` (Data API). The embedded player is loaded by the IFrame API inside the WebView. | Code search: no `youtube.com` HTTP calls outside the IFrame bootstrap |
| 3 | No stream URL extraction | No extraction code or library. `googlevideo.com` is classified as YouTube and refused by the independent player. | `rust/tube-core/src/youtube_ref.rs`, `IndependentMediaGuard`, `PlaybackIsolationTest`, `NativeContractCheck` |
| 4 | No bypass of auth/playback/geo restrictions | Player errors 100/101/150/153 are shown honestly with "Open in YouTube"; region is only used as the documented `regionCode` parameter. | `YouTubeEmbed.errorMessage`, `VideoDetailsScreen` (non-embeddable handling) |
| 5 | No download/caching of YouTube audiovisual content | No download feature. Media cache is Media3's, used only by the independent provider. WebView HTTP cache is the system default for the embed. | Absence of download code; provider isolation |
| 6 | No unauthorized offline playback | YouTube items are never stored as media; Library "offline" applies to user-owned files only. | `ProviderCapabilities.YOUTUBE.offline == false` (tested) |
| 7 | No background playback of YouTube content | Embed pauses on `ON_PAUSE`/`ON_STOP` and is destroyed on dispose; YouTube screen sets PiP-eligible = false; YouTube items cannot enter the Media3 service. | `YouTubeEmbedPlayer` lifecycle observer; `YouTubePlayerScreen`; `IndependentPlaybackService.onAddMediaItems` |
| 8 | No ad blocking/interference | No content blockers, no request interception, no CSS/JS injected into the player iframe. | `YouTubeEmbedPlayer` (no `shouldInterceptRequest`) |
| 9 | No modification/replacement of player controls | `controls: 1`; only documented `playerVars`; nothing drawn over the player; information and buttons are placed below it. | `YouTubeEmbed.html`, `YouTubePlayerScreen` layout |
| 10 | Preserve branding, attribution, links | YouTube logo/links inside the player open the YouTube app/browser; "Content from YouTube via YouTube API Services" + Terms link on every YouTube list/detail screen; About discloses API use. App icon/name do not imitate YouTube. | `YouTubeAttribution`, `AboutScreen`, `ic_launcher_foreground.xml` |
| 11 | Don't misrepresent capabilities | No personalized feed or watch-history claims (not available via the API). Unknown subscription state is shown as unknown, not guessed. Hidden subscriber counts are not shown. | `HomeScreen` (no feed), `ChannelScreen` `SubState.Unknown`, `YouTubeMapper.channel` |
| 12 | Independent value, not a YouTube clone | Independent Library player for user media (background, PiP, resume, subtitles), local playlists, bookmarks with offline access, link-sharing intake, quota-aware discovery, privacy-first design. **NEEDS HUMAN REVIEW** of the overall product positioning before audit submission. | ARCHITECTURE.md §Product |

## 2. Embedded player (RMF)

| Requirement | Implementation |
|---|---|
| API client identity via HTTP Referer (error 153 otherwise) | Local HTML loaded with `loadDataWithBaseURL("https://com.patronhubdevs.tube", …)`; RMF says the Referer domain must be the store app ID. **NEEDS DEVICE VERIFICATION**: confirm no error 153 on Android 8–15. |
| Use an OS-provided WebView | `android.webkit.WebView` (system WebView). |
| Viewport ≥ 200×200 px; controls fully visible | Full-width 16:9 in portrait (≥ ~202 dp tall on a 360 dp-wide phone), full screen in landscape. |
| Autoplay only when > 50% visible; one autoplaying player per screen | Single player per screen; it autoplays only after the user taps Play and the player screen is fully visible. |
| No overlays / no obscuring | No views over the player. Fullscreen uses the player's own fullscreen (WebChromeClient custom view). |
| No touch/mouseover triggers on the player | None. |

## 3. API operations, scopes and quota

Costs are the documented defaults at review time; verify at https://developers.google.com/youtube/v3/determine_quota_cost before release. The client-side budget (`YOUTUBE_DAILY_QUOTA_UNITS`, default 10 000) is configurable and the server remains authoritative.

| Operation (`YouTubeOperation`) | Endpoint | Auth | OAuth scope | Units |
|---|---|---|---|---|
| SEARCH_LIST | `search.list` | API key | — | 100 |
| VIDEOS_LIST | `videos.list?id=` (≤ 50 IDs) | API key | — | 1 |
| VIDEOS_LIST_MOST_POPULAR | `videos.list?chart=mostPopular` | API key | — | 1 |
| VIDEO_CATEGORIES_LIST | `videoCategories.list` | API key | — | 1 |
| CHANNELS_LIST | `channels.list` | API key | — | 1 |
| PLAYLISTS_LIST_CHANNEL | `playlists.list?channelId=` | API key | — | 1 |
| PLAYLIST_ITEMS_LIST | `playlistItems.list` (public) | API key | — | 1 |
| CHANNELS_LIST_MINE | `channels.list?mine=true` | OAuth | `youtube.readonly` | 1 |
| SUBSCRIPTIONS_LIST_MINE | `subscriptions.list?mine=true` | OAuth | `youtube.readonly` | 1 |
| PLAYLISTS_LIST_MINE | `playlists.list?mine=true` | OAuth | `youtube.readonly` | 1 |
| PLAYLIST_ITEMS_LIST_MINE | `playlistItems.list` (own) | OAuth | `youtube.readonly` | 1 |
| SUBSCRIPTIONS_INSERT | `subscriptions.insert` | OAuth | `youtube` | 50 |
| SUBSCRIPTIONS_DELETE | `subscriptions.delete` | OAuth | `youtube` | 50 |
| PLAYLISTS_INSERT | `playlists.insert` | OAuth | `youtube` | 50 |
| PLAYLIST_ITEMS_INSERT | `playlistItems.insert` | OAuth | `youtube` | 50 |
| PLAYLIST_ITEMS_DELETE | `playlistItems.delete` | OAuth | `youtube` | 50 |

Quota-conscious behaviour: search only on explicit submit (never per keystroke), duplicate-submit suppression, in-flight request coalescing, 5-minute memory cache, token-bucket rate limiter, bounded retries (reads only; never quota/auth/4xx; writes never retried), local budget guard, and server `quotaExceeded` latching until midnight Pacific. A `quotaExceeded`/429 result never loops.

Scopes are minimal and incremental: `youtube.readonly` when the user opens account lists; `youtube` only when the user starts a change (subscribe, create/edit playlist). Every change requires an explicit in-app confirmation (subscribe/unsubscribe/remove) or an explicit user selection (add to a chosen playlist).

## 4. Data retention and deletion

| Data | Classification | Handling |
|---|---|---|
| API responses in memory | Non-authorized/authorized API data | TTL 5 min, cleared on sign-out and from Settings |
| Bookmark title/channel/thumbnail URL | Non-authorized API data | `metadataFetchedAt` recorded; refreshed after 25 days when online (`videos.list`); stripped at 30 days (`BookmarkDao.stripExpiredMetadata`) |
| Recently-opened YouTube entries | Non-authorized API data | Deleted at 30 days |
| Thumbnail image disk cache (Coil) | API data | Entire cache directory deleted when older than 25 days |
| Bookmark video ID + user note | User-generated reference | Kept until the user deletes it. **NEEDS HUMAN REVIEW / audit confirmation**: the app treats a bare video ID saved by the user as user data; if YouTube's audit disagrees, change `stripExpiredMetadata` to delete the row. |
| Account profile (email, name, photo URL, granted scopes) | Authorized data | Encrypted (Keystore AES-GCM); deleted on sign-out/disconnect |
| Access tokens | Credentials | Memory only |

Revocation: Account › "Disconnect & revoke" calls `AuthorizationClient.revokeAccess`, clears tokens and local account data. The privacy policy links the Google security permissions page.

## 5. Branding

- The app name "PatronHubDevs Tube" and icon are PatronHubDevs-owned; the icon avoids YouTube's red play-button design. **NEEDS HUMAN REVIEW**: confirm the word "Tube" in the product name is acceptable under YouTube Branding Guidelines (naming that suggests YouTube endorsement is disallowed). If in doubt, request guidance during the API Compliance Audit.
- No YouTube logos are bundled; YouTube branding appears only inside YouTube's own player.

## 6. Items requiring action before public release

1. Complete YouTube API Compliance Audit / quota extension if traffic will exceed the default allocation.
2. Google OAuth consent screen: app name, logo, privacy policy URL, terms URL, authorized domain; sensitive-scope verification for `youtube` and `youtube.readonly`.
3. Host PRIVACY.md at a public URL (planned GitHub → Cloudflare Pages) and set it in the consent screen and store listing.
4. Device verification of embed identity (no error 153), fullscreen, and lifecycle pause on Android 8, 11 (Redmi Note 11), 13, 15.

## User-supplied API keys

Settings › YouTube API key lets a user run the app against their own Google Cloud project. Their requests count against their own quota and are governed by their own acceptance of the YouTube API Services Terms for that project. The app applies the same API behavior to a user key as to a built-in key (quota tracking, no scraping, no stream extraction, no caching of audiovisual content, 30-day data handling). The key is never transmitted to PatronHubDevs or any third party. **NEEDS HUMAN REVIEW:** confirm that distributing the app in a mode where end users supply their own keys is acceptable for your intended distribution channel and API Compliance Audit scope.
