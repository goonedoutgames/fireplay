package app.fireplay

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import app.fireplay.link.LinkParser
import app.fireplay.link.LinkTarget
import app.fireplay.ui.FirePlayRoot
import app.fireplay.ui.theme.FirePlayTheme
import kotlinx.coroutines.flow.MutableSharedFlow

class MainActivity : ComponentActivity() {
    /** Links from VIEW/SEND intents, consumed by the nav host. */
    private val links = MutableSharedFlow<LinkTarget>(replay = 1, extraBufferCapacity = 4)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) {
            container.stats.appOpened()
            handleIntent(intent)
        }
        setContent {
            FirePlayTheme {
                FirePlayRoot(links = links, onLinkConsumed = { links.resetReplayCache() })
            }
        }
    }

    override fun onStop() {
        super.onStop()
        container.stats.flush()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        intent ?: return
        val target = when (intent.action) {
            Intent.ACTION_VIEW -> intent.dataString?.let(LinkParser::parse)
            Intent.ACTION_SEND -> intent.getStringExtra(Intent.EXTRA_TEXT)?.let(LinkParser::fromText)
            else -> return
        }
        if (target == null) {
            Toast.makeText(this, "Not a RedGIFs link FirePlay can open", Toast.LENGTH_SHORT).show()
            return
        }
        links.tryEmit(target)
    }
}
