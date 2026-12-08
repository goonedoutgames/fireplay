package app.fireplay

import android.app.Application
import android.content.Context
import app.fireplay.api.RedGifsApi
import app.fireplay.auth.AuthInterceptor
import app.fireplay.auth.AuthManager
import app.fireplay.auth.UserAgentInterceptor
import app.fireplay.data.DownloadRepository
import app.fireplay.data.PlaylistRepository
import app.fireplay.data.SettingsRepository
import app.fireplay.data.UpdateChecker
import app.fireplay.data.StatsRepository
import app.fireplay.feed.FeedRegistry
import app.fireplay.player.PlaybackFactory
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import coil3.disk.directory
import coil3.memory.MemoryCache
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.crossfade
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import okhttp3.Cache
import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import java.io.File
import java.util.concurrent.TimeUnit

/** Hand-wired dependency container; the app is small enough not to need DI. */
class AppContainer(context: Context) {
    val userAgent = "FirePlay/${BuildConfig.VERSION_NAME} (Android; +https://github.com/goonedoutgames/fireplay)"

    val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        explicitNulls = false
    }

    /** UA only. Used for token endpoints and media; never carries a bearer. */
    val baseHttp: OkHttpClient = OkHttpClient.Builder()
        .addInterceptor(UserAgentInterceptor(userAgent))
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .cache(Cache(File(context.cacheDir, "http"), 50L * 1024 * 1024))
        .dispatcher(Dispatcher().apply { maxRequests = 64; maxRequestsPerHost = 24 })
        .connectionPool(ConnectionPool(10, 5, TimeUnit.MINUTES))
        .build()

    val auth = AuthManager(context, baseHttp, json)

    /** Adds the RedGIFs bearer to api.redgifs.com requests. Shared by API and player. */
    val apiHttp: OkHttpClient = baseHttp.newBuilder()
        .addInterceptor(AuthInterceptor({ auth }, json))
        .build()

    val api = RedGifsApi(apiHttp, json)
    val settings = SettingsRepository(context)
    val downloads = DownloadRepository(context, json, userAgent, baseHttp)
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val playlists = PlaylistRepository(context, json)
    val feeds = FeedRegistry(api, settings, playlists)
    val playback = PlaybackFactory(context, apiHttp, api)
    val stats = StatsRepository(context, json)
    val updates = UpdateChecker(context, baseHttp, json, BuildConfig.VERSION_NAME)
}

class FirePlayApp : Application(), SingletonImageLoader.Factory {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        // Start the token + first Trending page while the UI is still inflating.
        container.feeds.get(app.fireplay.feed.FeedKey.Trending)
        container.appScope.launch { container.updates.check() }
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader =
        ImageLoader.Builder(context)
            .components { add(OkHttpNetworkFetcherFactory(callFactory = { container.baseHttp })) }
            .memoryCache { MemoryCache.Builder().maxSizePercent(context, 0.2).build() }
            .diskCache {
                DiskCache.Builder().directory(context.cacheDir.resolve("images")).maxSizeBytes(200L * 1024 * 1024).build()
            }
            .crossfade(120)
            .build()
}

val Context.container: AppContainer get() = (applicationContext as FirePlayApp).container
