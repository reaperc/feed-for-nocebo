package com.custom.glassdiscover.mine

import android.content.Context
import com.custom.glassdiscover.web.Now
import org.json.JSONArray
import org.json.JSONObject
import java.net.URL

/** Wiktionary's word of the day with its first meanings. Its feed holds the last ten days, and is asked once a day. */
class WordOfDay(context: Context) {
    private val kept = Kept(context, KEPT)

    fun refresh(force: Boolean): Boolean {
        // The new word comes at midnight in London
        val today = Now.ms() / DAY
        val has = kept.data()?.optLong("at")?.let { it / DAY } == today
        if (has && !force || !kept.due(Kept.HOUR, if (force) 5 * 60_000L else Kept.HOUR, force)) return false
        val found = runCatching { Net.get(FEED) }.getOrNull()?.takeIf { it.code == 200 }?.let { read(String(it.body, Charsets.UTF_8), Now.ms()) } ?: return kept.bad()
        return kept.good(found)
    }

    fun forPage(): JSONObject = (kept.data()?.let { JSONObject(it.toString()) } ?: JSONObject()).put("failed", kept.failed()).put("today", (kept.data()?.optLong("at") ?: 0) / DAY == Now.ms() / DAY)

    companion object {
        const val FEED = "https://en.wiktionary.org/w/api.php?action=featuredfeed&feed=wotd"
        const val KEPT = "widget_word"
        private const val DAY = 24 * Kept.HOUR
        private const val MOST = 6
        private val TAG = Regex("<(/?)([a-zA-Z][a-zA-Z0-9]*)[^>]*>")

        /** The newest word whose day has begun. */
        fun read(feed: String, now: Long): JSONObject? = feed.split("<item>").drop(1).mapNotNull { item ->
            fun tag(name: String) = item.substringAfter("<$name>", "").substringBefore("</$name>")
            val at = FeedParser.date(tag("pubDate"))
            if (at <= 0 || at > now) null else entry(unescape(tag("description")))?.put("at", at)
        }.maxByOrNull { it.getLong("at") }

        private fun entry(page: String): JSONObject? {
            val word = FeedParser.plain(page.substringAfter("id=\"WOTD-rss-title\"", "").substringAfter('>', "").substringBefore("</span>").take(400)).take(80)
            if (word.isEmpty()) return null
            val before = page.substringBefore("id=\"WOTD-rss-title\"")
            val link = "https://en.wiktionary.org" + before.substringAfterLast("href=\"").substringBefore('"').takeIf { it.startsWith("/wiki/") }.orEmpty().ifEmpty { "/wiki/Wiktionary:Word_of_the_day" }
            val kind = FeedParser.plain(page.substringAfter("id=\"WOTD-rss-title\"").substringBefore("</td>").substringAfter("<i>", "").substringBefore("</i>").take(200))
            val means = meanings(page.substringAfter("id=\"WOTD-rss-description\"", "").substringAfter('>', "").substringBefore("</table>"))
            if (means.isEmpty() || !Net.allowed(link) || URL(link).host != "en.wiktionary.org") return null
            return JSONObject().put("w", word).put("k", KINDS[kind] ?: "").put("m", JSONArray(means)).put("u", link)
        }

        private val KINDS = mapOf("n" to "noun", "v" to "verb", "adj" to "adjective", "adv" to "adverb", "interj" to "interjection", "proper n" to "name", "prep" to "preposition", "conj" to "conjunction", "phrase" to "phrase", "proverb" to "proverb", "pron" to "pronoun", "num" to "number")

        /** The meanings are lists in lists. One that only holds a label, like "(figurative)", hands it to those inside it. */
        private fun meanings(page: String): List<String> {
            val out = ArrayList<String>()
            val open = ArrayList<StringBuilder>()
            val part = page.substringBefore("<p>").replace(Regex("<style.*?</style>", RegexOption.DOT_MATCHES_ALL), "")
            fun done(raw: StringBuilder) {
                val text = FeedParser.plain(raw.toString()).trim()
                raw.setLength(0)
                if (text.isEmpty()) return
                if (label(text)) raw.append(text).append(' ') else out += text.take(300)
            }
            var at = 0
            for (tag in TAG.findAll(part)) {
                open.lastOrNull()?.append(part, at, tag.range.first)
                at = tag.range.last + 1
                val ends = tag.groupValues[1] == "/"
                when (tag.groupValues[2].lowercase()) {
                    "li" -> if (ends) open.removeLastOrNull()?.let(::done) else open += StringBuilder(open.lastOrNull()?.toString()?.takeIf { label(it.trim()) }.orEmpty())
                    "ol", "ul", "dl" -> if (!ends) open.lastOrNull()?.let(::done)
                }
                if (out.size >= MOST) break
            }
            return out.filter { it.any(Char::isLetter) }
        }

        private fun label(text: String) = text.matches(Regex("(\\([^()]*\\)\\s*)+"))

        private fun unescape(text: String) = text.trim().removePrefix("<![CDATA[").removeSuffix("]]>").replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&#039;", "'").replace("&amp;", "&")
        private fun <T> MutableList<T>.removeLastOrNull(): T? = if (isEmpty()) null else removeAt(size - 1)
    }
}
