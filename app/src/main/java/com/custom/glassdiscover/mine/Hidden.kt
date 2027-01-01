package com.custom.glassdiscover.mine

import android.content.Context
import com.custom.glassdiscover.theme.FeedOptions
import org.json.JSONObject
import java.net.URI

/** What the person hides, for what isn't drawn by the feed's page: the briefing, the home screen widget, alerts, and what is saved for later. The same rules as in feed_tools.js. */
class Hidden(words: List<String>) {
    constructor(context: Context) : this(FeedOptions.hidden(context) + Breaks.entries(context))

    private val rules: List<(JSONObject) -> Boolean> = words.map { entry ->
        if (isSource(entry)) return@map { s: JSONObject -> blocks(entry, Source(s.optString("s"), host(s))) }
        val text = plain(entry)
        if (NO_SPACES.containsMatchIn(text)) return@map { s: JSONObject -> all(s).contains(text) }
        // Whole words only, so that "cat" doesn't hide "education"
        val word = Regex("(^|[^\\p{L}\\p{N}])" + Regex.escape(text) + "($|[^\\p{L}\\p{N}])")
        return@map { s: JSONObject -> word.containsMatchIn(all(s)) }
    }

    fun has(story: JSONObject): Boolean = rules.any { it(story) }

    private fun host(s: JSONObject) = runCatching { URI(s.optString("u")).host }.getOrNull().orEmpty().lowercase().removePrefix("www.").let { if (it == GOOGLE_NEWS) "" else it }
    private fun all(s: JSONObject) = plain(s.optString("t") + " " + s.optString("o") + " " + s.optString("s"))

    companion object {
        private val SITE = Regex("[^.\\s]+(\\.[^.\\s]+)*\\.[a-z]{2,}")
        private val NO_SPACES = Regex("[\\u3040-\\u30ff\\u3400-\\u9fff\\u0e00-\\u0e7f]")
        private const val GOOGLE_NEWS = "news.google.com"
        /** The middle part of addresses like bbc.co.uk. */
        private val SECOND = setOf("co", "com", "org", "net", "ne", "or", "ac", "gov", "go")
        private fun plain(text: String) = text.lowercase().replace(Regex("\\s+"), " ").trim()

        /** The address in an entry, or null when it is a word or a name. */
        fun siteOf(entry: String): String? {
            val text = plain(entry)
            if (text.startsWith("site:") || ' ' in text) return null
            return text.replace(Regex("^https?://"), "").substringBefore('/').substringBefore('?').substringBefore(':').replace(Regex("^(www|m|amp)\\.(?=.+\\.)"), "").takeIf { SITE.matches(it) }
        }

        fun nameOf(entry: String): String? = entry.trim().let { if (it.startsWith("site:", ignoreCase = true)) it.substring(5).trim().takeIf(String::isNotEmpty) else null }

        /** Whether an entry of the list means a source and not a word. */
        fun isSource(entry: String) = nameOf(entry) != null || siteOf(entry) != null

        fun blocks(entry: String, source: Source): Boolean {
            nameOf(entry)?.let { return plain(it) == plain(source.name) }
            val site = siteOf(entry) ?: return false
            // Google News doesn't give the address, so there the name has to do: "Fox News" for foxnews.com
            if (source.host.isEmpty()) return squash(source.name).let { it.isNotEmpty() && (it == squash(site) || it == main(site)) }
            return source.host == site || source.host.endsWith(".$site")
        }

        private fun squash(text: String) = text.lowercase().filter(Char::isLetterOrDigit)

        /** "foxnews" of foxnews.com and "bbc" of bbc.co.uk. Null for a part of a site, like sport.example.com. */
        private fun main(site: String): String? = site.split('.').let { if (it.size == 2 || it.size == 3 && it[1] in SECOND) squash(it[0]) else null }

        /** Whether a name and an address that stand side by side in the list are the same source, like NYTimes and nytimes.com. */
        fun belong(name: String, site: String): Boolean {
            val short = squash(site.split('.').let { if (it.size > 2 && it[it.size - 2] in SECOND) it[it.size - 3] else it[it.size - 2] })
            val long = squash(name)
            if (short.length < 2 || long.length < 2) return false
            val first = plain(name).split(' ').filter { it != "the" }.mapNotNull { it.firstOrNull(Char::isLetterOrDigit) }.joinToString("")
            return long in short || short in long || first.length > 1 && short.startsWith(first)
        }
    }
}
