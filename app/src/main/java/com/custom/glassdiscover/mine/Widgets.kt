package com.custom.glassdiscover.mine

import android.content.Context
import com.custom.glassdiscover.R
import com.custom.glassdiscover.theme.FeedOptions
import com.custom.glassdiscover.theme.ThemePreferences
import com.custom.glassdiscover.web.Now
import org.json.JSONArray
import org.json.JSONObject

/** What stands above the stories on My feed: which widgets are on, in which order, and what each of them shows. */
class Widgets(private val context: Context) {
    /** The first four are older than the others. They stand in the order they always had. */
    enum class Kind(val key: String, val title: Int, val option: FeedOptions.Option) {
        WEATHER("weather", R.string.widget_weather, FeedOptions.W_WEATHER),
        COUNTDOWNS("counts", R.string.option_countdowns, FeedOptions.COUNTDOWNS),
        RECAP("recap", R.string.option_recap, FeedOptions.RECAP),
        DAILY("daily", R.string.option_daily, FeedOptions.DAILY),
        CALENDAR("calendar", R.string.widget_calendar, FeedOptions.W_CALENDAR),
        NOTES("notes", R.string.widget_notes, FeedOptions.W_NOTES),
        CLOCKS("clocks", R.string.widget_clocks, FeedOptions.W_CLOCKS),
        RATES("rates", R.string.widget_rates, FeedOptions.W_RATES),
        WORD("word", R.string.widget_word, FeedOptions.W_WORD),
        SUN("sun", R.string.widget_sun, FeedOptions.W_SUN),
        QUAKES("quakes", R.string.widget_quakes, FeedOptions.W_QUAKES),
        SCORES("scores", R.string.widget_scores, FeedOptions.W_SCORES),
        SHOWS("shows", R.string.widget_shows, FeedOptions.W_SHOWS)
    }

    private val agenda = Agenda(context)
    val notes = Notes(context)
    val clocks = Clocks(context)
    val rates = Rates(context)
    private val word = WordOfDay(context)
    private val sun = SunAir(context)
    private val quakes = Quakes(context)
    val scores = Scores(context)
    val shows = Shows(context)

    /** What the page draws. A widget that breaks is left out, and the others still show. */
    fun forPage(): JSONObject {
        val out = JSONObject().put("order", JSONArray(order(context).filter { isOn(context, it) }.map { it.key })).put("folded", JSONArray(folded(context).toList()))
            .put("town", Weather(context).townName()).put("h24", android.text.format.DateFormat.is24HourFormat(context))
        fun add(kind: Kind, what: () -> Any) { if (isOn(context, kind)) runCatching(what).onSuccess { out.put(kind.key, it) } }
        add(Kind.CALENDAR) { agenda.forPage() }
        add(Kind.NOTES) { notes.list() }
        add(Kind.CLOCKS) { clocks.list() }
        add(Kind.RATES) { rates.forPage() }
        add(Kind.WORD) { word.forPage() }
        add(Kind.SUN) { sun.forPage() }
        add(Kind.QUAKES) { quakes.forPage() }
        add(Kind.SCORES) { scores.forPage() }
        add(Kind.SHOWS) { shows.forPage() }
        return out
    }

    /** One job for each widget that asks a service and is on. True from a job means there's something new to show. */
    fun jobs(force: Boolean): List<() -> Boolean> = listOf(
        Kind.RATES to { rates.refresh(force) }, Kind.WORD to { word.refresh(force) },
        Kind.SUN to { sun.refresh(force) }, Kind.QUAKES to { quakes.refresh(force) }, Kind.SCORES to { scores.refresh(force) },
        Kind.SHOWS to { shows.refresh(force) }
    ).filter { isOn(context, it.first) }.map { it.second }

