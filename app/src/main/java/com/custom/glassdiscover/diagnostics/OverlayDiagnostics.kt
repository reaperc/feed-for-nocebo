package com.custom.glassdiscover.diagnostics

import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.webkit.CookieManager
import android.webkit.WebView
import com.custom.glassdiscover.BuildConfig
import com.custom.glassdiscover.bridge.Launcher
import com.custom.glassdiscover.theme.FeedOptions
import com.custom.glassdiscover.theme.ThemePreferences
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class DiagnosticsSnapshot(
    val lastBindTs: Long,
    val lastBindComponent: String,
    val lastBindApiVer: Int,
    val lastAttachTs: Long,
    val lastAttachMethod: String,
    val lastAttachOk: Boolean,
    val lastWindowType: String,
    val lastScrollTs: Long,
    val lastDiscoverCards: Int,
    val lastError: String
)

object OverlayDiagnostics {
    private const val PREFS_NAME = "nocebo_feed_diagnostics"
    private const val KEY_BIND_TS = "last_bind_ts"
    private const val KEY_BIND_CMP = "last_bind_cmp"
    private const val KEY_BIND_API = "last_bind_api"
    private const val KEY_ATTACH_TS = "last_attach_ts"
    private const val KEY_ATTACH_METHOD = "last_attach_method"
    private const val KEY_ATTACH_OK = "last_attach_ok"
    private const val KEY_WINDOW_TYPE = "last_window_type"
    private const val KEY_SCROLL_TS = "last_scroll_ts"
    private const val KEY_DISCOVER_CARDS = "last_discover_cards"
    private const val KEY_LAST_PAGE = "last_page"
    private const val KEY_PAGE_LANGUAGE = "page_language"
    private const val KEY_DISCOVER_SWITCH = "discover_switch"
    private const val KEY_LAST_ERROR = "last_error"

    private const val SCROLL_WRITE_THROTTLE_MS = 10_000L
    const val LAUNCHER_PACKAGE = Launcher.PACKAGE

    @Volatile
    private var lastScrollWriteMs = 0L

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun recordBind(context: Context, component: String?, apiVer: Int) {
        prefs(context).edit()
            .putLong(KEY_BIND_TS, System.currentTimeMillis())
            .putString(KEY_BIND_CMP, component.orEmpty())
            .putInt(KEY_BIND_API, apiVer)
            .apply()
    }

    fun recordAttachResult(
        context: Context,
        method: String,
        ok: Boolean,
        windowType: String,
        error: String? = null
    ) {
        val editor = prefs(context).edit()
            .putLong(KEY_ATTACH_TS, System.currentTimeMillis())
            .putString(KEY_ATTACH_METHOD, method)
            .putBoolean(KEY_ATTACH_OK, ok)
            .putString(KEY_WINDOW_TYPE, windowType)
        if (ok) {
            editor.remove(KEY_LAST_ERROR)
        } else if (!error.isNullOrBlank()) {
            editor.putString(KEY_LAST_ERROR, error.take(180))
        }
        editor.apply()
    }

    fun recordError(context: Context, error: String) {
        prefs(context).edit()
            .putString(KEY_LAST_ERROR, error.take(180))
            .apply()
    }

    fun recordSwipe(context: Context) {
        val now = System.currentTimeMillis()
        if (now - lastScrollWriteMs < SCROLL_WRITE_THROTTLE_MS) return
        lastScrollWriteMs = now
        prefs(context).edit()
            .putLong(KEY_SCROLL_TS, now)
            .apply()
    }

    fun recordDiscoverCardCount(context: Context, count: Int) {
        prefs(context).edit()
            .putInt(KEY_DISCOVER_CARDS, count)
            .apply()
    }

    /** Keeps only the site and path. Everything after them could hold account details. */
    fun recordPage(context: Context, url: String?) {
        val uri = url?.let(Uri::parse) ?: return
        val host = uri.host ?: return
        prefs(context).edit().putString(KEY_LAST_PAGE, (host + uri.path.orEmpty()).take(80)).apply()
    }

