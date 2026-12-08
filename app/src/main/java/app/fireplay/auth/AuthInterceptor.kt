package app.fireplay.auth

import app.fireplay.api.ApiErrorBody
import kotlinx.serialization.json.Json
import okhttp3.Interceptor
import okhttp3.Response

/**
 * Adds the bearer to every api.redgifs.com request (including HLS manifests the
 * player loads) and retries once after a 401 with a fresh credential.
 */
class AuthInterceptor(
    private val auth: () -> AuthManager,
    private val json: Json,
) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val original = chain.request()
        if (original.url.host != API_HOST ||
            original.url.encodedPath.startsWith("/v2/auth/") ||
            original.header("Authorization") != null
        ) {
            return chain.proceed(original)
        }
        val manager = auth()
        val token = manager.bearer()
        if (app.fireplay.BuildConfig.DEBUG && original.method != "GET") {
            android.util.Log.i(
                "AuthInterceptor",
                "${original.method} ${original.url.encodedPath} as ${if (Jwt.isUserToken(token)) "user" else "guest"} " +
                    "exp=${Jwt.expiry(token)}",
            )
        }
        val response = chain.proceed(original.newBuilder().header("Authorization", "Bearer $token").build())
        if (response.code != 401) return response

        val code = runCatching {
            json.decodeFromString(ApiErrorBody.serializer(), response.peekBody(16_384).string()).error?.code
        }.getOrNull()
        if (!manager.onUnauthorized(token, code)) return response
        response.close()
        val retryToken = manager.bearer()
        return chain.proceed(original.newBuilder().header("Authorization", "Bearer $retryToken").build())
    }

    companion object {
        const val API_HOST = "api.redgifs.com"
    }
}

/** RedGIFs binds temporary tokens to the User-Agent, so it must never change. */
class UserAgentInterceptor(private val userAgent: String) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response =
        chain.proceed(chain.request().newBuilder().header("User-Agent", userAgent).build())
}
