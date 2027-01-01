package com.custom.glassdiscover.read

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.view.textclassifier.TextClassificationManager
import android.view.textclassifier.TextLanguage
import com.custom.glassdiscover.mine.Net
import com.custom.glassdiscover.theme.ThemePreferences
import org.json.JSONObject
import java.io.File
import java.util.Locale
import java.util.concurrent.Executors
import java.util.zip.GZIPInputStream

/**
 * What the translator needs for each language: files from Mozilla, the makers of Firefox, which are downloaded once and
 * then stay on the phone. Most of them go between English and one other language, so two other languages take two of
 * them. Which story is translated is never part of a download.
 */
object Languages {
    private const val FROM = "https://storage.googleapis.com/moz-fx-translations-data--303e-prod-translations-data/"
    private const val HOST = "storage.googleapis.com"
    private const val TO = "translate_to"
    private val main by lazy { Handler(Looper.getMainLooper()) }
    private val jobs = Executors.newSingleThreadExecutor()

    class Part(val name: String, val path: String, val size: Long, val md5: String)

    @Volatile private var table: Map<String, List<Part>>? = null

    /** From one language to another, as in "ja-en". */
    private fun table(context: Context): Map<String, List<Part>> = table ?: run {
        val all = JSONObject(context.assets.open("translate/languages.json").bufferedReader().use { it.readText() })
        all.keys().asSequence().associateWith { pair ->
            val parts = all.getJSONObject(pair)
            parts.keys().asSequence().map { name -> parts.getJSONArray(name).let { Part(name, it.getString(0), it.getLong(1), it.getString(2)) } }.toList()
        }.also { table = it }
    }

    // ---- which languages -----------------------------------------------------------------------

    /** How the files name the language of [tag], or empty for none. */
    fun code(tag: String): String {
        val l = Locale.forLanguageTag(tag.trim().replace('_', '-'))
        return when (l.language) {
            "", "und" -> ""
            "zh" -> if (l.script == "Hant" || l.script.isEmpty() && l.country in setOf("TW", "HK", "MO")) "zh_hant" else "zh"
            "nb", "nn" -> "no"
            "iw" -> "he"
            "in" -> "id"
            "fil" -> "tl"
            else -> l.language
        }
    }

    fun name(code: String): String = when (code) {
        "zh" -> "Chinese (Simplified)"
        "zh_hant" -> "Chinese (Traditional)"
        "tl" -> "Filipino"
        else -> Locale.forLanguageTag(code).getDisplayLanguage(Locale.ENGLISH)
    }

    /** What stories can be translated into. */
    fun targets(context: Context): List<String> = (table(context).keys.filter { it.startsWith("en-") }.map { it.substring(3) } + "en").sortedBy { name(it) }

    /** What the person chose, or empty for the phone's own language. */
    fun chosen(context: Context): String = ThemePreferences.prefs(context).getString(TO, "").orEmpty().takeIf { it in targets(context) }.orEmpty()

    fun choose(context: Context, code: String) {
        if (code.isEmpty() || code in targets(context)) ThemePreferences.prefs(context).edit().putString(TO, code).apply()
    }

    fun target(context: Context): String = chosen(context).ifEmpty { phone(context) }

    fun phone(context: Context): String = code(Locale.getDefault().toLanguageTag()).takeIf { it in targets(context) } ?: "en"

    /** The one or two steps from one language to another. Null when there is no way. */
    fun way(context: Context, from: String, to: String): List<String>? {
        if (from == to || from.isEmpty()) return null
        val first = if (from in setOf("bs", "hr", "sr")) "hbs" else from
        val steps = when {
            from == "en" -> listOf("en-$to")
            to == "en" -> listOf("$first-en")
            else -> listOf("$first-en", "en-$to")
        }
        return steps.takeIf { s -> s.all { it in table(context) } }
    }

    // ---- the language of a story ---------------------------------------------------------------

    /** All of the story's words in a row, as far as they are needed to tell. */
    private fun words(article: JSONObject): String = buildString {
        append(article.optString("title")).append('\n')
        val blocks = article.optJSONArray("blocks") ?: return@buildString
        for (i in 0 until blocks.length()) {
            val runs = blocks.optJSONObject(i)?.takeIf { it.optString("k") != "img" && it.optString("k") != "pre" }?.optJSONArray("r") ?: continue
            for (j in 0 until runs.length()) append(runs.optJSONArray(j)?.optString(0).orEmpty())
            append('\n')
            if (length > 3000) return@buildString
        }
    }

    /** What the letters say, and otherwise what the page says about itself. */
    fun guess(article: JSONObject): String {
        val text = words(article)
        val letters = text.count { it.isLetter() }.coerceAtLeast(1)
        fun many(of: CharRange, part: Int) = text.count { it in of } * part > letters
        val said = code(article.optString("lang"))
        return when {
            many('\u3040'..'\u30FF', 10) -> "ja"
            many('\uAC00'..'\uD7AF', 10) -> "ko"
            many('\u4E00'..'\u9FFF', 2) -> if (said == "zh_hant") said else "zh"
            said in setOf("ja", "ko", "zh", "zh_hant") -> ""
            else -> said
        }
    }

    /** Asks Android, which looks at the words on the phone itself. Empty when it isn't sure. Replaced in tests. */
    @JvmField
    var asks: (Context, String) -> String = { context, text ->
        val found = context.getSystemService(TextClassificationManager::class.java)?.textClassifier?.detectLanguage(TextLanguage.Request.Builder(text).build())
        if (found != null && found.localeHypothesisCount > 0) found.getLocale(0).let { if (found.getConfidenceScore(it) >= 0.7f) it.toLanguageTag() else "" } else ""
    }

