package com.custom.glassdiscover.mine

import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder

/** Finds a show's own feed by its name in Apple's public list of podcasts, which gets those words and nothing else. */
object FindPodcast {
    private const val SEARCH = "https://itunes.apple.com/search?media=podcast&limit=12&term="
    private const val LOOKUP = "https://itunes.apple.com/lookup?id="

    /** Null when there was no answer. */
    fun named(typed: String): JSONArray? {
        val words = Topics.clean(typed)
        if (words.isEmpty()) return JSONArray()
        return read(SEARCH + URLEncoder.encode(words, "UTF-8"))
    }

    /** From a link that Apple Podcasts shares, the show's own feed. Null for any other link. */
    fun behind(link: String): String? {
        val id = Regex("^(?:https?://)?(?:podcasts|itunes)\\.apple\\.com/[^?#]*/id(\\d{1,15})", RegexOption.IGNORE_CASE).find(link.trim())?.groupValues?.get(1) ?: return null
        return read(LOOKUP + id)?.optJSONObject(0)?.optString("feed")
    }

    private fun read(address: String): JSONArray? = runCatching {
        val answer = Net.get(address)
        if (answer.code != 200) return null
        val found = JSONObject(String(answer.body, Charsets.UTF_8)).optJSONArray("results") ?: JSONArray()
        JSONArray((0 until found.length()).mapNotNull { i ->
            val one = found.optJSONObject(i) ?: return@mapNotNull null
            val feed = one.optString("feedUrl").replaceFirst(Regex("^http://", RegexOption.IGNORE_CASE), "https://")
            if (!Net.allowed(feed) || feed.length > 2_000) null
            else JSONObject().put("feed", feed).put("t", one.optString("collectionName").take(120)).put("by", one.optString("artistName").take(120))
        })
    }.getOrNull()
}
