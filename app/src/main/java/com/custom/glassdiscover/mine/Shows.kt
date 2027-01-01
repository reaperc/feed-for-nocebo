package com.custom.glassdiscover.mine

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobScheduler
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.custom.glassdiscover.R
import com.custom.glassdiscover.theme.ThemePreferences
import com.custom.glassdiscover.web.Now
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.time.LocalDate
import java.time.LocalTime
import java.time.OffsetDateTime
import java.time.ZoneId

/**
 * The TV shows that the person follows, and when the next episode of each one comes. All of it is from TVmaze, which is
 * free for everybody and only hears which shows are asked for. An alert is a thing of its own for each show.
 */
class Shows(private val context: Context) {
    /** [id]: TVmaze's number for it. */
    class Show(val id: Int, val name: String, val image: String, val link: String, val alert: Boolean = false) {
        fun json(): JSONObject = JSONObject().put("id", id).put("n", name).put("i", image).put("u", link).put("alert", alert)
    }

    private val kept = Kept(context, KEPT)

    // ---- what the person follows -------------------------------------------------------------

    fun list(): List<Show> = runCatching { JSONArray(ThemePreferences.prefs(context).getString(SHOWS, "[]")) }.getOrDefault(JSONArray())
        .let { a -> (0 until minOf(a.length(), MOST)).mapNotNull { show(a.optJSONObject(it)) } }.distinctBy { it.id }

    private fun show(one: JSONObject?): Show? {
        val id = one?.optInt("id") ?: 0
        val name = words(one?.optString("n").orEmpty())
        if (id <= 0 || name.isEmpty()) return null
        return Show(id, name, picture(one!!.optString("i")), page(one.optString("u")), one.optBoolean("alert"))
    }

    private fun write(all: List<Show>) = ThemePreferences.prefs(context).edit().putString(SHOWS, JSONArray(all.take(MOST).map { it.json() }).toString()).commit()

    fun follow(one: JSONObject): Boolean = synchronized(LOCK) {
        val new = show(one) ?: return false
        val now = list()
        if (now.any { it.id == new.id }) return true
        now.size < MOST && write(now + new)
    }

    fun leave(id: Int) {
        synchronized(LOCK) { write(list().filter { it.id != id }) }
        plan(context)
    }

    fun alert(id: Int, on: Boolean) {
        synchronized(LOCK) { write(list().map { if (it.id == id) Show(it.id, it.name, it.image, it.link, on) else it }) }
        // What came out before is no news
        if (on) tell(context, silent = true)
        plan(context)
    }

    fun save(): JSONArray = JSONArray(list().map { it.json() })
    fun merge(more: JSONArray?) {
        if (more == null) return
        synchronized(LOCK) {
            val here = list()
            write(here + (0 until minOf(more.length(), MOST)).mapNotNull { show(more.optJSONObject(it)) }.filter { new -> here.none { it.id == new.id } })
        }
        plan(context)
    }

    // ---- asking ------------------------------------------------------------------------------

    /** Shows with such a name. Null when there was no answer. */
    fun find(typed: String): JSONArray? {
        val asked = Topics.clean(typed)
        if (asked.isEmpty()) return JSONArray()
        return runCatching {
            val answer = Net.get("$API/search/shows?q=" + URLEncoder.encode(asked, "UTF-8"))
            if (answer.code != 200) return null
            val all = JSONArray(String(answer.body, Charsets.UTF_8))
            JSONArray((0 until minOf(all.length(), 8)).mapNotNull { i ->
                val one = all.optJSONObject(i)?.optJSONObject("show") ?: return@mapNotNull null
                val show = show(JSONObject().put("id", one.optInt("id")).put("n", text(one, "name")).put("i", one.optJSONObject("image")?.let { text(it, "medium") }.orEmpty()).put("u", text(one, "url"))) ?: return@mapNotNull null
                show.json().put("of", listOf(text(one, "premiered").take(4), on(one), if (text(one, "status") == "Ended") "ended" else "").filter { it.isNotEmpty() }.joinToString(" \u00b7 "))
            })
        }.getOrNull()
    }

    private fun on(show: JSONObject) = words((show.optJSONObject("network") ?: show.optJSONObject("webChannel"))?.let { text(it, "name") }.orEmpty()).take(40)

