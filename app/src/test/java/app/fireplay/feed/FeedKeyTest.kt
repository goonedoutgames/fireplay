package app.fireplay.feed

import app.fireplay.api.CreatorOrder
import app.fireplay.api.NicheOrder
import app.fireplay.api.SearchOrder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FeedKeyTest {
    @Test fun roundTrips() {
        listOf(
            FeedKey.Trending,
            FeedKey.ForYou,
            FeedKey.Liked,
            FeedKey.Search("big | weird query", SearchOrder.TOP7),
            FeedKey.Creator("someone", CreatorOrder.TOP),
            FeedKey.Niche("amateur-girls", NicheOrder.HOT),
            FeedKey.Single("dampsneakyllama"),
            FeedKey.Playlist("3f2a-uuid"),
            FeedKey.Tag("Big Tits", SearchOrder.TOP),
        ).forEach { assertEquals(it, FeedKey.decode(it.encode())) }
    }

    @Test fun unknownOrderFallsBack() {
        assertEquals(FeedKey.Search("x", SearchOrder.TRENDING), FeedKey.decode("search|NOPE|x"))
        assertNull(FeedKey.decode("bogus"))
    }
}
