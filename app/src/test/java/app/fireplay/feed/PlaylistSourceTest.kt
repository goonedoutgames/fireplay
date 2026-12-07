package app.fireplay.feed

import app.fireplay.api.CreatorOrder
import app.fireplay.api.Gif
import app.fireplay.api.GifsPage
import app.fireplay.api.NicheOrder
import app.fireplay.api.SearchOrder
import app.fireplay.data.Playlist
import app.fireplay.data.PlaylistOrder
import app.fireplay.data.TagMatch
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class PlaylistSourceTest {
    private fun gif(id: String, vararg tags: String, user: String = "u", duration: Double = 20.0, audio: Boolean = true) =
        Gif(id = id, tags = tags.toList(), userName = user, duration = duration, hasAudio = audio)

    /** Two pages per query; records every call. */
    private class FakeApi(private val data: Map<String, List<List<Gif>>>) : PlaylistApi {
        val calls = mutableListOf<String>()
        private fun page(key: String, page: Int): GifsPage {
            calls += "$key#$page"
            val pages = data[key].orEmpty()
            return GifsPage(gifs = pages.getOrElse(page - 1) { emptyList() }, page = page, pages = pages.size.coerceAtLeast(1))
        }
        override suspend fun tags(tags: List<String>, order: SearchOrder, page: Int) = page("tag:${tags.joinToString(",")}:${order.api}", page)
        override suspend fun search(query: String, order: SearchOrder, page: Int) = page("search:$query:${order.api}", page)
        override suspend fun creator(username: String, order: CreatorOrder, page: Int) = page("user:$username", page)
        override suspend fun niche(id: String, order: NicheOrder, page: Int) = page("niche:$id", page)
        override suspend fun trending(page: Int) = page("trending", page)
    }

    @Test fun interleavesSourcesAndDropsDuplicates() = runTest {
        val api = FakeApi(
            mapOf(
                "tag:a:top" to listOf(listOf(gif("1", "a"), gif("2", "a"), gif("3", "a", "b"))),
                "user:bob" to listOf(listOf(gif("3", "a", "b", user = "bob"), gif("4", user = "bob"))),
            ),
        )
        val src = PlaylistSource(Playlist(tags = listOf("a"), creators = listOf("bob"), order = PlaylistOrder.TOP), api)
        val page = src.next(1)
        assertEquals(listOf("1", "3", "2", "4"), page.gifs.map { it.id })
        assertTrue(src.exhausted)
    }

    @Test fun excludesTagsCreatorsAndAppliesFilters() = runTest {
        val api = FakeApi(
            mapOf(
                "tag:a:trending" to listOf(
                    listOf(
                        gif("keep", "a"),
                        gif("badtag", "a", "Nope"),
                        gif("baduser", "a", user = "spam"),
                        gif("short", "a", duration = 4.0),
                        gif("silent", "a", audio = false),
                    ),
                ),
            ),
        )
        val p = Playlist(
            tags = listOf("a"),
            excludeTags = listOf("nope"),
            excludeCreators = listOf("SPAM"),
            minSeconds = 10,
            soundOnly = true,
        )
        assertEquals(listOf("keep"), PlaylistSource(p, api).next(1).gifs.map { it.id })
    }

    @Test fun allTagsSearchesFirstTagAndMatchesTheRestLocally() = runTest {
        val api = FakeApi(mapOf("tag:a,b:trending" to listOf(listOf(gif("ab", "A", "b"), gif("a", "a")))))
        val p = Playlist(tags = listOf("a", "b"), tagMatch = TagMatch.ALL)
        assertEquals(listOf("ab"), PlaylistSource(p, api).next(1).gifs.map { it.id })
        assertEquals(listOf("tag:a,b:trending#1"), api.calls)
    }

    @Test fun tagSourceDropsResultsWithoutTheTag() = runTest {
        // The API's loose matching can return clips that merely mention the word.
        val api = FakeApi(mapOf("tag:Blonde:trending" to listOf(listOf(gif("yes", "blonde"), gif("no", "Brunette")))))
        assertEquals(listOf("yes"), PlaylistSource(Playlist(tags = listOf("Blonde")), api).next(1).gifs.map { it.id })
    }

    @Test fun randomOrderReadsRandomPagesAndShuffles() = runTest {
        val pages = (1..5).map { n -> (1..4).map { gif("p$n-$it", "a") } }
        val api = FakeApi(mapOf("tag:a:top" to pages))
        val src = PlaylistSource(Playlist(tags = listOf("a"), order = PlaylistOrder.RANDOM), api, Random(42))
        val all = buildList { var r = 1; while (!src.exhausted) addAll(src.next(r++).gifs) }
        assertEquals(20, all.size)
        assertEquals(20, all.map { it.id }.toSet().size)
        assertEquals("tag:a:top#1", api.calls.first())
    }

    @Test fun noSourcesFallsBackToTrending() = runTest {
        val api = FakeApi(mapOf("trending" to listOf(listOf(gif("t")))))
        assertEquals(listOf("t"), PlaylistSource(Playlist(), api).next(1).gifs.map { it.id })
    }
}