    /**
     * Asks about the shows that are due, a few at a time, since TVmaze only takes so many questions in ten seconds. True
     * when something is new.
     */
    fun refresh(force: Boolean): Boolean {
        val all = list()
        if (all.isEmpty()) return false
        val now = Now.ms()
        val data = synchronized(LOCK) { kept.data() ?: JSONObject() }
        val due = all.filter { s ->
            val had = data.optJSONObject(s.id.toString()) ?: return@filter true
            val age = now - had.optLong("tried")
            // Once an episode is out, the next one may be known soon
            val fresh = if (had.optBoolean("bad")) AGAIN else if (force) SOON else if (had.optJSONObject("next")?.let { now > start(it) } == true) AGAIN else FRESH
            age !in 0 until fresh
        }.sortedBy { data.optJSONObject(it.id.toString())?.optLong("tried") ?: 0L }.take(AT_ONCE)
        if (due.isEmpty()) return false
        var bad = 0
        val new = HashMap<String, JSONObject>()
        for (s in due) {
            val answer = runCatching { Net.get("$API/shows/${s.id}?embed=nextepisode") }.getOrNull()
            val told = answer?.takeIf { it.code == 200 }?.let { runCatching { JSONObject(String(it.body, Charsets.UTF_8)) }.getOrNull() }
            val had = data.optJSONObject(s.id.toString()) ?: JSONObject()
            if (told == null) { bad++; new[s.id.toString()] = had.put("tried", now).put("bad", true); if (answer?.code == 429 || bad > 2) break else continue }
            val next = told.optJSONObject("_embedded")?.optJSONObject("nextepisode")?.let(::episode)
            val last = had.optJSONObject("next")?.takeIf { now >= start(it) } ?: had.optJSONObject("last")
            new[s.id.toString()] = JSONObject().put("tried", now).put("at", now).put("on", on(told)).put("over", text(told, "status") == "Ended").apply { if (next != null) put("next", next); if (last != null) put("last", last) }
        }
        synchronized(LOCK) {
            val there = kept.data() ?: JSONObject()
            val out = JSONObject()
            // Only of shows that are still followed
            list().forEach { s -> (new[s.id.toString()] ?: there.optJSONObject(s.id.toString()))?.let { out.put(s.id.toString(), it) } }
            kept.good(out)
        }
        plan(context)
        return true
    }

    private fun text(from: JSONObject, name: String) = if (from.isNull(name)) "" else from.optString(name)

    /** "d": the moment it starts. Streaming services only name a day, which stands as "day". */
    private fun episode(e: JSONObject): JSONObject? {
        val day = text(e, "airdate").takeIf { runCatching { LocalDate.parse(it) }.isSuccess } ?: return null
        val at = if (text(e, "airtime").isEmpty()) null else runCatching { OffsetDateTime.parse(text(e, "airstamp")).toInstant().toEpochMilli() }.getOrNull()
        return JSONObject().put("e", words(text(e, "name"))).put("s", e.optInt("season")).put("no", e.optInt("number")).put("u", page(text(e, "url"))).put("min", e.optInt("runtime")).apply { if (at != null) put("d", at) else put("day", day) }
    }

    /** What the page draws: the soonest first, and those without a date last. */
    fun forPage(): JSONObject {
        val data = kept.data()
        val all = list().map { s ->
            val one = data?.optJSONObject(s.id.toString())
            s.json().apply {
                if (one == null || !one.has("at")) put("waits", true).put("bad", one?.optBoolean("bad") == true)
                else for (k in listOf("next", "last", "on", "over")) if (one.has(k)) put(k, one.get(k))
            }
        }
        return JSONObject().put("most", MOST).put("list", JSONArray(all.sortedBy { it.optJSONObject("next")?.let(::start) ?: if (it.optBoolean("over")) Long.MAX_VALUE else Long.MAX_VALUE - 1 }))
    }

    fun report(): String = "${list().size} alerts:${list().count { it.alert }} ${kept.report()}"

