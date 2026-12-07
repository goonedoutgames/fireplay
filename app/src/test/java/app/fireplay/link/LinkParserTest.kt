package app.fireplay.link

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LinkParserTest {
    private fun watch(id: String) = LinkTarget.Watch(id)

    @Test fun watchPages() {
        assertEquals(watch("dampsneakyllama"), LinkParser.parse("https://www.redgifs.com/watch/dampsneakyllama"))
        assertEquals(watch("dampsneakyllama"), LinkParser.parse("https://redgifs.com/watch/DampSneakyLlama?utm_source=x"))
        assertEquals(watch("dampsneakyllama"), LinkParser.parse("http://v3.redgifs.com/watch/dampsneakyllama#rel=user"))
        assertEquals(watch("dampsneakyllama"), LinkParser.parse("https://www.redgifs.com/ifr/dampsneakyllama"))
    }

    @Test fun mediaFiles() {
        assertEquals(watch("dampsneakyllama"), LinkParser.parse("https://media.redgifs.com/DampSneakyLlama.mp4"))
        assertEquals(watch("dampsneakyllama"), LinkParser.parse("https://media.redgifs.com/DampSneakyLlama-mobile.mp4"))
        assertEquals(watch("dampsneakyllama"), LinkParser.parse("https://media.redgifs.com/DampSneakyLlama-poster.jpg"))
        assertEquals(watch("dampsneakyllama"), LinkParser.parse("https://thumbs2.redgifs.com/DampSneakyLlama-mobile.mp4"))
        assertEquals(watch("dampsneakyllama"), LinkParser.parse("https://i.redgifs.com/i/dampsneakyllama.jpg"))
    }

    @Test fun creatorsNichesAndSearch() {
        assertEquals(LinkTarget.Creator("candyai"), LinkParser.parse("https://www.redgifs.com/users/candyai"))
        assertEquals(LinkTarget.Niche("amateur-girls"), LinkParser.parse("https://www.redgifs.com/niches/amateur-girls"))
        assertEquals(LinkTarget.Search("big tits"), LinkParser.parse("https://www.redgifs.com/gifs/big-tits"))
        assertEquals(LinkTarget.Search("blonde"), LinkParser.parse("https://www.redgifs.com/browse?tags=blonde"))
    }

    @Test fun customScheme() {
        assertEquals(watch("abc"), LinkParser.parse("fireplay://watch/abc"))
        assertEquals(LinkTarget.Creator("someone"), LinkParser.parse("fireplay://users/someone"))
    }

    @Test fun rejectsOtherLinks() {
        assertNull(LinkParser.parse("https://example.com/watch/abc"))
        assertNull(LinkParser.parse("https://www.redgifs.com/"))
        assertNull(LinkParser.parse("https://www.redgifs.com/login"))
        assertNull(LinkParser.parse("not a url"))
        assertNull(LinkParser.parse("https://www.redgifs.com/watch/abc123"))
    }

    @Test fun findsLinkInSharedText() {
        val text = "lol look at this https://www.redgifs.com/watch/dampsneakyllama. so good"
        assertEquals(watch("dampsneakyllama"), LinkParser.fromText(text))
        assertNull(LinkParser.fromText("no links here"))
    }
}
