package app.fireplay.data

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.os.Environment
import androidx.core.net.toUri
import app.fireplay.api.Gif
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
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
    val hd: Boolean = true,
    val width: Int = 0,
    val height: Int = 0,
)

enum class DownloadStatus { PENDING, RUNNING, DONE, FAILED, MISSING }

data class DownloadItem(
    val record: DownloadRecord,
    val status: DownloadStatus,
    val progress: Float,
    val localUri: Uri?,
    val bytesSoFar: Long = 0,
    val totalBytes: Long = 0,
) {
    val active: Boolean get() = status == DownloadStatus.PENDING || status == DownloadStatus.RUNNING
}

/** One quality the user can save, with its size when the server reports it. */
data class DownloadOption(val hd: Boolean, val url: String, val bytes: Long?)

/**
 * Saves progressive MP4s (RedGIFs still serves an MP4 next to every HLS stream)
 * into Downloads/FirePlay through the system DownloadManager, so downloads keep
 * going in the background and show up in the user's file manager and gallery.
 *
 * [items] is the live status of every download. It is polled from
 * DownloadManager while anything is in flight and refreshed on demand otherwise.
 */
class DownloadRepository(
    private val context: Context,
    private val json: Json,
    private val userAgent: String,
    private val http: OkHttpClient,
) {
    private val dm = context.getSystemService(DownloadManager::class.java)
    private val store = File(context.filesDir, "downloads.json")
    private val serializer = ListSerializer(DownloadRecord.serializer())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _records = MutableStateFlow(load())
    val records: StateFlow<List<DownloadRecord>> = _records.asStateFlow()

    private val _items = MutableStateFlow<List<DownloadItem>>(emptyList())
    val items: StateFlow<List<DownloadItem>> = _items.asStateFlow()

    private val _finished = MutableSharedFlow<DownloadItem>(extraBufferCapacity = 8)
    /** Emits each download once, when it completes or fails. */
    val finished: SharedFlow<DownloadItem> = _finished.asSharedFlow()

    private var poller: Job? = null

    init {
        refresh()
    }

    /** Re-reads every status now, and keeps polling while anything is in flight. */
    fun refresh() {
        if (poller?.isActive == true) return
        poller = scope.launch {
            while (isActive) {
                val before = _items.value.associateBy { it.record.downloadId }
                val now = snapshot()
                _items.value = now
                now.forEach { item ->
                    val was = before[item.record.downloadId]
                    if (was != null && was.active && !item.active) _finished.tryEmit(item)
                }
                if (now.none { it.active }) break
                delay(POLL_MS)
            }
        }
    }

    fun item(gifId: String): DownloadItem? = _items.value.firstOrNull { it.record.gifId == gifId }

    /** The qualities on offer for [gif], with file sizes from a HEAD request. */
    suspend fun options(gif: Gif): List<DownloadOption> = withContext(Dispatchers.IO) {
        listOfNotNull(
            gif.urls.hd?.let { DownloadOption(true, it, null) },
            gif.urls.sd?.takeIf { it != gif.urls.hd }?.let { DownloadOption(false, it, null) },
        ).map { it.copy(bytes = contentLength(it.url)) }
    }

    private fun contentLength(url: String): Long? = runCatching {
        http.newCall(Request.Builder().url(url).head().build()).execute().use { r ->
            r.header("Content-Length")?.toLongOrNull()
        }
    }.getOrNull()

    /** Enqueues the MP4. Returns false when the gif has no downloadable file. */
    fun enqueue(gif: Gif, hd: Boolean): Boolean {
        val url = gif.downloadUrl(hd) ?: return false
        val record = start(
            url = url,
            gifId = gif.id,
            userName = gif.userName,
            description = gif.description,
            posterUrl = gif.urls.thumbnail ?: gif.urls.poster,
            hd = hd && gif.urls.hd != null,
            width = gif.width,
            height = gif.height,
        )
        update(listOf(record) + _records.value.filterNot { it.gifId == gif.id })
        refresh()
        return true
    }

    /** Starts a failed or removed download again from its saved URL. */
    fun retry(record: DownloadRecord) {
        runCatching { dm.remove(record.downloadId) }
        val again = start(
            record.sourceUrl, record.gifId, record.userName, record.description,
            record.posterUrl, record.hd, record.width, record.height,
        )
        update(_records.value.map { if (it.downloadId == record.downloadId) again else it })
        refresh()
    }

    private fun start(
        url: String,
        gifId: String,
        userName: String?,
        description: String?,
        posterUrl: String?,
        hd: Boolean,
        width: Int,
        height: Int,
    ): DownloadRecord {
        val ext = url.substringBefore('?').substringAfterLast('.', "mp4").take(4)
        val fileName = buildString {
            userName?.let { append(it.sanitize()).append('_') }
            append(gifId)
            if (!hd) append("_sd")
            append('.').append(ext)
        }
        val request = DownloadManager.Request(url.toUri())
            .addRequestHeader("User-Agent", userAgent)
            .setTitle(description?.takeIf { it.isNotBlank() }?.take(60) ?: userName?.let { "@$it · $gifId" } ?: gifId)
            .setDescription("FirePlay · Downloads/$FOLDER")
            .setMimeType(if (ext == "jpg") "image/jpeg" else "video/mp4")
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, "$FOLDER/$fileName")
        val id = dm.enqueue(request)
        return DownloadRecord(
            gifId = gifId,
            downloadId = id,
            fileName = fileName,
            userName = userName,
            description = description,
            posterUrl = posterUrl,
            sourceUrl = url,
            createdAt = System.currentTimeMillis(),
            hd = hd,
            width = width,
            height = height,
        )
    }

    /** Current status of every record, newest first. */
    private suspend fun snapshot(): List<DownloadItem> = withContext(Dispatchers.IO) {
        val records = _records.value
        if (records.isEmpty()) return@withContext emptyList()
        data class Row(val status: Int, val soFar: Long, val total: Long, val uri: Uri?)
        val byId = mutableMapOf<Long, Row>()
        val query = DownloadManager.Query().setFilterById(*records.map { it.downloadId }.toLongArray())
        runCatching {
            dm.query(query)?.use { c ->
                val idCol = c.getColumnIndexOrThrow(DownloadManager.COLUMN_ID)
                val statusCol = c.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS)
                val soFarCol = c.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR)
                val totalCol = c.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES)
                while (c.moveToNext()) {
                    val id = c.getLong(idCol)
                    val status = c.getInt(statusCol)
                    val uri = if (status == DownloadManager.STATUS_SUCCESSFUL) dm.getUriForDownloadedFile(id) else null
                    byId[id] = Row(status, c.getLong(soFarCol), c.getLong(totalCol), uri)
                }
            }
        }
        records.map { r ->
            val row = byId[r.downloadId]
            val status = when (row?.status) {
                null -> DownloadStatus.MISSING
                DownloadManager.STATUS_SUCCESSFUL -> DownloadStatus.DONE
                DownloadManager.STATUS_FAILED -> DownloadStatus.FAILED
                DownloadManager.STATUS_RUNNING -> DownloadStatus.RUNNING
                else -> DownloadStatus.PENDING
            }
            val total = row?.total?.coerceAtLeast(0) ?: 0
            val soFar = row?.soFar?.coerceAtLeast(0) ?: 0
            DownloadItem(
                record = r,
                status = status,
                progress = if (total > 0) soFar.toFloat() / total else 0f,
                localUri = row?.uri,
                bytesSoFar = soFar,
                totalBytes = total,
            )
        }
    }

    /** Removes the record and deletes the file. */
    fun delete(record: DownloadRecord) {
        runCatching { dm.remove(record.downloadId) }
        update(_records.value.filterNot { it.downloadId == record.downloadId })
        refresh()
    }

    /** Drops the record but leaves the file in Downloads. */
    fun forget(record: DownloadRecord) {
        update(_records.value.filterNot { it.downloadId == record.downloadId })
        refresh()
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
        private const val POLL_MS = 500L
    }
}

/** 18_403_944 -> "17.6 MB". */
fun formatBytes(bytes: Long): String = when {
    bytes >= 1L shl 30 -> "%.1f GB".format(bytes / (1L shl 30).toDouble())
    bytes >= 1L shl 20 -> "%.1f MB".format(bytes / (1L shl 20).toDouble())
    bytes >= 1L shl 10 -> "%d KB".format(bytes / (1L shl 10))
    else -> "$bytes B"
}
