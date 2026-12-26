package com.custom.glassdiscover.mine

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.webkit.WebResourceResponse
import com.custom.glassdiscover.diagnostics.OverlayDiagnostics
import com.custom.glassdiscover.theme.Looks
import com.custom.glassdiscover.theme.ThemePreferences
import com.custom.glassdiscover.theme.Tones
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.util.concurrent.Callable
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/** The My feed tab: a page of our own, filled with weather and the stories of the person's sites. */
class MyFeed(private val context: Context, private val runInPage: (String) -> Unit, private val onDone: () -> Unit, private val onWeather: () -> Unit = {}, private val onSetup: (String) -> Unit = {}) {
    val sites = MySites(context, PageReader(context)::read)
    val weather = Weather(context)
    private val daily = Daily(context)
    private val counts = Countdowns(context)
    val recap = Recap(context)
    private val main = Handler(Looper.getMainLooper())
    private val jobs: ExecutorService = Executors.newCachedThreadPool()
    private val readers: ExecutorService = Executors.newFixedThreadPool(4)
    private var reading = false
    private var again = false

    /** The person tapped the weather in the top bar, so show the whole forecast. */
    var openForecast = false
    private var asked = 0
    private var shown = 0

    /** The page is there: show what was read last time at once, then look for news. */
    fun opened() {
        show(first = true)
        refresh(force = false)
    }

    /** What the page sends. Only our own page can, and it only sends what the person pressed or typed. */
    fun ask(what: String, value: String) {
        when (what) {
            "backup", "list" -> onSetup(what)
            "podcast" -> work({ tell("podcasts", "none") }) { val found = FindPodcast.named(value); main.post { tell("podcasts", found ?: "none") } }
            "alert" -> {
                val how = runCatching { JSONObject(value) }.getOrNull() ?: return
                val id = how.optString("id")
                if (!how.optBoolean("on") || Alerts.allowed(context)) work { Alerts.set(context, id, how.optBoolean("on")); main.post { show() } }
                else {
                    // Only one of the app's own screens can ask Android for this
                    Alerts.waitFor(context, id)
                    onSetup("alerts")
                }
            }
            "group" -> work { JSONObject(value).let { sites.group(it.optString("id"), it.optString("name")) }; main.post { show() } }
            "view" -> ThemePreferences.prefs(context).edit().putString(VIEW, value.take(40)).apply()
            "again" -> show(first = true)
            "add" -> work({ tell("added", "BROKE") }) {
                val how = sites.add(value)
                val new = if (how == MySites.Added.OK) sites.list().lastOrNull() else null
                main.post {
                    tell("added", how.name)
                    if (new != null) show { tell("arrived", new.id) }
                }
            }
            "topic" -> work({ tell("topic", "BROKE") }) {
                val how = sites.addTopic(value)
                val new = if (how == MySites.Added.OK) sites.list().lastOrNull() else null
                main.post {
                    tell("topic", how.name)
                    if (new != null) show { tell("arrived", new.id) }
                }
            }
            "remove" -> work { sites.remove(value); main.post { show() } }
            "town" -> work { val found = weather.find(value); main.post { tell("towns", found ?: "none") } }
            "place" -> {
                runCatching { weather.choose(JSONObject(value)) }
                work { weather.refresh(force = true); main.post { show() } }
            }
            "no_weather" -> { weather.forget(); show() }
            "count" -> { runCatching { counts.put(JSONObject(value)) }; show() }
            "count_gone" -> { counts.remove(value); show() }
            "recap_away" -> { recap.putAway(); show() }
            "recap_clear" -> { recap.clear(); show() }
            "daily_away" -> { daily.putAway(); show() }
            "unit" -> { weather.switchUnit(); show() }
        }
    }

    /** Every tab shows the weather in the top bar, so it is kept fresh there too. Only with a town set. */
    fun refreshWeather() {
        if (weather.townName().isEmpty()) return
        work { weather.refresh(force = false); main.post(onWeather) }
    }

    /** Looks among the kept stories, away from the screen's own thread. */
    fun episode(link: String, then: (com.custom.glassdiscover.listen.Podcast.Episode?) -> Unit) = work({ then(null) }) {
        val found = sites.episode(link)
        main.post { then(found) }
    }

    /** For the end of Discover: what is kept here now. Sites that are due are read for the next time. */
    fun storiesForDiscover(then: (String) -> Unit) {
        if (sites.list().isEmpty()) return then("[]")
        work {
            val all = sites.stories()
            val some = org.json.JSONArray((0 until minOf(all.length(), 80)).map { all.getJSONObject(it) }).toString()
            main.post { then(some) }
            sites.list().forEach { site -> runCatching { sites.refresh(site, force = false) } }
        }
    }

    /** For the search box on My feed and Read later. The answer comes on the main thread. */
    fun search(asked: String, then: (String) -> Unit) = work {
        val found = Search.find(context, sites, asked).toString()
        main.post { then(found) }
    }

    /** Looks at every kept file, so not on the screen's own thread. */
    fun refreshIfOld() = work { if (sites.isOld()) main.post { refresh(force = false) } }

    fun forecast() {
        openForecast = true
        show()
    }

