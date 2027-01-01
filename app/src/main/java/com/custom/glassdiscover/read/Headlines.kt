package com.custom.glassdiscover.read

import android.content.Context
import android.os.Handler
import android.os.Looper
import com.custom.glassdiscover.diagnostics.OverlayDiagnostics
import com.custom.glassdiscover.theme.FeedOptions
import com.custom.glassdiscover.theme.ThemePreferences
import com.custom.glassdiscover.web.Now
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Headlines on My feed in English, whatever language their sites write in. The phone does it itself, with the same
 * translator as the reading view, and only for the stories that the page is about to show. Each headline is done once
 * and then kept. A language that isn't on the phone yet is never downloaded without asking.
 */
class Headlines(private val context: Context, private val work: (() -> Unit) -> Unit, private val tell: (what: String, value: Any) -> Unit) {
    private class Head(val title: String, val from: String)

    private val main = Handler(Looper.getMainLooper())
    private val translator = Translator(context)
    /** What still waits, in the order the page asked. Only on the main thread, like all that follows. */
    private val waiting = LinkedHashMap<String, Head>()
    private val missing = LinkedHashSet<String>()
    private var onScreen = false
    private var wanted = ""
    private var fault = ""
    private var asked = false
    private var began = 0L
    private var count = 0

    /** The page shows these soon. [stories]: as they came from their sites, by their links. */
    fun want(links: List<String>, stories: Map<String, JSONObject>, said: Map<String, String>) {
        if (!isOn(context)) return
        work {
            val spoken = spoken(stories.values, said)
            val known = known()
            val new = links.mapNotNull { stories[it] }.filter { !it.has("o") && it.optString("t") !in known }
                .mapNotNull { s -> languageOf(s, spoken[s.optString("id")].orEmpty())?.let { Head(s.optString("t"), it) } }
            main.post {
                new.forEach { waiting.putIfAbsent(it.title, it) }
                next()
            }
        }
    }

    /** One language after the other, because each takes a lot of memory. The one being translated goes first. */
    private fun next() {
        if (!onScreen || translator.isBusy || waiting.isEmpty()) return showOffer()
        val skipped = skipped(context)
        missing.clear()
        waiting.values.map { it.from }.distinct().filter { it !in skipped }.forEach { from ->
            if (Languages.missing(context, way(from) ?: return@forEach).isNotEmpty()) missing += from
        }
        val from = waiting.values.map { it.from }.let { all -> if (wanted in all) listOf(wanted) + all else all }.firstOrNull { it !in missing && it !in skipped }
        showOffer()
        if (from == null || fault.isNotEmpty()) return
        wanted = from
        val some = waiting.values.filter { it.from == from }.take(AT_ONCE)
        began = android.os.SystemClock.uptimeMillis()
        count = some.size
        val ears = Translator.Ears(part = { back, _, _ -> got(some, back) }, done = {
            // What didn't come back stays as it is
            some.forEach { waiting.remove(it.title) }
            OverlayDiagnostics.recordHeadlines(context, "ok $from $count in ${android.os.SystemClock.uptimeMillis() - began} ms")
            next()
        }, fault = { why -> failed(why) })
        translator.start(way(from)!!, from, "en", some.mapIndexed { i, it -> i to JSONArray().put(JSONArray().put(it.title).put(0).put("")) }, ears, polite = true)
    }

    private fun got(some: List<Head>, back: List<Pair<Int, JSONArray>>) {
        val now = JSONObject()
        back.forEach { (i, runs) ->
            val head = some.getOrNull(i) ?: return@forEach
            val english = tidy(head.title, (0 until runs.length()).joinToString("") { runs.optJSONArray(it)?.optString(0).orEmpty() })
            now.put(head.title, JSONObject().put("e", english).put("l", Languages.name(head.from)).put("c", head.from.take(2).uppercase()))
            waiting.remove(head.title)
        }
        if (now.length() == 0) return
        work { keep(now) }
        tell("english", now)
    }

    private fun failed(why: String) {
        OverlayDiagnostics.recordHeadlines(context, why)
        if (why == Translator.GAVE_WAY) return soon()
        fault = if (why == Translator.MEMORY || "memory" in why.lowercase() || "abort" in why.lowercase()) "memory" else "fault"
        showOffer()
    }

