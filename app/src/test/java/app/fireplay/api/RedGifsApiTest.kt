package app.fireplay.api

import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test

class RedGifsApiTest {
    private val server = MockWebServer()
    private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true; explicitNulls = false }
    private lateinit var api: RedGifsApi

    @Before fun setUp() {
        server.start()
        api = RedGifsApi(OkHttpClient(), json, server.url("/"))
    }

    @After fun tearDown() = server.shutdown()

    private fun fixture(name: String) = javaClass.classLoader!!.getResource(name)!!.readText()

    @Test fun parsesSearchPage() = runTest {
        server.enqueue(MockResponse().setBody(fixture("search.json")))
        val page = api.search("blonde", SearchOrder.TOP, page = 2)

        val req = server.takeRequest()
        assertEquals("/v2/gifs/search", req.requestUrl!!.encodedPath)
        assertEquals("blonde", req.requestUrl!!.queryParameter("search_text"))
        assertEquals("top", req.requestUrl!!.queryParameter("order"))
        assertEquals("2", req.requestUrl!!.queryParameter("page"))

        assertEquals(2, page.gifs.size)
        val hls = page.gifs[0]
        assertEquals("testclipone", hls.id)
        assertTrue(hls.hls)
        assertFalse(hls.isImage)
        assertEquals("https://media.redgifs.com/TestClipOne.mp4", hls.downloadUrl(preferHd = true))
        assertEquals("https://media.redgifs.com/TestClipOne-mobile.mp4", hls.downloadUrl(preferHd = false))
        assertNull(hls.cta)
        assertEquals(9f / 16f, hls.aspectRatio, 0.001f)

        val image = page.gifs[1]
        assertTrue(image.isImage)
        assertEquals(5000, page.pages)
    }

    @Test fun parsesGifWithUser() = runTest {
        server.enqueue(MockResponse().setBody(fixture("gif.json")))
        val r = api.gif("TestClipOne")
        assertEquals("/v2/gifs/testclipone", server.takeRequest().requestUrl!!.encodedPath)
        assertEquals("someone", r.user?.username)
        assertEquals("Sponsored", r.gif.cta?.text)
    }

    @Test fun mapsErrorBody() = runTest {
        server.enqueue(
            MockResponse().setResponseCode(401)
                .setBody("""{"error":{"code":"UserTokenRequired","message":"You need to log in","status":401}}"""),
        )
        try {
            api.forYou(1)
            fail("expected ApiException")
        } catch (e: ApiException) {
            assertEquals(401, e.httpCode)
            assertEquals("UserTokenRequired", e.code)
        }
    }

    @Test fun suggestionsAndHlsUrl() = runTest {
        server.enqueue(MockResponse().setBody("""[{"type":"tag","text":"Blonde","gifs":1457190},{"type":"niche","text":"Asian","id":"asian-sex"}]"""))
        val s = api.suggest("blo")
        assertEquals(2, s.size)
        assertEquals("asian-sex", s[1].id)
        assertTrue(api.hlsUrl("AbC", hd = true).endsWith("/v2/gifs/abc/hd.m3u8"))
        assertTrue(api.hlsUrl("abc", hd = false).endsWith("/v2/gifs/abc/sd.m3u8"))
    }

    @Test fun followsParserAcceptsShapes() {
        val parse = { s: String -> FollowsParser.parse(json.parseToJsonElement(s)) }
        assertEquals(setOf("a", "b"), parse("""["A","b"]"""))
        assertEquals(setOf("a"), parse("""{"follows":["a"]}"""))
        assertEquals(setOf("x"), parse("""[{"username":"X"}]"""))
    }
}
