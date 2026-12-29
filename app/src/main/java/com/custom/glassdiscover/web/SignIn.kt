package com.custom.glassdiscover.web

import android.content.Context
import android.net.Uri
import android.webkit.WebView
import com.custom.glassdiscover.bridge.Launcher
import com.custom.glassdiscover.diagnostics.OverlayDiagnostics
import com.custom.glassdiscover.theme.ThemePreferences

/**
 * In a version that Android opens to USB debugging, a computer could read a Google sign-in out of this app. So
 * Google's sign-in page only opens after the person has read that. In other versions none of this does anything.
 */
object SignIn {
    private const val READ = "sign_in_read"
    private const val READ_MS = 60 * 60_000L
    private val FORM = Regex("/(v\\d+/)?(signin|identifier|interactivelogin|addsession|accountchooser)\\b", RegexOption.IGNORE_CASE)
    private val HOST = Regex("([\\w-]+\\.)*accounts\\.google(\\.[a-z]{2,3}){1,2}")

    /** Remembered for an hour, which is enough for one sign-in. */
    fun accept(context: Context) = ThemePreferences.prefs(context).edit().putLong(READ, Now.ms()).apply()

    /**
     * Whether this address must wait. Google News passes through the same host by itself and comes back, so without
     * a tap only a page that asks for the account counts.
     */
    fun askFirst(context: Context, uri: Uri, tapped: Boolean): Boolean {
        if (!Launcher.OPEN_TO_DEBUGGING) return false
        if (!HOST.matches(uri.host.orEmpty().lowercase())) return false
        if (!tapped && !FORM.containsMatchIn(uri.path.orEmpty())) return false
        if (OverlayDiagnostics.hasGoogleSession()) return false
        return Now.ms() - ThemePreferences.prefs(context).getLong(READ, 0) !in 0..READ_MS
    }

    /** The web view opens its pages to a computer by itself in such a version. That stays closed. */
    fun closePages() {
        if (Launcher.OPEN_TO_DEBUGGING) runCatching { WebView.setWebContentsDebuggingEnabled(false) }
    }
}