    companion object {
        const val KEPT = "widget_shows"
        const val SHOWS = "shows"
        const val MOST = 40
        const val JOB = 25
        /** In front of a show's number, where a website's would be: see [Alerts.waitFor]. */
        const val WAITS = "show:"
        private const val TOLD = "shows_told"
        private const val CHANNEL = "new_episodes"
        private const val API = "https://api.tvmaze.com"
        private const val AT_ONCE = 15
        private const val MINUTE = 60_000L
        private const val AGAIN = Kept.HOUR
        private const val SOON = 10 * MINUTE
        private const val FRESH = 12 * Kept.HOUR
        private const val RECENT = 36 * Kept.HOUR
        /** When a day without a time is told. */
        private val MORNING: LocalTime = LocalTime.of(9, 0)
        private val LOCK = Any()

        private fun words(text: String) = text.replace(Regex("[\\s\\p{Cntrl}]+"), " ").trim().take(120)
        private fun picture(url: String) = url.takeIf { it.matches(Regex("https://static\\.tvmaze\\.com/[\\w./-]{4,300}")) }.orEmpty()
        private fun page(url: String) = url.takeIf { it.matches(Regex("https://www\\.tvmaze\\.com/[\\w./-]{4,300}")) }.orEmpty()

        /** When an episode counts as out, on this phone's clock. */
        private fun start(e: JSONObject): Long = if (e.has("d")) e.optLong("d") else runCatching { LocalDate.parse(e.optString("day")).atTime(MORNING).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli() }.getOrDefault(Long.MAX_VALUE)

        // ---- alerts --------------------------------------------------------------------------

        private fun key(show: Show, e: JSONObject) = "${show.id}/${e.optInt("s")}/${e.optInt("no")}"
        private fun told(context: Context): List<String> = runCatching { JSONArray(ThemePreferences.prefs(context).getString(TOLD, "[]")) }.getOrDefault(JSONArray()).let { a -> (0 until a.length()).map { a.optString(it) } }

        /** Asks Android for the next look: when an episode starts, and otherwise once a day, because dates move. */
        fun plan(context: Context) {
            val app = context.applicationContext ?: context
            val jobs = app.getSystemService(JobScheduler::class.java) ?: return
            val shows = Shows(app)
            val on = shows.list().filter { it.alert }
            if (on.isEmpty() || !Alerts.allowed(app)) return jobs.cancel(JOB)
            val now = Now.ms()
            val data = shows.kept.data()
            val had = told(app)
            val next = on.mapNotNull { s -> data?.optJSONObject(s.id.toString())?.optJSONObject("next")?.takeIf { key(s, it) !in had }?.let(::start) }.filter { now - it < RECENT }.minOrNull()
            val wait = minOf(maxOf((next ?: Long.MAX_VALUE) - now, if (next != null && next <= now) 5 * MINUTE else 0L), 24 * Kept.HOUR)
            val at = if (Quiet.now(app)) maxOf(wait, Quiet.untilEnd(app)) else wait
            jobs.schedule(JobInfo.Builder(JOB, ComponentName(app, Alerts.Look::class.java)).setMinimumLatency(at).setOverrideDeadline(at + 15 * MINUTE).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).build())
        }

        /** Away from the screen's own thread. */
        fun look(context: Context) {
            if (!Quiet.now(context)) {
                tell(context)
                // A date that moved a little may be now
                if (Shows(context).refresh(false)) tell(context)
            }
            plan(context)
        }

        private fun tell(context: Context, silent: Boolean = false) = synchronized(LOCK) {
            val shows = Shows(context)
            val data = shows.kept.data() ?: return@synchronized
            val had = told(context)
            val now = Now.ms()
            val out = shows.list().filter { it.alert }.flatMap { s -> listOf("last", "next").mapNotNull { data.optJSONObject(s.id.toString())?.optJSONObject(it) }.map { s to it } }
                .filter { (s, e) -> now >= start(e) && key(s, e) !in had }.distinctBy { (s, e) -> key(s, e) }
            if (out.isEmpty()) return@synchronized
            ThemePreferences.prefs(context).edit().putString(TOLD, JSONArray((had + out.map { (s, e) -> key(s, e) }).takeLast(200)).toString()).commit()
            if (!silent) out.filter { (_, e) -> now - start(e) < RECENT }.forEach { (s, e) -> notice(context, s, e, data.optJSONObject(s.id.toString())?.optString("on").orEmpty()) }
        }

        private fun notice(context: Context, show: Show, e: JSONObject, on: String) {
            if (!Alerts.allowed(context)) return
            val manager = context.getSystemService(NotificationManager::class.java)!!
            manager.createNotificationChannel(NotificationChannel(CHANNEL, context.getString(R.string.shows_channel), NotificationManager.IMPORTANCE_DEFAULT))
            val which = if (e.optInt("no") > 0) context.getString(R.string.shows_episode, e.optInt("s"), e.optInt("no")) else context.getString(R.string.shows_special)
            val words = listOf(context.getString(if (e.has("d")) R.string.shows_now else R.string.shows_today, which), e.optString("e"), on).filter { it.isNotEmpty() }.joinToString(" \u00b7 ")
            val page = e.optString("u").ifEmpty { show.link }.ifEmpty { "https://www.tvmaze.com/shows/${show.id}" }
            val open = Intent(Intent.ACTION_VIEW, Uri.parse(page)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            manager.notify("show" + show.id, 1, Notification.Builder(context, CHANNEL).setSmallIcon(R.drawable.ic_play).setContentTitle(show.name).setContentText(words).setStyle(Notification.BigTextStyle().bigText(words))
                .setWhen(start(e)).setShowWhen(true).setAutoCancel(true)
                .setContentIntent(PendingIntent.getActivity(context, show.id, open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)).build())
        }
    }
}
