package app.fireplay.data

import android.content.Context
import app.fireplay.api.Gif
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

/** Tags and creators the user never wants to see. Matching ignores case. */
@Serializable
data class Blocks(val tags: List<String> = emptyList(), val creators: List<String> = emptyList()) {
    private val tagSet by lazy { tags.map { it.lowercase() }.toSet() }
    private val creatorSet by lazy { creators.map { it.lowercase() }.toSet() }

    val isEmpty: Boolean get() = tags.isEmpty() && creators.isEmpty()

    fun hasTag(tag: String) = tag.lowercase() in tagSet
    fun hasCreator(name: String) = name.lowercase() in creatorSet

    fun hides(gif: Gif): Boolean =
        !isEmpty && (gif.userName?.let(::hasCreator) == true || gif.tags.any(::hasTag))
}

/** The block list, kept on this device in blocks.json. */
class BlockRepository(context: Context, private val json: Json) {
    private val file = File(context.filesDir, "blocks.json")
    private val _state = MutableStateFlow(
        runCatching { json.decodeFromString(Blocks.serializer(), file.readText()) }.getOrDefault(Blocks()),
    )
    val state: StateFlow<Blocks> = _state.asStateFlow()

    fun blockTag(tag: String) = change { b -> clean(tag).let { if (it.isEmpty() || b.hasTag(it)) b else b.copy(tags = b.tags + it) } }
    fun unblockTag(tag: String) = change { b -> b.copy(tags = b.tags.filterNot { it.equals(tag, ignoreCase = true) }) }
    fun blockCreator(name: String) = change { b -> clean(name).let { if (it.isEmpty() || b.hasCreator(it)) b else b.copy(creators = b.creators + it) } }
    fun unblockCreator(name: String) = change { b -> b.copy(creators = b.creators.filterNot { it.equals(name, ignoreCase = true) }) }

    private fun clean(s: String) = s.trim().removePrefix("#").removePrefix("@").trim()

    private fun change(f: (Blocks) -> Blocks) {
        val next = f(_state.value)
        if (next == _state.value) return
        _state.value = next
        runCatching { file.writeText(json.encodeToString(Blocks.serializer(), next)) }
    }
}
