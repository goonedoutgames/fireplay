package app.fireplay.ui.screens

import android.content.ActivityNotFoundException
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Whatshot
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import app.fireplay.data.DownloadItem
import app.fireplay.data.DownloadRecord
import app.fireplay.data.DownloadRepository
import app.fireplay.data.DownloadStatus
import app.fireplay.data.formatBytes
import app.fireplay.feed.FeedKey
import app.fireplay.ui.Navigator
import app.fireplay.ui.components.GlassButton
import app.fireplay.ui.components.GlassIconButton
import app.fireplay.ui.components.GlassScreen
import app.fireplay.ui.components.rememberContainer
import app.fireplay.ui.theme.Gold
import coil3.compose.AsyncImage
import java.text.DateFormat
import java.util.Date

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DownloadsScreen(nav: Navigator) {
    val c = rememberContainer()
    val items by c.downloads.items.collectAsState()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { c.downloads.refresh() }
    var confirmDelete by remember { mutableStateOf<DownloadRecord?>(null) }

    GlassScreen(title = { Text("Downloads", fontWeight = FontWeight.Bold) }) { padding ->
        if (items.isEmpty()) {
            EmptyDownloads(onBrowse = { nav.feed(FeedKey.Trending) })
            return@GlassScreen
        }
        val active = items.filter { it.active }
        val rest = items.filterNot { it.active }
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 12.dp, end = 12.dp,
                top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding(),
            ),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item(key = "summary") { Summary(items) }
            if (active.isNotEmpty()) {
                item(key = "h-active") { SectionTitle("Downloading · ${active.size}") }
                items(active, key = { it.record.downloadId }) { DownloadRow(it, nav, onDelete = { confirmDelete = it }) }
            }
            if (rest.isNotEmpty()) {
                item(key = "h-saved") { SectionTitle("Saved") }
                items(rest, key = { it.record.downloadId }) { DownloadRow(it, nav, onDelete = { confirmDelete = it }) }
            }
            item(key = "end") { Spacer(Modifier.height(12.dp)) }
        }
    }

    confirmDelete?.let { r ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            title = { Text("Delete this video?") },
            text = { Text("${r.fileName} will be deleted from Downloads/${DownloadRepository.FOLDER}. This can't be undone.") },
            confirmButton = {
                TextButton(onClick = { c.downloads.delete(r); confirmDelete = null }) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun Summary(items: List<DownloadItem>) {
    val done = items.filter { it.status == DownloadStatus.DONE }
    val bytes = done.sumOf { it.totalBytes }
    Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(44.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Filled.Folder, null, tint = MaterialTheme.colorScheme.onPrimaryContainer) }
            Spacer(Modifier.width(14.dp))
            Column {
                Text("Downloads/${DownloadRepository.FOLDER}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(
                    "${done.size} saved" + (if (bytes > 0) " · ${formatBytes(bytes)}" else "") + " · also in Gallery and Files",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 4.dp, top = 8.dp),
    )
}

@Composable
private fun DownloadRow(item: DownloadItem, nav: Navigator, onDelete: (DownloadRecord) -> Unit) {
    val c = rememberContainer()
    val context = LocalContext.current
    val r = item.record
    var menu by remember { mutableStateOf(false) }
    val open = {
        when {
            item.localUri != null -> nav.local(item.localUri)
            else -> nav.viewer(FeedKey.Single(r.gifId), 0)
        }
    }

    Surface(
        onClick = open,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(width = 64.dp, height = 84.dp).clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh)) {
                AsyncImage(r.posterUrl, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                if (item.status == DownloadStatus.DONE) {
                    Icon(
                        Icons.Filled.PlayArrow, null, tint = Color.White,
                        modifier = Modifier.align(Alignment.Center).size(30.dp).background(Color.Black.copy(alpha = 0.4f), CircleShape).padding(3.dp),
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    r.description?.takeIf { it.isNotBlank() } ?: r.userName?.let { "@$it" } ?: r.gifId,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    listOfNotNull(
                        r.userName?.takeIf { r.description?.isNotBlank() == true }?.let { "@$it" },
                        if (r.hd) "HD" else "SD",
                        item.totalBytes.takeIf { it > 0 }?.let(::formatBytes),
                        DateFormat.getDateInstance(DateFormat.SHORT).format(Date(r.createdAt)),
                    ).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
                when (item.status) {
                    DownloadStatus.PENDING, DownloadStatus.RUNNING -> {
                        if (item.progress > 0f) {
                            LinearProgressIndicator(
                                progress = { item.progress },
                                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                                color = Gold,
                                drawStopIndicator = {},
                            )
                        } else {
                            LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 4.dp), color = Gold)
                        }
                        Text(
                            if (item.totalBytes > 0) "${(item.progress * 100).toInt()}% · ${formatBytes(item.bytesSoFar)} of ${formatBytes(item.totalBytes)}"
                            else "Waiting to start…",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    DownloadStatus.DONE -> StatusPill("Saved", Gold)
                    DownloadStatus.FAILED -> Row(verticalAlignment = Alignment.CenterVertically) {
                        StatusPill("Failed", MaterialTheme.colorScheme.error)
                        Spacer(Modifier.width(8.dp))
                        GlassButton(onClick = { c.downloads.retry(r) }, contentPadding = PaddingValues(horizontal = 12.dp)) {
                            Icon(Icons.Filled.Refresh, null, Modifier.size(16.dp)); Spacer(Modifier.width(4.dp)); Text("Retry")
                        }
                    }
                    DownloadStatus.MISSING -> Row(verticalAlignment = Alignment.CenterVertically) {
                        StatusPill("File deleted", MaterialTheme.colorScheme.outline)
                        Spacer(Modifier.width(8.dp))
                        GlassButton(onClick = { c.downloads.retry(r) }, contentPadding = PaddingValues(horizontal = 12.dp)) {
                            Icon(Icons.Filled.Download, null, Modifier.size(16.dp)); Spacer(Modifier.width(4.dp)); Text("Again")
                        }
                    }
                }
            }
            Box {
                GlassIconButton(size = 36.dp, onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, "More") }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    item.localUri?.let { uri ->
                        DropdownMenuItem(
                            text = { Text("Play") },
                            leadingIcon = { Icon(Icons.Filled.PlayArrow, null) },
                            onClick = { menu = false; nav.local(uri) },
                        )
                        DropdownMenuItem(
                            text = { Text("Open with…") },
                            leadingIcon = { Icon(Icons.AutoMirrored.Filled.OpenInNew, null) },
                            onClick = {
                                menu = false
                                val view = Intent(Intent.ACTION_VIEW).setDataAndType(uri, "video/mp4")
                                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                try {
                                    context.startActivity(Intent.createChooser(view, "Open with"))
                                } catch (_: ActivityNotFoundException) {
                                }
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Share file") },
                            leadingIcon = { Icon(Icons.Filled.Share, null) },
                            onClick = {
                                menu = false
                                val send = Intent(Intent.ACTION_SEND)
                                    .setType("video/mp4")
                                    .putExtra(Intent.EXTRA_STREAM, uri)
                                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                context.startActivity(Intent.createChooser(send, "Share"))
                            },
                        )
                    }
                    DropdownMenuItem(
                        text = { Text("View on RedGIFs") },
                        leadingIcon = { Icon(Icons.Filled.Whatshot, null) },
                        onClick = { menu = false; nav.viewer(FeedKey.Single(r.gifId), 0) },
                    )
                    DropdownMenuItem(
                        text = { Text("Delete file") },
                        leadingIcon = { Icon(Icons.Filled.Delete, null) },
                        onClick = { menu = false; onDelete(r) },
                    )
                    DropdownMenuItem(
                        text = { Text("Remove from list (keep file)") },
                        onClick = { menu = false; c.downloads.forget(r) },
                    )
                }
            }
        }
    }
}

@Composable
private fun StatusPill(text: String, color: Color) {
    Text(
        text,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.Bold,
        color = color,
        modifier = Modifier.clip(RoundedCornerShape(50)).background(color.copy(alpha = 0.15f)).padding(horizontal = 10.dp, vertical = 3.dp),
    )
}

@Composable
private fun EmptyDownloads(onBrowse: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            Modifier.size(88.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHigh),
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Filled.Download, null, Modifier.size(40.dp), tint = MaterialTheme.colorScheme.primary) }
        Spacer(Modifier.height(20.dp))
        Text("No downloads yet", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        Text(
            "Tap Save on any clip to keep the MP4. Files go to Downloads/${DownloadRepository.FOLDER}, so they also show up in Gallery and Files.",
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(20.dp))
        GlassButton(onClick = onBrowse, prominent = true) { Text("Browse Trending") }
    }
}
