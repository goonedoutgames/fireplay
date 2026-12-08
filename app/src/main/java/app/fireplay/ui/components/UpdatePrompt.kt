package app.fireplay.ui.components

import android.content.Intent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import app.fireplay.BuildConfig

/**
 * Asks the user to fetch a newer release from GitHub. "Download" opens the APK
 * link in the browser, which downloads it; Android then offers to install it
 * over this version (same signing key).
 */
@Composable
fun UpdatePrompt() {
    val c = rememberContainer()
    val update by c.updates.available.collectAsState()
    val u = update ?: return
    val context = LocalContext.current

    AlertDialog(
        onDismissRequest = c.updates::dismiss,
        icon = { Icon(Icons.Filled.SystemUpdate, null) },
        title = { Text("FirePlay ${u.version} is out") },
        text = {
            Column(Modifier.heightIn(max = 280.dp).verticalScroll(rememberScrollState())) {
                Text("You have ${BuildConfig.VERSION_NAME}. Download the new APK and open it to update; your playlists and sign-in are kept.")
                u.notes?.let {
                    Text(
                        it.take(1_500),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 12.dp),
                    )
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                val target = u.apkUrl ?: u.pageUrl
                runCatching {
                    context.startActivity(Intent(Intent.ACTION_VIEW, target.toUri()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
                c.updates.dismiss()
            }) { Text("Download") }
        },
        dismissButton = {
            Column {
                TextButton(onClick = c.updates::dismiss) { Text("Later") }
                TextButton(onClick = { c.updates.skip(u) }) { Text("Skip this version") }
            }
        },
    )
}
