package app.fireplay.data

import android.content.Context
import app.fireplay.api.Gif
import app.fireplay.ui.components.formatDuration
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID

enum class PlaylistOrder(val label: String) {
    TRENDING("Trending"),
    TOP("Top all time"),
    TOP_WEEK("Top this week"),
    TOP_MONTH("Top this month"),
    LATEST("Newest"),
    RANDOM("Random"),
}

/** How several include tags combine. */
enum class TagMatch(val label: String) {
    ANY("Any tag"),
    ALL("All tags"),
}

/**
 * A personal feed built from rules: what to pull in (tags, creators, niches),
 * what to keep out, the order, and how it plays.
 */
@Serializable
data class Playlist(
    val id: String = UUID.randomUUID().toString(),
    val name: String = "",
    val tags: List<String> = emptyList(),
    val creators: List<String> = emptyList(),
    val niches: List<String> = emptyList(),
    val tagMatch: TagMatch = TagMatch.ANY,
    val excludeTags: List<String> = emptyList(),
    val excludeCreators: List<String> = emptyList(),
    val order: PlaylistOrder = PlaylistOrder.TRENDING,
    /** Shortest clip in seconds; 0 = no minimum. */
    val minSeconds: Int = 0,
    /** Longest clip in seconds; 0 = no maximum. */
    val maxSeconds: Int = 0,
    val videosOnly: Boolean = true,
    val soundOnly: Boolean = false,
    val verticalOnly: Boolean = false,
    val verifiedOnly: Boolean = false,
    /** Play mode when the playlist is started: autoplay, or loop each clip. */
    val autoplay: Boolean = true,
    val advanceRule: AdvanceRule = AdvanceRule.ONCE,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
) {
    val displayName: String get() = name.ifBlank { "Untitled playlist" }

    val hasSources: Boolean get() = tags.isNotEmpty() || creators.isNotEmpty() || niches.isNotEmpty()

    private val tagSet by lazy { tags.map { it.lowercase() }.toSet() }
    private val excludeTagSet by lazy { excludeTags.map { it.lowercase() }.toSet() }
    private val excludeCreatorSet by lazy { excludeCreators.map { it.lowercase() }.toSet() }

    /** Whether [gif] passes this playlist's filters and exclusions. */
    fun accepts(gif: Gif): Boolean {
        val gifTags = gif.tags.map { it.lowercase() }.toSet()
        if (excludeTagSet.isNotEmpty() && gifTags.any { it in excludeTagSet }) return false
        if (gif.userName?.lowercase() in excludeCreatorSet) return false
        if (tagMatch == TagMatch.ALL && tagSet.size > 1 && !gifTags.containsAll(tagSet)) return false
        if (videosOnly && gif.isImage) return false
        if (soundOnly && !gif.hasAudio) return false
        if (verticalOnly && !gif.isVertical) return false
        if (verifiedOnly && !gif.verified) return false
        val d = gif.duration
        if (d != null && !gif.isImage) {
            if (minSeconds > 0 && d < minSeconds) return false
            if (maxSeconds > 0 && d > maxSeconds) return false
        }
        return true
    }

    /** One line per rule group, for cards. */
    fun summaryLines(): List<String> = buildList {
        val include = tags.map { "#$it" } + creators.map { "@$it" } + niches.map { "◎$it" }
        add(
            if (include.isEmpty()) "Everything trending"
            else (if (tagMatch == TagMatch.ALL && tags.size > 1) "All of " else "") + include.joinToString("  "),
        )
        val exclude = excludeTags.map { "#$it" } + excludeCreators.map { "@$it" }
        if (exclude.isNotEmpty()) add("Not " + exclude.joinToString("  "))
        add(
            listOfNotNull(
                order.label,
                durationLabel(),
                "with sound".takeIf { soundOnly },
                "vertical".takeIf { verticalOnly },
                "verified".takeIf { verifiedOnly },
                if (autoplay) "autoplay · ${advanceRule.label}" else "loop",
            ).joinToString(" · "),
        )
    }

    fun durationLabel(): String? = when {
        minSeconds > 0 && maxSeconds > 0 -> "${formatDuration(minSeconds.toDouble())}–${formatDuration(maxSeconds.toDouble())}"
        minSeconds > 0 -> "${formatDuration(minSeconds.toDouble())}+"
        maxSeconds > 0 -> "under ${formatDuration(maxSeconds.toDouble())}"
        else -> null
    }
}

/** Playlists saved as JSON in app storage. */
class PlaylistRepository(context: Context, private val json: Json) {
    private val file = File(context.filesDir, "playlists.json")
    private val serializer = ListSerializer(Playlist.serializer())

    private val _playlists = MutableStateFlow(load())
    val playlists: StateFlow<List<Playlist>> = _playlists.asStateFlow()

    fun get(id: String): Playlist? = _playlists.value.firstOrNull { it.id == id }

    /** Inserts or replaces [p]. */
    fun save(p: Playlist): Playlist {
        val stamped = p.copy(updatedAt = System.currentTimeMillis())
        val list = _playlists.value
        write(if (list.any { it.id == p.id }) list.map { if (it.id == p.id) stamped else it } else listOf(stamped) + list)
        return stamped
    }

    fun duplicate(id: String): Playlist? {
        val src = get(id) ?: return null
        val now = System.currentTimeMillis()
        return save(src.copy(id = UUID.randomUUID().toString(), name = "${src.displayName} (copy)", createdAt = now))
    }

    fun delete(id: String) = write(_playlists.value.filterNot { it.id == id })

    private fun write(list: List<Playlist>) {
        _playlists.value = list
        runCatching { file.writeText(json.encodeToString(serializer, list)) }
    }

    private fun load(): List<Playlist> =
        runCatching { json.decodeFromString(serializer, file.readText()) }.getOrDefault(emptyList())
}
