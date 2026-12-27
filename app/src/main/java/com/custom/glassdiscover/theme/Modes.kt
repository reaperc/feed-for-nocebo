package com.custom.glassdiscover.theme

import android.content.Context
import android.content.SharedPreferences
import com.custom.glassdiscover.R
import com.custom.glassdiscover.mine.MySites
import org.json.JSONObject
import java.util.Calendar

/**
 * Another look and other stories first in the morning and at night. Off until the person turns it on. What they set
 * up for the rest of the day stays as it is: a mode only stands in front of it while its time lasts.
 */
object Modes {
    enum class Mode(val key: String, val title: Int, val from: Int, val to: Int) {
        MORNING("morning", R.string.mode_morning, 5 * 60, 10 * 60),
        NIGHT("night", R.string.mode_night, 18 * 60, 4 * 60);

        val shape get() = if (this == MORNING) FeedOptions.MORNING_SHAPE else FeedOptions.NIGHT_SHAPE
        val tab get() = if (this == MORNING) FeedOptions.MORNING_TAB else FeedOptions.NIGHT_TAB
        val first get() = if (this == MORNING) FeedOptions.MORNING_FIRST else FeedOptions.NIGHT_FIRST
    }

    private const val DAY = 24 * 60
    /** The colors of a mode, when they are the ones of the rest of the day. */
    const val USUAL = ""
    private const val ENTERED = "mode_entered"
    private const val BEFORE = "mode_before"
    private fun look(mode: Mode) = "mode_${mode.key}_look"
    private fun time(mode: Mode, start: Boolean) = "mode_${mode.key}_${if (start) "from" else "to"}"
    private fun prefs(context: Context) = ThemePreferences.prefs(context)

    /** For tests, which can't wait for the evening. */
    @JvmField var clock: () -> Long = { System.currentTimeMillis() }

    fun isOn(context: Context): Boolean = prefs(context).getInt(FeedOptions.MODES.key, FeedOptions.MODES.usual) == 0

    // ---- which one it is ---------------------------------------------------------------------

    /** While the feed is open, nothing changes under the reader. */
    @Volatile private var isHeld = false
    @Volatile private var held: Mode? = null

    fun hold(mode: Mode?) {
        if (isHeld) return
        held = mode
        isHeld = true
    }

    fun release() { isHeld = false }

    fun now(context: Context): Mode? = if (!isOn(context)) null else if (isHeld) held else atClock(context)

    private fun atClock(context: Context): Mode? = Calendar.getInstance().run { timeInMillis = clock(); at(context, get(Calendar.HOUR_OF_DAY) * 60 + get(Calendar.MINUTE)) }

    /** [minute] of the day. Where both reach, the morning goes first. */
    fun at(context: Context, minute: Int): Mode? = if (!isOn(context)) null else Mode.values().firstOrNull {
        val from = from(context, it)
        val to = to(context, it)
        if (from <= to) minute in from until to else minute >= from || minute < to
    }

    fun from(context: Context, mode: Mode) = prefs(context).getInt(time(mode, true), mode.from).coerceIn(0, DAY - 1)
    fun to(context: Context, mode: Mode) = prefs(context).getInt(time(mode, false), mode.to).coerceIn(0, DAY - 1)

    fun setTime(context: Context, mode: Mode, start: Boolean, minute: Int) {
        prefs(context).edit().putInt(time(mode, start), minute.coerceIn(0, DAY - 1)).apply()
        ThemePreferences.noteWebChange(context)
    }

