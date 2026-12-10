package app.fireplay.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.CircularProgressIndicator
import app.fireplay.data.UpdateChecker
import androidx.compose.material.icons.filled.Recommend
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import app.fireplay.BuildConfig
import app.fireplay.data.PlayMode
import app.fireplay.feed.FeedKey
import app.fireplay.link.LinkHandling
import app.fireplay.ui.Navigator
import app.fireplay.ui.components.currentSettings
import androidx.compose.material.icons.filled.Block
import app.fireplay.ui.components.GlassButton
import app.fireplay.ui.components.GlassScreen
import app.fireplay.ui.components.rememberContainer
import coil3.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun AccountScreen(nav: Navigator) {
    val c = rememberContainer()
    val context = LocalContext.current
    val session by c.auth.session.collectAsState()
    val settings = currentSettings()
    val scope = rememberCoroutineScope()
    var linkDomains by remember { mutableStateOf(LinkHandling.enabledDomains(context)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { linkDomains = LinkHandling.enabledDomains(context) }

    // Fill in the username if the session was captured before /v1/me succeeded.
    LaunchedEffect(session?.token) {
        if (session != null && session?.username == null) {
            withContext(Dispatchers.IO) { runCatching { c.api.me() }.getOrNull() }?.let(c.auth::updateProfile)
        }
    }

    val blocks by c.blocks.state.collectAsState()
    GlassScreen(title = { Text("Account", fontWeight = androidx.compose.ui.text.font.FontWeight.Bold) }) { padding ->
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(padding)) {
            Card(
                Modifier.fillMaxWidth().padding(16.dp).then(
                    if (BuildConfig.DEBUG && session != null) Modifier.combinedClickable(onClick = {}, onLongClick = {
                        // Debug builds: long-press tests the Kinde token refresh.
                        scope.launch {
                            val ok = withContext(Dispatchers.IO) { c.auth.forceRefresh() }
                            android.widget.Toast.makeText(context, if (ok) "Token refreshed" else "Refresh failed", android.widget.Toast.LENGTH_SHORT).show()
                        }
                    }) else Modifier,
                ),
            ) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    val s = session
                    if (s?.avatarUrl != null) {
                        AsyncImage(s.avatarUrl, null, contentScale = ContentScale.Crop, modifier = Modifier.size(56.dp).clip(CircleShape))
                    } else {
                        Icon(Icons.Filled.AccountCircle, null, modifier = Modifier.size(56.dp))
                    }
                    Spacer(Modifier.width(16.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            when {
                                s == null -> "Not signed in"
                                s.username != null -> "@${s.username}"
                                else -> "Signed in"
                            },
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text(
                            if (s == null) "Browsing anonymously" else "Likes, follows and For You are available",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (s == null) GlassButton(onClick = nav::login, prominent = true) { Text("Sign in") }
                }
            }

            if (session != null) {
                ListItem(
                    headlineContent = { Text("For you") },
                    leadingContent = { Icon(Icons.Filled.Recommend, null) },
                    modifier = Modifier.clickable { nav.feed(FeedKey.ForYou) },
                )
                ListItem(
                    headlineContent = { Text("Liked") },
                    leadingContent = { Icon(Icons.Filled.Favorite, null) },
                    modifier = Modifier.clickable { nav.feed(FeedKey.Liked) },
                )
                session?.username?.let { u ->
                    ListItem(
                        headlineContent = { Text("My profile") },
                        leadingContent = { Icon(Icons.Filled.Person, null) },
                        modifier = Modifier.clickable { nav.creator(u) },
                    )
                }
                ListItem(
                    headlineContent = { Text("Sign out") },
                    leadingContent = { Icon(Icons.AutoMirrored.Filled.Logout, null) },
                    modifier = Modifier.clickable {
                        c.auth.signOut()
                        c.feeds.invalidateUserFeeds()
                        c.pages.clearUser()
                    },
                )
                HorizontalDivider()
            }

            ListItem(
                headlineContent = { Text("Blocked tags and creators") },
                supportingContent = {
                    Text(
                        if (blocks.isEmpty) "Nothing blocked"
                        else "Tags: ${blocks.tags.size} · Creators: ${blocks.creators.size}",
                    )
                },
                leadingContent = { Icon(Icons.Filled.Block, null) },
                modifier = Modifier.clickable { nav.open(app.fireplay.ui.Routes.BLOCKED) },
            )

            SectionHeader("Your stats")
            StatsSection(nav)

            SectionHeader("Link handling")
            val domains = linkDomains
            ListItem(
                headlineContent = { Text("Open RedGIFs links in FirePlay") },
                supportingContent = {
                    Text(
                        when {
                            domains == null -> "Android will offer FirePlay when you tap a RedGIFs link."
                            domains.containsAll(listOf("redgifs.com", "www.redgifs.com")) ->
                                "Enabled for ${domains.size} of ${LinkHandling.DOMAINS.size} RedGIFs domains. Tap to review."
                            else -> "Not enabled yet. Tap, choose \"Add link\" and tick all redgifs.com entries."
                        },
                    )
                },
                leadingContent = { Icon(Icons.Filled.Link, null) },
                modifier = Modifier.clickable { LinkHandling.openSettings(context) },
            )

            SectionHeader("Playback")
            ToggleRow(
                "Autoplay next clip",
                if (settings.playMode == PlayMode.AUTO) "Moves on after ${settings.advanceRule.label}. Change it from the player's ⚙ menu."
                else "Off: clips loop until you swipe",
                settings.playMode == PlayMode.AUTO,
            ) { scope.launch { c.settings.setPlayMode(if (it) PlayMode.AUTO else PlayMode.LOOP) } }
            ToggleRow("Shuffle", "Play feeds in random order", settings.shuffle) { scope.launch { c.settings.setShuffle(it) } }
            ToggleRow("Stream in HD", "Sharper, uses about 5× the data", settings.hdPlayback) { scope.launch { c.settings.setHdPlayback(it) } }
            ToggleRow("Start muted", null, settings.startMuted) { scope.launch { c.settings.setStartMuted(it) } }
            ToggleRow("Vertical videos only", "Hide landscape and square clips in every feed", settings.verticalOnly) {
                scope.launch { c.settings.setVerticalOnly(it); c.feeds.refreshAll() }
            }
            ToggleRow("Hide sponsored posts", null, settings.hideSponsored) {
                scope.launch { c.settings.setHideSponsored(it) }
            }
            ToggleRow("Blur thumbnails", "Handy in public", settings.blurThumbnails) {
                scope.launch { c.settings.setBlurThumbnails(it) }
            }

            SectionHeader("Downloads")
            ToggleRow("Ask for quality when saving", "Shows HD and SD with file sizes", settings.askDownloadQuality) {
                scope.launch { c.settings.setAskDownloadQuality(it) }
            }
            ToggleRow("Download in HD", "Default quality. Otherwise the smaller mobile version", settings.hdDownloads) {
                scope.launch { c.settings.setHdDownloads(it) }
            }

            SectionHeader("About")
            var checking by remember { mutableStateOf(false) }
            var checkResult by remember { mutableStateOf<String?>(null) }
            ListItem(
                headlineContent = { Text("Check for updates") },
                supportingContent = { Text(checkResult ?: "Installed: ${BuildConfig.VERSION_NAME}") },
                leadingContent = { Icon(Icons.Filled.SystemUpdate, null) },
                trailingContent = { if (checking) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp) },
                modifier = Modifier.clickable(enabled = !checking) {
                    checking = true
                    scope.launch {
                        checkResult = when (c.updates.check(force = true)) {
                            UpdateChecker.Result.UPDATE -> "Update available: ${c.updates.available.value?.version ?: ""}"
                            UpdateChecker.Result.UP_TO_DATE -> "You're on the latest version (${BuildConfig.VERSION_NAME})"
                            else -> "Couldn't reach GitHub. Try again later."
                        }
                        checking = false
                    }
                },
            )

            Spacer(Modifier.height(16.dp))
            Text(
                "FirePlay ${BuildConfig.VERSION_NAME} · unofficial client, not affiliated with RedGIFs",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(16.dp),
            )
        }
    }
}

@Composable
private fun SectionHeader(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 16.dp, top = 20.dp, bottom = 4.dp),
    )
}

@Composable
private fun ToggleRow(title: String, subtitle: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    ListItem(
        headlineContent = { Text(title) },
        supportingContent = subtitle?.let { { Text(it) } },
        trailingContent = { Switch(checked = checked, onCheckedChange = onChange) },
        modifier = Modifier.clickable { onChange(!checked) },
    )
}
