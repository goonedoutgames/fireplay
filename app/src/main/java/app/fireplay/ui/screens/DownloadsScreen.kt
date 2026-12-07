package app.fireplay.ui.screens

import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.fireplay.data.DownloadItem
import app.fireplay.data.DownloadRepository
import app.fireplay.data.DownloadStatus
import app.fireplay.feed.FeedKey
import app.fireplay.ui.Navigator
import app.fireplay.ui.components.rememberContainer
import coil3.compose.AsyncImage
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DownloadsScreen(nav: Navigator) {
    val c = rememberContainer()
    val context = LocalContext.current
    val records by c.downloads.records.collectAsState()
    var items by remember { mutableStateOf<List<DownloadItem>>(emptyList()) }

    // DownloadManager has no change callbacks we can observe cheaply; poll while visible.
    LaunchedEffect(records) {
        while (true) {
            items = c.downloads.snapshot()
            val active = items.any { it.status == DownloadStatus.PENDING || it.status == DownloadStatus.RUNNING }
            delay(if (active) 700 else 5_000)
        }
    }

    Column(Modifier.fillMaxSize()) {
        TopAppBar(title = { Text("Downloads") })
        if (items.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                Text(
                    "Saved videos appear here and in Downloads/${DownloadRepository.FOLDER}.\nTap Save in the player to download.",
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            return@Column
        }
        LazyColumn(Modifier.fillMaxSize()) {
            items(items, key = { it.record.downloadId }) { item ->
                var menu by remember { mutableStateOf(false) }
                val r = item.record
                ListItem(
                    modifier = Modifier.clickable {
                        when {
                            item.localUri != null -> nav.local(item.localUri)
                            else -> nav.viewer(FeedKey.Single(r.gifId), 0)
                        }
                    },
                    leadingContent = {
                        AsyncImage(
                            r.posterUrl, null, contentScale = ContentScale.Crop,
                            modifier = Modifier.size(56.dp).clip(RoundedCornerShape(8.dp)),
                        )
                    },
                    headlineContent = {
                        Text(r.description?.takeIf { it.isNotBlank() } ?: r.gifId, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    },
                    supportingContent = {
                        Column {
                            Text(
                                listOfNotNull(r.userName?.let { "@$it" }, statusLabel(item.status)).joinToString(" · "),
                                maxLines = 1,
                            )
                            if (item.status == DownloadStatus.RUNNING || item.status == DownloadStatus.PENDING) {
                                LinearProgressIndicator(
                                    progress = { item.progress },
                                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                                )
                            }
                        }
                    },
                    trailingContent = {
                        Box {
                            IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, "More") }
                            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                if (item.localUri != null) {
                                    DropdownMenuItem(
                                        text = { Text("Share file") },
                                        leadingIcon = { Icon(Icons.Filled.Share, null) },
                                        onClick = {
                                            menu = false
                                            val send = Intent(Intent.ACTION_SEND)
                                                .setType("video/mp4")
                                                .putExtra(Intent.EXTRA_STREAM, item.localUri)
                                                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                            context.startActivity(Intent.createChooser(send, "Share"))
                                        },
                                    )
                                }
                                DropdownMenuItem(
                                    text = { Text("Delete file") },
                                    leadingIcon = { Icon(Icons.Filled.Delete, null) },
                                    onClick = { menu = false; c.downloads.delete(r) },
                                )
                                DropdownMenuItem(
                                    text = { Text("Remove from list") },
                                    onClick = { menu = false; c.downloads.forget(r) },
                                )
                            }
                        }
                    },
                )
            }
        }
    }
}

private fun statusLabel(s: DownloadStatus) = when (s) {
    DownloadStatus.PENDING -> "Queued"
    DownloadStatus.RUNNING -> "Downloading"
    DownloadStatus.DONE -> "Saved"
    DownloadStatus.FAILED -> "Failed"
    DownloadStatus.MISSING -> "File removed"
}