    fun recordPageLanguage(context: Context, lang: String?) {
        val tag = lang?.trim('"')?.takeIf { it.matches(Regex("[A-Za-z]{2,3}(-[A-Za-z0-9]{2,8})*")) } ?: return
        prefs(context).edit().putString(KEY_PAGE_LANGUAGE, tag).apply()
    }

    /** The last few page loads and why, to tell a real reload from a page that only moves. */
    fun recordLoad(context: Context, reason: String) {
        val old = prefs(context).getString("loads", "").orEmpty().split("; ").filter { it.isNotEmpty() }
        val now = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())
        prefs(context).edit().putString("loads", (old + "$now $reason").takeLast(6).joinToString("; ")).apply()
    }

    /** Only counts. The names of the sites stay out. */
    fun recordMyFeed(context: Context, counts: String) {
        prefs(context).edit().putString("my_feed", counts.take(400)).apply()
    }

    /** Each change of the list of sites: when, why, and how many there were before and after. */
    fun recordSites(context: Context, change: String) {
        val old = prefs(context).getString("sites_log", "").orEmpty().split("; ").filter { it.isNotEmpty() }
        val now = SimpleDateFormat("MM-dd HH:mm", Locale.US).format(Date())
        prefs(context).edit().putString("sites_log", (old + "$now $change").takeLast(8).joinToString("; ")).apply()
    }

    /** An error in the app itself: its kind and the place in the code, and nothing that a site sent. */
    fun recordTrouble(context: Context, e: Throwable) {
        val at = e.stackTrace.firstOrNull { it.className.startsWith("com.custom.") }?.let { "${it.className.substringAfterLast('.')}:${it.lineNumber}" } ?: "?"
        val now = SimpleDateFormat("MM-dd HH:mm:ss", Locale.US).format(Date())
        prefs(context).edit().putString("trouble", "$now ${e.javaClass.simpleName}${if (e is LinkageError) " " + e.message.orEmpty().take(80) else ""} at $at").apply()
    }

    /** How the last video went, without its name. */
    fun recordVideo(context: Context, how: String) = prefs(context).edit().putString("video", how).apply()

    /** How the last episode went, never which one. */
    fun recordPodcast(context: Context, how: String) = prefs(context).edit().putString("podcast", how.take(60)).apply()
    fun recordRadio(context: Context, how: String) = prefs(context).edit().putString("radio", how.take(120)).apply()
    fun recordOffline(context: Context, how: String) = prefs(context).edit().putString("offline", how.take(120)).apply()
    fun recordHomeWidget(context: Context, how: String) = prefs(context).edit().putString("home_widget", how.take(120)).apply()
    fun recordInterests(context: Context, how: String) = prefs(context).edit().putString("interests", how.take(120)).apply()
    fun recordAlerts(context: Context, how: String) = prefs(context).edit().putString("alerts_last", how.take(120)).apply()

    /** Why adding a site worked or not: codes and sizes, never its name. */
    fun recordLastAdd(context: Context, how: String) {
        prefs(context).edit().putString("last_add", how.take(120)).apply()
    }

    /** How the last article went, without its name or address. */
    /** Whether Android let the status bar go. */
    fun recordStatusBar(context: Context, how: String) = prefs(context).edit().putString("status_bar", how.take(60)).apply()
    fun recordReading(context: Context, how: String) = prefs(context).edit().putString("reading", how).apply()

    /** What came of the last translation, and for which languages. Never of which story. */
    fun recordTranslating(context: Context, how: String) = prefs(context).edit().putString("translating", how.take(120)).apply()

    /** The same for headlines: how many, how long it took, and from which language. */
    fun recordHeadlines(context: Context, how: String) = prefs(context).edit().putString("headlines", how.take(120)).apply()

    /** What came of the last swipe on a story. Never which story. */
    fun recordStorySwipe(context: Context, what: String) = prefs(context).edit().putString("story_swipe", what.take(40)).apply()

    fun recordTabBar(context: Context, state: String) {
        prefs(context).edit().putString("tab_bar", state.take(40)).apply()
    }

    fun recordMorePage(context: Context, result: String) {
        prefs(context).edit().putString("more_page", result.take(40)).apply()
    }

    /** What kind of page Google sent, for the visible page and the one behind it. Only our own words and counts. */
    fun recordGoogle(context: Context, where: String, what: String) {
        val old = prefs(context).getString("google", "").orEmpty().split("; ").filter { it.isNotEmpty() }
        val now = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())
        prefs(context).edit().putString("google", (old + "$now $where $what").takeLast(10).joinToString("; ")).apply()
    }

    fun recordMoreStories(context: Context, counts: String) {
        if (!counts.matches(Regex("[a-z0-9=. ]{1,140}"))) return
        prefs(context).edit().putString("more_stories", counts).apply()
    }

    /** Only counts, such as "stories=10 shared=10 hidden=1". */
    fun recordStoryTools(context: Context, counts: String) {
        if (!counts.matches(Regex("[a-z0-9= ]{1,60}"))) return
        prefs(context).edit().putString("story_tools", counts).apply()
    }

    fun recordDiscoverSwitch(context: Context, state: String) {
        prefs(context).edit().putString(KEY_DISCOVER_SWITCH, state).apply()
    }

    /** Only says whether a Google session exists, never whose. */
    fun hasGoogleSession(): Boolean {
        val cookies = CookieManager.getInstance().getCookie("https://www.google.com").orEmpty()
        return cookies.contains("SID=") || cookies.contains("SAPISID=")
    }

    private fun webViewVersion(): String =
        runCatching { WebView.getCurrentWebViewPackage()?.let { "${it.packageName} ${it.versionName}" } }
            .getOrNull() ?: "unknown"

    fun snapshot(context: Context): DiagnosticsSnapshot {
        val p = prefs(context)
        return DiagnosticsSnapshot(
            lastBindTs = p.getLong(KEY_BIND_TS, 0L),
            lastBindComponent = p.getString(KEY_BIND_CMP, "").orEmpty(),
            lastBindApiVer = p.getInt(KEY_BIND_API, -1),
            lastAttachTs = p.getLong(KEY_ATTACH_TS, 0L),
            lastAttachMethod = p.getString(KEY_ATTACH_METHOD, "").orEmpty(),
            lastAttachOk = p.getBoolean(KEY_ATTACH_OK, false),
            lastWindowType = p.getString(KEY_WINDOW_TYPE, "").orEmpty(),
            lastScrollTs = p.getLong(KEY_SCROLL_TS, 0L),
            lastDiscoverCards = p.getInt(KEY_DISCOVER_CARDS, -1),
            lastError = p.getString(KEY_LAST_ERROR, "").orEmpty()
        )
    }

    fun isBatteryUnrestricted(context: Context): Boolean {
        val pm = context.applicationContext.getSystemService(Context.POWER_SERVICE) as? PowerManager
            ?: return true
        return pm.isIgnoringBatteryOptimizations(context.packageName)
    }

    fun getLauncherVersion(context: Context): String? {
        return try {
            val info = context.packageManager.getPackageInfo(LAUNCHER_PACKAGE, 0)
            "${info.versionName} (${if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) info.longVersionCode else @Suppress("DEPRECATION") info.versionCode})"
        } catch (_: Exception) {
            null
        }
    }

    fun formatTimestamp(ts: Long): String {
        if (ts <= 0L) return "never"
        return SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date(ts))
    }

    fun buildSummary(context: Context): String {
        val snap = snapshot(context)
        val canDraw = Settings.canDrawOverlays(context)
        val batteryOk = isBatteryUnrestricted(context)
        val launcherVer = getLauncherVersion(context) ?: "not detected"
        val themeMode = ThemePreferences.getThemeMode(context).key
        val resolvedTheme = if (ThemePreferences.isDarkResolved(context)) "dark" else "light"
        val feedSource = ThemePreferences.getFeedSource(context).key
        val cardsText = if (snap.lastDiscoverCards >= 0) snap.lastDiscoverCards.toString() else "unknown"

        return buildString {
            appendLine("${Launcher.APP} (unofficial) diagnostics")
            appendLine("App: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
            appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL}")
            appendLine("Android: ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})")
            appendLine("${Launcher.NAME}: $launcherVer")
            appendLine("Feed source: $feedSource")
            appendLine("Last Discover cards: $cardsText")
            appendLine("Story buttons: ${prefs(context).getString("story_tools", null) ?: "none yet"}")
            appendLine("Options: ${FeedOptions.ALL.joinToString(" ") { it.key.removePrefix("opt_") + "=" + FeedOptions.get(context, it) }} hidden_list=${FeedOptions.hidden(context).size}")
            appendLine("My feed: ${prefs(context).getString("my_feed", null) ?: "not opened yet"} (now: sites=${com.custom.glassdiscover.mine.MySites(context).list().size} town=${if (com.custom.glassdiscover.mine.Weather(context).townName().isEmpty()) "no" else "yes"})")
            appendLine("Changes to the list: ${prefs(context).getString("sites_log", null) ?: "none yet"}")
            appendLine("Trouble in the app: ${prefs(context).getString("trouble", null) ?: "none"}")
            appendLine("Read later: ${com.custom.glassdiscover.mine.ReadLater(context).list().size} saved; for subscribers: ${com.custom.glassdiscover.read.Paid.count(context)}; reading view: ${prefs(context).getString("reading", null) ?: "not used yet"}; translating: to ${com.custom.glassdiscover.read.Languages.target(context)}, ${com.custom.glassdiscover.read.Languages.kept(context).size} on the phone, last ${prefs(context).getString("translating", null) ?: "not used yet"}; headlines: ${if (!com.custom.glassdiscover.read.Headlines.isOn(context)) "off" else "${com.custom.glassdiscover.read.Headlines.count(context)} known, left alone ${com.custom.glassdiscover.read.Headlines.skipped(context)}, last ${prefs(context).getString("headlines", null) ?: "not used yet"}"}; status bar: ${prefs(context).getString("status_bar", null) ?: "not hidden yet"}; highlights: ${com.custom.glassdiscover.read.Highlights(context).list().size}; backup: ${com.custom.glassdiscover.theme.Backup.state(context)?.let { if (it.lost) "can't be reached" else if (it.stays) "kept up to date" else "saved once" } ?: "none"}")
            appendLine("Last video: ${prefs(context).getString("video", null) ?: "none"}")
            appendLine("Last podcast: ${prefs(context).getString("podcast", null) ?: "none"}, now ${com.custom.glassdiscover.listen.Podcast.state}")
            appendLine("Learn my interests: ${if (com.custom.glassdiscover.mine.Interests.isOn(context)) prefs(context).getString("interests", null) ?: "on, nothing yet" else "off"}")
            appendLine("Alerts: on=${com.custom.glassdiscover.mine.Alerts.on(context).size} allowed=${com.custom.glassdiscover.mine.Alerts.allowed(context)}${if (com.custom.glassdiscover.mine.Quiet.isOn(context)) " quiet=${com.custom.glassdiscover.mine.Quiet.now(context)} waiting=${com.custom.glassdiscover.mine.Quiet.waiting(context)}" else ""} last=${prefs(context).getString("alerts_last", null) ?: "none"}")
            appendLine("My radio: ${prefs(context).getString("radio", null) ?: "not used yet"}, now ${com.custom.glassdiscover.listen.Radio.state}, in line: ${com.custom.glassdiscover.listen.UpNext(context).list().size}")
            appendLine("Home screen widget: ${com.custom.glassdiscover.home.HomeWidget.ids(context).size.let { if (it == 0) "none" else "$it, last ${prefs(context).getString("home_widget", null) ?: "not yet"}" }}")
            appendLine("Offline: ${prefs(context).getString("offline", null) ?: "nothing yet"}")
            appendLine("Newest on GitHub: ${com.custom.glassdiscover.web.Updates.forDiagnostics(context)}")
            appendLine("Last site added: ${prefs(context).getString("last_add", null) ?: "none"}")
            appendLine("Look: ${com.custom.glassdiscover.theme.Looks.let { l -> l.chosen(context, com.custom.glassdiscover.theme.ThemePreferences.isDarkResolved(context)).id }} ${ThemePreferences.getThemeMode(context).key}")
            appendLine("Last swipe on a story: ${prefs(context).getString("story_swipe", null) ?: "none yet"}, hidden=${com.custom.glassdiscover.mine.ReadStories.hidden(context).count()}, tabs=${FeedOptions.tabOrder(context).joinToString(",") { it.key + if (FeedOptions.shows(context, it)) "" else " hidden" }}")
            appendLine("Tab bar: ${prefs(context).getString("tab_bar", null) ?: "not yet"}")
            appendLine("More stories: ${prefs(context).getString("more_stories", null) ?: "not yet"} (page: ${prefs(context).getString("more_page", null) ?: "none"})")
            appendLine("Google's answers: ${prefs(context).getString("google", null) ?: "none yet"}")
            appendLine("Kept on the phone: ${com.custom.glassdiscover.web.MoreStories.kept(context).also { it.open(context) }.count()} stories; Google is left alone for ${com.custom.glassdiscover.web.MoreStories.pace(context).resting(com.custom.glassdiscover.web.Now.ms()) / 60_000} min")
            appendLine("Last page loads: ${prefs(context).getString("loads", null) ?: "none"}")
            appendLine("Last page: ${prefs(context).getString(KEY_LAST_PAGE, null) ?: "none"}")
            appendLine("Language: phone ${Locale.getDefault().toLanguageTag()}, page ${prefs(context).getString(KEY_PAGE_LANGUAGE, null) ?: "unknown"}")
            appendLine("Signed in to Google: ${com.custom.glassdiscover.web.GoogleAccount.state(context).let { if (it == com.custom.glassdiscover.web.GoogleAccount.State.IN) "yes" else if (it == com.custom.glassdiscover.web.GoogleAccount.State.OUT) "no" else "no, Google ended it" }}")
            appendLine("Google's Discover switch: ${prefs(context).getString(KEY_DISCOVER_SWITCH, null) ?: "not checked yet"}")
            appendLine("Web view: ${webViewVersion()}")
            appendLine("Widgets: ${com.custom.glassdiscover.mine.Widgets.report(context)}")
            appendLine("Morning and night: ${com.custom.glassdiscover.theme.Modes.let { m -> if (!m.isOn(context)) "off" else "now ${m.now(context)?.key ?: "neither"}, " + com.custom.glassdiscover.theme.Modes.Mode.values().joinToString(", ") { "${it.key} ${m.from(context, it)}-${m.to(context, it)} ${m.lookOf(context, it).ifEmpty { "usual" }}" } }}")
            appendLine("Theme: $themeMode (resolved: $resolvedTheme)")
            appendLine("Overlay permission: ${if (canDraw) "granted" else "DENIED"}")
            appendLine("Battery unrestricted: ${if (batteryOk) "yes" else "NO (optimized)"}")
            appendLine("Last bind: ${formatTimestamp(snap.lastBindTs)} cmp=${snap.lastBindComponent.ifBlank { "none" }} flags=${snap.lastBindApiVer}")
            appendLine("Last attach: ${formatTimestamp(snap.lastAttachTs)} method=${snap.lastAttachMethod.ifBlank { "none" }} ok=${snap.lastAttachOk} type=${snap.lastWindowType.ifBlank { "none" }}")
            appendLine("Last swipe: ${formatTimestamp(snap.lastScrollTs)}")
            append("Last error: ${snap.lastError.ifBlank { "none" }}")
        }
    }
}
