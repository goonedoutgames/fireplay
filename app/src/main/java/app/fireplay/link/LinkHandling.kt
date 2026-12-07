package app.fireplay.link

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.verify.domain.DomainVerificationManager
import android.content.pm.verify.domain.DomainVerificationUserState
import android.net.Uri
import android.os.Build
import android.provider.Settings

/**
 * Android 12+ only opens web links in an app automatically for verified domains.
 * A third-party client can't be verified for redgifs.com, so the user has to
 * tick the domains once under "Open by default". These helpers show the current
 * state and jump straight to that screen.
 */
object LinkHandling {
    val DOMAINS = listOf("redgifs.com", "www.redgifs.com", "v3.redgifs.com", "i.redgifs.com", "media.redgifs.com")

    /** Domains currently enabled for this app, or null when the OS doesn't gate links (Android 11-). */
    fun enabledDomains(context: Context): Set<String>? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return null
        val manager = context.getSystemService(DomainVerificationManager::class.java) ?: return null
        val state = runCatching { manager.getDomainVerificationUserState(context.packageName) }.getOrNull()
            ?: return emptySet()
        if (!state.isLinkHandlingAllowed) return emptySet()
        return state.hostToStateMap
            .filterValues { it == DomainVerificationUserState.DOMAIN_STATE_SELECTED || it == DomainVerificationUserState.DOMAIN_STATE_VERIFIED }
            .keys
    }

    fun openSettings(context: Context) {
        val pkg = Uri.parse("package:${context.packageName}")
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Intent(Settings.ACTION_APP_OPEN_BY_DEFAULT_SETTINGS, pkg)
        } else {
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkg)
        }.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            context.startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkg).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }
}