    fun refresh(force: Boolean) {
        if (reading) {
            again = again || force
            return
        }
        val all = sites.list()
        reading = true
        tell("busy", true)
        work({ reading = false; tell("busy", false); onDone() }) {
            val sky = readers.submit(Callable { weather.refresh(force) })
            val day = readers.submit { runCatching { daily.refresh() } }
            val each = all.map { site -> site to readers.submit(Callable { sites.refresh(site, force) }) }
            val failed = each.filter { !runCatching { it.second.get() }.getOrDefault(false) }.map { it.first.title }
            val skyOk = runCatching { sky.get() }.getOrDefault(false)
            runCatching { day.get() }
            OverlayDiagnostics.recordMyFeed(context, "sites=${all.size} failed=${failed.size} weather=${if (weather.forPage() == null) "off" else if (skyOk) "ok" else "failed"} stories=${all.joinToString(",") { held(it) }}")
            main.post {
                reading = false
                show {
                    tell("busy", false)
                    tell("failed", org.json.JSONArray(failed))
                    onDone()
                }
                if (again) { again = false; refresh(force = true) }
            }
        }
    }

    /** How far the person got: for each episode on the page the seconds, or -1 once it is done. */
    private fun heard(stories: org.json.JSONArray): JSONObject {
        val out = JSONObject()
        val places = com.custom.glassdiscover.listen.Heard(context).all()
        if (places.isNotEmpty()) for (i in 0 until stories.length()) {
            val sound = stories.optJSONObject(i)?.optString("a").orEmpty()
            places[sound]?.takeIf { sound.isNotEmpty() }?.let { out.put(sound, if (it.done) -1 else it.at / 1000) }
        }
        return out
    }

    /** For Copy Diagnostics: a site's number of stories and the age of the newest, without its name. */
    private fun held(site: MySites.Site): String {
        val (count, newest) = sites.holds(site.id)
        val hours = (System.currentTimeMillis() - newest) / 3_600_000
        return if (count == 0) "0" else "$count(newest ${if (hours < 48) "${hours}h" else "${hours / 24}d"})"
    }

    /** Reads the kept stories away from the screen's own thread, and never shows an older answer last. */
    private fun show(first: Boolean = false, then: () -> Unit = {}) {
        val turn = ++asked
        work({ if (turn > shown) tell("broke", true); onWeather(); then() }) {
            val stories = sites.stories()
            Alerts.seen(context, sites)
            val data = JSONObject().put("sites", sites.forPage()).put("stories", stories).put("heard", heard(stories))
                .put("weather", weather.forPage() ?: JSONObject.NULL).put("first", first).put("daily", daily.forPage() ?: JSONObject.NULL)
                .put("counts", if (com.custom.glassdiscover.theme.FeedOptions.isOn(context, com.custom.glassdiscover.theme.FeedOptions.COUNTDOWNS)) counts.list() else JSONObject.NULL).put("recap", recap.forPage() ?: JSONObject.NULL)
                .put("view", ThemePreferences.prefs(context).getString(VIEW, "").orEmpty())
                .put("backup", com.custom.glassdiscover.theme.Backup.state(context)?.at ?: 0L)
            main.post {
                if (turn > shown) {
                    shown = turn
                    tell("show", data)
                }
                if (openForecast) {
                    openForecast = false
                    tell("forecast", true)
                }
                onWeather()
                then()
            }
        }
    }

    private fun tell(what: String, value: Any) = runInPage("window.__mine && window.__mine.$what(${JSONObject.wrap(value).let { if (it is String) JSONObject.quote(it) else it.toString() }})")

    /** Away from the screen's own thread. What goes wrong there is written down, and the page hears of it. */
    private fun work(failed: () -> Unit = {}, job: () -> Unit) {
        if (jobs.isShutdown) return
        jobs.execute {
            try {
                job()
            } catch (e: Throwable) {
                if (jobs.isShutdown) return@execute
                OverlayDiagnostics.recordTrouble(context, e)
                main.post(failed)
            }
        }
    }

    fun stop() {
        jobs.shutdownNow()
        readers.shutdownNow()
        main.removeCallbacksAndMessages(null)
    }

    companion object {
        private const val VIEW = "mine_view"

        /** Never looked up on the internet: the web view gets this page from the app itself. */
        const val HOST = "my-feed.invalid"
        const val URL = "https://$HOST/"

        /** Discover's stories that were kept on the phone, for when Google sends none. */
        const val KEPT = "kept"
        const val KEPT_URL = "https://$HOST/$KEPT"

        /** The stories that the person saved. */
        const val LATER = "later"
        const val LATER_URL = "https://$HOST/$LATER"
        fun isLater(url: String?): Boolean = url != null && (url == LATER_URL || url.startsWith("$LATER_URL#"))
        fun isKept(url: String?): Boolean = url != null && (url == KEPT_URL || url.startsWith("$KEPT_URL#"))
        private const val RULES = "default-src 'none'; img-src https: data:; style-src 'unsafe-inline'; base-uri 'none'; form-action 'none'; frame-ancestors 'none'"

        fun isPage(url: String?): Boolean = url != null && (url == URL || url.startsWith("$URL#"))

        fun page(context: Context, mainFrame: Boolean): WebResourceResponse {
            val look = Looks.current(context)
            val html = "<!doctype html><html lang=\"en\"><head><meta charset=\"utf-8\"><meta name=\"viewport\" content=\"width=device-width,initial-scale=1\">" +
                "<meta name=\"color-scheme\" content=\"${if (look.dark) "dark" else "light"}\"><meta name=\"referrer\" content=\"no-referrer\"><title>My feed</title><style>html,body{margin:0;background:${Tones.hex(look.page)}}</style></head><body></body></html>"
            val answer = WebResourceResponse("text/html", "utf-8", ByteArrayInputStream((if (mainFrame) html else "").toByteArray()))
            answer.setStatusCodeAndReasonPhrase(if (mainFrame) 200 else 404, if (mainFrame) "OK" else "Not found")
            answer.responseHeaders = mapOf("Content-Security-Policy" to RULES, "Cache-Control" to "no-store")
            return answer
        }
    }
}
