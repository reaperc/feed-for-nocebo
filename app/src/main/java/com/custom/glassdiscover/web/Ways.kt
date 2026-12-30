package com.custom.glassdiscover.web

import android.content.Context
import android.net.Uri
import com.custom.glassdiscover.mine.Hidden
import com.custom.glassdiscover.mine.Source
import com.custom.glassdiscover.mine.Sources
import com.custom.glassdiscover.theme.FeedOptions
import com.custom.glassdiscover.theme.ThemePreferences
import org.json.JSONArray
import org.json.JSONObject

/**
 * Where a story opens: in a small browser window over the feed, in the reading view, or in the full browser. There is one
 * choice for all of them, [FeedOptions.OPEN], and a website can have one of its own that goes before it.
 */
object Ways {
    // The numbers are those of the option, which are what is kept
    const val WINDOW = 0
    const val READER = 1
    const val FULL = 2

    class Choice(val source: Source, val way: Int)

    private const val KEY = "site_ways"
    private const val MOST = 200

    /** Every website with a choice of its own, by name. */
    fun list(context: Context): List<Choice> = read(ThemePreferences.prefs(context).getString(KEY, null)).sortedBy { it.source.title.lowercase() }

    private fun read(text: String?): List<Choice> {
        val a = runCatching { JSONArray(text ?: "[]") }.getOrDefault(JSONArray())
        return (0 until minOf(a.length(), MOST)).mapNotNull { i ->
            val one = a.optJSONObject(i) ?: return@mapNotNull null
            val way = one.optInt("w", -1).takeIf { it in WINDOW..FULL } ?: return@mapNotNull null
            Sources.clean(one.optString("n"), one.optString("h"))?.let { Choice(it, way) }
        }
    }

    private fun matches(c: Choice, source: Source) = Sources.entries(c.source).any { Hidden.blocks(it, source) }

    /** The choice for this website alone, or null. That for sport.example.com goes before the one for example.com. */
    fun of(context: Context, source: Source): Int? = list(context).filter { matches(it, source) }.maxByOrNull { it.source.host.length }?.way

    fun set(context: Context, source: Source, way: Int?) {
        val asked = Sources.clean(source.name, source.host) ?: return
        fun same(c: Choice) = if (asked.host.isNotEmpty() && c.source.host.isNotEmpty()) asked.host == c.source.host else matches(c, asked)
        val others = list(context).filterNot(::same)
        write(context, if (way == null) others else others + Choice(asked, way))
        ThemePreferences.noteWebChange(context)
    }

    private fun write(context: Context, all: List<Choice>) = ThemePreferences.prefs(context).edit().putString(KEY, text(all).toString()).apply()

    private fun text(all: List<Choice>) = JSONArray(all.takeLast(MOST).map { JSONObject().put("n", it.source.name).put("h", it.source.host).put("w", it.way) })

    /** Google News keeps the address to itself, so there only the [name] of the website tells. */
    private fun sourceOf(link: Uri, name: String) =
        Source(name, if (ArticleFinder.isGoogleNews(link)) "" else link.host.orEmpty().lowercase().replace(Regex("^(www|m|amp)\\.(?=.+\\.)"), ""))

    /** How a tap on this story opens it. */
    fun forStory(context: Context, link: Uri, name: String = ""): Int = of(context, sourceOf(link, name)) ?: FeedOptions.get(context, FeedOptions.OPEN)

    fun isChosen(context: Context, link: Uri, name: String = ""): Boolean = of(context, sourceOf(link, name)) != null

    /** Which browser a web page gets. Someone who reads in the reading view still gets the small window for the page itself. */
    fun isFull(context: Context, link: Uri, name: String = ""): Boolean =
        (of(context, sourceOf(link, name)).takeIf { it != READER } ?: FeedOptions.get(context, FeedOptions.OPEN)) == FULL

    /** In the words of the hidden list, which the page already knows how to match. */
    fun forPage(context: Context): JSONArray = JSONArray(list(context).flatMap { c -> Sources.entries(c.source).map { JSONObject().put("e", it).put("w", c.way) } })

    fun save(context: Context): JSONArray = text(list(context))

    /** From a backup. What the person chose here stays. */
    fun merge(context: Context, more: JSONArray?) {
        val now = list(context)
        val new = read(more?.toString()).filter { c -> now.none { matches(it, c.source) || matches(c, it.source) } }
        if (new.isNotEmpty()) write(context, now + new)
    }
}
