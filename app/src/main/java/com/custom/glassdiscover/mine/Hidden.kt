package com.custom.glassdiscover.mine

import android.content.Context
import com.custom.glassdiscover.theme.FeedOptions
import org.json.JSONObject
import java.net.URI

/** What the person hides, for what isn't drawn by the feed's page: the briefing and the home screen widget. The same rules as in feed_tools.js. */
class Hidden(words: List<String>) {
    constructor(context: Context) : this(FeedOptions.hidden(context))

    private val rules: List<(JSONObject) -> Boolean> = words.map { entry ->
        val text = plain(entry)
        if (text.startsWith("site:")) {
            val name = text.substring(5).trim()
            return@map { s: JSONObject -> name.isNotEmpty() && plain(s.optString("s")) == name }
        }
        val site = text.replace(Regex("^https?://"), "").removePrefix("www.").substringBefore('/')
        if (!text.contains(' ') && SITE.matches(site)) return@map { s: JSONObject -> host(s).let { it == site || it.endsWith(".$site") } }
        if (NO_SPACES.containsMatchIn(text)) return@map { s: JSONObject -> all(s).contains(text) }
        // Whole words only, so that "cat" doesn't hide "education"
        val word = Regex("(^|[^\\p{L}\\p{N}])" + Regex.escape(text) + "($|[^\\p{L}\\p{N}])")
        return@map { s: JSONObject -> word.containsMatchIn(all(s)) }
    }

    fun has(story: JSONObject): Boolean = rules.any { it(story) }

    private fun host(s: JSONObject) = runCatching { URI(s.optString("u")).host }.getOrNull().orEmpty().lowercase().removePrefix("www.")
    private fun all(s: JSONObject) = plain(s.optString("t") + " " + s.optString("s"))

    private companion object {
        val SITE = Regex("[^.]+(\\.[^.]+)*\\.[a-z]{2,}")
        val NO_SPACES = Regex("[\\u3040-\\u30ff\\u3400-\\u9fff\\u0e00-\\u0e7f]")
        fun plain(text: String) = text.lowercase().replace(Regex("\\s+"), " ").trim()
    }
}
