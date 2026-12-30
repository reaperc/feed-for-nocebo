package com.custom.glassdiscover.mine

import android.content.Context
import com.custom.glassdiscover.theme.FeedOptions
import com.custom.glassdiscover.theme.ThemePreferences
import com.custom.glassdiscover.web.Now
import org.json.JSONArray
import org.json.JSONObject

/**
 * A break from a source: its stories are left out like those of a blocked one, but only until a moment that is written
 * down with it. After that it's simply not in the list any more, so nothing has to run for it to come back.
 */
object Breaks {
    class Break(val source: Source, val until: Long)

    private const val KEY = "source_breaks"
    const val DAY = 86_400_000L
    /** The choices, in days. */
    val DAYS = intArrayOf(1, 7)
    private const val LONGEST = 31 * DAY
    private const val MOST = 100

    /** Those that still go on, and the one that ends first at the top. */
    fun list(context: Context): List<Break> = read(ThemePreferences.prefs(context).getString(KEY, null))

    private fun read(text: String?): List<Break> {
        val a = runCatching { JSONArray(text ?: "[]") }.getOrDefault(JSONArray())
        val now = Now.ms()
        return (0 until minOf(a.length(), MOST)).mapNotNull { i ->
            val one = a.optJSONObject(i) ?: return@mapNotNull null
            val source = Sources.clean(one.optString("n"), one.optString("h")) ?: return@mapNotNull null
            // A clock that was wrong once can't make a break last for years
            Break(source, one.optLong("u")).takeIf { it.until > now && it.until <= now + LONGEST }
        }.sortedBy { it.until }
    }

    private fun matches(b: Break, source: Source) = Sources.entries(b.source).any { Hidden.blocks(it, source) }

    fun of(context: Context, source: Source): Break? = list(context).lastOrNull { matches(it, source) }

    /** A break of that many days from now on, or none any more with 0. A source that was blocked only takes a break then. */
    fun set(context: Context, source: Source, days: Int) {
        val asked = Sources.clean(source.name, source.host) ?: return
        val others = list(context).filterNot { matches(it, asked) || Sources.entries(asked).any { e -> Hidden.blocks(e, it.source) } }
        if (days > 0) Sources.unblock(context, asked)
        write(context, if (days > 0) others + Break(asked, Now.ms() + minOf(days * DAY, LONGEST)) else others)
    }

    private fun write(context: Context, all: List<Break>) =
        ThemePreferences.prefs(context).edit().putString(KEY, text(all).toString()).apply()

    private fun text(all: List<Break>) = JSONArray(all.takeLast(MOST).map { JSONObject().put("n", it.source.name).put("h", it.source.host).put("u", it.until) })

    /** In the words of the hidden list, for everything that leaves stories out. */
    fun entries(context: Context): List<String> = list(context).flatMap { Sources.entries(it.source) }

    /** The page has to know when each one ends, since it can stay open that long. */
    fun forPage(context: Context): JSONArray = JSONArray(list(context).flatMap { b -> Sources.entries(b.source).map { JSONObject().put("e", it).put("u", b.until) } })

    fun save(context: Context): JSONArray = text(list(context))

    /** From a backup. What the person decided here since then stays. */
    fun merge(context: Context, more: JSONArray?) {
        val new = read(more?.toString()).filter { b -> of(context, b.source) == null && !Sources.isBlocked(context, b.source) }
        if (new.isNotEmpty()) write(context, list(context) + new)
    }
}
