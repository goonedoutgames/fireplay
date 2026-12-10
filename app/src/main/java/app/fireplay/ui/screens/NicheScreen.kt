package app.fireplay.ui.screens

import android.widget.Toast
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.fireplay.api.Niche
import app.fireplay.api.NicheOrder
import app.fireplay.feed.FeedKey
import app.fireplay.ui.Navigator
import app.fireplay.ui.components.GifGrid
import app.fireplay.ui.components.GlassButton
import app.fireplay.ui.components.GlassIconButton
import app.fireplay.ui.components.GlassScreen
import app.fireplay.ui.components.OrderChips
import app.fireplay.ui.components.compactCount
import app.fireplay.ui.components.currentSettings
import app.fireplay.ui.components.rememberContainer
import coil3.compose.AsyncImage

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NicheScreen(id: String, nav: Navigator) {
    val c = rememberContainer()
    val settings = currentSettings()
    var niche by remember { mutableStateOf<Niche?>(c.pages.niches[id]) }
    var order by rememberSaveable { mutableStateOf(NicheOrder.HOT) }
    val key = FeedKey.Niche(id, order)

    val session by c.auth.session.collectAsState()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    /** Null until known (or when signed out). */
    var joined by remember { mutableStateOf<Boolean?>(c.pages.joined[id]) }

    LaunchedEffect(id) { runCatching { c.api.niche(id) }.getOrNull()?.let { niche = it; c.pages.niches[id] = it } }
    LaunchedEffect(id, session) {
        joined = if (session == null) null else
            runCatching { c.api.joinedNiches().any { it.id.equals(id, ignoreCase = true) } }.getOrNull()?.also { c.pages.joined[id] = it }
    }
    val toggleJoin: () -> Unit = toggle@{
        if (session == null) { nav.login(); return@toggle }
        val was = joined ?: return@toggle
        joined = !was
        c.pages.joined[id] = !was
        scope.launch {
            runCatching { if (was) c.api.leaveNiche(id) else c.api.joinNiche(id) }.onFailure {
                joined = was
                c.pages.joined[id] = was
                Toast.makeText(context, "Couldn't ${if (was) "leave" else "join"}: ${it.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    GlassScreen(
            title = { Text(niche?.name ?: id, maxLines = 1) },
            onBack = { nav.back() },
            actions = { GlassIconButton(onClick = { nav.viewer(key, 0) }) { Icon(Icons.Filled.PlayArrow, "Swipe through") } },
    ) { padding ->
        GifGrid(
            controller = c.feeds.get(key),
            onOpen = { nav.viewer(key, it) },
            blur = settings.blurThumbnails,
            contentPadding = padding,
            header = {
                Column(Modifier.fillMaxWidth().padding(4.dp)) {
                    niche?.cover?.let {
                        Box(Modifier.fillMaxWidth().aspectRatio(3f).clip(RoundedCornerShape(12.dp))) {
                            AsyncImage(it, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                        }
                        Spacer(Modifier.height(8.dp))
                    }
                    niche?.let { n ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "${compactCount(n.gifs)} posts · ${compactCount(n.subscribers)} members",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f),
                            )
                            when {
                                session == null -> GlassButton(onClick = toggleJoin) { Text("Join") }
                                joined == true -> GlassButton(onClick = toggleJoin) { Text("Joined") }
                                joined == false -> GlassButton(onClick = toggleJoin, prominent = true) { Text("Join") }
                            }
                        }
                        n.description?.takeIf { it.isNotBlank() }?.let {
                            Text(it, style = MaterialTheme.typography.bodyMedium, maxLines = 3, overflow = TextOverflow.Ellipsis)
                        }
                        Spacer(Modifier.height(8.dp))
                    }
                    OrderChips(NicheOrder.entries, order, { it.label }, { order = it }, Modifier.padding(0.dp))
                }
            },
        )
    }
}
