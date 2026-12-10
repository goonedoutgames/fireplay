package app.fireplay.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.FilledTonalButton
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.fireplay.R
import androidx.compose.material3.MaterialTheme
import app.fireplay.ui.theme.FlameGradientHorizontal
import app.fireplay.feed.FeedKey
import app.fireplay.ui.Navigator
import app.fireplay.ui.Routes
import androidx.compose.runtime.key
import app.fireplay.ui.components.GifGrid
import app.fireplay.ui.components.GlassButton
import app.fireplay.ui.components.GlassIconButton
import app.fireplay.ui.components.GlassScreen
import app.fireplay.ui.components.OrderChips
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

    GlassScreen(
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Image(
                    painter = painterResource(R.drawable.ic_logo),
                    contentDescription = null,
                    modifier = Modifier.height(28.dp),
                )
                Text(
                    "FirePlay",
                    style = MaterialTheme.typography.titleLarge.copy(brush = FlameGradientHorizontal),
                    fontWeight = FontWeight.ExtraBold,
                )
            }
        },
        actions = {
            GlassButton(
                onClick = { nav.viewer(key, 0) },
                prominent = true,
                contentPadding = PaddingValues(start = 12.dp, end = 16.dp),
            ) {
                Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("Play")
            }
            GlassIconButton(onClick = { nav.open(Routes.DISCOVER) }) {
                Icon(Icons.Filled.Search, contentDescription = "Search")
            }
        },
        below = if (tabs.size > 1) {
            { OrderChips(tabs.indices.toList(), selected, { tabs[it].first }, { selected = it }) }
        } else null,
    ) { padding ->
        // Keyed, so each tab keeps its own scroll position.
        key(selected) {
            GifGrid(
                controller = c.feeds.get(key),
                onOpen = { nav.viewer(key, it) },
                blur = settings.blurThumbnails,
                onSignIn = nav::login,
                contentPadding = padding,
            )
        }
    }
}
