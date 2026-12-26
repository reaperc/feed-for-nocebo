package com.custom.glassdiscover.mine

import android.net.Uri
import java.net.URLEncoder
import java.util.Locale

/**
 * A topic is a search at Bing News, whose results come as a feed. Microsoft allows that for a person's own reading in
 * a feed reader. Each result says who wrote it, and its link holds the article's own address.
 */
object Topics {
    private const val SEARCH = "https://www.bing.com/news/search"
    private val MARKETS = setOf(
        "en-US", "en-GB", "en-CA", "en-AU", "en-IN", "ja-JP", "de-DE", "de-AT", "de-CH", "fr-FR", "fr-CA", "fr-CH", "es-ES", "es-MX", "es-US",
        "it-IT", "nl-NL", "pt-BR", "ko-KR", "zh-CN", "zh-TW", "zh-HK", "sv-SE", "da-DK", "nb-NO", "fi-FI", "pl-PL", "ru-RU", "tr-TR"
    )

    fun clean(typed: String) = typed.replace(Regex("[\\s\\p{Cntrl}]+"), " ").trim().take(60).trim()

    fun feed(topic: String): String = "$SEARCH?q=${URLEncoder.encode(topic, "UTF-8")}&format=rss&mkt=${market(topic)}"

    /** News in the language of the words, or else of the phone. */
    private fun market(topic: String): String {
        if (topic.any { it in '\u3040'..'\u30FF' }) return "ja-JP"
        if (topic.any { it in '\uAC00'..'\uD7AF' }) return "ko-KR"
        val phone = Locale.getDefault()
        val here = "${phone.language}-${phone.country}"
        return if (here in MARKETS) here else MARKETS.firstOrNull { it.startsWith(phone.language + "-") } ?: "en-US"
    }

    /** The topic behind a feed's address, or null for an ordinary site. */
    fun of(feed: String): String? {
        if (!feed.startsWith("$SEARCH?")) return null
        return runCatching { Uri.parse(feed).getQueryParameter("q") }.getOrNull()
    }

    /** The same story with the article's own address, and a picture of a useful size. */
    fun story(s: Story): Story? {
        val link = Uri.parse(s.link)
        val article = if (link.host.orEmpty().endsWith("bing.com") && link.path.orEmpty().endsWith("/apiclick.aspx")) link.getQueryParameter("url") else s.link
        if (article == null || !article.matches(Regex("https?://\\S{4,1990}"))) return null
        val picture = s.image?.let { if (Uri.parse(it).host.orEmpty().endsWith("bing.com") && !it.contains("&w=")) "$it&w=720&h=405&c=14" else it }
        return Story(s.title, article, picture, s.time, s.rough, s.source)
    }
}
