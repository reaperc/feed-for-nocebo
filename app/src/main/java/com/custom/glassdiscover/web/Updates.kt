package com.custom.glassdiscover.web

import android.content.Context
import android.net.ConnectivityManager
import com.custom.glassdiscover.BuildConfig
import com.custom.glassdiscover.mine.Net
import com.custom.glassdiscover.theme.FeedOptions
import com.custom.glassdiscover.theme.ThemePreferences
import org.json.JSONObject
import java.util.concurrent.Executors

/**
 * Asks GitHub once a day which version is the newest, and remembers the answer. It sends nothing about the person or
 * the phone. By itself it only shows a notice: fetching and installing is [Updater]'s, and starts with a tap.
 */
object Updates {
    /** The app's repository, by its number, so that it is still found under another name. */
    private const val LATEST = "https://api.github.com/repositories/1510766613/releases/latest"
    private const val HOME = "https://github.com/reaperc/feed-for-nocebo"
    private const val DAY_MS = 86_400_000L
    private const val NEXT = "update_next"
    private const val ASKED = "update_asked"
    private const val FOUND = "update_found"
    private const val PAGE = "update_page"
    private const val FILE = "update_file"
    private const val SIZE = "update_size"
    private const val SUM = "update_sum"
    private const val PASSED = "update_passed"
    private const val HAD = "update_had"
    private const val MOST = 60_000_000L
    private val PAGES = Regex("https://github\\.com/[\\w.-]+/[\\w.-]+/releases/tag/[\\w.%-]+")
    private val FILES = Regex("https://github\\.com/[\\w.-]+/[\\w.-]+/releases/download/[\\w.%-]+/[\\w.%-]+\\.apk")
    private val SUMS = Regex("sha256:([0-9a-f]{64})")
    private val asker = Executors.newSingleThreadExecutor()

    /** [file] is null when the release has no app file, or more than one and none by its usual name. */
    class Newer(val version: Int, val page: String, val file: String?, val size: Long, val sum: String?)

    enum class Answer { NEWER, CURRENT, NO_CONNECTION, NO_ANSWER, ODD }

    /** Calls [then] on another thread, and only when it asked and there was an answer. */
    fun check(context: Context, then: () -> Unit = {}) {
        val app = context.applicationContext ?: context
        if (!FeedOptions.isOn(app, FeedOptions.UPDATES)) return
        val prefs = ThemePreferences.prefs(app)
        val now = Now.ms()
        val next = prefs.getLong(NEXT, 0)
        if (now < next && next - now <= DAY_MS) return
        // First, so that a failure can't lead to many tries
        prefs.edit().putLong(NEXT, now + DAY_MS).apply()
        asker.execute { if (ask(app).let { it == Answer.NEWER || it == Answer.CURRENT }) then() }
    }

    /** By hand, whenever the person wants, also with the notice off. Calls [then] on another thread, always. */
    fun checkNow(context: Context, then: (Answer) -> Unit) {
        val app = context.applicationContext ?: context
        asker.execute { then(ask(app)) }
    }

    private fun ask(app: Context): Answer {
        if (app.getSystemService(ConnectivityManager::class.java)?.activeNetwork == null) return Answer.NO_CONNECTION
        val answer = runCatching { Net.get(LATEST) }.getOrNull() ?: return Answer.NO_ANSWER
        if (answer.code != 200) return Answer.NO_ANSWER
        return runCatching { read(app, JSONObject(String(answer.body, Charsets.UTF_8))) }.getOrDefault(Answer.ODD)
    }

    private fun read(app: Context, latest: JSONObject): Answer {
        if (latest.optBoolean("draft") || latest.optBoolean("prerelease")) return Answer.ODD
        val page = latest.optString("html_url")
        val version = number(latest.optString("tag_name")) ?: return Answer.ODD
        if (!PAGES.matches(page)) return Answer.ODD
        val now = Now.ms()
        val edit = ThemePreferences.prefs(app).edit().putLong(NEXT, now + DAY_MS).putLong(ASKED, now).putInt(FOUND, version).putString(PAGE, page)
            .remove(FILE).remove(SIZE).remove(SUM)
        appFile(latest, page, version)?.let { edit.putString(FILE, it.optString("browser_download_url")).putLong(SIZE, it.optLong("size")).putString(SUM, sum(it)) }
        edit.apply()
        return if (version > BuildConfig.VERSION_CODE) Answer.NEWER else Answer.CURRENT
    }

