package app.fireplay.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.fireplay.api.Creator
import app.fireplay.api.CreatorOrder
import app.fireplay.feed.FeedKey
import app.fireplay.ui.Navigator
import androidx.compose.material.icons.filled.Block
import androidx.compose.material3.LocalContentColor
import app.fireplay.ui.components.GifGrid
import app.fireplay.ui.components.GlassButton
import app.fireplay.ui.components.GlassIconButton
import app.fireplay.ui.components.GlassScreen
import app.fireplay.ui.components.OrderChips
import app.fireplay.ui.components.compactCount
import app.fireplay.ui.components.currentSettings
import app.fireplay.ui.components.rememberContainer
import coil3.compose.AsyncImage
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreatorScreen(username: String, nav: Navigator) {
    val c = rememberContainer()
    val settings = currentSettings()
    val session by c.auth.session.collectAsState()
    val scope = rememberCoroutineScope()
    val context = androidx.compose.ui.platform.LocalContext.current
    val cacheKey = username.lowercase()
    var creator by remember { mutableStateOf<Creator?>(c.pages.creators[cacheKey]) }
    val blocks by c.blocks.state.collectAsState()
    val blocked = blocks.hasCreator(username)
    var following by remember { mutableStateOf<Boolean?>(c.pages.following[cacheKey]) }
    var order by rememberSaveable { mutableStateOf(CreatorOrder.LATEST) }
    val key = FeedKey.Creator(username, order)

    LaunchedEffect(username) {
        runCatching { c.api.creator(username) }.getOrNull()?.let { creator = it; c.pages.creators[cacheKey] = it }
    }
    LaunchedEffect(username, session) {
        following = if (session == null) null else
            runCatching { username.lowercase() in c.api.followingIds() }.getOrNull()?.also { c.pages.following[cacheKey] = it }
    }

    GlassScreen(
            title = { Text(creator?.name?.takeIf { it.isNotBlank() } ?: username, maxLines = 1) },
            onBack = { nav.back() },
            actions = {
                GlassIconButton(onClick = { if (blocked) c.blocks.unblockCreator(username) else c.blocks.blockCreator(username) }) {
                    Icon(
                        Icons.Filled.Block,
                        if (blocked) "Unblock creator" else "Block creator",
                        tint = if (blocked) MaterialTheme.colorScheme.error else LocalContentColor.current,
                    )
                }
                GlassIconButton(onClick = { nav.viewer(key, 0) }) { Icon(Icons.Filled.PlayArrow, "Swipe through") }
            },
    ) { padding ->
        GifGrid(
            controller = c.feeds.get(key),
            onOpen = { nav.viewer(key, it) },
            blur = settings.blurThumbnails,
            contentPadding = padding,
            header = {
                Column(Modifier.fillMaxWidth().padding(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        AsyncImage(
                            model = creator?.profileImageUrl,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.size(64.dp).clip(CircleShape),
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("@$username", style = MaterialTheme.typography.titleMedium)
                                if (creator?.verified == true) {
                                    Spacer(Modifier.width(4.dp))
                                    Icon(Icons.Filled.Verified, "Verified", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                                }
                            }
                            creator?.let {
                                Text(
                                    "${compactCount(it.followers)} followers · ${compactCount(it.publishedGifs)} posts · ${compactCount(it.views)} views",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        following?.let { isFollowing ->
                            val toggle: () -> Unit = {
                                scope.launch {
                                    runCatching {
                                        if (isFollowing) c.api.unfollow(username) else c.api.follow(username, FeedKey.Creator(username).apiSource)
                                    }.onSuccess { following = !isFollowing; c.pages.following[cacheKey] = !isFollowing }
                                        .onFailure {
                                            android.widget.Toast.makeText(
                                                context,
                                                "Couldn't ${if (isFollowing) "unfollow" else "follow"}: ${it.message}",
                                                android.widget.Toast.LENGTH_SHORT,
                                            ).show()
                                        }
                                }
                            }
                            GlassButton(onClick = toggle, prominent = !isFollowing) { Text(if (isFollowing) "Following" else "Follow") }
                        }
                    }
                    creator?.description?.takeIf { it.isNotBlank() }?.let {
                        Spacer(Modifier.height(8.dp))
                        Text(it, style = MaterialTheme.typography.bodyMedium, maxLines = 4, overflow = TextOverflow.Ellipsis)
                    }
                    if (blocked) {
                        Spacer(Modifier.height(8.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("You blocked @$username, so their posts are hidden.", modifier = Modifier.weight(1f))
                            GlassButton(onClick = { c.blocks.unblockCreator(username) }) { Text("Unblock") }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    OrderChips(CreatorOrder.entries, order, { it.label }, { order = it }, Modifier.padding(0.dp))
                }
            },
        )
    }
}
