package com.custom.glassdiscover.web

import android.content.Context
import com.custom.glassdiscover.BuildConfig
import com.custom.glassdiscover.mine.Net
import com.custom.glassdiscover.theme.FeedOptions
import com.custom.glassdiscover.theme.ThemePreferences
import org.json.JSONObject
import java.util.concurrent.Executors

/**
 * Asks GitHub about once a week which version is the newest, and remembers the answer. It sends nothing about the
 * person or the phone, and never downloads or installs anything: a notice only opens the version's own page.
 */
object Updates {
    /** The app's repository, by its number, so that it is still found under another name. */
    private const val LATEST = "https://api.github.com/repositories/1510766613/releases/latest"
    private const val WEEK_MS = 7 * 86_400_000L
    private const val DAY_MS = 86_400_000L
    private const val NEXT = "update_next"
    private const val FOUND = "update_found"
    private const val PAGE = "update_page"
    private const val PASSED = "update_passed"
    private val PAGES = Regex("https://github\\.com/[\\w.-]+/[\\w.-]+/releases/tag/[\\w.%-]+")
    private val asker = Executors.newSingleThreadExecutor()

    class Newer(val version: Int, val page: String)

    /** Calls [then] on another thread, and only when it asked and there was an answer. */
    fun check(context: Context, then: () -> Unit = {}) {
        val app = context.applicationContext ?: context
        if (!FeedOptions.isOn(app, FeedOptions.UPDATES)) return
        val prefs = ThemePreferences.prefs(app)
        val now = Now.ms()
        val next = prefs.getLong(NEXT, 0)
        if (now < next && next - now <= WEEK_MS) return
        // First, so that a failure can't lead to many tries
        prefs.edit().putLong(NEXT, now + DAY_MS).apply()
        asker.execute {
            runCatching {
                val answer = Net.get(LATEST)
                if (answer.code != 200) return@runCatching
                val latest = JSONObject(String(answer.body, Charsets.UTF_8))
                if (latest.optBoolean("draft") || latest.optBoolean("prerelease")) return@runCatching
                val page = latest.optString("html_url")
                val version = number(latest.optString("tag_name")) ?: return@runCatching
                if (!PAGES.matches(page)) return@runCatching
                prefs.edit().putLong(NEXT, now + WEEK_MS).putInt(FOUND, version).putString(PAGE, page).apply()
                then()
            }
        }
    }

    /** 17 from "V17", "v17", "17" or "1.0.3-unofficial.17". */
    fun number(tag: String): Int? =
        (Regex("unofficial[.-](\\d{1,6})$").find(tag) ?: Regex("^[vV]?(\\d{1,6})$").find(tag.trim()))?.groupValues?.get(1)?.toIntOrNull()

    /** The newer version, or null when this one is as new or newer, or the notice is off. */
    fun newer(context: Context): Newer? {
        if (!FeedOptions.isOn(context, FeedOptions.UPDATES)) return null
        val prefs = ThemePreferences.prefs(context)
        val version = prefs.getInt(FOUND, 0)
        val page = prefs.getString(PAGE, null) ?: return null
        return if (version > BuildConfig.VERSION_CODE && PAGES.matches(page)) Newer(version, page) else null
    }

    /** For the notice in the feed, which "Not now" takes away until the version after that one. */
    fun toShow(context: Context): Newer? = newer(context)?.takeIf { it.version > ThemePreferences.prefs(context).getInt(PASSED, 0) }

    fun pass(context: Context, version: Int) = ThemePreferences.prefs(context).edit().putInt(PASSED, version).apply()

    fun forDiagnostics(context: Context): String = if (!FeedOptions.isOn(context, FeedOptions.UPDATES)) "not checked, the notice is off"
        else ThemePreferences.prefs(context).getInt(FOUND, 0).let { if (it == 0) "not known yet" else "version $it" }
}
