package app.fireplay.api

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Media URLs for a gif. Not every key is present for every item. */
@Serializable
data class GifUrls(
    val sd: String? = null,
    val hd: String? = null,
    val poster: String? = null,
    val thumbnail: String? = null,
    val vthumbnail: String? = null,
    val silent: String? = null,
    val html: String? = null,
)

@Serializable
data class Gif(
    val id: String,
    val createDate: Long = 0,
    val description: String? = null,
    val duration: Double? = null,
    val hasAudio: Boolean = false,
    val width: Int = 0,
    val height: Int = 0,
    /** True when the API serves an HLS manifest at /v2/gifs/{id}/{sd|hd}.m3u8. */
    val hls: Boolean = false,
    val likes: Long = 0,
    val views: Long? = null,
    val tags: List<String> = emptyList(),
    val niches: List<String> = emptyList(),
    /** 1 = video, 2 = image. */
    val type: Int = 1,
    val urls: GifUrls = GifUrls(),
    val userName: String? = null,
    val verified: Boolean = false,
    /** Non-null on sponsored items. */
    val cta: Cta? = null,
    /** Average frame colour, e.g. "#2A1B14". Used as an instant placeholder. */
    val avgColor: String? = null,
) {
    val isImage: Boolean
        get() = type == 2 || urls.hd?.substringBefore('?')?.endsWith(".jpg") == true

    /** Taller than wide (portrait). Clips with unknown size count as vertical. */
    val isVertical: Boolean
        get() = width <= 0 || height <= 0 || height > width * 1.05f

    val aspectRatio: Float
        get() = if (width > 0 && height > 0) width.toFloat() / height else 9f / 16f

    val pageUrl: String get() = "https://www.redgifs.com/watch/$id"

    /** Best progressive MP4 for downloading. */
    fun downloadUrl(preferHd: Boolean = true): String? =
        if (preferHd) urls.hd ?: urls.sd else urls.sd ?: urls.hd
}

@Serializable
data class Cta(val text: String? = null, val link: String? = null)

@Serializable
data class Creator(
    val username: String = "",
    val name: String? = null,
    val description: String? = null,
    val profileImageUrl: String? = null,
    val followers: Long = 0,
    val following: Long = 0,
    val gifs: Long = 0,
    val publishedGifs: Long = 0,
    val views: Long = 0,
    val verified: Boolean = false,
    val url: String? = null,
)

@Serializable
data class GifsPage(
    val gifs: List<Gif> = emptyList(),
    val users: List<Creator> = emptyList(),
    val page: Int = 1,
    val pages: Int = 1,
    val total: Int = 0,
)

@Serializable
data class GifResponse(
    val gif: Gif,
    val user: Creator? = null,
)

@Serializable
data class Niche(
    val id: String,
    val name: String = id,
    val description: String? = null,
    val gifs: Long = 0,
    val subscribers: Long = 0,
    val tags: List<String> = emptyList(),
    val thumbnail: String? = null,
    val cover: String? = null,
    val following: Boolean = false,
)

@Serializable
data class NichesPage(
    val niches: List<Niche> = emptyList(),
    val page: Int = 1,
    val pages: Int = 1,
    val total: Int = 0,
)

@Serializable
data class NicheResponse(val niche: Niche)

@Serializable
data class TrendingTag(val name: String, val count: Long = 0)

@Serializable
data class TrendingTags(val tags: List<TrendingTag> = emptyList())

/** One entry of /v2/search/suggest: type is "tag", "niche" or "creator"/"user". */
@Serializable
data class Suggestion(
    val type: String = "tag",
    val text: String,
    val gifs: Long = 0,
    val id: String? = null,
)

@Serializable
data class TemporaryToken(
    val token: String,
    val addr: String? = null,
    val agent: String? = null,
    val session: String? = null,
)

/** Subset of /v1/me. */
@Serializable
data class Me(
    val username: String = "",
    val name: String? = null,
    val profileImageUrl: String? = null,
)

@Serializable
data class ApiErrorBody(val error: ApiErrorDetail? = null)

@Serializable
data class ApiErrorDetail(
    val code: String? = null,
    val message: String? = null,
    val status: Int? = null,
)

/** Sort orders accepted by the different listing endpoints. */
enum class SearchOrder(val api: String, val label: String) {
    TRENDING("trending", "Trending"),
    TOP("top", "Top"),
    TOP7("top7", "Top week"),
    TOP28("top28", "Top month"),
    LATEST("latest", "Latest"),
}

enum class CreatorOrder(val api: String, val label: String) {
    LATEST("latest", "Latest"),
    TRENDING("trending", "Trending"),
    TOP("top", "Top"),
    OLDEST("oldest", "Oldest"),
}

/**
 * Orders for niche feeds. The API's error text lists "trending" as valid, but
 * /v2/niches/{id}/gifs rejects it with 400 BadOrder, so it is not offered.
 */
enum class NicheOrder(val api: String, val label: String) {
    HOT("hot", "Hot"),
    BEST("best", "Best"),
    LATEST("latest", "Latest"),
    OLDEST("oldest", "Oldest"),
}

class ApiException(
    val httpCode: Int,
    val code: String?,
    message: String,
) : Exception(message)