    /** Pages often name the wrong language, so the words decide where Android is sure of them. [then] comes on the main thread. */
    fun tell(context: Context, article: JSONObject, then: (String) -> Unit) {
        val first = guess(article)
        val text = words(article)
        if (first in setOf("ja", "ko", "zh", "zh_hant") || text.length < 80) return then(first)
        jobs.execute {
            val found = runCatching { code(asks(context, text)) }.getOrDefault("")
            main.post { then(found.ifEmpty { first }) }
        }
    }

    // ---- what is on the phone ------------------------------------------------------------------

    /** Not part of the phone's own backup: they can always be downloaded again. */
    private fun folder(context: Context) = File(context.noBackupFilesDir, "translate")

    fun file(context: Context, pair: String, name: String): File? =
        if (table(context)[pair]?.any { it.name == name } == true) File(File(folder(context), pair), name).takeIf { it.isFile } else null

    fun parts(context: Context, pair: String): List<String> = table(context)[pair].orEmpty().map { it.name }

    fun has(context: Context, pair: String): Boolean = table(context)[pair]?.all { file(context, pair, it.name) != null } == true

    fun missing(context: Context, way: List<String>): List<String> = way.filterNot { has(context, it) }

    /** How much has to be downloaded, in bytes. */
    fun size(context: Context, pairs: List<String>): Long = pairs.sumOf { p -> table(context)[p].orEmpty().sumOf { it.size } }

    /** Each pair that is here, and its room on the phone. */
    fun kept(context: Context): List<Pair<String, Long>> =
        table(context).keys.filter { has(context, it) }.map { p -> p to (File(folder(context), p).listFiles()?.sumOf { it.length() } ?: 0L) }.sortedBy { title(it.first) }

    fun title(pair: String): String = pair.split('-').let { (from, to) -> "${if (from == "hbs") "Bosnian, Croatian, Serbian" else name(from)} \u2192 ${name(to)}" }

    fun delete(context: Context, pair: String) {
        if (pair in table(context)) File(folder(context), pair).deleteRecursively()
    }

    // ---- downloading ---------------------------------------------------------------------------

    enum class State { NONE, LOADING, FAILED, NO_ROOM }

    @Volatile var state = State.NONE
        private set
    @Volatile var got = 0L
        private set
    @Volatile var all = 0L
        private set
    @Volatile private var stopped = false
    private var loading: List<String> = emptyList()

    /** Told on the main thread about every step. Only the open article listens. */
    var onChange: (() -> Unit)? = null
    /** The same for the headlines on My feed. */
    var onHeadlines: (() -> Unit)? = null
    private fun tell() { onChange?.invoke(); onHeadlines?.invoke() }

    fun isLoading(pairs: List<String>) = state == State.LOADING && pairs.any { it in loading }

    /** Replaced in tests. */
    @JvmField
    var saver: (url: String, to: File, most: Long, stop: (Long) -> Boolean) -> Net.Saved = { url, to, most, stop -> Net.saveFrom(HOST, url, to, most, stop) }

    fun load(context: Context, pairs: List<String>) {
        if (state == State.LOADING) return
        val app = context.applicationContext ?: context
        val wanted = missing(app, pairs)
        loading = wanted
        stopped = false
        got = 0
        all = size(app, wanted)
        state = State.LOADING
        tell()
        jobs.execute {
            val end = runCatching { if (wanted.all { fetch(app, it) }) State.NONE else State.FAILED }.getOrDefault(State.FAILED)
            val room = folder(app).let { it.mkdirs(); it.usableSpace }
            main.post {
                state = if (stopped) State.NONE else if (end == State.FAILED && room < 60_000_000) State.NO_ROOM else end
                loading = emptyList()
                tell()
            }
        }
    }

    fun stop() { stopped = true }

    /** The person saw what went wrong. */
    fun forget() { if (state != State.LOADING) state = State.NONE }

    /** All files of one pair or none: they only get their place once each of them is what it should be. */
    private fun fetch(context: Context, pair: String): Boolean {
        val part = File(folder(context), "$pair.part")
        part.deleteRecursively()
        part.mkdirs()
        try {
            for (p in table(context).getValue(pair)) {
                val packed = File(part, "packed")
                val before = got
                var told = 0L
                val saved = saver(FROM + p.path, packed, p.size) { now ->
                    got = before + now
                    if (now - told > 400_000) { told = now; main.post { if (state == State.LOADING) tell() } }
                    stopped
                }
                if (saved != Net.Saved.OK || packed.length() != p.size || md5(packed) != p.md5) return false
                got = before + p.size
                GZIPInputStream(packed.inputStream().buffered(65_536)).use { from -> File(part, p.name).outputStream().use { from.copyTo(it, 65_536) } }
                packed.delete()
            }
            val place = File(folder(context), pair)
            place.deleteRecursively()
            return !stopped && part.renameTo(place)
        } finally {
            part.deleteRecursively()
        }
    }

    private fun md5(file: File): String {
        val sum = java.security.MessageDigest.getInstance("MD5")
        file.inputStream().use { input ->
            val buffer = ByteArray(65_536)
            while (true) { val n = input.read(buffer); if (n < 0) break; sum.update(buffer, 0, n) }
        }
        return sum.digest().joinToString("") { "%02x".format(it) }
    }
}
