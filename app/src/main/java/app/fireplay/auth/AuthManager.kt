package app.fireplay.auth

import android.content.Context
import android.util.Log
import android.webkit.CookieManager
import app.fireplay.api.Me
import app.fireplay.api.TemporaryToken
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request

/** A signed-in RedGIFs session, captured from the login WebView. */
@Serializable
data class UserSession(
    /** The bearer the site sends to api.redgifs.com when signed in (a Kinde id_token). */
    val token: String,
    val refreshToken: String? = null,
    val username: String? = null,
    val avatarUrl: String? = null,
)

/**
 * Owns every credential the app uses against api.redgifs.com.
 *
 * Anonymous access: GET /v2/auth/temporary issues a "device" token that the API
 * binds to the caller's IP address and User-Agent (a mismatch answers 401
 * WrongSender). We always send the same User-Agent and fetch a fresh token when
 * the network changes and the old one is rejected.
 *
 * Signed in: the website logs in through Kinde (auth2.redgifs.com) and then sends
 * the Kinde id_token as its bearer. We capture that token from the login WebView
 * and refresh it through Kinde's token endpoint using the WebView's cookies.
 *
 * All methods block; they are called from OkHttp interceptor threads or IO.
 */
class AuthManager(
    context: Context,
    private val http: OkHttpClient,
    private val json: Json,
) {
    private val prefs = context.getSharedPreferences("auth", Context.MODE_PRIVATE)
    private val lock = Any()

    private val _session = MutableStateFlow(loadSession())
    val session: StateFlow<UserSession?> = _session.asStateFlow()

    @Volatile private var tempToken: String? = prefs.getString(KEY_TEMP, null)

    val isSignedIn: Boolean get() = _session.value != null

    /** The bearer to send right now. Never returns an expired token if it can avoid it. */
    fun bearer(): String = synchronized(lock) {
        _session.value?.let { s ->
            if (!isExpired(s.token)) return s.token
            refreshUserLocked()?.let { return it.token }
        }
        tempToken?.takeUnless { isExpired(it) } ?: fetchTemporaryLocked()
    }

    /**
     * Called when the API answered 401 to [rejected]. Returns true when a different
     * credential is now available and the request is worth retrying once.
     */
    fun onUnauthorized(rejected: String, errorCode: String?): Boolean = synchronized(lock) {
        val s = _session.value
        if (s != null && s.token == rejected) {
            if (refreshUserLocked() != null) return true
            // UserTokenRequired etc. would fail anyway; other calls work anonymously.
            Log.w(TAG, "User token rejected ($errorCode) and refresh failed; signing out")
            clearSessionLocked()
            fetchTemporaryLocked()
            return true
        }
        if (tempToken == rejected || tempToken == null) {
            if (errorCode == "UserTokenRequired") return false
            tempToken = null
            fetchTemporaryLocked()
            return true
        }
        // The token was already replaced by another thread.
        return true
    }

    /** Store a session captured by the login WebView. */
    fun signIn(token: String, refreshToken: String?) = synchronized(lock) {
        val current = _session.value
        val s = UserSession(
            token = token,
            refreshToken = refreshToken ?: current?.refreshToken,
            username = current?.username,
            avatarUrl = current?.avatarUrl,
        )
        saveSessionLocked(s)
    }

    /** Refreshes the signed-in token now. False when not signed in or Kinde refused. */
    fun forceRefresh(): Boolean = synchronized(lock) {
        _session.value != null && refreshUserLocked() != null
    }

    fun updateProfile(me: Me) = synchronized(lock) {
        _session.value?.let { saveSessionLocked(it.copy(username = me.username, avatarUrl = me.profileImageUrl)) }
    }

    fun signOut() = synchronized(lock) {
        clearSessionLocked()
        CookieManager.getInstance().apply {
            removeAllCookies(null)
            flush()
        }
    }

    // ---- internals ----

    private fun fetchTemporaryLocked(): String {
        val req = Request.Builder().url("$API/v2/auth/temporary").get().build()
        http.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) error("Temporary token request failed: HTTP ${resp.code}")
            val token = json.decodeFromString(TemporaryToken.serializer(), body).token
            tempToken = token
            prefs.edit().putString(KEY_TEMP, token).apply()
            return token
        }
    }

    /** Uses Kinde's refresh grant. The refresh token usually lives in an auth2 cookie. */
    private fun refreshUserLocked(): UserSession? {
        val s = _session.value ?: return null
        val cookies = CookieManager.getInstance()
        val form = FormBody.Builder()
            .add("client_id", KINDE_CLIENT_ID)
            .add("grant_type", "refresh_token")
            .apply { s.refreshToken?.let { add("refresh_token", it) } }
            .build()
        val req = Request.Builder()
            .url(TOKEN_URL)
            .post(form)
            .header("Origin", WEB)
            .header("Referer", "$WEB/")
            // The site's Kinde SDK identifies itself; match it.
            .header("Kinde-SDK", "JavaScript/4.1.1")
            // Kinde keeps the refresh token in an httpOnly cookie scoped to the token
            // path, so ask for that URL's cookies, not the site root's.
            .apply { cookies.getCookie(TOKEN_URL)?.let { header("Cookie", it) } }
            .build()
        return runCatching {
            http.newCall(req).execute().use { resp ->
                resp.headers("Set-Cookie").forEach { cookies.setCookie(TOKEN_URL, it) }
                cookies.flush()
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    Log.w(
                        TAG,
                        "Kinde refresh failed: HTTP ${resp.code} ${body.take(400)} cookies=" +
                            cookies.getCookie(TOKEN_URL)?.split("; ")?.map { it.substringBefore('=') },
                    )
                    return null
                }
                val obj = json.parseToJsonElement(body).jsonObject
                Log.i(
                    TAG,
                    "Kinde refresh OK: keys=${obj.keys} idExp=${obj["id_token"]?.jsonPrimitive?.content?.let { Jwt.expiry(it) }} " +
                        "accessExp=${obj["access_token"]?.jsonPrimitive?.content?.let { Jwt.expiry(it) }} expires_in=${obj["expires_in"]}",
                )
                val token = obj["id_token"]?.jsonPrimitive?.content ?: return null
                val refresh = obj["refresh_token"]?.jsonPrimitive?.content ?: s.refreshToken
                s.copy(token = token, refreshToken = refresh).also { saveSessionLocked(it) }
            }
        }.onFailure { Log.w(TAG, "Kinde refresh error", it) }.getOrNull()
    }

    private fun isExpired(token: String): Boolean {
        val exp = runCatching { Jwt.expiry(token) }.getOrNull() ?: return false
        return exp - EXPIRY_SKEW_SECONDS <= System.currentTimeMillis() / 1000
    }

    private fun loadSession(): UserSession? = prefs.getString(KEY_SESSION, null)?.let {
        runCatching { json.decodeFromString(UserSession.serializer(), it) }.getOrNull()
    }

    private fun saveSessionLocked(s: UserSession) {
        prefs.edit().putString(KEY_SESSION, json.encodeToString(UserSession.serializer(), s)).apply()
        _session.value = s
    }

    private fun clearSessionLocked() {
        prefs.edit().remove(KEY_SESSION).apply()
        _session.value = null
    }

    companion object {
        private const val TAG = "AuthManager"
        const val API = "https://api.redgifs.com"
        const val WEB = "https://www.redgifs.com"
        const val KINDE = "https://auth2.redgifs.com"
        private const val TOKEN_URL = "$KINDE/oauth2/token"
        /** Public client id of the redgifs.com web app (from its JS bundle). */
        const val KINDE_CLIENT_ID = "e06c34dac7654821bcb37e0393b54350"
        private const val EXPIRY_SKEW_SECONDS = 60
        private const val KEY_TEMP = "temp_token"
        private const val KEY_SESSION = "user_session"
    }
}
