package app.fireplay.feed

import app.fireplay.api.Creator
import app.fireplay.api.CreatorOrder
import app.fireplay.api.Gif
import app.fireplay.api.GifsPage
import app.fireplay.api.NicheOrder
import app.fireplay.api.SearchOrder
import app.fireplay.data.Playlist
import app.fireplay.data.PlaylistOrder
import app.fireplay.data.TagMatch
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlin.random.Random

/** Fetches one page of one source (a tag search, a creator, a niche...). */
fun interface PageFetcher {
    suspend fun fetch(page: Int): GifsPage
}

/** The API calls a playlist draws on. Implemented by [app.fireplay.api.RedGifsApi]. */
interface PlaylistApi {
    /** Clips carrying exactly these tags. */
    suspend fun tags(tags: List<String>, order: SearchOrder, page: Int): GifsPage
    /** Free-text search; with an empty query, everything in [order]. */
    suspend fun search(query: String, order: SearchOrder, page: Int): GifsPage
    suspend fun creator(username: String, order: CreatorOrder, page: Int): GifsPage
    suspend fun niche(id: String, order: NicheOrder, page: Int): GifsPage
    suspend fun trending(page: Int): GifsPage
}

/**
 * Turns a [Playlist] into a paged feed.
 *
 * The API searches one tag at a time, so each include (tag, creator, niche) is
 * its own stream; tags use the exact-tag query, and each result is checked for
 * its tag again on the device. Each call to [next] pulls the next page of every
 * live stream in parallel, interleaves them, then applies the playlist's filters
 * and exclusions. With "all tags", one query asks for every tag and the match
 * is enforced locally. Random order reads random pages of each source
 * and shuffles what it gets.
 */
class PlaylistSource(
    private val playlist: Playlist,
    api: PlaylistApi,
    private val random: Random = Random.Default,
) {
    private val isRandom = playlist.order == PlaylistOrder.RANDOM
    private val seen = HashSet<String>()

    /** [keep] drops results the source shouldn't have returned (e.g. a tag search without the tag). */
    private inner class Stream(val keep: (Gif) -> Boolean = { true }, val fetcher: PageFetcher) {
        var done = false
        private var nextPage = 1
        private var randomPages: MutableList<Int>? = null

        suspend fun next(): GifsPage {
            val page = when {
                !isRandom -> nextPage++
                randomPages == null -> 1
                else -> randomPages!!.removeAt(random.nextInt(randomPages!!.size))
            }
            val r = fetcher.fetch(page)
            if (isRandom) {
                if (randomPages == null) {
                    // The API serves at most ~100 pages deep.
                    randomPages = (2..minOf(r.pages, MAX_RANDOM_PAGE)).toMutableList()
                }
                if (randomPages!!.isEmpty()) done = true
            } else if (r.gifs.isEmpty() || page >= r.pages) {
                done = true
            }
            return r
        }
    }

    private val streams: List<Stream> = buildList {
        val o = playlist.order
        val searchOrder = when (o) {
            PlaylistOrder.TRENDING -> SearchOrder.TRENDING
            PlaylistOrder.TOP, PlaylistOrder.RANDOM -> SearchOrder.TOP
            PlaylistOrder.TOP_WEEK -> SearchOrder.TOP7
            PlaylistOrder.TOP_MONTH -> SearchOrder.TOP28
            PlaylistOrder.LATEST -> SearchOrder.LATEST
        }
        val creatorOrder = when (o) {
            PlaylistOrder.TRENDING -> CreatorOrder.TRENDING
            PlaylistOrder.LATEST -> CreatorOrder.LATEST
            else -> CreatorOrder.TOP
        }
        val nicheOrder = when (o) {
            PlaylistOrder.TRENDING -> NicheOrder.HOT
            PlaylistOrder.LATEST -> NicheOrder.LATEST
            else -> NicheOrder.BEST
        }
        fun Gif.hasTag(t: String) = tags.any { it.equals(t, ignoreCase = true) }
        if (playlist.tagMatch == TagMatch.ALL && playlist.tags.size > 1) {
            add(Stream(keep = { g -> playlist.tags.all { g.hasTag(it) } }) { p -> api.tags(playlist.tags, searchOrder, p) })
        } else {
            playlist.tags.forEach { t -> add(Stream(keep = { g -> g.hasTag(t) }) { p -> api.tags(listOf(t), searchOrder, p) }) }
        }
        playlist.creators.forEach { u -> add(Stream { p -> api.creator(u, creatorOrder, p) }) }
        playlist.niches.forEach { n -> add(Stream { p -> api.niche(n, nicheOrder, p) }) }
        if (isEmpty()) {
            if (o == PlaylistOrder.TRENDING) add(Stream { p -> api.trending(p) })
            else add(Stream { p -> api.search("", searchOrder, p) })
        }
    }

    val exhausted: Boolean get() = streams.all { it.done }

    /**
     * The next batch, numbered [round]. Keeps pulling until it has a useful
     * number of matches or every source is used up, so strict filters don't
     * end the playlist early.
     */
    suspend fun next(round: Int): GifsPage = coroutineScope {
        val out = mutableListOf<Gif>()
        val users = mutableListOf<Creator>()
        var pulls = 0
        var lastError: Throwable? = null
        while (out.size < MIN_BATCH && pulls < MAX_PULLS && !exhausted) {
            pulls++
            val live = streams.filterNot { it.done }
            val results = live.map { s ->
                async {
                    runCatching { s.next() }
                        .onFailure { s.done = true; lastError = it }
                        .getOrNull()
                        ?.let { r -> r.copy(gifs = r.gifs.filter(s.keep)) }
                }
            }.awaitAll()
            if (results.all { it == null }) break
            results.filterNotNull().forEach { users += it.users }
            // Round-robin so one busy source doesn't drown out the others.
            val lists = results.map { it?.gifs.orEmpty() }
            val longest = lists.maxOfOrNull { it.size } ?: 0
            for (i in 0 until longest) {
                for (l in lists) {
                    val g = l.getOrNull(i) ?: continue
                    if (playlist.accepts(g) && seen.add(g.id)) out += g
                }
            }
        }
        if (out.isEmpty() && lastError != null && exhausted) throw lastError!!
        if (isRandom) out.shuffle(random)
        GifsPage(
            gifs = out,
            users = users.distinctBy { it.username },
            page = round,
            pages = if (exhausted && out.isEmpty()) round else round + 1,
        )
    }

    private companion object {
        const val MIN_BATCH = 16
        const val MAX_PULLS = 6
        const val MAX_RANDOM_PAGE = 100
    }
}
