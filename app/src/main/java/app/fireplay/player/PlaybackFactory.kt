package app.fireplay.player

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.Player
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
import okhttp3.Protocol
import java.io.File
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import javax.net.SocketFactory

/**
 * Builds players that stream through the app's OkHttp client and share an
 * on-disk media cache, so a looping clip is read from disk after its first play.
 *
 * Clips play from the progressive MP4 on media.redgifs.com. It needs no auth and
 * starts after one request, while the HLS route costs an authenticated manifest
 * request to the API and then ~2 MB segments. HLS is kept as the last fallback.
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

    /**
     * Whatever the server has sent but the player has not read yet is lost when the user
     * swipes on, so keep that small. HTTP/2 lets up to 16 MB pile up per clip; HTTP/1.1
     * with a small socket buffer wastes little. Clips go in [cache], not OkHttp's cache.
     */
    private val mediaHttp by lazy {
        http.newBuilder()
            .cache(null)
            .protocols(listOf(Protocol.HTTP_1_1))
            .socketFactory(SmallBufferSocketFactory)
            .build()
    }

    private val dataSourceFactory by lazy {
        val upstream = DefaultDataSource.Factory(appContext, OkHttpDataSource.Factory(mediaHttp))
        CacheDataSource.Factory()
            .setCache(cache)
            .setUpstreamDataSourceFactory(upstream)
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
    }

    fun newPlayer(): ExoPlayer = ExoPlayer.Builder(appContext)
        .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
        .setLoadControl(
            // Short clips: start on the first quarter second, and keep preloaded
            // neighbours from buffering whole files.
            DefaultLoadControl.Builder()
                .setBufferDurationsMs(2_000, 12_000, 250, 750)
                .setPrioritizeTimeOverSizeThresholds(true)
                .build(),
        )
        .setHandleAudioBecomingNoisy(true)
        .build()
        .apply {
            repeatMode = Player.REPEAT_MODE_ONE
            videoScalingMode = C.VIDEO_SCALING_MODE_SCALE_TO_FIT
        }

    /** Whether [item], made by [mediaItem] when asked for [hd], really is the HD file. */
    fun isHd(gif: Gif, hd: Boolean, item: MediaItem): Boolean =
        when (item.localConfiguration?.uri?.toString()) {
            gif.urls.hd -> true
            gif.urls.sd -> false
            else -> hd // HLS, served in the quality asked for
        }

    /**
     * The source to try on [attempt] (0, 1, 2...): the preferred MP4, then the
     * other quality, then HLS. Null when there is nothing left to try.
     */
    fun mediaItem(gif: Gif, hd: Boolean, attempt: Int = 0): MediaItem? {
        val first = if (hd) gif.urls.hd else gif.urls.sd
        val second = if (hd) gif.urls.sd else gif.urls.hd
        val candidates = buildList {
            first?.let { add(it to null) }
            second?.let { add(it to null) }
            if (gif.hls) add(api.hlsUrl(gif.id, hd) to MimeTypes.APPLICATION_M3U8)
        }.distinctBy { it.first }
        val (url, mime) = candidates.getOrNull(attempt) ?: return null
        return MediaItem.Builder()
            .setMediaId(gif.id)
            .setUri(url)
            .apply { mime?.let(::setMimeType) }
            .build()
    }

    companion object {
        private const val MEDIA_CACHE_BYTES = 768L * 1024 * 1024
    }
}

/** Plain sockets that hold at most [BUFFER_BYTES] of unread data. */
private object SmallBufferSocketFactory : SocketFactory() {
    private const val BUFFER_BYTES = 512 * 1024

    // OkHttp only asks for unconnected sockets; the buffer size must be set before connecting.
    override fun createSocket(): Socket = Socket().apply { receiveBufferSize = BUFFER_BYTES }

    override fun createSocket(host: String, port: Int): Socket =
        createSocket().apply { connect(InetSocketAddress(host, port)) }
    override fun createSocket(host: InetAddress, port: Int): Socket =
        createSocket().apply { connect(InetSocketAddress(host, port)) }
    override fun createSocket(host: String, port: Int, localHost: InetAddress, localPort: Int): Socket =
        createSocket().apply { bind(InetSocketAddress(localHost, localPort)); connect(InetSocketAddress(host, port)) }
    override fun createSocket(address: InetAddress, port: Int, localAddress: InetAddress, localPort: Int): Socket =
        createSocket().apply { bind(InetSocketAddress(localAddress, localPort)); connect(InetSocketAddress(address, port)) }
}

/**
 * Reuses a handful of players for the swipe viewer: the visible page and the
 * pages either side each hold one, so the next clip is already buffered when
 * the user swipes.
 */
@OptIn(UnstableApi::class)
class PlayerPool(private val factory: PlaybackFactory) {
    private val idle = ArrayDeque<ExoPlayer>()
    private val all = mutableListOf<ExoPlayer>()

    fun acquire(): ExoPlayer = idle.removeFirstOrNull() ?: factory.newPlayer().also { all += it }

    fun recycle(player: ExoPlayer) {
        player.playWhenReady = false
        player.stop()
        player.clearMediaItems()
        player.repeatMode = Player.REPEAT_MODE_ONE
        player.clearVideoSurface()
        if (player !in idle) idle.addLast(player)
    }

    fun releaseAll() {
        all.forEach { it.release() }
        all.clear()
        idle.clear()
    }
}
