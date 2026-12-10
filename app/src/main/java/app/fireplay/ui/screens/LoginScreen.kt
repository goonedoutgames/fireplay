package app.fireplay.ui.screens

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import app.fireplay.auth.AuthManager
import app.fireplay.auth.LoginBridge
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import app.fireplay.ui.Navigator
import app.fireplay.ui.components.GlassIconButton
import app.fireplay.ui.components.rememberContainer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Signs in on the real redgifs.com login page (it uses Kinde OAuth plus a
 * captcha, so a native form isn't practical) and captures the user token the
 * site then sends to the API.
 */
// Lint can't see through remember { } that LoginBridge's methods carry
// @JavascriptInterface (they do), and reports the bridge as an unannotated T.
@SuppressLint("JavascriptInterface", "SetJavaScriptEnabled")
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LoginScreen(nav: Navigator) {
    val c = rememberContainer()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var progress by remember { mutableStateOf(0f) }
    var done by remember { mutableStateOf(false) }
    var refreshToken by remember { mutableStateOf<String?>(null) }

    fun complete(token: String) {
        if (done) return
        done = true
        c.auth.signIn(token, refreshToken)
        c.feeds.invalidateUserFeeds()
        c.pages.clearUser()
        scope.launch {
            val me = withContext(Dispatchers.IO) { runCatching { c.api.me() }.getOrNull() }
            me?.let(c.auth::updateProfile)
            Toast.makeText(context, "Signed in" + (me?.let { " as ${it.username}" } ?: ""), Toast.LENGTH_SHORT).show()
            nav.back()
        }
    }

    val bridge: LoginBridge = remember {
        LoginBridge(
            onUserToken = { token -> scope.launch { complete(token) } },
            onRefreshToken = { r ->
                scope.launch {
                    refreshToken = r
                    if (c.auth.isSignedIn) c.auth.session.value?.let { c.auth.signIn(it.token, r) }
                }
            },
        )
    }

    Column(Modifier.fillMaxSize().navigationBarsPadding().imePadding()) {
        TopAppBar(
            title = { Text("Sign in to RedGIFs") },
            navigationIcon = { GlassIconButton(onClick = { nav.back() }) { Icon(Icons.Filled.Close, "Cancel") } },
        )
        if (progress in 0.01f..0.99f) {
            LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
        }
        Text(
            "You sign in on redgifs.com itself. FirePlay only keeps the session token the site issues.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
        )
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                WebView(ctx).apply {
                    layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    CookieManager.getInstance().setAcceptCookie(true)
                    CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                    addJavascriptInterface(bridge, LoginBridge.NAME)

                    val documentStart = WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)
                    if (documentStart) {
                        WebViewCompat.addDocumentStartJavaScript(this, LoginBridge.SCRIPT, setOf(AuthManager.WEB))
                    }

                    webViewClient = object : WebViewClient() {
                        override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
                            if (!documentStart && url.orEmpty().startsWith(AuthManager.WEB)) {
                                view.evaluateJavascript(LoginBridge.SCRIPT, null)
                            }
                        }

                        override fun onPageFinished(view: WebView, url: String?) {
                            progress = 1f
                            if (url.orEmpty().startsWith(AuthManager.WEB)) view.evaluateJavascript(LoginBridge.SCRIPT, null)
                            CookieManager.getInstance().flush()
                        }

                        // Also watch request headers directly; covers anything the JS hook misses.
                        override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
                            if (request.url.host == "api.redgifs.com") {
                                val auth = request.requestHeaders.entries
                                    .firstOrNull { it.key.equals("Authorization", ignoreCase = true) }?.value
                                auth?.removePrefix("Bearer ")?.trim()?.let { bridge.onBearer(it) }
                            }
                            return null
                        }

                        // Let http(s) navigations through (social login providers etc.); drop app intents.
                        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean =
                            request.url.scheme !in setOf("http", "https")
                    }
                    webChromeClient = object : android.webkit.WebChromeClient() {
                        override fun onProgressChanged(view: WebView, newProgress: Int) {
                            progress = newProgress / 100f
                        }
                    }
                    loadUrl("${AuthManager.WEB}/login")
                }
            },
            onRelease = { it.destroy() },
        )
    }
}

