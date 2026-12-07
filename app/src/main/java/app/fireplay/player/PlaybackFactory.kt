package app.fireplay.player

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import app.fireplay.api.Gif
import app.fireplay.api.RedGifsApi
import okhttp3.OkHttpClient
import java.io.File

/**
 * Builds players that stream through the app's OkHttp client, so HLS manifests
 * on api.redgifs.com get the bearer token, and share an on-disk media cache.
 */
@OptIn(UnstableApi::class)
class PlaybackFactory(
    context: Context,
    http: OkHttpClient,
    private val api: RedGifsApi,
) {
    private val appContext = context.applicationContext

    private val cache: SimpleCache by lazy {
        SimpleCache(
            File(appContext.cacheDir, "media"),
            LeastRecentlyUsedCacheEvictor(MEDIA_CACHE_BYTES),
            StandaloneDatabaseProvider(appContext),
        )
    }

    private val dataSourceFactory by lazy {
        val upstream = DefaultDataSource.Factory(appContext, OkHttpDataSource.Factory(http))
        CacheDataSource.Factory()
            .setCache(cache)
            .setUpstreamDataSourceFactory(upstream)
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
    }

    fun newPlayer(): ExoPlayer = ExoPlayer.Builder(appContext)
        .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
        .setLoadControl(
            // Short clips: start fast, don't buffer minutes ahead.
            DefaultLoadControl.Builder()
                .setBufferDurationsMs(2_500, 20_000, 500, 1_000)
                .build(),
        )
        .build()

    /** HLS when the API offers it, otherwise (or as fallback) the progressive MP4. */
    fun mediaItem(gif: Gif, hd: Boolean, forceProgressive: Boolean = false): MediaItem? {
        if (gif.hls && !forceProgressive) {
            return MediaItem.Builder()
                .setMediaId(gif.id)
                .setUri(api.hlsUrl(gif.id, hd))
                .setMimeType(MimeTypes.APPLICATION_M3U8)
                .build()
        }
        val url = (if (hd) gif.urls.hd ?: gif.urls.sd else gif.urls.sd ?: gif.urls.hd) ?: return null
        return MediaItem.Builder().setMediaId(gif.id).setUri(url).build()
    }

    companion object {
        private const val MEDIA_CACHE_BYTES = 512L * 1024 * 1024
    }
}