    /** How long until a mode begins or ends, or null when none ever does. */
    fun untilNext(context: Context): Long? {
        if (!isOn(context)) return null
        val now = Calendar.getInstance().apply { timeInMillis = clock() }
        val passed = (now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE)) * 60_000L + now.get(Calendar.SECOND) * 1000L
        return Mode.values().flatMap { listOf(from(context, it), to(context, it)) }.minOf { at -> (at * 60_000L - passed).let { if (it <= 0) it + DAY * 60_000L else it } }
    }

    // ---- its look ----------------------------------------------------------------------------

    /** The id of the colors that a mode has, or [USUAL]. Until the person picks some, they fit what the feed has by day. */
    fun lookOf(context: Context, mode: Mode): String = prefs(context).getString(look(mode), null)
        ?: if (mode == Mode.NIGHT) "ember" else if (ThemePreferences.usuallyDark(context)) "midnight" else "sunrise"

    fun setLook(context: Context, mode: Mode, id: String) {
        prefs(context).edit().putString(look(mode), id).apply()
        ThemePreferences.noteWebChange(context)
    }

    fun styleOf(context: Context, mode: Mode): Looks.Style? = lookOf(context, mode).let { id -> (Looks.DARK + Looks.LIGHT).firstOrNull { it.id == id } }

    /** The colors in use now because of the time, or null when the usual ones are. */
    fun style(context: Context): Looks.Style? = now(context)?.let { styleOf(context, it) }

    /** The feed style in use now because of the time, or null. */
    fun shape(context: Context): Int? = now(context)?.let { prefs(context).getInt(it.shape.key, 0) }?.takeIf { it in 1..Shape.IDS.size }?.minus(1)

    /** A feed style picked during a mode that has its own. False when the usual one is to change. */
    fun takeShape(context: Context, value: Int): Boolean {
        if (shape(context) == null) return false
        prefs(context).edit().putInt(now(context)!!.shape.key, value + 1).apply()
        ThemePreferences.noteWebChange(context)
        return true
    }

    /** Colors picked during a mode that has its own. False when the usual ones are to change. */
    fun takeLook(context: Context, id: String): Boolean {
        if (style(context) == null) return false
        setLook(context, now(context)!!, id)
        return true
    }

    // ---- what it shows -----------------------------------------------------------------------

    private val TABS = listOf(FeedSource.DISCOVER, FeedSource.NEWS, FeedSource.MINE, FeedSource.LATER)

    /** The tab that a mode opens with, or null. My feed only counts with something in it. */
    fun tab(context: Context, mode: Mode? = now(context)): FeedSource? {
        val tab = TABS.getOrNull(FeedOptions.get(context, (mode ?: return null).tab) - 1) ?: return null
        if (tab == FeedSource.MINE && (!FeedOptions.isOn(context, FeedOptions.MY_TAB) || MySites(context).list().isEmpty())) return null
        if (tab == FeedSource.LATER && !FeedOptions.isOn(context, FeedOptions.LATER_TAB)) return null
        return tab
    }

    /** What stands at the top of My feed now: "news", "fun", "sound", or nothing special. */
    fun first(context: Context): String = now(context)?.let { arrayOf("", "news", "fun", "sound")[FeedOptions.get(context, it.first)] }.orEmpty()

    /**
     * True once for each time a mode begins or ends. A beginning also opens the mode's tab, and the end goes back to
     * the one from before, unless the person has gone to another since.
     */
    fun turned(context: Context): Boolean {
        val mode = now(context)
        val before = prefs(context).getString(ENTERED, "").orEmpty()
        val day = Calendar.getInstance().run {
            timeInMillis = clock()
            // A night that goes on after midnight is still the same one
            if (mode != null && get(Calendar.HOUR_OF_DAY) * 60 + get(Calendar.MINUTE) < from(context, mode)) add(Calendar.DAY_OF_YEAR, -1)
            get(Calendar.YEAR) * 1000 + get(Calendar.DAY_OF_YEAR)
        }
        val entered = if (mode == null) "" else "${mode.key} $day"
        if (entered == before) return false
        val source = ThemePreferences.getFeedSource(context)
        val edit = prefs(context).edit().putString(ENTERED, entered)
        if (!source.opensOtherApp) {
            val old = Mode.values().firstOrNull { before.startsWith(it.key + " ") }
            val back = prefs(context).getString(BEFORE, null)
            val tab = tab(context, mode)
            if (mode != null) {
                // From one mode straight into the other, the tab from before both still counts
                if (back == null) edit.putString(BEFORE, source.key)
                edit.remove(VIEW)
            } else edit.remove(BEFORE)
            edit.apply()
            if (tab != null) ThemePreferences.setFeedSource(context, tab)
            else if (mode == null && old != null && back != null && source == tab(context, old)) ThemePreferences.setFeedSource(context, FeedSource.fromKey(back))
        } else edit.apply()
        return true
    }

    /** After a change in the settings, the mode of now opens as if it had just begun. */
    fun again(context: Context) {
        val before = prefs(context).getString(ENTERED, "").orEmpty()
        if (before.isNotEmpty()) prefs(context).edit().putString(ENTERED, before.substringBefore(' ') + " again").apply()
    }

    /** The group chosen on My feed, which a mode starts without. */
    const val VIEW = "mine_view"

    private val COMICS = Regex("comic|manga|webtoon|manhwa|漫画|マンガ", RegexOption.IGNORE_CASE)
    private const val MOST = 30
    private const val NEWS_MS = 36 * 3_600_000L
    private const val FUN_MS = 7 * 86_400_000L

    /** The stories with some of one kind at the top. All the others follow in the order they had. */
    fun arrange(stories: List<JSONObject>, first: String, groups: Map<String, String>, isVideo: (String) -> Boolean): List<JSONObject> {
        if (first.isEmpty()) return stories
        val now = clock()
        fun young(s: JSONObject, ms: Long) = now - s.optLong("d") < ms
        fun isFun(s: JSONObject) = isVideo(s.optString("u")) || s.optBoolean("w") || COMICS.containsMatchIn(groups[s.optString("id")].orEmpty())
        val top = stories.filter { s ->
            when (first) {
                "news" -> !s.has("a") && !isFun(s) && young(s, NEWS_MS)
                "fun" -> !s.has("a") && isFun(s) && young(s, FUN_MS)
                else -> s.has("a") && young(s, FUN_MS)
            }
        }.take(MOST)
        val there = top.toHashSet()
        return top + stories.filter { it !in there }
    }

    // ---- with the other settings ---------------------------------------------------------------

    fun reset(editor: SharedPreferences.Editor) = Mode.values().forEach { editor.remove(look(it)).remove(time(it, true)).remove(time(it, false)) }

    /** For the backup file. The options of a mode are with all other options there. */
    fun save(context: Context) = JSONObject().apply {
        Mode.values().forEach { m ->
            prefs(context).getString(look(m), null)?.let { put(look(m), it) }
            listOf(true, false).map { time(m, it) }.filter { prefs(context).contains(it) }.forEach { put(it, prefs(context).getInt(it, 0)) }
        }
    }

    fun restore(context: Context, from: JSONObject?) {
        if (from == null) return
        val edit = prefs(context).edit()
        Mode.values().forEach { m ->
            (from.opt(look(m)) as? String)?.takeIf { id -> id == USUAL || (Looks.DARK + Looks.LIGHT).any { it.id == id } }?.let { edit.putString(look(m), it) }
            listOf(true, false).map { time(m, it) }.forEach { key -> (from.opt(key) as? Int)?.takeIf { it in 0 until DAY }?.let { edit.putInt(key, it) } }
        }
        edit.apply()
    }
}
