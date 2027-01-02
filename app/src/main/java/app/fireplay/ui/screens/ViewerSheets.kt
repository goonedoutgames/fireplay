package app.fireplay.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Sd
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.fireplay.api.Creator
import app.fireplay.api.Gif
import app.fireplay.data.AdvanceRule
import app.fireplay.data.AppSettings
import app.fireplay.data.DownloadOption
import app.fireplay.data.DownloadRepository
import app.fireplay.data.PlayMode
import app.fireplay.data.formatBytes
import androidx.compose.material.icons.filled.Block
import app.fireplay.ui.components.GlassButton
import app.fireplay.ui.components.compactCount
import app.fireplay.ui.components.formatDuration
import coil3.compose.AsyncImage
import java.text.DateFormat
import java.util.Date

private val SPEEDS = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f)

/** Everything about a clip: creator, full description, stats, tags and niches. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun InfoSheet(
    gif: Gif,
    hasSound: Boolean,
    creator: Creator?,
    onDismiss: () -> Unit,
    onCreator: () -> Unit,
    onTag: (String) -> Unit,
    onNiche: (String) -> Unit,
    onShare: () -> Unit,
    onCopy: () -> Unit,
    onBlockCreator: () -> Unit,
    onBlockTag: (String) -> Unit,
) {
    var blockingTags by remember { mutableStateOf(false) }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainer) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Creator
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable(onClick = onCreator)) {
                Box(
                    Modifier.size(52.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHighest),
                    contentAlignment = Alignment.Center,
                ) {
                    val url = creator?.profileImageUrl
                    if (url != null) AsyncImage(url, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                    else Icon(Icons.Filled.Person, null)
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            gif.userName?.let { "@$it" } ?: "Unknown creator",
                            style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
                        )
                        if (gif.verified || creator?.verified == true) {
                            Spacer(Modifier.width(4.dp))
                            Icon(Icons.Filled.Verified, "Verified", tint = Color(0xFF4FC3F7), modifier = Modifier.size(18.dp))
                        }
                    }
                    creator?.let { cr ->
                        val line = listOfNotNull(
                            cr.followers.takeIf { it > 0 }?.let { "${compactCount(it)} followers" },
                            (cr.publishedGifs.takeIf { it > 0 } ?: cr.gifs.takeIf { it > 0 })?.let { "${compactCount(it)} posts" },
                        ).joinToString(" · ")
                        if (line.isNotEmpty()) {
                            Text(line, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                if (gif.userName != null) GlassButton(onClick = onCreator) { Text("Profile") }
            }

            gif.description?.takeIf { it.isNotBlank() }?.let {
                SelectionContainer { Text(it, style = MaterialTheme.typography.bodyLarge) }
            }

            // Stats
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                gif.views?.let { Stat(Icons.Filled.Visibility, "${compactCount(it)} views") }
                Stat(Icons.Filled.Favorite, "${compactCount(gif.likes)} likes")
                formatDuration(gif.duration)?.let { Stat(Icons.Filled.Timer, it) }
                if (gif.width > 0 && gif.height > 0) Stat(Icons.Filled.AspectRatio, "${gif.width}×${gif.height}")
                if (!gif.isImage) {
                    Stat(
                        if (hasSound) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
                        if (hasSound) "Sound" else "No sound",
                    )
                }
                if (gif.createDate > 0) {
                    Stat(Icons.Filled.CalendarMonth, DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(gif.createDate * 1000)))
                }
            }

            if (gif.tags.isNotEmpty()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) { SheetLabel(if (blockingTags) "Tap a tag to block it" else "Tags") }
                    GlassButton(onClick = { blockingTags = !blockingTags }) {
                        Text(if (blockingTags) "Cancel" else "Block a tag")
                    }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    gif.tags.forEach { tag ->
                        SuggestionChip(
                            onClick = { if (blockingTags) onBlockTag(tag) else onTag(tag) },
                            label = { Text(tag) },
                            icon = if (blockingTags) {
                                { Icon(Icons.Filled.Block, "Block", Modifier.size(16.dp), tint = MaterialTheme.colorScheme.error) }
                            } else null,
                        )
                    }
                }
            }
            if (gif.niches.isNotEmpty()) {
                SheetLabel("Niches")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    gif.niches.forEach { n -> SuggestionChip(onClick = { onNiche(n) }, label = { Text(n) }) }
                }
            }

            HorizontalDivider()
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                GlassButton(onClick = onShare, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Filled.Share, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text("Share link")
                }
                GlassButton(onClick = onCopy, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Filled.ContentCopy, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text("Copy link")
                }
            }
            gif.userName?.let { name ->
                GlassButton(onClick = onBlockCreator, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Filled.Block, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.error)
                    Spacer(Modifier.width(8.dp))
                    Text("Block @$name")
                }
            }
        }
    }
}

@Composable
private fun Stat(icon: ImageVector, text: String) {
    Row(
        Modifier.clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(6.dp))
        Text(text, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
private fun SheetLabel(text: String) {
    Text(text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
}

/** Loop vs autoplay, when autoplay moves on, shuffle, speed and quality. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PlaybackSheet(
    settings: AppSettings,
    onDismiss: () -> Unit,
    onMode: (PlayMode) -> Unit,
    onRule: (AdvanceRule) -> Unit,
    onShuffle: (Boolean) -> Unit,
    onSpeed: (Float) -> Unit,
    onHd: (Boolean) -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text("Playback", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)

            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                PlayMode.entries.forEachIndexed { i, m ->
                    SegmentedButton(
                        selected = settings.playMode == m,
                        onClick = { onMode(m) },
                        shape = SegmentedButtonDefaults.itemShape(i, PlayMode.entries.size),
                        icon = {
                            Icon(
                                if (m == PlayMode.LOOP) Icons.Filled.RepeatOne else Icons.AutoMirrored.Filled.PlaylistPlay,
                                null, Modifier.size(18.dp),
                            )
                        },
                    ) { Text(m.label) }
                }
            }
            Text(
                if (settings.playMode == PlayMode.LOOP) "Each clip repeats until you swipe."
                else "Keeps going on its own: each clip plays, then the next one slides in.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            SheetLabel("Move to the next clip after")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AdvanceRule.entries.forEach { r ->
                    FilterChip(
                        selected = settings.advanceRule == r,
                        onClick = { onRule(r); if (settings.playMode != PlayMode.AUTO) onMode(PlayMode.AUTO) },
                        label = { Text(r.label) },
                    )
                }
            }
            Text(
                "Plays: how many times a clip loops. Seconds: short clips loop until at least that long has played.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            HorizontalDivider()
            SwitchRow("Shuffle", "Play this feed in random order. New pages are shuffled in as they load.", settings.shuffle, onShuffle)
            SwitchRow("Stream in HD", "Sharper, but uses about 5× the data of SD.", settings.hdPlayback, onHd)

            SheetLabel("Speed")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SPEEDS.forEach { s ->
                    FilterChip(
                        selected = settings.playbackSpeed == s,
                        onClick = { onSpeed(s) },
                        label = { Text(if (s == 1f) "Normal" else "${s}×".replace(".0×", "×")) },
                    )
                }
            }

            Text(
                "Tips: tap to pause, double-tap to like, long-press to hide the controls, drag the bar at the bottom to seek.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun SwitchRow(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { onChange(!checked) }.padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

/** Pick HD or SD (with file sizes) before saving. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DownloadSheet(
    gif: Gif,
    preferHd: Boolean,
    loadOptions: suspend () -> List<DownloadOption>,
    onDismiss: () -> Unit,
    onPick: (hd: Boolean, remember: Boolean) -> Unit,
) {
    var options by remember(gif.id) { mutableStateOf<List<DownloadOption>?>(null) }
    var rememberChoice by remember { mutableStateOf(false) }
    LaunchedEffect(gif.id) { options = runCatching { loadOptions() }.getOrDefault(emptyList()) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 16.dp).navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Save video", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(
                listOfNotNull(gif.userName?.let { "@$it" }, formatDuration(gif.duration)).joinToString(" · "),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            val list = options
            if (list == null) {
                Box(Modifier.fillMaxWidth().height(120.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            } else if (list.isEmpty()) {
                Text("This post has no downloadable file.")
            } else {
                list.forEach { o ->
                    val preferred = o.hd == preferHd || list.size == 1
                    Surface(
                        onClick = { onPick(o.hd, rememberChoice) },
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = if (preferred) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else null,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                if (o.hd) Icons.Filled.HighQuality else Icons.Filled.Sd, null,
                                tint = if (preferred) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(32.dp),
                            )
                            Spacer(Modifier.width(14.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    if (o.hd) "HD" + (if (gif.width > 0) " · ${gif.width}×${gif.height}" else "") else "SD · mobile quality",
                                    style = MaterialTheme.typography.titleMedium,
                                )
                                Text(
                                    if (o.hd) "Original quality" else "Much smaller file",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Text(
                                o.bytes?.let(::formatBytes) ?: "MP4",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable { rememberChoice = !rememberChoice },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(checked = rememberChoice, onCheckedChange = { rememberChoice = it })
                    Text("Always use this quality (change it in Account)", style = MaterialTheme.typography.bodyMedium)
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Folder, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    "Saved as MP4 to Downloads/${DownloadRepository.FOLDER}. It also shows up in Gallery, Files and the Downloads tab.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
