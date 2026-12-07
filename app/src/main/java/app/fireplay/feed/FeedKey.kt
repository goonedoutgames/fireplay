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
    data class Creator(val username: String, val order: CreatorOrder = CreatorOrder.LATEST) : FeedKey
    data class Niche(val id: String, val order: NicheOrder = NicheOrder.TRENDING) : FeedKey
    /** One gif (e.g. from an external link), followed by more from its creator. */
    data class Single(val gifId: String) : FeedKey

    fun encode(): String = when (this) {
        Trending -> "trending"
        ForYou -> "foryou"
        Liked -> "liked"
        is Search -> "search|${order.name}|$query"
        is Creator -> "creator|${order.name}|$username"
        is Niche -> "niche|${order.name}|$id"
        is Single -> "gif|$gifId"
    }

    companion object {
        fun decode(s: String): FeedKey? {
            val parts = s.split('|', limit = 3)
            return when (parts[0]) {
                "trending" -> Trending
                "foryou" -> ForYou
                "liked" -> Liked
                "search" -> if (parts.size == 3) Search(parts[2], enumOr(parts[1], SearchOrder.TRENDING)) else null
                "creator" -> if (parts.size == 3) Creator(parts[2], enumOr(parts[1], CreatorOrder.LATEST)) else null
                "niche" -> if (parts.size == 3) Niche(parts[2], enumOr(parts[1], NicheOrder.TRENDING)) else null
                "gif" -> parts.getOrNull(1)?.let { Single(it) }
                else -> null
            }
        }

        private inline fun <reified E : Enum<E>> enumOr(name: String, default: E): E =
            runCatching { enumValueOf<E>(name) }.getOrDefault(default)
    }
}
