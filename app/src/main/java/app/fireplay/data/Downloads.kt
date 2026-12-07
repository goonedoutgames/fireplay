package app.fireplay.data

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.os.Environment
import androidx.core.net.toUri
import app.fireplay.api.Gif
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.File

@Serializable
data class DownloadRecord(
    val gifId: String,
    val downloadId: Long,
    val fileName: String,
    val userName: String? = null,
    val description: String? = null,
    val posterUrl: String? = null,
    val sourceUrl: String,
    val createdAt: Long,
)

enum class DownloadStatus { PENDING, RUNNING, DONE, FAILED, MISSING }

data class DownloadItem(
    val record: DownloadRecord,
    val status: DownloadStatus,
    val progress: Float,
    val localUri: Uri?,
)

/**
 * Saves progressive MP4s (RedGIFs still serves an MP4 next to every HLS stream)
 * into Downloads/FirePlay through the system DownloadManager, so downloads keep
 * going in the background and show up in the user's file manager and gallery.
 */
class DownloadRepository(
    private val context: Context,
    private val json: Json,
    private val userAgent: String,
) {
    private val dm = context.getSystemService(DownloadManager::class.java)
    private val store = File(context.filesDir, "downloads.json")
    private val serializer = ListSerializer(DownloadRecord.serializer())

    private val _records = MutableStateFlow(load())
    val records: StateFlow<List<DownloadRecord>> = _records.asStateFlow()

    fun isDownloaded(gifId: String) = _records.value.any { it.gifId == gifId }

    /** Enqueues the MP4. Returns false when the gif has no downloadable file. */
    fun enqueue(gif: Gif, hd: Boolean): Boolean {
        val url = gif.downloadUrl(hd) ?: return false
        val ext = url.substringBefore('?').substringAfterLast('.', "mp4").take(4)
        val fileName = buildString {
            gif.userName?.let { append(it.sanitize()).append('_') }
            append(gif.id)
            append('.').append(ext)
        }
        val request = DownloadManager.Request(url.toUri())
            .addRequestHeader("User-Agent", userAgent)
            .setTitle(gif.description?.takeIf { it.isNotBlank() }?.take(60) ?: gif.id)
            .setDescription("FirePlay")
            .setMimeType(if (ext == "jpg") "image/jpeg" else "video/mp4")
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, "$FOLDER/$fileName")
        val id = dm.enqueue(request)
        val record = DownloadRecord(
            gifId = gif.id,
            downloadId = id,
            fileName = fileName,
            userName = gif.userName,
            description = gif.description,
            posterUrl = gif.urls.thumbnail ?: gif.urls.poster,
            sourceUrl = url,
            createdAt = System.currentTimeMillis(),
        )
        update(listOf(record) + _records.value.filterNot { it.gifId == gif.id })
        return true
    }

    /** Current status of every record, newest first. */
    suspend fun snapshot(): List<DownloadItem> = withContext(Dispatchers.IO) {
        val records = _records.value
        if (records.isEmpty()) return@withContext emptyList()
        val byId = mutableMapOf<Long, Triple<Int, Float, Uri?>>()
        val query = DownloadManager.Query().setFilterById(*records.map { it.downloadId }.toLongArray())
        dm.query(query)?.use { c ->
            val idCol = c.getColumnIndexOrThrow(DownloadManager.COLUMN_ID)
            val statusCol = c.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS)
            val soFarCol = c.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR)
            val totalCol = c.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES)
            while (c.moveToNext()) {
                val id = c.getLong(idCol)
                val total = c.getLong(totalCol)
                val progress = if (total > 0) c.getLong(soFarCol).toFloat() / total else 0f
                val status = c.getInt(statusCol)
                val uri = if (status == DownloadManager.STATUS_SUCCESSFUL) dm.getUriForDownloadedFile(id) else null
                byId[id] = Triple(status, progress, uri)
            }
        }
        records.map { r ->
            val info = byId[r.downloadId]
            val status = when (info?.first) {
                null -> DownloadStatus.MISSING
                DownloadManager.STATUS_SUCCESSFUL -> DownloadStatus.DONE
                DownloadManager.STATUS_FAILED -> DownloadStatus.FAILED
                DownloadManager.STATUS_RUNNING -> DownloadStatus.RUNNING
                else -> DownloadStatus.PENDING
            }
            DownloadItem(r, status, info?.second ?: 0f, info?.third)
        }
    }

    /** Removes the record and deletes the file. */
    fun delete(record: DownloadRecord) {
        runCatching { dm.remove(record.downloadId) }
        update(_records.value.filterNot { it.downloadId == record.downloadId })
    }

    /** Drops the record but leaves the file in Downloads. */
    fun forget(record: DownloadRecord) {
        update(_records.value.filterNot { it.downloadId == record.downloadId })
    }

    private fun update(list: List<DownloadRecord>) {
        _records.value = list
        runCatching { store.writeText(json.encodeToString(serializer, list)) }
    }

    private fun load(): List<DownloadRecord> =
        runCatching { json.decodeFromString(serializer, store.readText()) }.getOrDefault(emptyList())

    private fun String.sanitize() = replace(Regex("[^A-Za-z0-9._-]"), "_").take(40)

    companion object {
        const val FOLDER = "FirePlay"
    }
}
