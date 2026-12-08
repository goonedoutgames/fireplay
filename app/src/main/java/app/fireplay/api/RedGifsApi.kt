package app.fireplay.api

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/**
 * Thin client for the RedGIFs v1/v2 JSON API. Authentication is added by
 * [app.fireplay.auth.AuthInterceptor] on the supplied [http] client.
 */
class RedGifsApi(
    private val http: OkHttpClient,
    private val json: Json,
    private val baseUrl: HttpUrl = "https://api.redgifs.com/".toHttpUrl(),
) {
    // ---- feeds ----

    suspend fun trending(page: Int, count: Int = PAGE_SIZE): GifsPage =
        get(GifsPage.serializer(), "v2/feeds/trending/popular", "page" to page, "count" to count)

    /** Personalised feed; requires a signed-in user. */
    suspend fun forYou(page: Int, count: Int = PAGE_SIZE): GifsPage =
        get(GifsPage.serializer(), "v2/feeds/for-you", "page" to page, "count" to count)

    /** The signed-in user's liked gifs. */
    suspend fun liked(page: Int, count: Int = PAGE_SIZE): GifsPage =
        get(GifsPage.serializer(), "v2/feeds/liked", "page" to page, "count" to count)

    suspend fun search(
        query: String,
        order: SearchOrder,
        page: Int,
        count: Int = PAGE_SIZE,
    ): GifsPage = get(
        GifsPage.serializer(), "v2/gifs/search",
        "search_text" to query, "order" to order.api, "page" to page, "count" to count,
    )

    /**
     * Clips that carry exactly [tags] (case-insensitive). With several tags,
     * clips having all of them rank first. Unlike [search], which also matches
     * descriptions and related words, every result has the first tag.
     */
    suspend fun tagGifs(
        tags: List<String>,
        order: SearchOrder,
        page: Int,
        count: Int = PAGE_SIZE,
    ): GifsPage = get(
        GifsPage.serializer(), "v2/gifs/search",
        "tags" to tags.joinToString(","), "order" to order.api, "page" to page, "count" to count,
    )

    suspend fun creatorGifs(
        username: String,
        order: CreatorOrder,
        page: Int,
        count: Int = PAGE_SIZE,
    ): GifsPage = get(
        GifsPage.serializer(), "v2/users/${username.lowercase()}/search",
        "order" to order.api, "page" to page, "count" to count,
    )

    suspend fun nicheGifs(
        niche: String,
        order: NicheOrder,
        page: Int,
        count: Int = PAGE_SIZE,
    ): GifsPage = get(
        GifsPage.serializer(), "v2/niches/$niche/gifs",
        "order" to order.api, "page" to page, "count" to count,
    )

    // ---- single items ----

    suspend fun gif(id: String): GifResponse =
        get(GifResponse.serializer(), "v2/gifs/${id.lowercase()}", "views" to "yes", "users" to "yes")

    suspend fun creator(username: String): Creator =
        get(Creator.serializer(), "v1/users/${username.lowercase()}")

    suspend fun niche(id: String): Niche =
        get(NicheResponse.serializer(), "v2/niches/$id").niche

    suspend fun me(): Me = get(Me.serializer(), "v1/me")

    // ---- discovery ----

    suspend fun trendingNiches(): List<Niche> =
        get(NichesPage.serializer(), "v2/niches/trending").niches

    suspend fun searchNiches(query: String, page: Int = 1, count: Int = 20): NichesPage =
        get(NichesPage.serializer(), "v2/niches/search", "query" to query, "page" to page, "count" to count)

    suspend fun trendingTags(): List<TrendingTag> =
        get(TrendingTags.serializer(), "v2/tags/trending").tags

    suspend fun suggest(query: String): List<Suggestion> =
        get(ListSerializer(Suggestion.serializer()), "v2/search/suggest", "query" to query)

    // ---- signed-in actions ----

    // The API rejects likes and follows without a "source" (where in the app the
    // action happened, one of the site's feed names) and unlikes without a JSON body.

    suspend fun like(id: String, source: String = SOURCE_OTHER) =
        send("PUT", "v2/gifs/${id.lowercase()}/like", sourceBody(source))
    suspend fun unlike(id: String) = send("DELETE", "v2/gifs/${id.lowercase()}/like", "{}")
    suspend fun follow(username: String, source: String = SOURCE_OTHER) =
        send("PUT", "v1/me/follows/${username.lowercase()}", sourceBody(source))
    suspend fun unfollow(username: String) = send("DELETE", "v1/me/follows/${username.lowercase()}")

    /** Joins (subscribes to) a niche. */
    suspend fun joinNiche(id: String) = send("POST", "v2/niches/$id/subscription", "{}")
    suspend fun leaveNiche(id: String) = send("DELETE", "v2/niches/$id/subscription")

    /** Niches the signed-in user has joined. */
    suspend fun joinedNiches(): List<Niche> = get(NichesPage.serializer(), "v2/niches/following").niches

    private fun sourceBody(source: String) = """{"source":"$source","source_id":null,"position":1}"""

    /** Usernames the signed-in user follows. Shape varies, so parse leniently. */
    suspend fun followingIds(): Set<String> {
        val body = raw(url("v1/me/follows"))
        val element = json.parseToJsonElement(body)
        return FollowsParser.parse(element)
    }

    /** HLS manifest URL for [id]. Loaded by the player through the authenticated client. */
    fun hlsUrl(id: String, hd: Boolean): String =
        baseUrl.newBuilder().addPathSegments("v2/gifs/${id.lowercase()}/${if (hd) "hd" else "sd"}.m3u8")
            .build().toString()

    // ---- plumbing ----

    private suspend fun <T> get(
        strategy: DeserializationStrategy<T>,
        path: String,
        vararg query: Pair<String, Any>,
    ): T = json.decodeFromString(strategy, raw(url(path, *query)))

    private fun url(path: String, vararg query: Pair<String, Any>): HttpUrl =
        baseUrl.newBuilder().addPathSegments(path).apply {
            query.forEach { (k, v) -> addQueryParameter(k, v.toString()) }
        }.build()

    private suspend fun raw(url: HttpUrl): String = execute(Request.Builder().url(url).get().build())

    private suspend fun send(method: String, path: String, body: String? = null) {
        val rb = body?.toRequestBody(JSON_MEDIA)
        execute(Request.Builder().url(url(path)).method(method, rb).build())
    }

    private suspend fun execute(request: Request): String = withContext(Dispatchers.IO) {
        http.newCall(request).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                val detail = runCatching {
                    json.decodeFromString(ApiErrorBody.serializer(), body).error
                }.getOrNull()
                // runCatching: android.util.Log is a stub in JVM unit tests.
                runCatching {
                    android.util.Log.w(
                        "RedGifsApi",
                        "${request.method} ${request.url.encodedPath} -> HTTP ${resp.code} ${detail?.code} ${detail?.message}",
                    )
                }
                throw ApiException(
                    httpCode = resp.code,
                    code = detail?.code,
                    message = detail?.message ?: "HTTP ${resp.code}",
                )
            }
            body
        }
    }

    companion object {
        const val PAGE_SIZE = 40
        const val SOURCE_OTHER = "other"
        private val JSON_MEDIA = "application/json".toMediaType()
    }
}
