package app.fireplay.link

import java.net.URI
import java.net.URLDecoder

/** Something inside the app that a RedGIFs URL points to. */
sealed interface LinkTarget {
    data class Watch(val id: String) : LinkTarget
    data class Creator(val username: String) : LinkTarget
    data class Niche(val id: String) : LinkTarget
    data class Search(val query: String) : LinkTarget
}

/**
 * Maps RedGIFs URLs (and text that contains one) to [LinkTarget]s. Pure JVM code
 * so it is covered by plain unit tests.
 */
object LinkParser {
    private val URL_IN_TEXT = Regex("""(?:https?|fireplay)://[^\s<>"']+""", RegexOption.IGNORE_CASE)
    private val MEDIA_FILE = Regex("""^/([A-Za-z]+)(?:-[A-Za-z0-9-]+)?\.(?:mp4|m4s|jpg|jpeg|png|webm|gif|m3u8)$""")
    private val ID = Regex("""^[A-Za-z]+$""")

    /** Finds the first RedGIFs URL in free text (e.g. an ACTION_SEND share) and parses it. */
    fun fromText(text: String): LinkTarget? =
        URL_IN_TEXT.findAll(text).firstNotNullOfOrNull { parse(it.value.trimEnd('.', ',', ')', ']')) }

    fun parse(url: String): LinkTarget? {
        val uri = runCatching { URI(url.trim()) }.getOrNull() ?: return null
        val scheme = uri.scheme?.lowercase() ?: return null
        val segments = (uri.rawPath ?: "").split('/').filter { it.isNotEmpty() }.map(::decode)

        if (scheme == "fireplay") {
            // fireplay://watch/<id>  -> host = "watch", path = "/<id>"
            val all = listOfNotNull(uri.host) + segments
            return fromSegments(all)
        }
        if (scheme != "https" && scheme != "http") return null

        val host = uri.host?.lowercase()?.removePrefix("www.") ?: return null
        return when {
            host == "redgifs.com" || host == "v3.redgifs.com" -> fromSegments(segments) ?: fromQuery(uri)
            host == "i.redgifs.com" -> segments.lastOrNull()?.let { mediaFileId("/$it") }?.let(LinkTarget::Watch)
            host == "media.redgifs.com" || (host.startsWith("thumbs") && host.endsWith(".redgifs.com")) ->
                mediaFileId(uri.rawPath ?: "")?.let(LinkTarget::Watch)
            else -> null
        }
    }

    private fun fromSegments(s: List<String>): LinkTarget? {
        if (s.isEmpty()) return null
        val head = s[0].lowercase()
        val arg = s.getOrNull(1)
        return when (head) {
            "watch", "ifr", "i" -> arg?.let { cleanId(it) }?.let(LinkTarget::Watch)
            "users", "user", "u" -> arg?.takeIf { it.isNotBlank() }?.let { LinkTarget.Creator(it) }
            "niches", "niche" -> arg?.takeIf { it.isNotBlank() }?.let { LinkTarget.Niche(it.lowercase()) }
            "gifs", "tag", "search" -> arg?.takeIf { it.isNotBlank() }?.let {
                LinkTarget.Search(it.replace('-', ' ').replace('+', ' '))
            }
            else -> null
        }
    }

    private fun fromQuery(uri: URI): LinkTarget? {
        val params = (uri.rawQuery ?: return null).split('&').mapNotNull {
            val i = it.indexOf('=')
            if (i <= 0) null else it.substring(0, i) to decode(it.substring(i + 1))
        }.toMap()
        val q = params["tags"] ?: params["query"] ?: params["q"] ?: return null
        return q.takeIf { it.isNotBlank() }?.let { LinkTarget.Search(it.replace(',', ' ')) }
    }

    /** "DampSneakyLlama-mobile.mp4" -> "dampsneakyllama". */
    private fun mediaFileId(path: String): String? =
        MEDIA_FILE.find(path)?.groupValues?.get(1)?.lowercase()

    /** Ids are letters only; strip anything like "#rel=..." or "-mobile". */
    private fun cleanId(raw: String): String? {
        val id = raw.substringBefore('#').substringBefore('?').substringBefore('-').substringBefore('.')
        return id.takeIf { ID.matches(it) }?.lowercase()
    }

    private fun decode(s: String): String = runCatching { URLDecoder.decode(s, "UTF-8") }.getOrDefault(s)
}
