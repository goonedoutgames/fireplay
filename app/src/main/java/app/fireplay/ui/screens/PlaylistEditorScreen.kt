package app.fireplay.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tag
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.InputChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import app.fireplay.api.Suggestion
import app.fireplay.data.AdvanceRule
import app.fireplay.data.Playlist
import app.fireplay.data.PlaylistOrder
import app.fireplay.data.TagMatch
import app.fireplay.feed.FeedKey
import app.fireplay.ui.Navigator
import app.fireplay.ui.components.compactCount
import app.fireplay.ui.components.formatDuration
import androidx.compose.foundation.layout.navigationBarsPadding
import app.fireplay.ui.components.GlassButton
import app.fireplay.ui.components.GlassScreen
import app.fireplay.ui.components.rememberContainer
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

internal sealed interface Term {
    data class Tag(val name: String) : Term
    data class Creator(val name: String) : Term
    data class Niche(val id: String) : Term
}

/** Longest value on the duration slider; at the top end it means "no maximum". */
private const val DURATION_CAP = 120f

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PlaylistEditorScreen(id: String?, nav: Navigator) {
    val c = rememberContainer()
    val scope = rememberCoroutineScope()
    val existing = remember(id) { id?.let(c.playlists::get) }
    var p by remember(id) { mutableStateOf(existing ?: Playlist()) }

    fun save(): Playlist {
        val saved = c.playlists.save(p.copy(name = p.name.trim().ifBlank { suggestedName(p) }))
        c.feeds.invalidate(FeedKey.Playlist(saved.id))
        return saved
    }

    GlassScreen(
            title = { Text(if (existing == null) "New playlist" else "Edit playlist", fontWeight = FontWeight.Bold) },
            onBack = { nav.back() },
            backIcon = Icons.Filled.Close,
            actions = { GlassButton(onClick = { save(); nav.back() }, modifier = Modifier.padding(end = 8.dp)) { Text("Save") } },
    ) { padding ->
      Column(Modifier.fillMaxSize().imePadding()) {
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Spacer(Modifier.size(padding.calculateTopPadding() - 12.dp))
            OutlinedTextField(
                value = p.name,
                onValueChange = { p = p.copy(name = it) },
                label = { Text("Name") },
                placeholder = { Text(suggestedName(p)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            // ---- Include ----
            Section("Include", "Clips from any of these. Leave empty for everything.")
            TermField("Add a tag, @creator or niche") { t ->
                p = when (t) {
                    is Term.Tag -> p.copy(tags = (p.tags + t.name).distinctBy { it.lowercase() })
                    is Term.Creator -> p.copy(creators = (p.creators + t.name).distinctBy { it.lowercase() })
                    is Term.Niche -> p.copy(niches = (p.niches + t.id).distinct())
                }
            }
            if (p.tags.isNotEmpty() || p.creators.isNotEmpty() || p.niches.isNotEmpty()) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    p.tags.forEach { t -> TermChip("#$t", Icons.Filled.Tag) { p = p.copy(tags = p.tags - t) } }
                    p.creators.forEach { u -> TermChip("@$u", Icons.Filled.Person) { p = p.copy(creators = p.creators - u) } }
                    p.niches.forEach { n -> TermChip(n, Icons.Filled.Category) { p = p.copy(niches = p.niches - n) } }
                }
            }
            if (p.tags.size > 1) {
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    TagMatch.entries.forEachIndexed { i, m ->
                        SegmentedButton(
                            selected = p.tagMatch == m,
                            onClick = { p = p.copy(tagMatch = m) },
                            shape = SegmentedButtonDefaults.itemShape(i, TagMatch.entries.size),
                        ) { Text(m.label) }
                    }
                }
                Hint(
                    if (p.tagMatch == TagMatch.ALL) "Only clips tagged with every tag above. Stricter, so the playlist is shorter."
                    else "Clips with at least one of the tags, mixed together.",
                )
            }

            // ---- Exclude ----
            Section("Exclude", "Never show clips with these tags or from these creators.")
            TermField("Tag or @creator to keep out") { t ->
                p = when (t) {
                    is Term.Creator -> p.copy(excludeCreators = (p.excludeCreators + t.name).distinctBy { it.lowercase() })
                    is Term.Tag -> p.copy(excludeTags = (p.excludeTags + t.name).distinctBy { it.lowercase() })
                    is Term.Niche -> p.copy(excludeTags = (p.excludeTags + t.id).distinctBy { it.lowercase() })
                }
            }
            if (p.excludeTags.isNotEmpty() || p.excludeCreators.isNotEmpty()) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    p.excludeTags.forEach { t ->
                        TermChip("#$t", Icons.Filled.Tag, exclude = true) { p = p.copy(excludeTags = p.excludeTags - t) }
                    }
                    p.excludeCreators.forEach { u ->
                        TermChip("@$u", Icons.Filled.Person, exclude = true) { p = p.copy(excludeCreators = p.excludeCreators - u) }
                    }
                }
            }

            // ---- Order ----
            Section("Order", null)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PlaylistOrder.entries.forEach { o ->
                    FilterChip(selected = p.order == o, onClick = { p = p.copy(order = o) }, label = { Text(o.label) })
                }
            }

            // ---- Filters ----
            Section("Filters", null)
            val lo = p.minSeconds.toFloat().coerceIn(0f, DURATION_CAP)
            val hi = if (p.maxSeconds == 0) DURATION_CAP else p.maxSeconds.toFloat().coerceIn(0f, DURATION_CAP)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Length", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                Text(p.durationLabel() ?: "Any length", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
            }
            RangeSlider(
                value = lo..hi,
                onValueChange = { r ->
                    val min = (r.start / 5).roundToInt() * 5
                    val max = (r.endInclusive / 5).roundToInt() * 5
                    p = p.copy(minSeconds = min, maxSeconds = if (max >= DURATION_CAP.toInt()) 0 else max)
                },
                valueRange = 0f..DURATION_CAP,
            )
            ToggleLine("Videos only", "Skip still images", p.videosOnly) { p = p.copy(videosOnly = it) }
            ToggleLine("Vertical only", "Skip landscape and square clips", p.verticalOnly) { p = p.copy(verticalOnly = it) }
            ToggleLine("With sound only", "Skip silent clips", p.soundOnly) { p = p.copy(soundOnly = it) }
            ToggleLine("Verified creators only", null, p.verifiedOnly) { p = p.copy(verifiedOnly = it) }

            // ---- Playback ----
            Section("When it plays", null)
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                listOf(true, false).forEachIndexed { i, auto ->
                    SegmentedButton(
                        selected = p.autoplay == auto,
                        onClick = { p = p.copy(autoplay = auto) },
                        shape = SegmentedButtonDefaults.itemShape(i, 2),
                        icon = {
                            Icon(
                                if (auto) Icons.AutoMirrored.Filled.PlaylistPlay else Icons.Filled.RepeatOne,
                                null, Modifier.size(18.dp),
                            )
                        },
                    ) { Text(if (auto) "Autoplay" else "Loop each") }
                }
            }
            if (p.autoplay) {
                Hint("Next clip after:")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AdvanceRule.entries.forEach { r ->
                        FilterChip(selected = p.advanceRule == r, onClick = { p = p.copy(advanceRule = r) }, label = { Text(r.label) })
                    }
                }
            } else {
                Hint("Each clip repeats until you swipe to the next.")
            }
            Spacer(Modifier.size(8.dp))
        }

        HorizontalDivider()
        Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            GlassButton(onClick = { save(); nav.back() }, modifier = Modifier.weight(1f)) { Text("Save") }
            GlassButton(
                prominent = true,
                onClick = {
                    val saved = save()
                    nav.back()
                    scope.launch { playPlaylist(c, nav, saved) }
                },
                modifier = Modifier.weight(1f),
            ) {
                Icon(Icons.Filled.PlayArrow, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Save & play")
            }
        }
      }
    }
}

