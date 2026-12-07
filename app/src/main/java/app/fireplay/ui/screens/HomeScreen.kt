package app.fireplay.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.font.FontWeight
import app.fireplay.feed.FeedKey
import app.fireplay.ui.Navigator
import app.fireplay.ui.Routes
import app.fireplay.ui.components.GifGrid
import app.fireplay.ui.components.currentSettings
import app.fireplay.ui.components.rememberContainer

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(nav: Navigator) {
    val c = rememberContainer()
    val session by c.auth.session.collectAsState()
    val settings = currentSettings()
    val tabs = buildList {
        add("Trending" to FeedKey.Trending)
        if (session != null) {
            add("For you" to FeedKey.ForYou)
            add("Liked" to FeedKey.Liked)
        }
    }
    var selected by rememberSaveable { mutableIntStateOf(0) }
    if (selected >= tabs.size) selected = 0
    val key = tabs[selected].second

    Column {
        TopAppBar(
            title = { Text("FirePlay", fontWeight = FontWeight.Bold) },
            actions = {
                IconButton(onClick = { nav.viewer(key, 0) }) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = "Swipe through feed")
                }
                IconButton(onClick = { nav.open(Routes.DISCOVER) }) {
                    Icon(Icons.Filled.Search, contentDescription = "Search")
                }
            },
        )
        if (tabs.size > 1) {
            PrimaryTabRow(selectedTabIndex = selected) {
                tabs.forEachIndexed { i, (label, _) ->
                    Tab(selected = i == selected, onClick = { selected = i }, text = { Text(label) })
                }
            }
        }
        GifGrid(
            controller = c.feeds.get(key),
            onOpen = { nav.viewer(key, it) },
            blur = settings.blurThumbnails,
            onSignIn = nav::login,
        )
    }
}
