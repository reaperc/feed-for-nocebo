package com.custom.glassdiscover.mine

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.webkit.WebResourceResponse
import com.custom.glassdiscover.diagnostics.OverlayDiagnostics
import com.custom.glassdiscover.theme.Looks
import com.custom.glassdiscover.theme.Modes
import com.custom.glassdiscover.theme.ThemePreferences
import com.custom.glassdiscover.theme.Tones
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.util.concurrent.Callable
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/** The My feed tab: a page of our own, filled with weather and the stories of the person's sites. */
class MyFeed(private val context: Context, private val runInPage: (String) -> Unit, private val onDone: () -> Unit, private val onWeather: () -> Unit = {}, private val onSetup: (String) -> Unit = {}, private val onOpen: (android.content.Intent) -> Unit = {}) {
    val sites = MySites(context, PageReader(context)::read)
    val weather = Weather(context)
    private val daily = Daily(context)
    private val counts = Countdowns(context)
    val recap = Recap(context)
    private val widgets = Widgets(context)
    private val interests = Interests(context)
    private val caughtUp = CaughtUp(context)
    private val headlines by lazy { com.custom.glassdiscover.read.Headlines(context, { job -> work { job() } }, ::tell) }
    @Volatile private var onScreen = false
    @Volatile private var lastShown: List<JSONObject> = emptyList()

