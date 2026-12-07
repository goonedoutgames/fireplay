package app.fireplay.auth

import android.util.Base64
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

/** Minimal, unverified JWT payload reader: enough to read expiry and subject. */
object Jwt {
    fun payload(token: String, decoder: (String) -> ByteArray = ::decodeBase64Url): JsonObject? {
        val parts = token.split('.')
        if (parts.size < 2) return null
        return runCatching {
            Json.parseToJsonElement(String(decoder(parts[1]), Charsets.UTF_8)).jsonObject
        }.getOrNull()
    }

    /** Expiry in epoch seconds, or null. */
    fun expiry(token: String, decoder: (String) -> ByteArray = ::decodeBase64Url): Long? =
        payload(token, decoder)?.get("exp")?.jsonPrimitive?.longOrNull

    fun subject(token: String, decoder: (String) -> ByteArray = ::decodeBase64Url): String? =
        payload(token, decoder)?.get("sub")?.jsonPrimitive?.content

    /**
     * RedGIFs temporary tokens have sub = "client/<id>". Anything else that the
     * site sends as a bearer is a signed-in user's token.
     */
    fun isUserToken(token: String, decoder: (String) -> ByteArray = ::decodeBase64Url): Boolean {
        val sub = subject(token, decoder) ?: return false
        return !sub.startsWith("client/")
    }

    private fun decodeBase64Url(s: String): ByteArray =
        Base64.decode(s, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
}
