package app.fireplay.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.fireplay.AppContainer
import app.fireplay.data.PlayMode
import app.fireplay.data.Playlist
import app.fireplay.feed.FeedKey
import app.fireplay.ui.Navigator
import app.fireplay.ui.components.GlassButton
import app.fireplay.ui.components.GlassIconButton
import app.fireplay.ui.components.GlassScreen
import app.fireplay.ui.components.LocalBottomInset
import app.fireplay.ui.components.rememberContainer
import app.fireplay.ui.theme.FlameGradient
import kotlinx.coroutines.launch

/** Applies [p]'s play mode, then opens it full screen from the top with fresh results. */
suspend fun playPlaylist(c: AppContainer, nav: Navigator, p: Playlist) {
    c.settings.setPlayMode(if (p.autoplay) PlayMode.AUTO else PlayMode.LOOP)
    c.settings.setAdvanceRule(p.advanceRule)
    // Random playlists shuffle themselves; viewer shuffle on top would only repeat the work.
    c.settings.setShuffle(false)
    c.feeds.invalidate(FeedKey.Playlist(p.id))
    c.stats.playlistPlayed()
    nav.viewer(FeedKey.Playlist(p.id), 0)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaylistsScreen(nav: Navigator) {
    val c = rememberContainer()
    val playlists by c.playlists.playlists.collectAsState()
    val scope = rememberCoroutineScope()
    var confirmDelete by remember { mutableStateOf<Playlist?>(null) }

    GlassScreen(
        title = { Text("Playlists", fontWeight = FontWeight.Bold) },
        overlay = {
            if (playlists.isNotEmpty()) {
                GlassButton(
                    onClick = { nav.playlistEditor(null) },
                    prominent = true,
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 15.dp),
                    modifier = Modifier.align(Alignment.BottomEnd).padding(end = 16.dp, bottom = LocalBottomInset.current + 8.dp),
                ) {
                    Icon(Icons.Filled.Add, null); Spacer(Modifier.width(8.dp)); Text("New playlist")
                }
            }
        },
    ) { padding ->
            if (playlists.isEmpty()) {
                EmptyPlaylists(onCreate = { nav.playlistEditor(null) })
                return@GlassScreen
            }
            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding() + 80.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(playlists, key = { it.id }) { p ->
                    PlaylistCard(
                        p = p,
                        onPlay = { scope.launch { playPlaylist(c, nav, p) } },
                        onBrowse = {
                            c.feeds.invalidate(FeedKey.Playlist(p.id))
                            nav.feed(FeedKey.Playlist(p.id))
                        },
                        onEdit = { nav.playlistEditor(p.id) },
                        onDuplicate = { c.playlists.duplicate(p.id) },
                        onDelete = { confirmDelete = p },
                    )
                }
            }
    }

    confirmDelete?.let { p ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            title = { Text("Delete \"${p.displayName}\"?") },
            text = { Text("The playlist's rules are removed. No videos are deleted.") },
            confirmButton = {
                TextButtonError("Delete") {
                    c.playlists.delete(p.id)
                    c.feeds.invalidate(FeedKey.Playlist(p.id))
                    confirmDelete = null
                }
            },
            dismissButton = { androidx.compose.material3.TextButton(onClick = { confirmDelete = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun TextButtonError(text: String, onClick: () -> Unit) {
    androidx.compose.material3.TextButton(onClick = onClick) { Text(text, color = MaterialTheme.colorScheme.error) }
}

@Composable
private fun PlaylistCard(
    p: Playlist,
    onPlay: () -> Unit,
    onBrowse: () -> Unit,
    onEdit: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    Surface(
        onClick = onBrowse,
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(FlameGradient),
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.AutoMirrored.Filled.PlaylistPlay, null, tint = Color.White) }
                Spacer(Modifier.width(12.dp))
                Text(
                    p.displayName,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Box {
                    GlassIconButton(size = 36.dp, onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, "More") }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(
                            text = { Text("Edit") }, leadingIcon = { Icon(Icons.Filled.Edit, null) },
                            onClick = { menu = false; onEdit() },
                        )
                        DropdownMenuItem(
                            text = { Text("Duplicate") }, leadingIcon = { Icon(Icons.Filled.ContentCopy, null) },
                            onClick = { menu = false; onDuplicate() },
                        )
                        DropdownMenuItem(
                            text = { Text("Delete") }, leadingIcon = { Icon(Icons.Filled.Delete, null) },
                            onClick = { menu = false; onDelete() },
                        )
                    }
                }
            }
            p.summaryLines().forEachIndexed { i, line ->
                Text(
                    line,
                    style = if (i == 0) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.bodySmall,
                    color = if (i == 0) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GlassButton(
                    onClick = onPlay,
                    prominent = true,
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Filled.PlayArrow, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Play")
                }
                GlassButton(onClick = onBrowse, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Filled.GridView, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Browse")
                }
                GlassButton(onClick = onEdit, contentPadding = PaddingValues(horizontal = 14.dp)) {
                    Icon(Icons.Filled.Edit, "Edit", Modifier.size(18.dp))
                }
            }
        }
    }
}

@Composable
private fun EmptyPlaylists(onCreate: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(Modifier.size(88.dp).clip(CircleShape).background(FlameGradient), contentAlignment = Alignment.Center) {
            Icon(Icons.AutoMirrored.Filled.PlaylistPlay, null, Modifier.size(44.dp), tint = Color.White)
        }
        Spacer(Modifier.height(20.dp))
        Text("Build your own feed", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        Text(
            "Pick tags, creators and niches to pull in, tags to keep out, an order (Top, Newest or Random) and length filters. " +
                "Then press Play and let it autoplay, loop or scroll.",
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(20.dp))
        GlassButton(onClick = onCreate, prominent = true) {
            Icon(Icons.Filled.Add, null); Spacer(Modifier.width(6.dp)); Text("Create a playlist")
        }
    }
}
