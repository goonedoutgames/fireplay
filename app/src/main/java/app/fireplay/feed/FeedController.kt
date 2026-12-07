package app.fireplay.feed

import app.fireplay.api.ApiException
import app.fireplay.api.Creator
import app.fireplay.api.CreatorOrder
import app.fireplay.api.Gif
import app.fireplay.api.NicheOrder
import app.fireplay.api.SearchOrder
import app.fireplay.data.PlaylistRepository
import app.fireplay.api.GifsPage
import app.fireplay.api.RedGifsApi
import app.fireplay.data.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class FeedState(
    val items: List<Gif> = emptyList(),
    val loading: Boolean = false,
    val endReached: Boolean = false,
    val error: String? = null,
    /** True when the feed needs a signed-in user (401 UserTokenRequired). */
    val needsLogin: Boolean = false,
    /** Creator profiles that came with the pages, by lowercase username. */
    val creators: Map<String, Creator> = emptyMap(),
)

class FeedController(
    val key: FeedKey,
    private val api: RedGifsApi,
    private val settings: SettingsRepository,
    private val scope: CoroutineScope,
    private val playlists: PlaylistRepository? = null,
) {
    private var playlistSource: PlaylistSource? = null

    private val _state = MutableStateFlow(FeedState())
    val state: StateFlow<FeedState> = _state.asStateFlow()

    private var nextPage = 1
    private var job: Job? = null
    private val seen = HashSet<String>()

    init {
        loadMore()
    }

    fun loadMore() {
        val s = _state.value
        if (s.loading || s.endReached || job?.isActive == true) return
        _state.update { it.copy(loading = true, error = null) }
        job = scope.launch {
            try {
                val page = fetch(nextPage)
                val hideSponsored = settings.settings.first().hideSponsored
                val fresh = page.gifs.filter { g ->
                    (!hideSponsored || g.cta == null) && seen.add(g.id)
                }
                nextPage++
                _state.update {
                    it.copy(
                        items = it.items + fresh,
                        creators = if (page.users.isEmpty()) it.creators
                        else it.creators + page.users.associateBy { u -> u.username.lowercase() },
                        loading = false,
                        endReached = page.gifs.isEmpty() || page.page >= page.pages,
                    )
                }
            } catch (e: ApiException) {
                _state.update {
                    it.copy(
                        loading = false,
                        error = e.message,
                        needsLogin = e.code == "UserTokenRequired",
                        endReached = e.httpCode in 400..499,
                    )
                }
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                _state.update { it.copy(loading = false, error = e.message ?: "Network error") }
            }
        }
    }

    fun retry() {
        _state.update { it.copy(error = null, endReached = false, needsLogin = false) }
        loadMore()
    }

    fun refresh() {
        job?.cancel()
        nextPage = 1
        seen.clear()
        _state.value = FeedState()
        loadMore()
    }

    /** Called by the UI when the user is near the end of what is loaded. */
    fun onVisible(index: Int) {
        if (index >= _state.value.items.size - PREFETCH_DISTANCE) loadMore()
    }

    private suspend fun fetch(page: Int): GifsPage = when (key) {
        FeedKey.Trending -> api.trending(page)
        FeedKey.ForYou -> api.forYou(page)
        FeedKey.Liked -> api.liked(page)
        is FeedKey.Search -> api.search(key.query, key.order, page)
        is FeedKey.Tag -> api.tagGifs(listOf(key.name), key.order, page)
        is FeedKey.Creator -> api.creatorGifs(key.username, key.order, page)
        is FeedKey.Niche -> api.nicheGifs(key.id, key.order, page)
        is FeedKey.Single -> fetchSingle(page)
        is FeedKey.Playlist -> fetchPlaylist(key.id, page)
    }

    private suspend fun fetchPlaylist(id: String, page: Int): GifsPage {
        if (page == 1 || playlistSource == null) {
            val p = playlists?.get(id) ?: throw ApiException(404, "NotFound", "This playlist no longer exists")
            playlistSource = PlaylistSource(p, PlaylistApiAdapter(api))
        }
        return playlistSource!!.next(page)
    }

    private var singleCreator: String? = null

    /** Page 1 is the linked gif; later pages are more from the same creator. */
    private suspend fun fetchSingle(page: Int): GifsPage {
        key as FeedKey.Single
        if (page == 1) {
            val r = api.gif(key.gifId)
            singleCreator = r.gif.userName
            return GifsPage(
                gifs = listOf(r.gif),
                users = listOfNotNull(r.user),
                page = 1,
                pages = if (singleCreator != null) 2 else 1,
            )
        }
        val user = singleCreator ?: return GifsPage(page = page, pages = page)
        val more = api.creatorGifs(user, CreatorOrder.TRENDING, page - 1)
        return more.copy(page = more.page + 1, pages = more.pages + 1)
    }

    companion object {
        const val PREFETCH_DISTANCE = 8
    }
}

/** Adapts [RedGifsApi] to the calls a [PlaylistSource] needs. */
private class PlaylistApiAdapter(private val api: RedGifsApi) : PlaylistApi {
    override suspend fun tags(tags: List<String>, order: SearchOrder, page: Int) = api.tagGifs(tags, order, page)
    override suspend fun search(query: String, order: SearchOrder, page: Int) = api.search(query, order, page)
    override suspend fun creator(username: String, order: CreatorOrder, page: Int) = api.creatorGifs(username, order, page)
    override suspend fun niche(id: String, order: NicheOrder, page: Int) = api.nicheGifs(id, order, page)
    override suspend fun trending(page: Int) = api.trending(page)
}

/** Keeps recently used feeds alive so grid -> viewer -> back keeps its position. */
class FeedRegistry(
    private val api: RedGifsApi,
    private val settings: SettingsRepository,
    private val playlists: PlaylistRepository? = null,
) {
    private val scope = CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Main.immediate)
    private val cache = object : LinkedHashMap<String, FeedController>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, FeedController>?) = size > MAX
    }

    @Synchronized
    fun get(key: FeedKey): FeedController =
        cache.getOrPut(key.encode()) { FeedController(key, api, settings, scope, playlists) }

    /** Forget a feed so it is rebuilt from scratch next time (e.g. a playlist was edited). */
    @Synchronized
    fun invalidate(key: FeedKey) {
        cache.remove(key.encode())
    }

    /** Drop feeds whose content depends on who is signed in. */
    @Synchronized
    fun invalidateUserFeeds() {
        cache.remove(FeedKey.ForYou.encode())
        cache.remove(FeedKey.Liked.encode())
    }

    private companion object {
        const val MAX = 24
    }
}
