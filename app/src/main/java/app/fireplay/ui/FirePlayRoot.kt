package app.fireplay.ui

import android.net.Uri
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.unit.dp
import app.fireplay.ui.components.rememberContainer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Whatshot
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import app.fireplay.feed.FeedKey
import app.fireplay.link.LinkTarget
import app.fireplay.ui.screens.AccountScreen
import app.fireplay.ui.screens.CreatorScreen
import app.fireplay.ui.screens.DiscoverScreen
import app.fireplay.ui.screens.DownloadsScreen
import app.fireplay.ui.screens.FeedScreen
import app.fireplay.ui.screens.HomeScreen
import app.fireplay.ui.screens.LocalPlayerScreen
import app.fireplay.ui.screens.LoginScreen
import app.fireplay.ui.screens.NicheScreen
import app.fireplay.ui.screens.PlaylistEditorScreen
import app.fireplay.ui.screens.PlaylistsScreen
import app.fireplay.ui.screens.ViewerScreen
import app.fireplay.ui.components.UpdatePrompt
import kotlinx.coroutines.flow.Flow

private data class Tab(val route: String, val label: String, val icon: ImageVector)

private val tabs = listOf(
    Tab(Routes.HOME, "Home", Icons.Filled.Whatshot),
    Tab(Routes.DISCOVER, "Discover", Icons.Filled.Explore),
    Tab(Routes.PLAYLISTS, "Playlists", Icons.AutoMirrored.Filled.PlaylistPlay),
    Tab(Routes.DOWNLOADS, "Downloads", Icons.Filled.Download),
    Tab(Routes.ACCOUNT, "Account", Icons.Filled.AccountCircle),
)

/** Navigation callbacks handed to every screen. */
class Navigator(private val nav: NavHostController) {
    fun back() = nav.popBackStack()
    fun open(route: String) = nav.navigate(route) { launchSingleTop = true }
    fun viewer(key: FeedKey, index: Int) = open(Routes.viewer(key, index))
    fun feed(key: FeedKey) = open(Routes.feed(key))
    fun creator(name: String) = open(Routes.creator(name))
    fun niche(id: String) = open(Routes.niche(id))
    fun search(query: String) = feed(FeedKey.Search(query))
    fun tag(name: String) = feed(FeedKey.Tag(name))
    fun login() = open(Routes.LOGIN)
    fun local(uri: Uri) = open(Routes.local(uri))
    fun playlistEditor(id: String?) = open(Routes.playlistEditor(id))
}

@Composable
fun FirePlayRoot(links: Flow<LinkTarget>, onLinkConsumed: () -> Unit) {
    val nav = rememberNavController()
    val navigator = Navigator(nav)
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route

    LaunchedEffect(links) {
        links.collect { target ->
            nav.navigate(Routes.forLink(target))
            onLinkConsumed()
        }
    }

    val container = rememberContainer()
    val downloads by container.downloads.items.collectAsState()
    val activeDownloads = downloads.count { it.active }

    Scaffold(
        // Screens draw their own TopAppBar, which already pads for the status bar.
        // Letting the Scaffold pad the top as well left a blank band above it.
        contentWindowInsets = WindowInsets.navigationBars,
        bottomBar = {
            if (route in Routes.topLevel) {
                NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainerLow, tonalElevation = 0.dp) {
                    tabs.forEach { tab ->
                        NavigationBarItem(
                            selected = route == tab.route,
                            onClick = {
                                nav.navigate(tab.route) {
                                    popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = {
                                if (tab.route == Routes.DOWNLOADS && activeDownloads > 0) {
                                    BadgedBox(badge = { Badge { Text("$activeDownloads") } }) {
                                        Icon(tab.icon, contentDescription = tab.label)
                                    }
                                } else {
                                    Icon(tab.icon, contentDescription = tab.label)
                                }
                            },
                            label = { Text(tab.label) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.primary,
                                selectedTextColor = MaterialTheme.colorScheme.onSurface,
                                indicatorColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                            ),
                        )
                    }
                }
            }
        },
    ) { padding ->
        // Full-screen routes draw under the system bars themselves.
        val fullScreen = route == Routes.VIEWER || route == Routes.LOCAL
        Box(Modifier.fillMaxSize().then(if (fullScreen) Modifier else Modifier.padding(padding))) {
            NavHost(nav, startDestination = Routes.HOME) {
                composable(Routes.HOME) { HomeScreen(navigator) }
                composable(Routes.DISCOVER) { DiscoverScreen(navigator) }
                composable(Routes.DOWNLOADS) { DownloadsScreen(navigator) }
                composable(Routes.ACCOUNT) { AccountScreen(navigator) }
                composable(Routes.PLAYLISTS) { PlaylistsScreen(navigator) }
                composable(Routes.PLAYLIST_EDIT, listOf(navArgument("id") { type = NavType.StringType })) {
                    PlaylistEditorScreen(it.arguments?.getString("id")?.takeIf { id -> id != "new" }, navigator)
                }
                composable(Routes.LOGIN) { LoginScreen(navigator) }
                composable(Routes.FEED, listOf(navArgument("key") { type = NavType.StringType })) {
                    val key = FeedKey.decode(it.arguments?.getString("key").orEmpty()) ?: FeedKey.Trending
                    FeedScreen(key, navigator)
                }
                composable(
                    Routes.VIEWER,
                    listOf(
                        navArgument("key") { type = NavType.StringType },
                        navArgument("index") { type = NavType.IntType },
                    ),
                ) {
                    val key = FeedKey.decode(it.arguments?.getString("key").orEmpty()) ?: FeedKey.Trending
                    ViewerScreen(key, it.arguments?.getInt("index") ?: 0, navigator)
                }
                composable(Routes.CREATOR, listOf(navArgument("name") { type = NavType.StringType })) {
                    CreatorScreen(it.arguments?.getString("name").orEmpty(), navigator)
                }
                composable(Routes.NICHE, listOf(navArgument("id") { type = NavType.StringType })) {
                    NicheScreen(it.arguments?.getString("id").orEmpty(), navigator)
                }
                composable(Routes.LOCAL, listOf(navArgument("uri") { type = NavType.StringType })) {
                    LocalPlayerScreen(Uri.parse(it.arguments?.getString("uri").orEmpty()), navigator)
                }
            }
        }
    }
    UpdatePrompt()
}
