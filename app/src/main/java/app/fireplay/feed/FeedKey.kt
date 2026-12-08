package app.fireplay.feed

import app.fireplay.api.CreatorOrder
import app.fireplay.api.NicheOrder
import app.fireplay.api.SearchOrder

/**
 * Identifies a paged list of gifs. Encodes to a string so the grid and the
 * full-screen viewer can share one [FeedController] across navigation.
 */
sealed interface FeedKey {
    data object Trending : FeedKey
    data object ForYou : FeedKey
    data object Liked : FeedKey
    data class Search(val query: String, val order: SearchOrder = SearchOrder.TRENDING) : FeedKey
    /** Clips carrying exactly this tag (free-text [Search] also matches descriptions). */
    data class Tag(val name: String, val order: SearchOrder = SearchOrder.TRENDING) : FeedKey
    data class Creator(val username: String, val order: CreatorOrder = CreatorOrder.LATEST) : FeedKey
    data class Niche(val id: String, val order: NicheOrder = NicheOrder.HOT) : FeedKey
    /** One gif (e.g. from an external link), followed by more from its creator. */
    data class Single(val gifId: String) : FeedKey
    /** A user-built playlist, by id. */
    data class Playlist(val id: String) : FeedKey

    /** Where an action happened, in the API's terms (the "source" of likes and follows). */
    val apiSource: String
        get() = when (this) {
            Trending -> "trending"
            ForYou -> "for-you"
            Liked -> "favourites"
            is Search, is Tag -> "search-gifs"
            is Creator -> "profile"
            is Niche -> "niche"
            is Single -> "direct"
            is Playlist -> "other"
        }

    fun encode(): String = when (this) {
        Trending -> "trending"
        ForYou -> "foryou"
        Liked -> "liked"
        is Search -> "search|${order.name}|$query"
        is Tag -> "tag|${order.name}|$name"
        is Creator -> "creator|${order.name}|$username"
        is Niche -> "niche|${order.name}|$id"
        is Single -> "gif|$gifId"
        is Playlist -> "playlist|$id"
    }

    companion object {
        fun decode(s: String): FeedKey? {
            val parts = s.split('|', limit = 3)
            return when (parts[0]) {
                "trending" -> Trending
                "foryou" -> ForYou
                "liked" -> Liked
                "search" -> if (parts.size == 3) Search(parts[2], enumOr(parts[1], SearchOrder.TRENDING)) else null
                "tag" -> if (parts.size == 3) Tag(parts[2], enumOr(parts[1], SearchOrder.TRENDING)) else null
                "creator" -> if (parts.size == 3) Creator(parts[2], enumOr(parts[1], CreatorOrder.LATEST)) else null
                "niche" -> if (parts.size == 3) Niche(parts[2], enumOr(parts[1], NicheOrder.HOT)) else null
                "gif" -> parts.getOrNull(1)?.let { Single(it) }
                "playlist" -> parts.getOrNull(1)?.let { Playlist(it) }
                else -> null
            }
        }

        private inline fun <reified E : Enum<E>> enumOr(name: String, default: E): E =
            runCatching { enumValueOf<E>(name) }.getOrDefault(default)
    }
}
