package com.custom.glassdiscover.mine

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.text.Normalizer

/** Finds stories in what is on the phone already: My feed and Read later. Nothing is asked on the internet. */
object Search {
    private const val MOST = 100
    private val MARKS = Regex("[\\u0300-\\u036F]")

    /** Small letters, without accents, and full-width letters like the usual ones. */
    fun plain(text: String): String = Normalizer.normalize(Normalizer.normalize(text, Normalizer.Form.NFKD).replace(MARKS, ""), Normalizer.Form.NFC).lowercase()

    private fun words(asked: String) = plain(asked.take(200)).split(Regex("\\s+")).filter { it.isNotEmpty() }.take(12)

    /** Stories that have every word. Those with all of them in the headline come first, and each group newest first. */
    fun find(context: Context, sites: MySites, asked: String): JSONArray {
        val words = words(asked)
        if (words.isEmpty()) return JSONArray()
        val head = ArrayList<JSONObject>()
        val body = ArrayList<JSONObject>()
        val seen = HashSet<String>()
        val later = ReadLater(context)
        later.list().forEach { s ->
            seen.add(s.url)
            val found = s.json().put("d", s.at).put("dated", false).put("saved", true)
            val top = plain("${s.title} ${s.source} ${s.url.substringAfter("://").substringBefore('/')}")
            if (words.all { it in top }) head.add(found)
            else later.text(s.url)?.let { article -> if (plain(words(article)).let { text -> words.all { it in text || it in top } }) body.add(found) }
        }
        sites.all().forEach { s ->
            if (s.optString("u") in seen) return@forEach
            val top = plain("${s.optString("t")} ${s.optString("s")} ${s.optString("about")}")
            if (words.all { it in top }) head.add(s)
        }
        return JSONArray((head.sortedByDescending { it.optLong("d") } + body.sortedByDescending { it.optLong("d") }).take(MOST))
    }

    private fun words(article: JSONObject): String = buildString {
        val blocks = article.optJSONArray("blocks") ?: return@buildString
        for (i in 0 until blocks.length()) {
            val runs = blocks.optJSONObject(i)?.optJSONArray("r") ?: continue
            for (k in 0 until runs.length()) append(runs.optJSONArray(k)?.optString(0).orEmpty())
            append(' ')
        }
    }
}
