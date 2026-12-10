package app.fireplay.ui

import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.navigation.NamedNavArgument
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavGraphBuilder
import app.fireplay.ui.components.GlassNavBar
import app.fireplay.ui.components.GlassNavBarHeight
import app.fireplay.ui.components.GlassTab
import app.fireplay.ui.components.LocalBottomInset
import app.fireplay.ui.components.LocalGlassBackdrop
import app.fireplay.ui.components.rememberGlassBackdrop
import app.fireplay.ui.screens.BlockedScreen
import app.fireplay.ui.screens.ImmersiveMode
import com.kyant.backdrop.backdrops.layerBackdrop
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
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

private val tabs = listOf(
    GlassTab(Routes.HOME, "Home", Icons.Filled.Whatshot),
    GlassTab(Routes.DISCOVER, "Discover", Icons.Filled.Explore),
    GlassTab(Routes.PLAYLISTS, "Playlists", Icons.AutoMirrored.Filled.PlaylistPlay),
    GlassTab(Routes.DOWNLOADS, "Downloads", Icons.Filled.Download),
    GlassTab(Routes.ACCOUNT, "Account", Icons.Filled.AccountCircle),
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

@OptIn(ExperimentalLayoutApi::class)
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

    val night = MaterialTheme.colorScheme.background
    val backdrop = rememberGlassBackdrop(night)
    val navInset = WindowInsets.navigationBarsIgnoringVisibility.asPaddingValues().calculateBottomPadding()
    ImmersiveMode(route == Routes.VIEWER || route == Routes.LOCAL)

    /** One destination. Opaque, so screens cross-fade without showing through each other. */
    fun NavGraphBuilder.screen(
        path: String,
        arguments: List<NamedNavArgument> = emptyList(),
        content: @Composable (NavBackStackEntry) -> Unit,
    ) = composable(path, arguments) {
        // Fixed per screen: insets that followed the tab bar would move the layout mid-transition.
        val bottom = if (path in Routes.topLevel) navInset + GlassNavBarHeight + 16.dp else navInset + 8.dp
        Box(Modifier.fillMaxSize().background(night)) {
            CompositionLocalProvider(
                LocalBottomInset provides bottom,
                LocalContentColor provides MaterialTheme.colorScheme.onBackground,
            ) { content(it) }
        }
    }

    Box(Modifier.fillMaxSize().background(night)) {
        NavHost(
            nav,
            startDestination = Routes.HOME,
            modifier = Modifier.fillMaxSize().layerBackdrop(backdrop),
            // Only the top screen fades; the one below stays solid, so nothing dips to black.
            enterTransition = { fadeIn(tween(180)) },
            exitTransition = { ExitTransition.KeepUntilTransitionsFinished },
            popEnterTransition = { EnterTransition.None },
            popExitTransition = { fadeOut(tween(180)) },
        ) {
            screen(Routes.HOME) { HomeScreen(navigator) }
        screen(Routes.DISCOVER) { DiscoverScreen(navigator) }
        screen(Routes.DOWNLOADS) { DownloadsScreen(navigator) }
        screen(Routes.ACCOUNT) { AccountScreen(navigator) }
            screen(Routes.BLOCKED) { BlockedScreen(navigator) }
        screen(Routes.PLAYLISTS) { PlaylistsScreen(navigator) }
        screen(Routes.PLAYLIST_EDIT, listOf(navArgument("id") { type = NavType.StringType })) {
                PlaylistEditorScreen(it.arguments?.getString("id")?.takeIf { id -> id != "new" }, navigator)
            }
        screen(Routes.LOGIN) { LoginScreen(navigator) }
        screen(Routes.FEED, listOf(navArgument("key") { type = NavType.StringType })) {
                val key = FeedKey.decode(it.arguments?.getString("key").orEmpty()) ?: FeedKey.Trending
                FeedScreen(key, navigator)
            }
        screen(
                Routes.VIEWER,
                listOf(
                    navArgument("key") { type = NavType.StringType },
                    navArgument("index") { type = NavType.IntType },
                ),
            ) {
                val key = FeedKey.decode(it.arguments?.getString("key").orEmpty()) ?: FeedKey.Trending
                ViewerScreen(key, it.arguments?.getInt("index") ?: 0, navigator)
            }
        screen(Routes.CREATOR, listOf(navArgument("name") { type = NavType.StringType })) {
                CreatorScreen(it.arguments?.getString("name").orEmpty(), navigator)
            }
        screen(Routes.NICHE, listOf(navArgument("id") { type = NavType.StringType })) {
                NicheScreen(it.arguments?.getString("id").orEmpty(), navigator)
            }
            screen(Routes.LOCAL, listOf(navArgument("uri") { type = NavType.StringType })) {
                LocalPlayerScreen(Uri.parse(it.arguments?.getString("uri").orEmpty()), navigator)
            }
        }

        val tab = tabs.indexOfFirst { it.route == route }
        var lastTab by remember { mutableIntStateOf(0) }
        if (tab >= 0) lastTab = tab
        AnimatedVisibility(
            visible = tab >= 0,
            enter = fadeIn(tween(180)),
            exit = fadeOut(tween(120)),
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            CompositionLocalProvider(LocalGlassBackdrop provides backdrop) {
                GlassNavBar(
                    tabs = tabs,
                    selected = lastTab,
                    onSelect = { t ->
                        nav.navigate(t.route) {
                            popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                    badge = { if (it.route == Routes.DOWNLOADS) activeDownloads else 0 },
                    modifier = Modifier.padding(bottom = navInset + 8.dp),
                )
            }
        }
    }
    UpdatePrompt()
}