    /** The reading view needed the memory. */
    private val later = Runnable { next() }
    private fun soon() { main.removeCallbacks(later); main.postDelayed(later, 20_000L) }

    // ---- languages that aren't here yet ------------------------------------------------------

    private val loaded = {
        if (Languages.state != Languages.State.LOADING && asked) Languages.state.let { end ->
            asked = false
            fault = when (end) { Languages.State.FAILED -> "download"; Languages.State.NO_ROOM -> "room"; else -> "" }
            if (fault.isNotEmpty()) Languages.forget()
        }
        next()
    }

    /** What the person pressed in the box above the stories. */
    fun pressed(what: String, from: String) {
        when (what) {
            "load" -> way(from)?.let { fault = ""; wanted = from; asked = true; Languages.forget(); Languages.load(context, it) }
            "stop" -> { asked = false; Languages.stop() }
            "skip" -> { skip(context, from); waiting.values.removeAll { it.from == from }; missing -= from; next() }
            "again" -> { fault = ""; next() }
        }
        showOffer()
    }

    /** One question at a time. */
    private fun showOffer() {
        val from = (if (wanted in missing) wanted else missing.firstOrNull()).orEmpty()
        val pair = way(from).orEmpty()
        val now = JSONObject()
        when {
            !isOn(context) -> {}
            from.isNotEmpty() && Languages.isLoading(pair) -> now.put("is", "loading").put("got", mb(Languages.got)).put("all", mb(Languages.all))
            fault.isNotEmpty() -> now.put("is", fault)
            from.isNotEmpty() -> now.put("is", "ask").put("mb", mb(Languages.size(context, pair))).put("metered", FeedOptions.isMetered(context))
        }
        if (now.has("is")) now.put("l", from).put("n", if (from.isEmpty()) "" else Languages.name(from))
        tell("language", now)
    }

    private fun mb(bytes: Long) = Math.ceil(bytes / 1_000_000.0).toInt()
    private fun way(from: String): List<String>? = Languages.way(context, from, "en")

    // ---- when --------------------------------------------------------------------------------

    /** Nothing is translated while nobody looks. */
    fun looking(now: Boolean) {
        onScreen = now
        Languages.onHeadlines = if (now) loaded else null
        if (now) { if (fault == "memory" || fault == "fault") fault = ""; if (waiting.isNotEmpty()) next() } else { main.removeCallbacks(later); translator.stop() }
    }

    /** The page is a new one, and asks again for what it needs. */
    fun fresh() { waiting.clear(); missing.clear(); fault = ""; translator.stop() }

    fun destroy() {
        main.removeCallbacksAndMessages(null)
        if (Languages.onHeadlines === loaded) Languages.onHeadlines = null
        waiting.clear()
        translator.destroy()
    }

    // ---- which language ----------------------------------------------------------------------

    private var spokenFor: Pair<Long, Map<String, String>>? = null

    /** One headline is too short to tell, so all of a site's are looked at together. */
    private fun spoken(stories: Collection<JSONObject>, said: Map<String, String>): Map<String, String> = synchronized(this) {
        spokenFor?.takeIf { Now.ms() - it.first in 0 until SPOKEN_MS && stories.all { s -> s.optString("id") in it.second } }?.second
            ?: stories.groupBy { it.optString("id") }.mapValues { (id, all) ->
                val words = all.take(25).joinToString("\n") { original(it) }
                letters(words).ifEmpty { if (words.length < 40) "" else ask(words) }.ifEmpty { Languages.code(said[id].orEmpty()) }
            }.also { spokenFor = Now.ms() to it }
    }

    /** The language to translate from, or null for a headline that stays as it is. */
    private fun languageOf(story: JSONObject, site: String): String? {
        val title = story.optString("t")
        val own = letters(title)
        val from = when {
            own == "zh" && site in EAST -> site
            own.isNotEmpty() -> own
            // A name or a headline in Latin letters on a Japanese site is mostly English already
            site in EAST -> return null
            // People write in more than one language, and a post is long enough to tell
            story.has("p") && title.length > 60 -> ask(title).ifEmpty { site }
            else -> site
        }
        return from.takeIf { it.isNotEmpty() && it != "en" && title.any(Char::isLetter) && way(it) != null }
    }

