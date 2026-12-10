# FirePlay

An unofficial, sideloadable Android client for RedGIFs, which also opens RedGIFs links.

- **Browse and scroll:** the Trending feed as a masonry grid, or full-screen vertical swiping. The clips either side of the current one are already buffered, so the next one starts as you swipe.
- **Playback controls:** Loop (a clip repeats until you swipe) or Autoplay (moves on after 1–3 plays, or once 15/30/60 s have played), Shuffle, speed, a drag-to-seek bar, an HD/SD button that switches just that clip, and an Info sheet with the full description, stats, tags and niches. Tap pauses, double-tap likes, long-press hides the controls.
- **Playlists:** build your own feed from tags, creators and niches to include, tags and creators to exclude, an order (Trending, Top, Top week/month, Newest, Random) and filters (length, videos only, vertical only, sound only, verified). Play it with Autoplay or Loop, or browse it as a grid.
- **Blocking:** block tags and creators from a clip's Info sheet, a profile, a tag feed, or Account → *Blocked tags and creators*. Matching posts vanish from every feed, search and playlist. The list stays on your device.
- **Liquid glass:** buttons and the tab bar refract the content behind them, live video included (full effect on Android 13+, blur on 12, a plain tint below that).
- **Discover:** search with live suggestions, trending tags, trending and searchable niches, creator profiles, and sort orders.
- **Sign in:** with your RedGIFs account. This unlocks *For you*, *Liked*, liking (tap the heart or double-tap the video), following creators and joining niches. You stay signed in: the hourly token is refreshed automatically.
- **Link handler:** opens `redgifs.com/watch/…`, `/ifr/…`, `/users/…`, `/niches/…`, `/gifs/<tag>`, `media.redgifs.com/<Name>.mp4`, `i.redgifs.com/i/…` and links shared as text ("Share → FirePlay").
- **Downloads:** pick HD or SD (with file sizes), and the MP4 is saved to `Downloads/FirePlay` through Android's DownloadManager. Progress shows on the Save button and the Downloads tab. From the tab you can play, open with another app, share, retry, or delete files.

- **Vertical videos only:** an optional filter (Account → Playback) that hides landscape and square clips in every feed.
- **Your stats:** watch time (today, this week, a 7-day chart), clips, loops, streaks, longest session, likes, downloads and your most-watched tags and creators. Stats are kept only on the device and never synced.
- **Update check:** FirePlay looks for a newer GitHub release (at most every 6 hours, or from Account → Check for updates) and offers to download it.

Requires Android 8.0 (API 26) or newer.

## Install

Get the APK from the **Build** GitHub Actions run (artifact `fireplay-apks`) or from a GitHub Release (push a `v*` tag), then sideload it.

### Make links open in FirePlay (Android 12+)

Android opens web links in an app automatically only for domains the app owns and can verify. A third-party client can't verify redgifs.com, so you turn this on once:

**Account → "Open RedGIFs links in FirePlay"**. This opens *Open by default* for the app. Tap **Add link** and tick every `redgifs.com` entry.

On Android 11 and older, Android asks which app to use the first time you tap a link.

## How it talks to RedGIFs

