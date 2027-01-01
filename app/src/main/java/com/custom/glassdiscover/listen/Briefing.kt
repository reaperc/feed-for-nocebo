package com.custom.glassdiscover.listen

import android.content.Context
import com.custom.glassdiscover.R
import com.custom.glassdiscover.mine.Agenda
import com.custom.glassdiscover.mine.Hidden
import com.custom.glassdiscover.mine.MySites
import com.custom.glassdiscover.mine.SameStory
import com.custom.glassdiscover.mine.Weather
import com.custom.glassdiscover.mine.YouTube
import com.custom.glassdiscover.theme.FeedOptions
import com.custom.glassdiscover.web.Now
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * The briefing: the weather, the calendar, and the top headlines as one short text, for the voice that also reads
 * articles. It is written on the phone each time from what the app has anyway, and nothing of it is kept.
 */
object Briefing {
    private val HEADLINES = intArrayOf(5, 3, 10, 0)
    private const val WAIT_MS = 6_000L
    private const val NEWS_MS = 36 * 3_600_000L
    private const val MOST_EVENTS = 6
    private const val EVENING = 17

    private fun hour(): Int = Instant.ofEpochMilli(Now.ms()).atZone(ZoneId.systemDefault()).hour
    private fun today(): LocalDate = Instant.ofEpochMilli(Now.ms()).atZone(ZoneId.systemDefault()).toLocalDate()

    fun title(context: Context): String = context.getString(when (hour()) { in 4..11 -> R.string.brief_morning; in 12..16 -> R.string.brief_afternoon; else -> R.string.brief_evening })

    /** The whole text, or null when there is nothing to say. Asks the weather and the sites first, but not for long. Not for the main thread. */
    fun make(context: Context): JSONObject? {
        freshen(context)
        val parts = ArrayList<String>()
        if (FeedOptions.isOn(context, FeedOptions.BRIEF_WEATHER)) weather(context)?.let(parts::addAll)
        if (FeedOptions.isOn(context, FeedOptions.BRIEF_CALENDAR)) calendar(context)?.let(parts::addAll)
        headlines(context)?.let(parts::addAll)
        if (parts.isEmpty()) return null
        val day = today().format(DateTimeFormatter.ofPattern("EEEE, MMMM d", Locale.US))
        val now = hour()
        val hello = if (now in 4..11) "Good morning." else if (now in 12..16) "Good afternoon." else "Good evening."
        parts += if (now in 4 until EVENING) "That's your briefing. Have a good day." else "That's your briefing. Have a good evening."
        val blocks = JSONArray()
        parts.forEach { blocks.put(JSONObject().put("k", "p").put("r", JSONArray().put(JSONArray().put(it).put(0).put("")))) }
        return JSONObject().put("title", "$hello It's $day.").put("lang", "en").put("blocks", blocks)
    }

    private fun freshen(context: Context) {
        if (!FeedOptions.isConnected(context)) return
        val workers = Executors.newFixedThreadPool(4)
        val jobs = ArrayList<Callable<Boolean>>()
        if (FeedOptions.isOn(context, FeedOptions.BRIEF_WEATHER)) jobs += Callable { Weather(context).refresh(force = false) }
        if (count(context) > 0) { val sites = MySites(context); sites.list().forEach { jobs += Callable { sites.refresh(it, force = false) } } }
        runCatching { workers.invokeAll(jobs, WAIT_MS, TimeUnit.MILLISECONDS) }
        workers.shutdownNow()
    }

    private fun count(context: Context) = HEADLINES[FeedOptions.get(context, FeedOptions.BRIEF_NEWS)]

    // ---- the weather -------------------------------------------------------------------------

    /** Null without a town. */
    private fun weather(context: Context): List<String>? {
        val shown = Weather(context).forPage() ?: return null
        val town = shown.optString("town")
        val data = shown.optJSONObject("data") ?: return listOf("I couldn't get the weather for $town.")
        val f = shown.optBoolean("f")
        val out = ArrayList<String>()
        data.optJSONObject("current")?.let { now ->
            val t = now.optDouble("temperature_2m")
            if (t.isNaN()) return@let
            val feels = now.optDouble("apparent_temperature")
            val far = !feels.isNaN() && abs(degrees(feels, f) - degrees(t, f)) >= if (f) 7 else 4
            out += "In $town it's ${say(t, f)} and ${sky(now.optInt("weather_code", -1), now.optInt("is_day", 1) == 1)}" + if (far) ", but it feels like ${number(degrees(feels, f))}." else "."
        }
        val days = data.optJSONObject("daily")
        val here = Instant.ofEpochMilli(Now.ms()).atOffset(ZoneOffset.ofTotalSeconds(data.optInt("utc_offset_seconds").coerceIn(-64_800, 64_800)))
        val day = here.toLocalDate().let { if (here.hour >= EVENING) it.plusDays(1) else it }
        val at = days?.optJSONArray("time")?.let { all -> (0 until all.length()).firstOrNull { all.optString(it) == day.toString() } }
        if (days != null && at != null) {
            fun of(key: String) = days.optJSONArray(key)?.optDouble(at) ?: Double.NaN
            val high = of("temperature_2m_max")
            val low = of("temperature_2m_min")
            if (!high.isNaN() && !low.isNaN()) {
                val rain = of("precipitation_probability_max")
                val code = days.optJSONArray("weather_code")?.optInt(at, -1) ?: -1
                val wet = if (code in 71..77 || code in 85..86) "snow" else "rain"
                out += (if (here.hour >= EVENING) "Tomorrow" else "Today") + " will be ${sky(code, true)}, with a high of ${number(degrees(high, f))} and a low of ${number(degrees(low, f))}" +
                    if (rain.isNaN() || rain < 20) "." else ", and a ${rain.roundToInt()} percent chance of $wet."
            }
        }
        return out.ifEmpty { listOf("I couldn't get the weather for $town.") }
    }

