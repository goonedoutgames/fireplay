package app.fireplay.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.map
import kotlin.math.ceil

private val Context.dataStore by preferencesDataStore("settings")

/** What the viewer does when a clip finishes. */
enum class PlayMode(val label: String) {
    /** Repeat the current clip until the user swipes. */
    LOOP("Loop"),
    /** Move to the next clip on its own once [AdvanceRule] is met. */
    AUTO("Autoplay"),
}

/** When autoplay moves on. A clip always finishes its current play first. */
enum class AdvanceRule(val label: String, private val plays: Int, private val minSeconds: Int) {
    ONCE("1 play", 1, 0),
    TWICE("2 plays", 2, 0),
    THRICE("3 plays", 3, 0),
    MIN_15S("15 s+", 1, 15),
    MIN_30S("30 s+", 1, 30),
    MIN_60S("60 s+", 1, 60);

    /** Number of full plays of a clip lasting [durationSec] before moving on. */
    fun playsFor(durationSec: Double?): Int {
        val d = durationSec?.takeIf { it > 0 } ?: return plays
        return maxOf(plays, ceil(minSeconds / d).toInt())
    }

    /** How long a still image stays up in autoplay. */
    val imageSeconds: Int get() = maxOf(minSeconds, 6 * plays)
}

data class AppSettings(
    /** Play the HD MP4 (more data) instead of the mobile one. */
    val hdPlayback: Boolean = true,
    /** Download the HD MP4 instead of the mobile one. */
    val hdDownloads: Boolean = true,
    /** Show the quality picker every time Save is tapped. */
    val askDownloadQuality: Boolean = true,
    /** Start videos muted. */
    val startMuted: Boolean = false,
    /** Hide sponsored/boosted items in feeds. */
    val hideSponsored: Boolean = true,
    /** Blur thumbnails until tapped, for use in public. */
    val blurThumbnails: Boolean = false,
    val playMode: PlayMode = PlayMode.LOOP,
    val advanceRule: AdvanceRule = AdvanceRule.ONCE,
    /** Play the loaded feed in random order. */
    val shuffle: Boolean = false,
    val playbackSpeed: Float = 1f,
    /** Drop landscape and square clips from every feed. */
    val verticalOnly: Boolean = false,
)

class SettingsRepository(private val context: Context, scope: CoroutineScope) {
    private object Keys {
        val HD_PLAYBACK = booleanPreferencesKey("hd_playback")
        val HD_DOWNLOADS = booleanPreferencesKey("hd_downloads")
        val ASK_QUALITY = booleanPreferencesKey("ask_download_quality")
        val START_MUTED = booleanPreferencesKey("start_muted")
        val HIDE_SPONSORED = booleanPreferencesKey("hide_sponsored")
        val BLUR = booleanPreferencesKey("blur_thumbnails")
        val PLAY_MODE = stringPreferencesKey("play_mode")
        val ADVANCE_RULE = stringPreferencesKey("advance_rule")
        val SHUFFLE = booleanPreferencesKey("shuffle")
        val SPEED = floatPreferencesKey("playback_speed")
        val VERTICAL_ONLY = booleanPreferencesKey("vertical_only")
    }

    val settings: Flow<AppSettings> = context.dataStore.data.map { p ->
        val d = AppSettings()
        AppSettings(
            hdPlayback = p[Keys.HD_PLAYBACK] ?: d.hdPlayback,
            hdDownloads = p[Keys.HD_DOWNLOADS] ?: d.hdDownloads,
            askDownloadQuality = p[Keys.ASK_QUALITY] ?: d.askDownloadQuality,
            startMuted = p[Keys.START_MUTED] ?: d.startMuted,
            hideSponsored = p[Keys.HIDE_SPONSORED] ?: d.hideSponsored,
            blurThumbnails = p[Keys.BLUR] ?: d.blurThumbnails,
            playMode = p[Keys.PLAY_MODE]?.let { v -> PlayMode.entries.find { it.name == v } } ?: d.playMode,
            advanceRule = p[Keys.ADVANCE_RULE]?.let { v -> AdvanceRule.entries.find { it.name == v } } ?: d.advanceRule,
            shuffle = p[Keys.SHUFFLE] ?: d.shuffle,
            playbackSpeed = p[Keys.SPEED] ?: d.playbackSpeed,
            verticalOnly = p[Keys.VERTICAL_ONLY] ?: d.verticalOnly,
        )
    }

    /** The current settings without waiting, so screens never flash the defaults. */
    val state: StateFlow<AppSettings> = settings.stateIn(scope, SharingStarted.Eagerly, AppSettings())

    suspend fun setHdPlayback(v: Boolean) = context.dataStore.edit { it[Keys.HD_PLAYBACK] = v }
    suspend fun setHdDownloads(v: Boolean) = context.dataStore.edit { it[Keys.HD_DOWNLOADS] = v }
    suspend fun setAskDownloadQuality(v: Boolean) = context.dataStore.edit { it[Keys.ASK_QUALITY] = v }
    suspend fun setStartMuted(v: Boolean) = context.dataStore.edit { it[Keys.START_MUTED] = v }
    suspend fun setHideSponsored(v: Boolean) = context.dataStore.edit { it[Keys.HIDE_SPONSORED] = v }
    suspend fun setBlurThumbnails(v: Boolean) = context.dataStore.edit { it[Keys.BLUR] = v }
    suspend fun setPlayMode(v: PlayMode) = context.dataStore.edit { it[Keys.PLAY_MODE] = v.name }
    suspend fun setAdvanceRule(v: AdvanceRule) = context.dataStore.edit { it[Keys.ADVANCE_RULE] = v.name }
    suspend fun setShuffle(v: Boolean) = context.dataStore.edit { it[Keys.SHUFFLE] = v }
    suspend fun setPlaybackSpeed(v: Float) = context.dataStore.edit { it[Keys.SPEED] = v }
    suspend fun setVerticalOnly(v: Boolean) = context.dataStore.edit { it[Keys.VERTICAL_ONLY] = v }
}