| Concern | Approach |
| --- | --- |
| Anonymous access | `GET api.redgifs.com/v2/auth/temporary` issues a "device" token. The API **binds it to the client IP and User-Agent** and rejects a mismatch with `401 WrongSender`. FirePlay sends a fixed User-Agent and fetches a new token when this happens (for example after switching between Wi-Fi and mobile data). See `auth/AuthManager.kt` and `auth/AuthInterceptor.kt`. |
| Sign in | redgifs.com signs in through Kinde OAuth (`auth2.redgifs.com`) with a captcha. FirePlay shows the real login page in a WebView and keeps the bearer the site sends to the API afterwards (a Kinde `id_token`). The id_token lasts an hour. FirePlay refreshes it at `auth2.redgifs.com/oauth2/token` with Kinde's httpOnly `refresh_token` cookie, which is scoped to that path. The API rejects Kinde's access_token (`BadTokenFormat`). If the refresh fails, FirePlay falls back to anonymous access. |
| Playback | FirePlay plays the progressive MP4 on `media.redgifs.com` (`urls.hd` / `urls.sd`). It needs no auth and starts after one request. The HLS route (`api.redgifs.com/v2/gifs/{id}/{sd,hd}.m3u8`) costs an authenticated manifest request, then ~2 MB segments, so it is only the last fallback after the other MP4 quality. Each visible page and its neighbours get a player from a small pool, so the next clip is buffered before you swipe. Media goes through a 768 MB disk cache. |
| Tags | `v2/gifs/search?search_text=` is a loose text search: only ~5% of its results for "Blonde" carry that tag. Tag pages and playlists use `v2/gifs/search?tags=` instead, which matches the tag exactly (`tags=A,B` ranks clips with every tag first). Playlists also re-check tags on the device. |
| Account actions | Likes (`PUT v2/gifs/{id}/like`) and follows (`PUT v1/me/follows/{user}`) need a JSON body with a `source` (the site's feed name, such as `trending` or `profile`), or the API answers `400 FormValueNotSet`. An unlike needs a JSON body too. Niches are joined with `POST v2/niches/{id}/subscription`. |
| Vertical filter | The API has no orientation filter. Every result already carries `width` and `height`, so FirePlay filters on the device and pulls up to 3 more pages when a page is mostly landscape. |
| Downloads | Every clip still has a progressive MP4 (`urls.hd` / `urls.sd`) that needs no auth, so FirePlay downloads that file instead of remuxing HLS. |

## Build

```bash
./gradlew testDebugUnitTest   # unit tests (link parsing, API models, JWT, feed keys)
./gradlew assembleDebug       # app/build/outputs/apk/debug/app-debug.apk
./gradlew assembleRelease     # minified; see signing below
```

You need JDK 17+ and the Android SDK (platform 35). Point `ANDROID_HOME` or `local.properties` at the SDK.

### Releasing

The version lives in one place: `fireplay.version` in `gradle.properties` (semver, `MAJOR.MINOR.PATCH`, optionally `-beta.1`). `versionCode` is derived from it as `MAJOR*10000 + MINOR*100 + PATCH`.

1. Bump `fireplay.version` and commit to `main`.
2. Tag the commit with the same version and push the tag: `git tag v0.2.0 && git push origin v0.2.0`.
3. CI checks that the tag matches, runs tests and lint, builds the signed release APK and publishes a GitHub Release with `FirePlay-v0.2.0.apk` and its SHA-256. Versions with a `-` suffix are published as pre-releases.

### Release signing

Without signing configured, release builds use the debug key. CI's debug key changes on every run, so an APK from a later CI run won't install as an update over an earlier one.

To keep a stable signature:

- **Locally:** create a git-ignored `keystore.properties` with `storeFile`, `storePassword`, `keyAlias` and `keyPassword`.
- **In CI:** add the repository secrets `SIGNING_KEYSTORE_BASE64`, `SIGNING_STORE_PASSWORD`, `SIGNING_KEY_ALIAS` and `SIGNING_KEY_PASSWORD`.

## Layout

```
app/src/main/java/app/fireplay/
  api/        RedGifsApi (OkHttp + kotlinx.serialization), models
  auth/       AuthManager (temp + user tokens), interceptors, JWT, login JS bridge
  data/       settings (DataStore), downloads (DownloadManager), playlists
  feed/       FeedKey + FeedController: paging shared by grid and swipe viewer;
              PlaylistSource turns a playlist's rules into a paged feed
  link/       LinkParser (URL -> screen), "open by default" helpers
  player/     ExoPlayer factory: HLS/MP4, auth'd data source, cache
  ui/         Compose screens: Home, Discover, Feed, Viewer, Creator, Niche,
              Downloads, Account, Login, LocalPlayer
```

## Disclaimer

FirePlay is not affiliated with or endorsed by RedGIFs. It uses the same public API as the redgifs.com website. It is intended for adults (18+) only.