    /** Whether the person is looking at My feed. Only what they could see counts for the line that says where they stopped. */
    fun looking(now: Boolean) {
        if (onScreen == now) return
        onScreen = now
        main.removeCallbacks(goOn)
        if (now) main.postDelayed(goOn, 60_000L)
        headlines.looking(now)
        val shown = lastShown
        work { if (now) caughtUp.seen(shown) else caughtUp.left() }
    }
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
        headlines.fresh()
        show(first = true)
        refresh(force = false)
    }

    /** What the page sends. Only our own page can, and it only sends what the person pressed or typed. */
    fun ask(what: String, value: String) {
        when (what) {
            "backup", "list", "modes", "widgets", "calendar", "interests" -> onSetup(what)
            "keep" -> work { sites.own(value); main.post { show() } }
            "podcast" -> work({ tell("podcasts", "none") }) { val found = FindPodcast.named(value); main.post { tell("podcasts", found ?: "none") } }
            "alert" -> {
                val how = runCatching { JSONObject(value) }.getOrNull() ?: return
                val id = how.optString("id")
                if (!how.optBoolean("on") || Alerts.allowed(context)) work { if (how.optBoolean("on")) sites.own(id); Alerts.set(context, id, how.optBoolean("on")); main.post { show() } }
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
            "person", "project" -> work({ tell("followed", JSONObject().put("w", what).put("how", "BROKE")) }) {
                val feed = if (what == "person") People.person(value) else People.project(value)
                if (feed != null) follow(what, feed)
                else {
                    val found = if (what == "person") People.named(value) else People.projects(value)
                    main.post { tell("people", JSONObject().put("w", what).put("found", found ?: JSONObject.NULL)) }
                }
            }
            "follow" -> {
                val how = runCatching { JSONObject(value) }.getOrNull() ?: return
                if (People.kind(how.optString("u")).isNotEmpty() && Net.allowed(how.optString("u"))) work({ tell("followed", how.put("how", "BROKE")) }) { follow(how.optString("w"), how.optString("u")) }
            }
            "english" -> {
                val links = runCatching { org.json.JSONArray(value) }.getOrNull() ?: return
                val now = lastShown
                work { val said = sites.languages(); main.post { headlines.want((0 until minOf(links.length(), 200)).map { links.optString(it) }, now.associateBy { it.optString("u") }, said) } }
            }
            "language" -> runCatching { JSONObject(value) }.getOrNull()?.let { headlines.pressed(it.optString("do"), it.optString("l")) }
            "remove" -> work { leaveOut(context, sites, value); main.post { show() } }
            "town" -> work { val found = weather.find(value); main.post { tell("towns", found ?: "none") } }
            "place" -> {
                runCatching { weather.choose(JSONObject(value)) }
                work { weather.refresh(force = true); main.post { show() } }
                refreshWidgets(force = true)
            }
            "no_weather" -> { weather.forget(); show() }
            "count" -> { runCatching { counts.put(JSONObject(value)) }; show() }
            "count_gone" -> { counts.remove(value); show() }
            "recap_away" -> { recap.putAway(); show() }
            "recap_clear" -> { recap.clear(); show() }
            "daily_away" -> { daily.putAway(); show() }
            "unit" -> { weather.switchUnit(); show() }
            "fold" -> { Widgets.fold(context, value.removePrefix("-"), !value.startsWith("-")) }
            "widget_order" -> Widgets.move(context, value.split(','))
            "event" -> Agenda.open(value)?.let(onOpen)
            "note" -> { runCatching { widgets.notes.put(JSONObject(value)) }; tellWidgets() }
            "note_gone" -> { if (value == "done") widgets.notes.removeDone() else widgets.notes.remove(value.removePrefix("id:")); tellWidgets() }
            "city" -> work({ tell("cities", "none") }) { val found = Clocks.find(value); main.post { tell("cities", found ?: "none") } }
            "clock" -> { runCatching { widgets.clocks.add(JSONObject(value)) }; tellWidgets() }
            "clock_gone" -> { runCatching { widgets.clocks.remove(JSONObject(value)) }; tellWidgets() }
            "league" -> { widgets.scores.turn(value); tellWidgets(); refreshWidgets(force = false) }
            "google_scores" -> { widgets.scores.turnGoogle(value); tellWidgets() }
            "team_find" -> work({ tell("teams", "none") }) { val found = widgets.scores.find(value); main.post { tell("teams", found ?: "none") } }
            "team" -> { runCatching { widgets.scores.follow(JSONObject(value)) }; tellWidgets(); refreshWidgets(force = false) }
            "team_gone" -> { widgets.scores.leave(value); tellWidgets() }
            "team_alert" -> {
                val how = runCatching { JSONObject(value) }.getOrNull() ?: return
                if (!how.optBoolean("on") || Alerts.allowed(context)) work { ScoreAlerts.set(context, how.optString("id"), how.optBoolean("on")); main.post { tellWidgets() } }
                else {
                    Alerts.waitFor(context, ScoreAlerts.WAITS + how.optString("id"))
                    onSetup("alerts")
                }
            }
            "show_find" -> work({ tell("shows", "none") }) { val found = widgets.shows.find(value); main.post { tell("shows", found ?: "none") } }
            "show" -> { runCatching { widgets.shows.follow(JSONObject(value)) }; tellWidgets(); refreshWidgets(force = false) }
            "show_gone" -> { value.toIntOrNull()?.let(widgets.shows::leave); tellWidgets() }
            "show_alert" -> {
                val how = runCatching { JSONObject(value) }.getOrNull() ?: return
                if (!how.optBoolean("on") || Alerts.allowed(context)) work { widgets.shows.alert(how.optInt("id"), how.optBoolean("on")); main.post { tellWidgets() } }
                else {
                    Alerts.waitFor(context, Shows.WAITS + how.optInt("id"))
                    onSetup("alerts")
                }
            }
            "pair", "pair_gone", "pair_turn" -> value.split('/').takeIf { it.size == 2 }?.let { (from, to) ->
                when (what) { "pair" -> widgets.rates.add(from, to); "pair_gone" -> widgets.rates.remove(from, to); else -> widgets.rates.turn(from, to) }
                tellWidgets()
                if (what == "pair") refreshWidgets(force = false)
            }
        }
    }

    /** Away from the screen's own thread. */
    private fun follow(what: String, feed: String) {
        val how = sites.follow(feed)
        val new = if (how == MySites.Added.OK) sites.list().lastOrNull() else null
        main.post {
            tell("followed", JSONObject().put("w", what).put("how", how.name))
            if (new != null) show { tell("arrived", new.id) }
        }
    }

    /** Every tab shows the weather in the top bar, so it is kept fresh there too. Only with a town set. */
    fun refreshWeather() {
        if (weather.townName().isEmpty()) return
        work { weather.refresh(force = false); main.post(onWeather) }
    }

    /** The widgets that ask a service each have a job of their own, so a slow one holds up neither the stories nor the others. */
    private fun refreshWidgets(force: Boolean) = widgets.jobs(force).forEach { job -> work { if (job()) main.post { tellWidgets() } } }

    private fun tellWidgets() = work { val now = widgets.forPage(); if (onScreen) ScoreAlerts.seen(context); main.post { tell("widgets", now) } }

    /** While a game is on and the person looks at My feed, its score goes on by itself. Asked every minute, and the widget itself knows when it's time. */
    private val goOn = object : Runnable {
        override fun run() {
            if (!onScreen) return
            if (Widgets.isOn(context, Widgets.Kind.SCORES)) work { if (widgets.scores.refresh(false)) main.post { tellWidgets() } }
            main.postDelayed(this, 60_000L)
        }
    }

    /** The feed was opened again: the calendar, and what has grown old. */
    fun lookAtWidgets() { tellWidgets(); refreshWidgets(force = false) }

    /** Looks among the kept stories, away from the screen's own thread. */
    fun episode(link: String, then: (com.custom.glassdiscover.listen.Podcast.Episode?) -> Unit) = work({ then(null) }) {
        val found = sites.episode(link)
        main.post { then(found) }
    }

    /** Headlines that Discover showed, for Learn my interests. New topics come now and then, and are there the next time the feed loads. */
    fun learn(titles: List<String>) = work { interests.shown(titles); interests.turn(sites) }
    fun learnOpened(title: String) = work { interests.opened(title) }

    /** For the end of Discover: what is kept here now. Sites that are due are read for the next time. */
    fun storiesForDiscover(then: (String) -> Unit) {
        if (sites.list().isEmpty()) return then("[]")
        work {
            val all = sites.stories()
            val some = org.json.JSONArray((0 until all.length()).map { all.getJSONObject(it) }.filter { !it.has("p") }.take(80)).toString()
            main.post { then(some) }
            sites.list().forEach { site -> runCatching { sites.refresh(site, force = false) } }
        }
    }

    /** For One mixed feed: the newest from each site in turn, and the same news only once. Not what has no place among Discover's stories. */
    fun storiesToMix(then: (String) -> Unit) {
        if (sites.list().isEmpty()) return then("[]")
        work {
            val all = sites.stories(mixed = true)
            val some = (0 until all.length()).map { all.getJSONObject(it) }.filter { !it.has("a") && !it.has("p") && !it.optBoolean("w") && System.currentTimeMillis() - it.optLong("d") < MIX_MS }
            SameStory.mark(some)
            val told = HashSet<Int>()
            val out = org.json.JSONArray(some.filter { !it.has("k") || told.add(it.optInt("k")) }.take(80)).toString()
            main.post { then(out) }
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
        refreshWidgets(force)
        reading = true
        tell("busy", true)
        work({ reading = false; tell("busy", false); onDone() }) {
            val sky = readers.submit(Callable { weather.refresh(force) })
            val day = readers.submit { runCatching { daily.refresh() } }
            val each = all.map { site -> site to readers.submit(Callable { sites.refresh(site, force) }) }
            val failed = each.filter { !runCatching { it.second.get() }.getOrDefault(false) }.map { it.first.title }
            runCatching { interests.turn(sites) }
            val skyOk = runCatching { sky.get() }.getOrDefault(false)
            runCatching { day.get() }
            OverlayDiagnostics.recordMyFeed(context, "sites=${all.size} failed=${failed.size} weather=${if (weather.forPage() == null) "off" else if (skyOk) "ok" else "failed"} stories=${all.joinToString(",") { held(it) }}")
            main.post {
                reading = false
                show {
                    tell("busy", false)
                    if (failed.isNotEmpty() && !com.custom.glassdiscover.theme.FeedOptions.isConnected(context)) tell("offline", true) else tell("failed", org.json.JSONArray(failed))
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

    private fun onPhone(stories: org.json.JSONArray) = org.json.JSONArray(Offline(context).here((0 until stories.length()).map { stories.getJSONObject(it).optString("u") }))

    /** Something more was saved, or removed. Only the marks change. */
    fun savedMore() = work { val now = onPhone(sites.stories()); main.post { tell("phone", now) } }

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
            val stories = arranged()
            lastShown = (0 until stories.length()).map { stories.getJSONObject(it) }
            if (onScreen) caughtUp.seen(lastShown)
            Alerts.seen(context, sites)
            val data = JSONObject().put("sites", sites.forPage()).put("stories", stories).put("heard", heard(stories)).put("phone", onPhone(stories)).put("off", !com.custom.glassdiscover.theme.FeedOptions.isConnected(context))
                .put("weather", weather.forPage() ?: JSONObject.NULL).put("first", first).put("lead", Modes.first(context)).put("mode", Modes.now(context)?.let { context.getString(it.title) }.orEmpty()).put("daily", daily.forPage() ?: JSONObject.NULL).put("widgets", widgets.forPage())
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

    /** The stories in their order for this time of day, and those that tell the same marked. */
    private fun arranged(): org.json.JSONArray {
        val stories = inOrder()
        return org.json.JSONArray(caughtUp.arrange((0 until stories.length()).map { stories.getJSONObject(it) }))
    }

    private fun inOrder(): org.json.JSONArray {
        val stories = sites.stories()
        val first = Modes.first(context)
        val oneCard = com.custom.glassdiscover.theme.FeedOptions.isOn(context, com.custom.glassdiscover.theme.FeedOptions.ONE_CARD)
        if (first.isEmpty() && !oneCard) return stories
        val all = (0 until stories.length()).map { stories.getJSONObject(it) }
        if (oneCard) SameStory.mark(all)
        return org.json.JSONArray(Modes.arrange(all, first, sites.list().associate { it.id to "${it.title} ${it.group}" }, YouTube::isVideo))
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
        headlines.destroy()
        jobs.shutdownNow()
        readers.shutdownNow()
        main.removeCallbacksAndMessages(null)
    }

    companion object {
        /** Takes a site off the list for good. A topic that was found by itself must not come back, either. */
        fun leaveOut(context: Context, sites: MySites, id: String) {
            sites.list().firstOrNull { it.id == id && it.auto }?.let { Topics.of(it.feed) }?.let { Interests.never(context, it) }
            sites.remove(id)
        }

        private const val MIX_MS = 5 * 86_400_000L
        private const val VIEW = com.custom.glassdiscover.theme.Modes.VIEW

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

        /** A picture that was saved for the way without a connection, or null to get it from its site. */
        fun savedPicture(context: Context, request: android.webkit.WebResourceRequest): WebResourceResponse? {
            if (request.isForMainFrame || request.method != "GET" || request.url?.scheme != "https") return null
            val (bytes, type) = Offline(context).picture(request.url.toString()) ?: return null
            return WebResourceResponse(type, null, 200, "OK", mapOf("Cache-Control" to "no-store"), ByteArrayInputStream(bytes))
        }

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