    companion object {
        private const val ORDER = "widget_order"
        private const val FOLDED = "widget_folded"

        fun order(context: Context): List<Kind> = orderFrom(ThemePreferences.prefs(context).getString(ORDER, "").orEmpty().split(','))

        /** Every widget exactly once, whatever the list holds. */
        fun orderFrom(keys: List<String>): List<Kind> = (keys.mapNotNull { key -> Kind.values().firstOrNull { it.key == key } } + Kind.values()).distinct()

        fun setOrder(context: Context, order: List<Kind>) = ThemePreferences.prefs(context).edit().putString(ORDER, order.joinToString(",") { it.key }).apply()

        /** From My feed, which only knows the widgets that are on. Those that are off keep their places. */
        fun move(context: Context, keys: List<String>) {
            val new = keys.mapNotNull { key -> Kind.values().firstOrNull { it.key == key } }.distinct().iterator()
            val moved = keys.toSet()
            setOrder(context, order(context).map { if (it.key in moved) new.next() else it })
        }

        fun reset(editor: android.content.SharedPreferences.Editor) { editor.remove(ORDER).remove(FOLDED) }

        /** The card of the day has more choices than two, and the last one is Off. */
        fun isOn(context: Context, kind: Kind): Boolean = if (kind == Kind.DAILY) FeedOptions.get(context, kind.option) != kind.option.labels.size - 1 else FeedOptions.isOn(context, kind.option)

        private fun folded(context: Context): Set<String> = ThemePreferences.prefs(context).getString(FOLDED, "").orEmpty().split(',').filter { it.isNotEmpty() }.toSet()

        /** Only the title of a folded widget shows. */
        fun fold(context: Context, key: String, on: Boolean) {
            if (Kind.values().none { it.key == key }) return
            ThemePreferences.prefs(context).edit().putString(FOLDED, (if (on) folded(context) + key else folded(context) - key).joinToString(",")).apply()
        }

        /** For Copy Diagnostics: only what is on and how many of each, never what is in them. */
        fun report(context: Context): String = order(context).joinToString(", ") { kind ->
            kind.key + "=" + if (!isOn(context, kind)) "off" else when (kind) {
                Kind.CALENDAR -> if (Agenda.allowed(context)) "on" else "not allowed"
                Kind.NOTES -> Notes(context).list().length().toString()
                Kind.CLOCKS -> Clocks(context).list().length().toString()
                Kind.RATES -> Rates(context).pairs().size.toString() + " " + Kept(context, Rates.KEPT).report()
                Kind.WORD -> Kept(context, WordOfDay.KEPT).report()
                Kind.SUN -> Kept(context, SunAir.KEPT).report()
                Kind.QUAKES -> Kept(context, Quakes.KEPT).report()
                Kind.SCORES -> Scores(context).report()
                Kind.SHOWS -> Shows(context).report()
                else -> "on"
            }
        }
    }
}

/** The last answer of a service, with the time it came, and when the app last tried. */
class Kept(private val context: Context, private val key: String) {
    private fun all(): JSONObject = runCatching { JSONObject(ThemePreferences.prefs(context).getString(key, "{}")!!) }.getOrDefault(JSONObject())
    private fun write(what: JSONObject) = ThemePreferences.prefs(context).edit().putString(key, what.toString()).apply()

    fun data(): JSONObject? = all().optJSONObject("data")
    /** When the last good answer came. */
    fun at(): Long = all().optLong("at")
    fun failed(): Boolean = all().optBoolean("failed")

    /** Whether to ask now: after [fresh] for a good answer, and after [again] for a bad one. The person can hurry a good one, but not more often than [again]. */
    fun due(fresh: Long, again: Long, force: Boolean): Boolean {
        val now = Now.ms()
        val all = all()
        val tried = all.optLong("tried")
        if (tried > now + HOUR) return true // the clock was wrong
        return now - tried >= if (all.optBoolean("failed") || force || !all.has("data")) again else fresh
    }

    fun good(data: JSONObject): Boolean = true.also { write(JSONObject().put("data", data).put("at", Now.ms()).put("tried", Now.ms())) }

    /** What was there stays, with its age. */
    fun bad(): Boolean = all().let { val news = !it.optBoolean("failed"); write(it.put("tried", Now.ms()).put("failed", true)); news }

    /** So that the next look asks again right away, as after another town. */
    fun forget() = ThemePreferences.prefs(context).edit().remove(key).apply()

    fun report(): String = all().let { if (!it.has("data")) if (it.has("tried")) "no answer yet" else "not asked yet" else "${(Now.ms() - it.optLong("at")) / 60_000} min old" + if (it.optBoolean("failed")) ", last try failed" else "" }

    companion object {
        const val HOUR = 3_600_000L
    }
}
