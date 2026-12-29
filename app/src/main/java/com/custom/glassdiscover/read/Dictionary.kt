package com.custom.glassdiscover.read

import com.custom.glassdiscover.mine.FeedParser
import com.custom.glassdiscover.mine.Net
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.Locale

/** What a word means, from the English Wiktionary. It gets the word and nothing else, and only when someone holds one. */
object Dictionary {
    /** The meanings under one heading, such as "noun". [word] is another one where this is only a form of it. */
    class Group(val word: String, val kind: String, val meanings: List<String>)

    /** [language] is only named where it isn't the one that was asked for. */
    class Entry(val word: String, val language: String, val groups: List<Group>) {
        val page get() = "$SITE/wiki/" + coded(word)
    }

    /** [entry] is null when there is none, or when nothing [answered]. */
    class Answer(val entry: Entry?, val answered: Boolean)

    const val SITE = "https://en.wiktionary.org"
    private const val WHERE = "$SITE/api/rest_v1/page/definition/"
    private const val EACH = 3
    private const val MOST = 8
    private const val KEEP = 60
    private val known = object : LinkedHashMap<String, Answer>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Answer>?) = size > KEEP
    }

    private fun coded(word: String) = URLEncoder.encode(word.replace(' ', '_'), "UTF-8").replace("+", "%20")

    /** The ways to write it, the likeliest first. At the start of a sentence a capital letter says nothing. */
    fun forms(held: String, startsSentence: Boolean): List<String> {
        val word = held.trim().replace('\u2019', '\'').take(60)
        val bare = word.removeSuffix("'s").removeSuffix("'")
        val low = bare.lowercase(Locale.ROOT)
        val shouted = bare.length > 1 && bare == bare.uppercase(Locale.ROOT) && bare != low
        return (if (startsSentence && !shouted) listOf(low, bare) else listOf(bare, low)).plus(word).filter { it.isNotEmpty() }.distinct().take(3)
    }

    /** Asks at most four times. Belongs away from the main thread. */
    fun find(held: String, language: String, startsSentence: Boolean): Answer {
        val code = language.substringBefore('-').substringBefore('_').lowercase(Locale.ROOT).ifEmpty { "en" }
        val key = "$code $startsSentence $held"
        synchronized(known) { known[key] }?.let { return it }
        for (word in forms(held, startsSentence)) {
            val page = ask(word) ?: return Answer(null, answered = false)
            val entry = entry(word, code, page) { other -> ask(other) } ?: continue
            return Answer(entry, answered = true).also { synchronized(known) { known[key] = it } }
        }
        return Answer(null, answered = true).also { synchronized(known) { known[key] = it } }
    }

    fun forget() = synchronized(known) { known.clear() }

    /** An empty page for a word that isn't there, and null when nothing answered. */
    private fun ask(word: String): JSONObject? {
        val answer = runCatching { Net.get(WHERE + coded(word)) }.getOrNull() ?: return null
        return when (answer.code) {
            200 -> runCatching { JSONObject(String(answer.body, Charsets.UTF_8)) }.getOrNull()
            404 -> JSONObject()
            else -> null
        }
    }

    private fun entry(word: String, code: String, page: JSONObject, more: (String) -> JSONObject?): Entry? {
        val here = listOf(code, "en").firstOrNull { page.has(it) } ?: page.keys().asSequence().firstOrNull() ?: return null
        val parts = objects(page.optJSONArray(here))
        val groups = ArrayList<Group>()
        parts.forEach { part ->
            val raw = objects(part.optJSONArray("definitions")).map { it.optString("definition") }
            val kind = part.optString("partOfSpeech").lowercase(Locale.ROOT).take(30)
            val said = raw.map(::plain).filter { it.isNotEmpty() }.distinct().take(EACH)
            if (said.isNotEmpty()) groups += Group("", kind, said)
            // "Present participle of run" helps nobody who doesn't know what run means
            val base = raw.firstOrNull { "form-of-definition" in it }?.let(::baseOf)?.takeIf { it != word && groups.none { g -> g.word == it && g.kind == kind } } ?: return@forEach
            if (groups.count { it.word.isNotEmpty() } > 1) return@forEach
            val from = more(base) ?: return@forEach
            objects(from.optJSONArray(here)).firstOrNull { it.optString("partOfSpeech").equals(part.optString("partOfSpeech"), ignoreCase = true) }?.let { p ->
                val means = objects(p.optJSONArray("definitions")).map { plain(it.optString("definition")) }.filter { it.isNotEmpty() }.distinct().take(EACH)
                if (means.isNotEmpty()) groups += Group(base, kind, means)
            }
        }
        if (groups.isEmpty()) return null
        var room = MOST
        val some = groups.mapNotNull { g -> g.meanings.take(room).also { room -= it.size }.takeIf { it.isNotEmpty() }?.let { Group(g.word, g.kind, it) } }
        return Entry(word, if (here == code) "" else parts.firstOrNull()?.optString("language").orEmpty().take(40), some)
    }

    private fun objects(from: JSONArray?) = (0 until (from?.length() ?: 0)).mapNotNull { from!!.optJSONObject(it) }

    private fun baseOf(raw: String): String? = raw.substringAfter("form-of-definition-link", "").let { Regex("href=\"/wiki/([^\"#]+)").find(it) }?.groupValues?.get(1)
        ?.let { runCatching { URLDecoder.decode(it, "UTF-8") }.getOrNull() }?.replace('_', ' ')?.takeIf { it.length in 1..60 && ':' !in it }

    /** Only the meaning itself. The finer ones in lists below it come again as meanings of their own. */
    private fun plain(raw: String): String = FeedParser.plain(
        raw.replace(Regex("<style.*?</style>", RegexOption.DOT_MATCHES_ALL), "").substringBefore("<ol").substringBefore("<ul").substringBefore("<dl").substringBefore("<span class=\"maintenance-line\"").take(6000)
    ).replace(Regex("\\s+([.,;:])"), "$1").trim().trim(':').take(260)
}
