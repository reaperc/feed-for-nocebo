package com.custom.glassdiscover.mine

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.text.Normalizer

/** Finds stories in what is on the phone already: My feed, Read later with its saved texts, and marked lines. Nothing is asked on the internet. */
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
        val offline = Offline(context)
        val all = sites.all()
        val fromSites = all.mapTo(HashSet()) { it.optString("u") }
        fun inText(found: JSONObject, article: JSONObject?, top: String) {
            val text = article?.let(::words) ?: return
            if (plain(text).let { t -> words.all { it in t || it in top } }) body.add(found.put("m", around(text, words)))
        }
        com.custom.glassdiscover.read.Highlights(context).list().forEach { m ->
            val line = m.words.replace('\n', ' ')
            val top = plain("$line ${m.title} ${m.source}")
            if (words.all { it in top }) head.add(JSONObject().put("t", m.title).put("u", m.url).put("s", m.source).put("i", m.image).put("d", m.at).put("dated", false).put("q", m.id).put("m", around(line, words)))
        }
        later.list().forEach { s ->
            seen.add(s.url)
            val found = s.json().put("d", s.at).put("dated", false).put("saved", true).put("mine", s.url in fromSites)
            val top = plain("${s.title} ${s.source} ${s.url.substringAfter("://").substringBefore('/')}")
            if (words.all { it in top }) head.add(found)
            else inText(found, later.text(s.url), top)
        }
        all.forEach { s ->
            if (s.optString("u") in seen) return@forEach
            val top = plain("${s.optString("t")} ${s.optString("o")} ${s.optString("s")} ${s.optString("about")}")
            s.put("mine", true)
            if (words.all { it in top }) head.add(s) else inText(s, offline.text(s.optString("u")), top)
        }
        return JSONArray((head.sortedByDescending { it.optLong("d") } + body.sortedByDescending { it.optLong("d") }).take(MOST))
    }

    /** The words around the first place where one of [words] stands. */
    private fun around(text: String, words: List<String>): String {
        val low = text.lowercase()
        val at = words.map { low.indexOf(it) }.filter { it >= 0 }.minOrNull() ?: plain(text).let { p -> words.map { p.indexOf(it) }.filter { it >= 0 }.minOrNull() }?.coerceAtMost(text.length) ?: 0
        var from = (at - 50).coerceAtLeast(0)
        if (from > 0) text.indexOf(' ', from).let { if (it in from until at) from = it + 1 }
        val to = (from + 170).coerceAtMost(text.length)
        return (if (from > 0) "\u2026" else "") + text.substring(from, to).trim() + (if (to < text.length) "\u2026" else "")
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
