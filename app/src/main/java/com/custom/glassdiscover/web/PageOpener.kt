package com.custom.glassdiscover.web

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import com.custom.glassdiscover.theme.Looks
import com.custom.glassdiscover.theme.ThemePreferences

/** Opens a link outside the feed: in the app that it belongs to, or in the person's browser, in the way chosen for it: see [Ways]. */
object PageOpener {
    fun open(from: Context, link: Uri): Boolean = (link.scheme == "https" || link.scheme == "http") && (isVideo(link) && inItsOwnApp(from, link) || byWay(from, link))

    /** [name]: who wrote it, for a link of Google News, which doesn't tell its website. */
    fun byWay(from: Context, link: Uri, name: String = ""): Boolean = !isVideo(link) && Ways.isFull(from, link, name) && inFullBrowser(from, link) || inBrowser(from, link)

    fun isVideo(uri: Uri) = uri.host.orEmpty().lowercase().let { it == "youtu.be" || it == "youtube.com" || it.endsWith(".youtube.com") }

    /** YouTube videos, for example, open in the YouTube app. False when no app but a browser takes the link. */
    fun inItsOwnApp(from: Context, uri: Uri): Boolean = runCatching {
        from.startActivity(
            Intent(Intent.ACTION_VIEW, uri).addCategory(Intent.CATEGORY_BROWSABLE)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REQUIRE_NON_BROWSER or Intent.FLAG_ACTIVITY_REQUIRE_DEFAULT)
        )
    }.isSuccess

    /** The browser itself, with all its tabs and buttons, and not an app that claims the site's links. */
    fun inFullBrowser(from: Context, uri: Uri): Boolean = runCatching {
        from.startActivity(Intent(Intent.ACTION_VIEW, uri).addCategory(Intent.CATEGORY_BROWSABLE).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).setPackage(FeedOpener.defaultBrowser(from)))
    }.isSuccess

    fun inBrowser(from: Context, uri: Uri): Boolean {
        return try {
            val isDark = ThemePreferences.isDarkResolved(from)
            val barColor = Looks.current(from).page
            // Plain-intent form of a Chrome Custom Tab, so no AndroidX library is needed
            val intent = Intent(Intent.ACTION_VIEW, uri).apply {
                putExtras(Bundle().apply { putBinder("android.support.customtabs.extra.SESSION", null) })
                putExtra("android.support.customtabs.extra.TOOLBAR_COLOR", barColor)
                putExtra("android.support.customtabs.extra.TITLE_VISIBILITY", 1)
                putExtra("androidx.browser.customtabs.extra.NAVIGATION_BAR_COLOR", barColor)
                putExtra("androidx.browser.customtabs.extra.COLOR_SCHEME", if (isDark) 2 else 1)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                // Search results go to the browser, not to an app that claims Google's links
                if (isGoogleDomain(uri.host?.lowercase().orEmpty())) {
                    FeedOpener.browserPackage(from)?.let { setPackage(it) }
                }
            }
            from.startActivity(intent)
            true
        } catch (_: ActivityNotFoundException) {
            plainly(from, uri)
        }
    }

    fun plainly(from: Context, uri: Uri): Boolean {
        return try {
            val intent = Intent(Intent.ACTION_VIEW, uri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            from.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun isGoogleDomain(host: String): Boolean {
        return host == "www.google.com" ||
            host == "google.com" ||
            host == "m.google.com" ||
            host.matches(Regex("^(www\\.)?google\\.((co|com)\\.)?[a-z]{2}$"))
    }
}
