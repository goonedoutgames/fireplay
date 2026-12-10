package app.fireplay.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Tag
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.fireplay.ui.Navigator
import app.fireplay.ui.components.GlassScreen
import app.fireplay.ui.components.rememberContainer

/** Add and remove blocked tags and creators. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BlockedScreen(nav: Navigator) {
    val c = rememberContainer()
    val blocks by c.blocks.state.collectAsState()
    GlassScreen(title = { Text("Blocked", fontWeight = FontWeight.Bold) }, onBack = { nav.back() }) { padding ->
        Column(
            Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(padding).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                "Posts from these creators, or with any of these tags, never appear in feeds, search or playlists. Kept on this device.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            TermField("Block a tag or @creator") { t ->
                when (t) {
                    is Term.Tag -> c.blocks.blockTag(t.name)
                    is Term.Creator -> c.blocks.blockCreator(t.name)
                    is Term.Niche -> c.blocks.blockTag(t.id)
                }
            }
            if (blocks.isEmpty) Text("Nothing blocked yet.")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                blocks.tags.forEach { t ->
                    TermChip("#$t", Icons.Filled.Tag, exclude = true) { c.blocks.unblockTag(t) }
                }
                blocks.creators.forEach { u ->
                    TermChip("@$u", Icons.Filled.Person, exclude = true) { c.blocks.unblockCreator(u) }
                }
            }
        }
    }
}
