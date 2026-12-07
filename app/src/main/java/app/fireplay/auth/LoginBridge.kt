package app.fireplay.auth

import android.webkit.JavascriptInterface

/**
 * JS -> native bridge used only inside the login WebView on www.redgifs.com.
 * The injected script reports every bearer the site attaches to its API calls;
 * we keep the first one that belongs to a signed-in user.
 */
class LoginBridge(
    private val onUserToken: (token: String) -> Unit,
    private val onRefreshToken: (token: String) -> Unit,
) {
    @JavascriptInterface
    fun onBearer(token: String?) {
        val t = token?.trim().orEmpty()
        if (t.count { it == '.' } == 2 && runCatching { Jwt.isUserToken(t) }.getOrDefault(false)) {
            onUserToken(t)
        }
    }

    @JavascriptInterface
    fun onRefresh(token: String?) {
        token?.takeIf { it.isNotBlank() }?.let(onRefreshToken)
    }

    companion object {
        const val NAME = "FirePlayBridge"

        /** Wraps XHR and fetch so we see the Authorization header the site sends. */
        val SCRIPT = """
            (function () {
              if (window.__firePlayHooked) return;
              window.__firePlayHooked = true;
              var bridge = window.$NAME;
              if (!bridge) return;
              function report(v) {
                try {
                  if (v && /^Bearer\s+/i.test(v)) bridge.onBearer(String(v).replace(/^Bearer\s+/i, ''));
                } catch (e) {}
              }
              var setHeader = XMLHttpRequest.prototype.setRequestHeader;
              XMLHttpRequest.prototype.setRequestHeader = function (k, v) {
                if (String(k).toLowerCase() === 'authorization') report(v);
                return setHeader.apply(this, arguments);
              };
              var origFetch = window.fetch;
              if (origFetch) {
                window.fetch = function (input, init) {
                  try {
                    var h = (init && init.headers) || (input && input.headers);
                    if (h) report(typeof h.get === 'function' ? h.get('Authorization') : (h.Authorization || h.authorization));
                  } catch (e) {}
                  return origFetch.apply(this, arguments);
                };
              }
              setInterval(function () {
                try {
                  var r = localStorage.getItem('kinde_refresh_token');
                  if (r) bridge.onRefresh(r);
                } catch (e) {}
              }, 1500);
            })();
        """.trimIndent()
    }
}
