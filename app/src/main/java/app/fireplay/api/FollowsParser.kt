package app.fireplay.api

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/** Accepts ["a","b"], {"follows":[...]}, or [{"username":"a"}, ...]. */
internal object FollowsParser {
    fun parse(element: JsonElement): Set<String> = when (element) {
        is JsonArray -> element.mapNotNull { item ->
            when (item) {
                is JsonPrimitive -> item.contentOrNull
                is JsonObject -> (item["username"] ?: item["userName"] ?: item["id"])
                    ?.let { (it as? JsonPrimitive)?.contentOrNull }
                else -> null
            }
        }.map { it.lowercase() }.toSet()
        is JsonObject -> element.values.firstOrNull { it is JsonArray }?.let { parse(it) } ?: emptySet()
        else -> emptySet()
    }
}
