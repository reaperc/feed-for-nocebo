package com.custom.glassdiscover.web

import android.content.Context
import android.webkit.CookieManager
import com.custom.glassdiscover.diagnostics.OverlayDiagnostics
import com.custom.glassdiscover.theme.ThemePreferences

/**
 * Whether the web view is signed in to Google. A cookie alone doesn't say so: Google can end a sign-in by itself, and the
 * cookie stays. Then its page offers to sign in, and that is remembered until there is another cookie. Never whose it is.
 */
object GoogleAccount {
    private const val ENDED = "google_ended"
    enum class State { OUT, ENDED, IN }

    /** Only tells one sign-in from the next. */
    private fun mark(): Int {
        val all = CookieManager.getInstance().getCookie("https://www.google.com").orEmpty()
        return (Regex("(?:^|; *)SID=([^;]+)").find(all) ?: Regex("SAPISID=([^;]+)").find(all))?.groupValues?.get(1)?.hashCode() ?: 0
    }

    fun state(context: Context): State {
        if (!OverlayDiagnostics.hasGoogleSession()) return State.OUT
        val prefs = ThemePreferences.prefs(context)
        return if (prefs.contains(ENDED) && prefs.getInt(ENDED, 0) == mark()) State.ENDED else State.IN
    }

    fun isIn(context: Context) = state(context) == State.IN

    /** What Google's page turned out to be: see feed_kind.js. */
    fun saw(context: Context, kind: String) {
        val prefs = ThemePreferences.prefs(context)
        if (kind.startsWith("signed out") && OverlayDiagnostics.hasGoogleSession()) prefs.edit().putInt(ENDED, mark()).apply()
        else if (prefs.contains(ENDED) && (kind.contains("signed in") || kind.startsWith("stories"))) prefs.edit().remove(ENDED).apply()
    }
}
