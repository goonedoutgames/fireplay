# FirePlay

An unofficial, sideloadable Android client for RedGIFs, which also opens RedGIFs links.

- **Browse and scroll:** the Trending feed as a masonry grid, or full-screen vertical swiping with autoplay and looping.
- **Discover:** search with live suggestions, trending tags, trending and searchable niches, creator profiles, and sort orders.
- **Sign in:** with your RedGIFs account. This unlocks *For you*, *Liked*, liking (tap the heart or double-tap the video) and following creators.
- **Link handler:** opens `redgifs.com/watch/…`, `/ifr/…`, `/users/…`, `/niches/…`, `/gifs/<tag>`, `media.redgifs.com/<Name>.mp4`, `i.redgifs.com/i/…` and links shared as text ("Share → FirePlay").
- **Downloads:** saves the MP4 to `Downloads/FirePlay` through Android's DownloadManager. You can play, share and delete files in the app.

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
| Sign in | redgifs.com signs in through Kinde OAuth (`auth2.redgifs.com`) with a captcha. FirePlay shows the real login page in a WebView and keeps the bearer the site sends to the API afterwards (a Kinde `id_token`). It refreshes that token through Kinde's token endpoint, using the WebView's cookies. If the refresh fails, FirePlay falls back to anonymous access. |
| Playback | When a clip has `hls: true`, FirePlay streams `api.redgifs.com/v2/gifs/{id}/{sd,hd}.m3u8` (fMP4 segments on `media.redgifs.com`) through Media3/ExoPlayer, sending the bearer. If that fails it falls back to the progressive MP4. Media goes through a 512 MB disk cache. |
| Downloads | Every clip still has a progressive MP4 (`urls.hd` / `urls.sd`) that needs no auth, so FirePlay downloads that file instead of remuxing HLS. |

## Build

```bash
./gradlew testDebugUnitTest   # unit tests (link parsing, API models, JWT, feed keys)
./gradlew assembleDebug       # app/build/outputs/apk/debug/app-debug.apk
./gradlew assembleRelease     # minified; see signing below
```

You need JDK 17+ and the Android SDK (platform 35). Point `ANDROID_HOME` or `local.properties` at the SDK.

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
  data/       settings (DataStore), downloads (DownloadManager)
  feed/       FeedKey + FeedController: paging shared by grid and swipe viewer
  link/       LinkParser (URL -> screen), "open by default" helpers
  player/     ExoPlayer factory: HLS/MP4, auth'd data source, cache
  ui/         Compose screens: Home, Discover, Feed, Viewer, Creator, Niche,
              Downloads, Account, Login, LocalPlayer
```

## Disclaimer

FirePlay is not affiliated with or endorsed by RedGIFs. It uses the same public API as the redgifs.com website. It is intended for adults (18+) only.
