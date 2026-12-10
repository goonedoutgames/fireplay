package app.fireplay.ui.screens

import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tag
import androidx.compose.material3.AssistChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.background
import app.fireplay.api.Niche
import app.fireplay.api.Suggestion
import app.fireplay.api.TrendingTag
import app.fireplay.link.LinkParser
import app.fireplay.ui.Navigator
import app.fireplay.ui.Routes
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.runtime.collectAsState
import app.fireplay.ui.components.GlassScreen
import app.fireplay.ui.components.glass
import app.fireplay.ui.components.compactCount
import app.fireplay.ui.components.rememberContainer
import coil3.compose.AsyncImage
import kotlinx.coroutines.delay

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DiscoverScreen(nav: Navigator) {
    val c = rememberContainer()
    var query by rememberSaveable { mutableStateOf("") }
    var suggestions by remember { mutableStateOf<List<Suggestion>>(emptyList()) }
    var tags by remember { mutableStateOf<List<TrendingTag>>(c.pages.trendingTags) }
    var niches by remember { mutableStateOf<List<Niche>>(c.pages.trendingNiches) }
    var nicheResults by remember { mutableStateOf<List<Niche>>(emptyList()) }

    LaunchedEffect(Unit) {
        if (tags.isEmpty()) tags = runCatching { c.api.trendingTags() }.getOrDefault(emptyList()).also { c.pages.trendingTags = it }
        if (niches.isEmpty()) niches = runCatching { c.api.trendingNiches() }.getOrDefault(emptyList()).also { c.pages.trendingNiches = it }
    }
    LaunchedEffect(query) {
        val q = query.trim()
        if (q.length < 2) {
            suggestions = emptyList(); nicheResults = emptyList(); return@LaunchedEffect
        }
        delay(250) // debounce
        suggestions = runCatching { c.api.suggest(q) }.getOrDefault(emptyList())
        nicheResults = runCatching { c.api.searchNiches(q, count = 6).niches }.getOrDefault(emptyList())
    }

    fun submit(text: String = query) {
        val t = text.trim()
        if (t.isEmpty()) return
        // Pasting a RedGIFs link into search opens it directly.
        LinkParser.fromText(t)?.let { nav.open(Routes.forLink(it)); return }
        c.stats.searched()
        nav.search(t)
    }

    val blocks by c.blocks.state.collectAsState()
    GlassScreen(title = {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth().padding(end = 16.dp).glass(),
            placeholder = { Text("Search or paste a link", maxLines = 1) },
            leadingIcon = { Icon(Icons.Filled.Search, null) },
            trailingIcon = {
                if (query.isNotEmpty()) IconButton(onClick = { query = "" }) { Icon(Icons.Filled.Clear, "Clear") }
            },
            singleLine = true,
            shape = RoundedCornerShape(28.dp),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { submit() }),
            textStyle = MaterialTheme.typography.bodyLarge,
            colors = OutlinedTextFieldDefaults.colors(
                unfocusedBorderColor = Color.Transparent,
                focusedBorderColor = Color.Transparent,
            ),
        )
    }) { padding ->

        if (query.trim().length >= 2) {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = padding) {
                item {
                    ListItem(
                        headlineContent = { Text("Search \"${query.trim()}\"") },
                        leadingContent = { Icon(Icons.Filled.Search, null) },
                        modifier = Modifier.clickable { submit() },
                    )
                }
                items(suggestions.filterNot { blocks.hasTag(it.text) || blocks.hasCreator(it.text) }) { s ->
                    val isCreator = s.type == "creator" || s.type == "user"
                    val isNiche = s.type == "niche"
                    ListItem(
                        headlineContent = { Text(s.text) },
                        supportingContent = { if (s.gifs > 0) Text("${compactCount(s.gifs)} posts") },
                        leadingContent = {
                            Icon(
                                when {
                                    isCreator -> Icons.Filled.Person
                                    isNiche -> Icons.Filled.Groups
                                    else -> Icons.Filled.Tag
                                },
                                null,
                            )
                        },
                        modifier = Modifier.clickable {
                            when {
                                isCreator -> nav.creator(s.id ?: s.text)
                                isNiche -> nav.niche(s.id ?: s.text.lowercase().replace(' ', '-'))
                                else -> nav.tag(s.text)
                            }
                        },
                    )
                }
                if (nicheResults.isNotEmpty()) {
                    item { HorizontalDivider(); SectionTitle("Niches") }
                    items(nicheResults) { n ->
                        ListItem(
                            headlineContent = { Text(n.name) },
                            supportingContent = { Text("${compactCount(n.gifs)} posts · ${compactCount(n.subscribers)} members") },
                            leadingContent = {
                                AsyncImage(n.thumbnail, null, contentScale = ContentScale.Crop,
                                    modifier = Modifier.width(48.dp).aspectRatio(1f).clip(RoundedCornerShape(8.dp)))
                            },
                            modifier = Modifier.clickable { nav.niche(n.id) },
                        )
                    }
                }
            }
        } else {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = padding) {
                if (niches.isNotEmpty()) {
                    item { SectionTitle("Trending niches") }
                    item {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            items(niches, key = { it.id }) { n -> NicheCard(n) { nav.niche(n.id) } }
                        }
                    }
                }
                if (tags.isNotEmpty()) {
                    item { SectionTitle("Trending tags") }
                    item {
                        FlowRow(
                            Modifier.padding(horizontal = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            tags.filterNot { blocks.hasTag(it.name) }.forEach { t ->
                                AssistChip(onClick = { nav.tag(t.name) }, label = { Text(t.name) })
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(start = 16.dp, top = 16.dp, bottom = 8.dp),
    )
}

@Composable
private fun NicheCard(n: Niche, onClick: () -> Unit) {
    Box(
        Modifier.width(150.dp).aspectRatio(0.75f).clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick),
    ) {
        AsyncImage(n.thumbnail ?: n.cover, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(0.5f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.85f)),
            ),
        )
        Column(Modifier.align(Alignment.BottomStart).padding(8.dp)) {
            Text(n.name, color = Color.White, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(2.dp))
            Row { Text("${compactCount(n.subscribers)} members", color = Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.labelSmall) }
        }
    }
}
