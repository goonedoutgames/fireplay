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
import app.fireplay.ui.components.GifGrid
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

    Column {
        TopAppBar(
            title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            navigationIcon = {
                IconButton(onClick = { nav.back() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
            },
            actions = {
                IconButton(onClick = { nav.viewer(key, 0) }) { Icon(Icons.Filled.PlayArrow, "Swipe through") }
            },
        )
        if (key is FeedKey.Search || key is FeedKey.Tag) {
            OrderChips(SearchOrder.entries, searchOrder, { it.label }, { searchOrder = it })
        }
        GifGrid(
            controller = c.feeds.get(key),
            onOpen = { nav.viewer(key, it) },
            blur = settings.blurThumbnails,
            onSignIn = nav::login,
        )
    }
}
