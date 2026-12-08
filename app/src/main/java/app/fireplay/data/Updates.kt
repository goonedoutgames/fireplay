package app.fireplay.data

import android.content.Context
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request

/** A semantic version: MAJOR.MINOR.PATCH with an optional -prerelease part. */
data class SemVer(val major: Int, val minor: Int, val patch: Int, val pre: String? = null) : Comparable<SemVer> {
    override fun compareTo(other: SemVer): Int {
        compareValuesBy(this, other, { it.major }, { it.minor }, { it.patch }).let { if (it != 0) return it }
        // A release outranks any prerelease of the same version.
        return when {
            pre == other.pre -> 0
            pre == null -> 1
            other.pre == null -> -1
            else -> comparePre(pre, other.pre)
        }
    }

    override fun toString() = "$major.$minor.$patch" + (pre?.let { "-$it" } ?: "")

    companion object {
        private val PATTERN = Regex("""^v?(\d+)\.(\d+)\.(\d+)(?:-([0-9A-Za-z.-]+))?(?:\+.*)?$""")

        /** "v1.2.3", "1.2.3-beta.1"; null for anything else. A "-debug" suffix counts as a prerelease. */
        fun parse(text: String): SemVer? = PATTERN.matchEntire(text.trim())?.destructured?.let { (a, b, c, p) ->
            SemVer(a.toInt(), b.toInt(), c.toInt(), p.ifEmpty { null })
        }

        private fun comparePre(a: String, b: String): Int {
            val x = a.split('.')
            val y = b.split('.')
            for (i in 0 until minOf(x.size, y.size)) {
                val n = x[i].toIntOrNull()
                val m = y[i].toIntOrNull()
                val c = when {
                    n != null && m != null -> n.compareTo(m)
                    n != null -> -1
                    m != null -> 1
                    else -> x[i].compareTo(y[i])
                }
                if (c != 0) return c
            }
            return x.size.compareTo(y.size)
        }
    }
}

/** A newer release than the installed app. */
data class AppUpdate(
    val version: SemVer,
    val pageUrl: String,
    val apkUrl: String?,
    val notes: String?,
)

@Serializable
private data class GitHubRelease(
    val tag_name: String,
    val html_url: String,
    val body: String? = null,
    val draft: Boolean = false,
    val prerelease: Boolean = false,
    val assets: List<GitHubAsset> = emptyList(),
)

@Serializable
private data class GitHubAsset(val name: String, val browser_download_url: String)

/**
 * Asks GitHub for the latest stable FirePlay release and publishes it in
 * [available] when it is newer than the installed version. Automatic checks run
 * at most every [INTERVAL_MS] and stay quiet about a version the user skipped;
 * [check] with force=true always asks and always reports.
 */
class UpdateChecker(
    context: Context,
    private val http: OkHttpClient,
    private val json: Json,
    currentVersion: String,
) {
    private val prefs = context.getSharedPreferences("updates", Context.MODE_PRIVATE)
    val current: SemVer? = SemVer.parse(currentVersion)

    private val _available = MutableStateFlow<AppUpdate?>(null)
    /** The update to prompt for, or null. */
    val available: StateFlow<AppUpdate?> = _available.asStateFlow()

    enum class Result { UPDATE, UP_TO_DATE, FAILED, SKIPPED_RECENTLY }

    suspend fun check(force: Boolean = false): Result = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        if (!force && now - prefs.getLong(KEY_LAST, 0) < INTERVAL_MS) return@withContext Result.SKIPPED_RECENTLY
        val installed = current ?: return@withContext Result.FAILED
        val release = runCatching { latest() }.onFailure { Log.w(TAG, "Update check failed", it) }.getOrNull()
            ?: return@withContext Result.FAILED
        prefs.edit().putLong(KEY_LAST, now).apply()
        val version = SemVer.parse(release.tag_name) ?: return@withContext Result.FAILED
        // Installed debug builds compare as prereleases, so x.y.z-debug is offered x.y.z.
        if (version <= installed) return@withContext Result.UP_TO_DATE
        val update = AppUpdate(
            version = version,
            pageUrl = release.html_url,
            apkUrl = release.assets.firstOrNull { it.name.endsWith(".apk") }?.browser_download_url,
            notes = release.body?.trim()?.takeIf { it.isNotEmpty() },
        )
        if (force || prefs.getString(KEY_SKIPPED, null) != version.toString()) _available.value = update
        Result.UPDATE
    }

    /** Closes the prompt until the next check. */
    fun dismiss() {
        _available.value = null
    }

    /** Closes the prompt and stops automatic checks from offering this version again. */
    fun skip(update: AppUpdate) {
        prefs.edit().putString(KEY_SKIPPED, update.version.toString()).apply()
        _available.value = null
    }

    private fun latest(): GitHubRelease {
        // /releases/latest skips drafts and prereleases.
        val req = Request.Builder()
            .url("https://api.github.com/repos/$REPO/releases/latest")
            .header("Accept", "application/vnd.github+json")
            .build()
        http.newCall(req).execute().use { r ->
            check(r.isSuccessful) { "HTTP ${r.code}" }
            return json.decodeFromString(GitHubRelease.serializer(), r.body!!.string())
        }
    }

    companion object {
        private const val TAG = "UpdateChecker"
        const val REPO = "goonedoutgames/fireplay"
        private const val INTERVAL_MS = 6L * 60 * 60 * 1000
        private const val KEY_LAST = "last_check"
        private const val KEY_SKIPPED = "skipped_version"
    }
}
