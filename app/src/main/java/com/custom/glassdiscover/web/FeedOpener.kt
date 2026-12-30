package com.custom.glassdiscover.web

import android.app.ActivityOptions
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import com.custom.glassdiscover.theme.FeedSource
import java.util.Locale

/** Opens Discover in the apps that Google shows it in: its own app, or the person's browser. */
object FeedOpener {
    const val GOOGLE_APP = "com.google.android.googlequicksearchbox"
    private const val BRAVE = "com.brave.browser"

    /**
     * Google offers Discover on its web page only for some languages, and an "English" phone in
     * Japan is not US English to Google. So ask for US English when the phone uses any English.
     */
    fun googleUrl(page: String): String {
        if (Locale.getDefault().language != "en") return page
        val hash = page.indexOf('#').let { if (it < 0) page.length else it }
        return page.substring(0, hash) + "?hl=en" + page.substring(hash)
    }

    fun languageHeaders(): Map<String, String> =
        if (Locale.getDefault().language == "en") mapOf("Accept-Language" to "en-US,en;q=0.9") else emptyMap()

    /** The one that the person chose in Android's settings. Without such a choice, the same as [browserPackage]. */
    fun defaultBrowser(context: Context): String? {
        val probe = Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com")).addCategory(Intent.CATEGORY_BROWSABLE)
        return context.packageManager.resolveActivity(probe, android.content.pm.PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName?.takeIf { it != "android" } ?: browserPackage(context)
    }

    /** Brave if it is installed, or else the phone's default browser. */
    fun browserPackage(context: Context): String? {
        val pm = context.packageManager
        if (runCatching { pm.getApplicationInfo(BRAVE, 0).enabled }.getOrDefault(false)) return BRAVE
        val probe = Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com")).addCategory(Intent.CATEGORY_BROWSABLE)
        return pm.resolveActivity(probe, 0)?.activityInfo?.packageName?.takeIf { it != "android" }
    }

    fun label(context: Context, source: FeedSource): String? {
        val pkg = if (source == FeedSource.GOOGLE_APP) GOOGLE_APP else browserPackage(context)
        val pm = context.packageManager
        return pkg?.let { runCatching { pm.getApplicationInfo(it, 0).takeIf { i -> i.enabled }?.loadLabel(pm)?.toString() }.getOrNull() }
    }

    fun intentFor(context: Context, source: FeedSource): Intent? = when (source) {
        FeedSource.GOOGLE_APP -> context.packageManager.getLaunchIntentForPackage(GOOGLE_APP)
            ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        FeedSource.BROWSER -> browserPackage(context)?.let { pkg ->
            // A custom tab: the browser's own sign-in and settings, without its address bar tools
            Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/")).setPackage(pkg)
                .putExtras(Bundle().apply { putBinder("android.support.customtabs.extra.SESSION", null) })
                .putExtra("android.support.customtabs.extra.TOOLBAR_COLOR", 0xFF000000.toInt())
                .putExtra("androidx.browser.customtabs.extra.NAVIGATION_BAR_COLOR", 0xFF000000.toInt())
                .putExtra("androidx.browser.customtabs.extra.COLOR_SCHEME", 2)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        else -> null
    }

    fun open(context: Context, source: FeedSource): Boolean {
        val intent = intentFor(context, source) ?: return false
        // The panel has already slid in, so the app appears under it without its own animation
        val quiet = ActivityOptions.makeCustomAnimation(context, 0, 0).toBundle()
        return runCatching { context.startActivity(intent, quiet) }.isSuccess
    }
}
