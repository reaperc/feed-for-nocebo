package com.custom.glassdiscover.mine

import android.content.Context
import com.custom.glassdiscover.theme.FeedOptions
import com.custom.glassdiscover.theme.ThemePreferences
import org.json.JSONArray

/** Who publishes a story: a name, an address, or both. Google News only gives the name. */
class Source(val name: String, val host: String) {
    val title get() = name.ifEmpty { host }
}

/**
 * The sources that the feed has shown lately, and which of them are blocked. What is blocked stands in the same list as
 * the hidden words, the way the button on a story writes it: "example.com", and "site:" with the name. The names seen
 * lately stay on the phone and aren't in the backup.
 */
object Sources {
    private const val KEY = "sources_seen"
    const val MOST = 150
    const val DAYS = 30L
    private const val DAY = 86_400_000L
    const val YOUTUBE = "youtube.com"
    private val LETTER = Regex("\\p{L}")

    // ---- seen lately -------------------------------------------------------------------------

    private class Seen(val source: Source, val day: Long)

    private fun read(context: Context): List<Seen> {
        val a = runCatching { JSONArray(ThemePreferences.prefs(context).getString(KEY, "[]")) }.getOrDefault(JSONArray())
        return (0 until a.length()).mapNotNull { i -> a.optJSONArray(i)?.let { Seen(Source(it.optString(0), it.optString(1)), it.optLong(2)) } }
    }

    private fun today() = com.custom.glassdiscover.web.Now.ms() / DAY

    /** The newest first. */
    fun list(context: Context): List<Source> = today().let { now -> read(context).filter { now - it.day in -1..DAYS }.map { it.source } }

    private fun same(a: Source, b: Source): Boolean = when {
        a.host.isNotEmpty() && b.host.isNotEmpty() -> a.host == b.host && (a.name.isEmpty() || b.name.isEmpty() || a.name.equals(b.name, ignoreCase = true))
        else -> a.name.isNotEmpty() && a.name.equals(b.name, ignoreCase = true)
    }

    /** From the feed's page: [[name, host], ...]. A page can say anything, so only what looks like a source is kept. */
    fun note(context: Context, json: String) {
        val told = runCatching { JSONArray(json) }.getOrNull() ?: return
        val now = today()
        val all = read(context).toMutableList()
        var changed = false
        for (i in 0 until minOf(told.length(), 200)) {
            val one = told.optJSONArray(i) ?: continue
            val source = clean(one.optString(0), one.optString(1)) ?: continue
            val at = all.indexOfFirst { same(it.source, source) }
            val had = all.getOrNull(at)
            val both = if (had == null) source else Source(source.name.ifEmpty { had.source.name }, source.host.ifEmpty { had.source.host })
            if (had != null && had.day == now && had.source.name == both.name && had.source.host == both.host) continue
            if (at >= 0) all.removeAt(at)
            all.add(0, Seen(both, now))
            changed = true
        }
        if (!changed) return
        val keep = all.filter { now - it.day in -1..DAYS }.take(MOST)
        ThemePreferences.prefs(context).edit().putString(KEY, JSONArray(keep.map { JSONArray().put(it.source.name).put(it.source.host).put(it.day) }).toString()).apply()
    }

    /** Null for what isn't a source at all. */
    fun clean(name: String, host: String): Source? {
        val words = name.replace(Regex("[\\s\\p{Cntrl}]+"), " ").trim().let { if (it.length in 2..60 && LETTER.containsMatchIn(it)) it else "" }
        val site = Hidden.siteOf(host)?.takeIf { it.length <= 70 && !it.endsWith("google.com") }.orEmpty()
        return if (words.isEmpty() && (site.isEmpty() || site == YOUTUBE)) null else Source(words, site)
    }

    // ---- blocked -----------------------------------------------------------------------------

    /** What the list gets for it. YouTube is one address for every channel, so there only the name counts. */
    fun entries(source: Source): List<String> =
        listOfNotNull(source.host.takeIf { it.isNotEmpty() && !(it == YOUTUBE && source.name.isNotEmpty()) }, source.name.takeIf { it.isNotEmpty() }?.let { "site:$it" })

    private fun rules(context: Context) = FeedOptions.hidden(context).filter(Hidden::isSource)

    fun isBlocked(context: Context, source: Source) = rules(context).any { Hidden.blocks(it, source) }

    fun set(context: Context, source: Source, blocked: Boolean) {
        val now = rules(context)
        if (blocked) entries(source).filter { e -> now.none { it.equals(e, ignoreCase = true) } }.forEach { FeedOptions.changeHidden(context, it, true) }
        // Turned on again means that it's there, whichever way it was left out. And blocked is more than a break
        else unblock(context, source)
        Breaks.set(context, source, 0)
        ThemePreferences.noteWebChange(context)
    }

    fun unblock(context: Context, source: Source) = rules(context).filter { Hidden.blocks(it, source) }.forEach { FeedOptions.changeHidden(context, it, false) }

    /** What somebody typed: an address, also with everything around it, or a name. Null when it's neither. */
    fun typed(context: Context, text: String): Source? {
        val words = text.replace(Regex("[\\s\\p{Cntrl}]+"), " ").trim().replace(Regex("^site:\\s*", RegexOption.IGNORE_CASE), "").take(70)
        val site = Hidden.siteOf(words)
        if (site == null && !LETTER.containsMatchIn(words)) return null
        val asked = if (site != null) Source("", site) else Source(words, "")
        // The feed may know the other half
        return list(context).firstOrNull { if (site != null) it.host == site && it.host != YOUTUBE else it.name.equals(words, ignoreCase = true) } ?: asked
    }

    /** Everything blocked, with the name and the address of a source on one line where they belong together. */
    fun blocked(context: Context): List<Source> {
        val rules = rules(context)
        val known = list(context).filter { s -> rules.any { Hidden.blocks(it, s) } }
        val rest = rules.filter { r -> known.none { Hidden.blocks(r, it) } }
        val out = ArrayList<Source>()
        var i = 0
        while (i < rest.size) {
            val site = Hidden.siteOf(rest[i])
            val name = rest.getOrNull(i + 1)?.let(Hidden::nameOf)
            when {
                site == null -> out += Source(Hidden.nameOf(rest[i]).orEmpty(), "")
                name != null && Hidden.belong(name, site) -> { out += Source(name, site); i++ }
                else -> out += Source("", site)
            }
            i++
        }
        return known + out
    }
}
