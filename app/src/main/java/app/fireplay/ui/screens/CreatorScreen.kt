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
import app.fireplay.ui.components.GifGrid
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
    var creator by remember { mutableStateOf<Creator?>(null) }
    var following by remember { mutableStateOf<Boolean?>(null) }
    var order by rememberSaveable { mutableStateOf(CreatorOrder.LATEST) }
    val key = FeedKey.Creator(username, order)

    LaunchedEffect(username) {
        creator = runCatching { c.api.creator(username) }.getOrNull()
    }
    LaunchedEffect(username, session) {
        following = if (session == null) null else
            runCatching { username.lowercase() in c.api.followingIds() }.getOrNull()
    }

    Column {
        TopAppBar(
            title = { Text(creator?.name?.takeIf { it.isNotBlank() } ?: username, maxLines = 1) },
            navigationIcon = { IconButton(onClick = { nav.back() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
            actions = { IconButton(onClick = { nav.viewer(key, 0) }) { Icon(Icons.Filled.PlayArrow, "Swipe through") } },
        )
        GifGrid(
            controller = c.feeds.get(key),
            onOpen = { nav.viewer(key, it) },
            blur = settings.blurThumbnails,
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
                                    }.onSuccess { following = !isFollowing }
                                        .onFailure {
                                            android.widget.Toast.makeText(
                                                context,
                                                "Couldn't ${if (isFollowing) "unfollow" else "follow"}: ${it.message}",
                                                android.widget.Toast.LENGTH_SHORT,
                                            ).show()
                                        }
                                }
                            }
                            if (isFollowing) OutlinedButton(onClick = toggle) { Text("Following") }
                            else Button(onClick = toggle) { Text("Follow") }
                        }
                    }
                    creator?.description?.takeIf { it.isNotBlank() }?.let {
                        Spacer(Modifier.height(8.dp))
                        Text(it, style = MaterialTheme.typography.bodyMedium, maxLines = 4, overflow = TextOverflow.Ellipsis)
                    }
                    Spacer(Modifier.height(8.dp))
                    OrderChips(CreatorOrder.entries, order, { it.label }, { order = it }, Modifier.padding(0.dp))
                }
            },
        )
    }
}