    private fun ask(words: String) = runCatching { Languages.code(Languages.asks(context, words.take(1500))) }.getOrDefault("")

    private fun letters(words: String): String = Languages.guess(JSONObject().put("title", words))

    companion object {
        private const val AT_ONCE = 24
        private const val MOST = 4000
        private const val SPOKEN_MS = 10 * 60_000L
        private const val SKIPPED = "headlines_skipped"
        private val EAST = setOf("ja", "ko", "zh", "zh_hant")
        private val LOCK = Any()
        private var all: LinkedHashMap<String, JSONObject>? = null

        fun isOn(context: Context) = FeedOptions.isOn(context, FeedOptions.HEADLINES)

        private fun original(story: JSONObject) = story.optString("o").ifEmpty { story.optString("t") }

        /** Languages that the person wants to read themselves. */
        fun skipped(context: Context): Set<String> = ThemePreferences.prefs(context).getString(SKIPPED, "").orEmpty().split(',').filter { it.isNotEmpty() }.toSet()
        private fun skip(context: Context, from: String) { if (from.isNotEmpty()) ThemePreferences.prefs(context).edit().putString(SKIPPED, (skipped(context) + from).joinToString(",")).apply() }
        fun skipNone(context: Context) { ThemePreferences.prefs(context).edit().remove(SKIPPED).apply() }

        /** A machine sometimes adds a full stop, starts small, or says the same thing over and over. */
        fun tidy(was: String, now: String): String {
            var out = now.replace(Regex("\\s+"), " ").trim()
            if (out.length > was.length * 6 + 80 || Regex("(.{3,40}?)\\1{4,}").containsMatchIn(out)) return ""
            if (out.endsWith('.') && !out.endsWith("..") && !Regex("[.\u3002]$").containsMatchIn(was.trim())) out = out.dropLast(1)
            return out.replaceFirstChar { it.uppercase() }.takeIf { it.any(Char::isLetterOrDigit) && it != was }.orEmpty()
        }

        private fun file(context: Context) = File((context.applicationContext ?: context).filesDir, "headlines.json")

        /** An own-language headline to its English one, which is empty when it stays as it is. */
        private fun read(context: Context): LinkedHashMap<String, JSONObject> = all ?: LinkedHashMap<String, JSONObject>().also { map ->
            runCatching { JSONObject(file(context).readText()) }.getOrNull()?.let { kept -> kept.keys().forEach { k -> kept.optJSONObject(k)?.let { map[k] = it } } }
            all = map
        }

        /** Puts the English headlines on the stories that have one. The site's own goes along as "o". */
        fun dress(context: Context, stories: List<JSONObject>) {
            if (stories.isEmpty() || !isOn(context)) return
            val skipped = skipped(context).map { Languages.name(it) }
            synchronized(LOCK) {
                val known = read(context)
                if (known.isNotEmpty()) stories.forEach { s ->
                    val title = s.optString("t")
                    val it = known[title] ?: return@forEach
                    val english = it.optString("e")
                    if (english.isNotEmpty() && it.optString("l") !in skipped) s.put("t", english).put("o", title).put("l", it.optString("l")).put("c", it.optString("c"))
                }
            }
        }

        fun count(context: Context) = synchronized(LOCK) { read(context).size }
        /** Nothing stays of a feature that was turned off. */
        fun forget(context: Context) = synchronized(LOCK) { all = LinkedHashMap(); file(context).delete(); Unit }
        /** For tests: as after the app was stopped. */
        fun restart() = synchronized(LOCK) { all = null }
    }

    private fun known(): Set<String> = synchronized(LOCK) { read(context).keys.toHashSet() }

    private fun keep(new: JSONObject) = synchronized(LOCK) {
        val now = read(context)
        new.keys().forEach { k -> now.remove(k); now[k] = new.getJSONObject(k) }
        while (now.size > MOST) now.remove(now.keys.first())
        val part = File(file(context).path + ".part")
        part.writeText(JSONObject(now as Map<*, *>).toString())
        part.renameTo(file(context))
        Unit
    }
}
