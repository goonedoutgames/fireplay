package app.fireplay.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore("settings")

data class AppSettings(
    /** Stream the HD rendition (more data) instead of SD. */
    val hdPlayback: Boolean = true,
    /** Download the HD MP4 instead of the mobile one. */
    val hdDownloads: Boolean = true,
    /** Start videos muted. */
    val startMuted: Boolean = false,
    /** Hide sponsored/boosted items in feeds. */
    val hideSponsored: Boolean = true,
    /** Blur thumbnails until tapped, for use in public. */
    val blurThumbnails: Boolean = false,
)

class SettingsRepository(private val context: Context) {
    private object Keys {
        val HD_PLAYBACK = booleanPreferencesKey("hd_playback")
        val HD_DOWNLOADS = booleanPreferencesKey("hd_downloads")
        val START_MUTED = booleanPreferencesKey("start_muted")
        val HIDE_SPONSORED = booleanPreferencesKey("hide_sponsored")
        val BLUR = booleanPreferencesKey("blur_thumbnails")
    }

    val settings: Flow<AppSettings> = context.dataStore.data.map { p ->
        val d = AppSettings()
        AppSettings(
            hdPlayback = p[Keys.HD_PLAYBACK] ?: d.hdPlayback,
            hdDownloads = p[Keys.HD_DOWNLOADS] ?: d.hdDownloads,
            startMuted = p[Keys.START_MUTED] ?: d.startMuted,
            hideSponsored = p[Keys.HIDE_SPONSORED] ?: d.hideSponsored,
            blurThumbnails = p[Keys.BLUR] ?: d.blurThumbnails,
        )
    }

    suspend fun setHdPlayback(v: Boolean) = context.dataStore.edit { it[Keys.HD_PLAYBACK] = v }
    suspend fun setHdDownloads(v: Boolean) = context.dataStore.edit { it[Keys.HD_DOWNLOADS] = v }
    suspend fun setStartMuted(v: Boolean) = context.dataStore.edit { it[Keys.START_MUTED] = v }
    suspend fun setHideSponsored(v: Boolean) = context.dataStore.edit { it[Keys.HIDE_SPONSORED] = v }
    suspend fun setBlurThumbnails(v: Boolean) = context.dataStore.edit { it[Keys.BLUR] = v }
}