    private fun degrees(celsius: Double, f: Boolean): Int = (if (f) celsius * 9 / 5 + 32 else celsius).roundToInt()
    private fun number(n: Int) = if (n < 0) "minus ${-n}" else "$n"
    private fun say(celsius: Double, f: Boolean) = degrees(celsius, f).let { "${number(it)} ${if (abs(it) == 1) "degree" else "degrees"}" }

    fun sky(code: Int, day: Boolean): String = when (code) {
        0 -> if (day) "sunny" else "clear"
        1 -> if (day) "mostly sunny" else "mostly clear"
        2 -> "partly cloudy"
        3 -> "cloudy"
        45, 48 -> "foggy"
        in 51..57 -> "drizzly"
        in 61..67, in 80..82 -> "rainy"
        in 71..77, 85, 86 -> "snowy"
        in 95..99 -> "stormy"
        else -> "dry"
    }

    // ---- the calendar ------------------------------------------------------------------------

    /** Null when the person hasn't allowed it. */
    private fun calendar(context: Context): List<String>? {
        val page = runCatching { Agenda(context).forPage() }.getOrNull()?.takeIf { it.optBoolean("allowed") } ?: return null
        val all = page.optJSONArray("events") ?: return null
        val events = (0 until all.length()).mapNotNull { all.optJSONObject(it) }.filter { it.optString("t").isNotEmpty() }
        val today = today()
        val late = hour() >= EVENING
        fun on(day: LocalDate) = events.filter { it.optString("on") == day.toString() }
        val out = ArrayList<String>()
        fun tell(list: List<JSONObject>, whenever: String) {
            if (list.isEmpty()) return
            out += (if (list.size == 1) "You have one thing on your calendar $whenever." else "You have ${list.size} things on your calendar $whenever.")
            list.take(MOST_EVENTS).forEach { out += event(context, it) }
            if (list.size > MOST_EVENTS) out += "And ${list.size - MOST_EVENTS} more."
        }
        val left = on(today)
        if (left.isEmpty()) out += if (late) "Nothing else is on your calendar today." else "Nothing is on your calendar today." else tell(left, if (late) "for the rest of today" else "today")
        if (late) on(today.plusDays(1)).let { if (it.isEmpty()) out += "Nothing is on your calendar tomorrow." else tell(it, "tomorrow") }
        return out
    }

    private fun event(context: Context, e: JSONObject): String {
        val name = e.optString("t").trimEnd('.', ' ')
        val where = e.optString("w").takeIf { it.isNotEmpty() && it.length <= 40 && !it.contains("://") }?.let { ", at ${it.trimEnd('.', ' ')}" }.orEmpty()
        return if (e.optBoolean("all")) "All day: $name." else if (e.optBoolean("now")) "Going on now, until ${clock(context, e.optLong("e"))}: $name$where." else "At ${clock(context, e.optLong("b"))}: $name$where."
    }

    private fun clock(context: Context, at: Long): String {
        val t = Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault())
        return t.format(DateTimeFormatter.ofPattern(if (android.text.format.DateFormat.is24HourFormat(context)) "HH:mm" else if (t.minute == 0) "h a" else "h:mm a", Locale.US))
    }

    // ---- the headlines -----------------------------------------------------------------------

    private fun headlines(context: Context): List<String>? {
        val many = count(context)
        if (many == 0) return null
        val stories = MySites(context).stories().let { all -> (0 until all.length()).map { all.getJSONObject(it) } }
        if (stories.isEmpty()) return null
        val top = top(stories, Hidden(context), many, Now.ms())
        if (top.isEmpty()) return listOf("There are no new headlines on My feed.")
        return listOf(if (top.size == 1) "Here's the top headline." else "Here are the top ${top.size} headlines.") + top.map { "From ${it.optString("s").ifEmpty { "My feed" }}: ${it.optString("t").trim().let { t -> if (t.last().isLetterOrDigit()) "$t." else t }}" }
    }

    /**
     * What several sites report comes first, and then the first story of each site, in the order of My feed. Videos,
     * episodes, posts, and comics have no headline to read out, and an English voice can't read some letters at all.
     */
    fun top(stories: List<JSONObject>, hidden: Hidden, many: Int, now: Long): List<JSONObject> {
        val can = stories.filter { s ->
            val title = s.optString("t").trim()
            title.isNotEmpty() && now - s.optLong("d") < NEWS_MS && !s.has("a") && s.optString("p") != com.custom.glassdiscover.mine.People.POST && !s.optBoolean("w") && !YouTube.isVideo(s.optString("u")) && readable(title) && !hidden.has(s)
        }.map { JSONObject(it.toString()) }
        SameStory.mark(can)
        val groups = can.filter { it.has("k") }.groupBy { it.optInt("k") }.values.sortedWith(compareByDescending<List<JSONObject>> { it.size }.thenByDescending { g -> g.maxOf { it.optLong("d") } })
        val out = ArrayList<JSONObject>()
        groups.take((many + 1) / 2).forEach { g -> out += g.maxByOrNull { it.optLong("d") }!! }
        val told = groups.flatten().toHashSet()
        val rest = can.filter { it !in told }
        val firsts = rest.distinctBy { it.optString("id").ifEmpty { it.optString("s") } }
        (firsts.filter { f -> out.none { it.optString("s") == f.optString("s") } } + firsts + rest).distinct().forEach { if (out.size < many) out += it }
        return out.take(many)
    }

    private fun readable(title: String): Boolean {
        val letters = title.count { it.isLetter() }.coerceAtLeast(1)
        return title.count { it.isLetter() && it <= '\u024F' } * 10 >= letters * 8
    }
}
