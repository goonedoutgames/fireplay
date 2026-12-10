package app.fireplay.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.style.TextOverflow
import app.fireplay.api.SearchOrder
import app.fireplay.feed.FeedKey
import app.fireplay.ui.Navigator
import androidx.compose.material.icons.filled.Block
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.collectAsState
import app.fireplay.ui.components.GifGrid
import app.fireplay.ui.components.GlassIconButton
import app.fireplay.ui.components.GlassScreen
import app.fireplay.ui.components.OrderChips
import app.fireplay.ui.components.currentSettings
import app.fireplay.ui.components.rememberContainer

/** Generic grid for any feed: search results, liked, etc. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FeedScreen(initial: FeedKey, nav: Navigator) {
    val c = rememberContainer()
    val settings = currentSettings()
    var searchOrder by rememberSaveable {
        mutableStateOf((initial as? FeedKey.Search)?.order ?: (initial as? FeedKey.Tag)?.order ?: SearchOrder.TRENDING)
    }
    val key = when (initial) {
        is FeedKey.Search -> initial.copy(order = searchOrder)
        is FeedKey.Tag -> initial.copy(order = searchOrder)
        else -> initial
    }

    val title = when (key) {
        is FeedKey.Search -> key.query
        is FeedKey.Tag -> "#${key.name}"
        FeedKey.Liked -> "Liked"
        FeedKey.ForYou -> "For you"
        FeedKey.Trending -> "Trending"
        is FeedKey.Creator -> key.username
        is FeedKey.Niche -> key.id
        is FeedKey.Single -> key.gifId
        is FeedKey.Playlist -> c.playlists.get(key.id)?.displayName ?: "Playlist"
    }

    GlassScreen(
        title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        onBack = { nav.back() },
        actions = {
            (key as? FeedKey.Tag)?.let { BlockTagAction(it.name) }
            GlassIconButton(onClick = { nav.viewer(key, 0) }) { Icon(Icons.Filled.PlayArrow, "Swipe through") }
        },
        below = if (key is FeedKey.Search || key is FeedKey.Tag) {
            { OrderChips(SearchOrder.entries, searchOrder, { it.label }, { searchOrder = it }) }
        } else null,
    ) { padding ->
        GifGrid(
            controller = c.feeds.get(key),
            onOpen = { nav.viewer(key, it) },
            blur = settings.blurThumbnails,
            onSignIn = nav::login,
            contentPadding = padding,
        )
    }
}

/** Blocks or unblocks [tag]. */
@Composable
private fun BlockTagAction(tag: String) {
    val c = rememberContainer()
    val blocks by c.blocks.state.collectAsState()
    val blocked = blocks.hasTag(tag)
    GlassIconButton(onClick = { if (blocked) c.blocks.unblockTag(tag) else c.blocks.blockTag(tag) }) {
        Icon(
            Icons.Filled.Block,
            if (blocked) "Unblock this tag" else "Block this tag",
            tint = if (blocked) MaterialTheme.colorScheme.error else LocalContentColor.current,
        )
    }
}