    /** Release files are added by hand, so one may be missing or have another name. It has to lie on the very release. */
    private fun appFile(latest: JSONObject, page: String, version: Int): JSONObject? {
        val all = latest.optJSONArray("assets") ?: return null
        val place = page.substringBefore("/releases/tag/") + "/releases/download/"
        val apps = (0 until all.length()).mapNotNull { all.optJSONObject(it) }.filter {
            val link = it.optString("browser_download_url")
            link.startsWith(place) && FILES.matches(link) && it.optLong("size") in 1..MOST && it.optString("state", "uploaded") == "uploaded"
        }
        return apps.firstOrNull { it.optString("name") == "feed-for-nocebo-unofficial-$version.apk" } ?: apps.singleOrNull()
    }

    private fun sum(file: JSONObject): String? = SUMS.matchEntire(file.optString("digest"))?.groupValues?.get(1)

    /** 17 from "V17", "v17", "17" or "1.0.3-unofficial.17", and 41 from "V41" or "V4.1". Versions before 4.0 only know the first kind. */
    fun number(tag: String): Int? =
        Regex("^[vV]?(\\d{1,4})\\.(\\d)$").find(tag.trim())?.let { it.groupValues[1].toInt() * 10 + it.groupValues[2].toInt() + BuildConfig.NAMED_FROM }?.takeIf { it >= 40 } ?: (Regex("unofficial[.-](\\d{1,6})$").find(tag) ?: Regex("^[vV]?(\\d{1,6})$").find(tag.trim()))?.groupValues?.get(1)?.toIntOrNull()

    /** What people call a version. Until 39 that was its number. From 40 on, 40 is 4.0, 41 is 4.1, and 50 is 5.0. */
    @JvmOverloads
    fun name(version: Int = BuildConfig.VERSION_CODE): String = if (version < 40) "$version" else (version - BuildConfig.NAMED_FROM).let { "${it / 10}.${it % 10}" }

    /** The newer version as far as the app knows, whether or not it may give notice of it. */
    fun known(context: Context): Newer? {
        val prefs = ThemePreferences.prefs(context)
        val version = prefs.getInt(FOUND, 0)
        val page = prefs.getString(PAGE, null) ?: return null
        if (version <= BuildConfig.VERSION_CODE || !PAGES.matches(page)) return null
        return Newer(version, page, prefs.getString(FILE, null)?.takeIf { FILES.matches(it) }, prefs.getLong(SIZE, 0), prefs.getString(SUM, null))
    }

    /** The newer version, or null when this one is as new or newer, or the notice is off. */
    fun newer(context: Context): Newer? = if (FeedOptions.isOn(context, FeedOptions.UPDATES)) known(context) else null

    /** For the notice in the feed, which "Not now" takes away until the version after that one. */
    fun toShow(context: Context): Newer? = newer(context)?.takeIf { it.version > ThemePreferences.prefs(context).getInt(PASSED, 0) }

    fun pass(context: Context, version: Int) = ThemePreferences.prefs(context).edit().putInt(PASSED, version).apply()

    /** True once, the first time that the feed opens after an update. */
    fun justUpdated(context: Context): Boolean {
        val prefs = ThemePreferences.prefs(context)
        val had = prefs.getInt(HAD, 0)
        if (had == BuildConfig.VERSION_CODE) return false
        prefs.edit().putInt(HAD, BuildConfig.VERSION_CODE).apply()
        return had in 1 until BuildConfig.VERSION_CODE && FeedOptions.isOn(context, FeedOptions.UPDATES)
    }

    /** When GitHub last answered, or 0. */
    fun askedAt(context: Context): Long = ThemePreferences.prefs(context).getLong(ASKED, 0)

    /** The project's page, where GitHub last said it is. */
    fun home(context: Context): String = ThemePreferences.prefs(context).getString(PAGE, null)?.takeIf { PAGES.matches(it) }?.substringBefore("/releases/tag/") ?: HOME

    fun forDiagnostics(context: Context): String = ThemePreferences.prefs(context).getInt(FOUND, 0).let { if (it == 0) "not known yet" else "version ${name(it)} ($it)" } +
        (if (known(context)?.let { it.file == null } == true) ", without an app file" else "") + (if (FeedOptions.isOn(context, FeedOptions.UPDATES)) "" else ", the notice is off") +
        "; last update: ${ThemePreferences.prefs(context).getString(Updater.LOG, null) ?: "none"}"
}