private fun suggestedName(p: Playlist): String {
    val parts = p.tags.take(2) + p.creators.take(1).map { "@$it" } + p.niches.take(1)
    return if (parts.isEmpty()) "${p.order.label} mix" else parts.joinToString(" + ")
}

@Composable
private fun Section(title: String, subtitle: String?) {
    Column(Modifier.padding(top = 8.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
        subtitle?.let { Hint(it) }
    }
}

@Composable
private fun Hint(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun ToggleLine(title: String, subtitle: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable { onChange(!checked) }.padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            subtitle?.let { Hint(it) }
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TermChip(label: String, icon: ImageVector, exclude: Boolean = false, onRemove: () -> Unit) {
    InputChip(
        selected = true,
        onClick = onRemove,
        label = { Text(label) },
        leadingIcon = { Icon(icon, null, Modifier.size(16.dp)) },
        trailingIcon = { Icon(Icons.Filled.Close, "Remove", Modifier.size(16.dp)) },
        colors = if (exclude) InputChipDefaults.inputChipColors(
            selectedContainerColor = MaterialTheme.colorScheme.error.copy(alpha = 0.18f),
            selectedLabelColor = MaterialTheme.colorScheme.onSurface,
        ) else InputChipDefaults.inputChipColors(),
    )
}

/** Text field with live suggestions from RedGIFs. Enter adds the text as a tag ("@name" adds a creator). */
@Composable
internal fun TermField(placeholder: String, onAdd: (Term) -> Unit) {
    val c = rememberContainer()
    var text by remember { mutableStateOf("") }
    var suggestions by remember { mutableStateOf<List<Suggestion>>(emptyList()) }
    LaunchedEffect(text) {
        val q = text.trim().removePrefix("@")
        if (q.length < 2) {
            suggestions = emptyList()
            return@LaunchedEffect
        }
        delay(250)
        suggestions = runCatching { c.api.suggest(q) }.getOrDefault(emptyList()).take(6)
    }
    fun addRaw() {
        val t = text.trim()
        if (t.isEmpty()) return
        onAdd(if (t.startsWith("@")) Term.Creator(t.removePrefix("@")) else Term.Tag(t.removePrefix("#")))
        text = ""
    }

    Column {
        OutlinedTextField(
            value = text,
            onValueChange = { text = it },
            placeholder = { Text(placeholder) },
            leadingIcon = { Icon(Icons.Filled.Search, null) },
            trailingIcon = {
                if (text.isNotBlank()) IconButton(onClick = ::addRaw) { Icon(Icons.Filled.Add, "Add") }
            },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { addRaw() }),
            modifier = Modifier.fillMaxWidth(),
        )
        if (suggestions.isNotEmpty() && text.isNotBlank()) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            ) {
                Column {
                    suggestions.forEach { s ->
                        val creator = s.type == "creator" || s.type == "user"
                        val niche = s.type == "niche"
                        Row(
                            Modifier.fillMaxWidth().clickable {
                                onAdd(
                                    when {
                                        creator -> Term.Creator(s.text)
                                        niche -> Term.Niche(s.id ?: s.text)
                                        else -> Term.Tag(s.text)
                                    },
                                )
                                text = ""
                            }.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                when {
                                    creator -> Icons.Filled.Person
                                    niche -> Icons.Filled.Category
                                    else -> Icons.Filled.Tag
                                },
                                null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(if (creator) "@${s.text}" else s.text, modifier = Modifier.weight(1f))
                            if (s.gifs > 0) {
                                Text(
                                    "${compactCount(s.gifs)} clips",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Text(
                                when {
                                    creator -> "  creator"
                                    niche -> "  niche"
                                    else -> "  tag"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.Gray,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Suppress("unused")
private fun formatSeconds(s: Int) = formatDuration(s.toDouble())
