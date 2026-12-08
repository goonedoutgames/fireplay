package app.fireplay.data

import android.content.Context
import app.fireplay.api.Gif
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Viewing stats kept only on this device: nothing here is sent anywhere or
 * synced to the RedGIFs account. Times are milliseconds of actual playback.
 */
@Serializable
data class Stats(
    val since: Long = System.currentTimeMillis(),
    val watchMs: Long = 0,
    val clipsViewed: Long = 0,
    val loops: Long = 0,
    val likes: Long = 0,
    val downloads: Long = 0,
    val playlistPlays: Long = 0,
    val searches: Long = 0,
    val appOpens: Long = 0,
    val longestSessionMs: Long = 0,
    /** Watch time per local day, "2026-12-07" -> ms. */
    val daily: Map<String, Long> = emptyMap(),
    /** Watch time per hour of the day, 0..23. */
    val hourly: List<Long> = List(24) { 0L },
    /** Watch time per tag and per creator. */
    val tags: Map<String, Long> = emptyMap(),
    val creators: Map<String, Long> = emptyMap(),
) {
    fun watchOn(day: LocalDate): Long = daily[day.toString()] ?: 0

    fun watchSince(day: LocalDate): Long = daily.entries.filter { it.key >= day.toString() }.sumOf { it.value }

    val activeDays: Int get() = daily.count { it.value > 0 }

    /** Days in a row with any playback, ending today (or yesterday, if today has none yet). */
    fun currentStreak(today: LocalDate): Int {
        var day = if (watchOn(today) > 0) today else today.minusDays(1)
        var n = 0
        while (watchOn(day) > 0) { n++; day = day.minusDays(1) }
        return n
    }

    fun longestStreak(): Int {
        val days = daily.filter { it.value > 0 }.keys.mapNotNull { runCatching { LocalDate.parse(it) }.getOrNull() }.sorted()
        var best = 0
        var run = 0
        var prev: LocalDate? = null
        for (d in days) {
            run = if (prev != null && prev.plusDays(1) == d) run + 1 else 1
            best = maxOf(best, run)
            prev = d
        }
        return best
    }

    val averageClipMs: Long get() = if (clipsViewed == 0L) 0 else watchMs / clipsViewed

    fun topTags(n: Int) = tags.entries.sortedByDescending { it.value }.take(n)
    fun topCreators(n: Int) = creators.entries.sortedByDescending { it.value }.take(n)
}

/**
 * Records [Stats] in filesDir/stats.json. Updates land in memory at once and are
 * written to disk a few seconds later, so per-second watch ticks stay cheap.
 */
class StatsRepository(context: Context, private val json: Json) {
    private val file = File(context.filesDir, "stats.json")
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val zone: ZoneId get() = ZoneId.systemDefault()

    private val _stats = MutableStateFlow(load())
    val stats: StateFlow<Stats> = _stats.asStateFlow()

    private var sessionMs = 0L
    private var pendingSave: Job? = null

    fun appOpened() = change { it.copy(appOpens = it.appOpens + 1) }
    fun clipViewed() = change { it.copy(clipsViewed = it.clipsViewed + 1) }
    fun looped() = change { it.copy(loops = it.loops + 1) }
    fun liked() = change { it.copy(likes = it.likes + 1) }
    fun downloaded() = change { it.copy(downloads = it.downloads + 1) }
    fun playlistPlayed() = change { it.copy(playlistPlays = it.playlistPlays + 1) }
    fun searched() = change { it.copy(searches = it.searches + 1) }

    /** Adds [ms] of playback of [gif] (null for local files). */
    fun watched(gif: Gif?, ms: Long) {
        if (ms <= 0) return
        sessionMs += ms
        val now = LocalDateTime.now(zone)
        val day = now.toLocalDate().toString()
        change { s ->
            s.copy(
                watchMs = s.watchMs + ms,
                longestSessionMs = maxOf(s.longestSessionMs, sessionMs),
                daily = s.daily + (day to (s.daily[day] ?: 0) + ms),
                hourly = s.hourly.toMutableList().also { it[now.hour] += ms },
                tags = gif?.tags?.fold(s.tags) { m, t -> m + (t to (m[t] ?: 0) + ms) }?.capped() ?: s.tags,
                creators = gif?.userName?.takeIf { it.isNotBlank() }
                    ?.let { u -> (s.creators + (u to (s.creators[u] ?: 0) + ms)).capped() } ?: s.creators,
            )
        }
    }

    /** Ends the current viewing session (the viewer closed). */
    fun endSession() {
        sessionMs = 0
        flush()
    }

    fun reset() {
        sessionMs = 0
        change { Stats() }
        flush()
    }

    private fun change(f: (Stats) -> Stats) {
        _stats.update(f)
        if (pendingSave?.isActive != true) {
            pendingSave = scope.launch { delay(SAVE_DELAY_MS); save() }
        }
    }

    fun flush() {
        pendingSave?.cancel()
        scope.launch { save() }
    }

    private fun save() {
        runCatching {
            val tmp = File(file.parentFile, "stats.json.tmp")
            tmp.writeText(json.encodeToString(Stats.serializer(), _stats.value))
            tmp.renameTo(file)
        }
    }

    private fun load(): Stats = runCatching {
        json.decodeFromString(Stats.serializer(), file.readText()).let {
            if (it.hourly.size == 24) it else it.copy(hourly = List(24) { 0L })
        }
    }.getOrDefault(Stats())

    /** Keeps the per-tag and per-creator maps from growing without bound. */
    private fun Map<String, Long>.capped(): Map<String, Long> =
        if (size <= MAX_KEYS) this else entries.sortedByDescending { it.value }.take(MAX_KEYS * 3 / 4).associate { it.toPair() }

    companion object {
        private const val SAVE_DELAY_MS = 5_000L
        private const val MAX_KEYS = 400
    }
}

/** 5_430_000 -> "1h 30m", 95_000 -> "1m 35s". */
fun formatWatchTime(ms: Long): String {
    val s = ms / 1000
    val h = s / 3600
    val m = (s % 3600) / 60
    return when {
        h >= 24 -> "${h / 24}d ${h % 24}h"
        h > 0 -> "${h}h ${m}m"
        m > 0 -> "${m}m ${s % 60}s"
        else -> "${s}s"
    }
}
