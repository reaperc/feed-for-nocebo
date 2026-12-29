package com.custom.glassdiscover.read

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.widget.FrameLayout
import com.custom.glassdiscover.R
import com.custom.glassdiscover.theme.FeedOptions
import com.custom.glassdiscover.theme.ThemePreferences
import org.json.JSONArray
import org.json.JSONObject

/**
 * What a finger that rests on an article does: it picks a word, and more while it moves on. One word gets its meaning,
 * and what was picked can be highlighted, copied or shared. The page itself only answers where the words are: marks.js.
 */
class Marker(
    private val context: Context,
    private val page: () -> ArticleView?,
    private val frame: () -> FrameLayout?,
    private val insets: () -> IntArray,
    private val story: () -> ReaderPanel.Story?,
    private val language: () -> String,
    private val openPage: (Uri) -> Unit,
    private val share: (String, String) -> Unit,
    private val all: () -> Unit
) {
    private val script by lazy { listOf("article_words.js", "marks.js").joinToString("\n;") { name -> context.assets.open(name).bufferedReader().use { it.readText() } } }
    private val store = Highlights(context)
    private val main = Handler(Looper.getMainLooper())
    private val density = context.resources.displayMetrics.density
    private var card: WordCard? = null
    private var turn = 0
    private var led = -LED_MS

    /** A finger rests on the text and picks. */
    var holding = false
        private set
    /** The page's answer to the last question is still out, and where the finger went meanwhile. */
    private var asking = false
    private var next: Pair<Float, Float>? = null
    private var lifted = false
    private var picked: JSONObject? = null
    private var several = false

    /** The page moves by itself right now, so that isn't the person's own scroll. */
    val leads get() = SystemClock.uptimeMillis() - led < LED_MS

    private fun marks() = Highlights.isOn(context)
    private fun words() = FeedOptions.isOn(context, FeedOptions.READ_WORDS)

    // ---- the page ----------------------------------------------------------------------------

    /** Another article is on its way. */
    fun fresh() {
        turn++
        reset()
        close(atOnce = true)
    }

    private fun reset() {
        holding = false
        asking = false
        next = null
        lifted = false
        picked = null
        several = false
    }

    /** The article is on the page: its marked lines light up. [to]: the one that the person came for. */
    fun ready(to: String? = null) {
        val url = story()?.url ?: return
        val here = store.of(url)
        if (here.isEmpty()) return
        ask("draw(${json(here)})") {
            if (to != null) ask("goTo(${JSONObject.quote(to)}, 60, false)") { found -> if (found == "true") led = SystemClock.uptimeMillis() }
        }
    }

    private fun json(marks: List<Highlights.Mark>) = JSONArray(marks.map { it.json() })
    private fun redraw() { story()?.url?.let { ask("draw(${json(store.of(it))})") {} } }

    private fun ask(call: String, then: (String) -> Unit) {
        val on = page() ?: return
        val now = turn
        on.evaluateJavascript("window.__marks ? window.__marks.$call : 'none'") { answer ->
            if (page() !== on || now != turn) return@evaluateJavascript
            if (answer != "\"none\"") then(answer) else on.evaluateJavascript("$script\n;window.__marks.$call") { if (page() === on && now == turn) then(it) }
        }
    }

    private fun near(at: Float) = String.format(java.util.Locale.ROOT, "%.1f", at / density)

    // ---- the finger --------------------------------------------------------------------------

    /** False when nothing here is for a finger that rests. */
    fun hold(x: Float, y: Float): Boolean {
        if (!marks() && !words()) return false
        close()
        reset()
        holding = true
        asking = true
        ask("hold(${near(x)}, ${near(y)})") { answer ->
            asking = false
            picked = runCatching { JSONObject(answer) }.getOrNull()
            if (picked == null) reset() else on()
        }
        return true
    }

    fun drag(x: Float, y: Float) {
        if (!holding) return
        next = x to y
        on()
    }

    /** The finger is gone. Without [kept], something else took the touch. */
    fun lift(kept: Boolean) {
        if (!holding) return
        if (!kept) { reset(); return clear() }
        lifted = true
        on()
    }

    /** One question at a time: the newest place of the finger, and at the end what to do with it all. */
    private fun on() {
        if (asking || picked == null) return
        val to = next
        if (to != null) {
            next = null
            asking = true
            ask("drag(${near(to.first)}, ${near(to.second)})") { answer ->
                asking = false
                runCatching { JSONObject(answer) }.getOrNull()?.let { now ->
                    if (now.optInt("n") > 1) several = true
                    if (now.optString("q") != picked?.optString("q")) page()?.performHapticFeedback(android.view.HapticFeedbackConstants.TEXT_HANDLE_MOVE)
                    picked?.put("q", now.optString("q"))?.put("n", now.optInt("n"))
                }
                on()
            }
            return
        }
        if (!lifted) return
        holding = false
        val what = picked ?: return
        val mark = what.optString("id").takeIf { it.isNotEmpty() && !several }?.let(store::get)
        when {
            several && what.optInt("n") > 1 -> lines(what.optString("q"))
            words() -> word(what, mark)
            mark != null -> marked(mark)
            else -> sentence()
        }
    }

    /** A short tap: closes the card, or opens the one of a marked line. */
    fun tap(x: Float, y: Float) {
        if (close()) return
        if (!marks() || story()?.url?.let { store.of(it).isEmpty() } != false) return
        ask("at(${near(x)}, ${near(y)})") { answer -> store.get(answer.trim('"'))?.let(::marked) }
    }

    // ---- the card ----------------------------------------------------------------------------

    private fun card(): WordCard? = card ?: frame()?.let { WordCard(context, it, insets()) }?.also { card = it }

    private fun clearOf() {
        val high = card?.high() ?: return
        ask("clearOf($high, ${FeedOptions.animate(context)})") { if (it == "true") led = SystemClock.uptimeMillis() }
    }

    private fun word(what: JSONObject, mark: Highlights.Mark?) {
        val word = what.optString("w")
        val shown = card() ?: return
        val now = ++looking
        val buttons = listOfNotNull(
            if (!marks()) null else if (mark != null) WordCard.Button(R.id.word_unmark, R.string.mark_remove) { unmark(mark) } else WordCard.Button(R.id.word_mark, R.string.mark_sentence) { sentence() },
            WordCard.Button(R.id.word_copy, R.string.mark_copy) { copy(word) }
        )
        // Nobody finds this by chance, so it's said a few times
        val prefs = ThemePreferences.prefs(context)
        val told = prefs.getInt(HINTS, 0)
        val hint = marks() && mark == null && told < 5
        if (hint) prefs.edit().putInt(HINTS, told + 1).apply()
        fun say(text: CharSequence, entry: Dictionary.Entry? = null) {
            val from = entry?.let { e -> context.getString(R.string.word_source) to { close(); openPage(Uri.parse(e.page)) } }
            shown.show(entry?.word ?: word, true, if (hint) shown.withHint(text, context.getString(R.string.mark_hint)) else text, from, buttons)
            clearOf()
        }
        say(context.getString(R.string.word_looking))
        val lang = language()
        val start = what.optBoolean("start")
        Thread {
            val answer = runCatching { Dictionary.find(word, lang, start) }.getOrDefault(Dictionary.Answer(null, false))
            main.post {
                if (now != looking || card !== shown) return@post
                val entry = answer.entry
                if (entry != null) say(shown.list(entry), entry)
                else say(context.getString(if (answer.answered) R.string.word_none else R.string.word_no_answer))
            }
        }.start()
    }

    private var looking = 0

    private fun sentence() = ask("sentence()") { answer -> runCatching { JSONObject(answer) }.getOrNull()?.let { lines(it.optString("q")) } }

    /** What was picked, before anything is done with it. */
    private fun lines(text: String) {
        looking++
        if (text.isBlank()) return clear()
        card()?.show("\u201C$text\u201D", false, "", null, listOfNotNull(
            if (marks()) WordCard.Button(R.id.word_mark, R.string.mark_add) { mark() } else null,
            WordCard.Button(R.id.word_copy, R.string.mark_copy) { copy(text) },
            WordCard.Button(R.id.word_share, R.string.reader_share) { shareLine(text) }
        ))
        clearOf()
    }

    private fun marked(mark: Highlights.Mark) {
        looking++
        card()?.show("\u201C${mark.words}\u201D", false, "", null, listOf(
            WordCard.Button(R.id.word_unmark, R.string.mark_remove) { unmark(mark) },
            WordCard.Button(R.id.word_copy, R.string.mark_copy) { copy(mark.words) },
            WordCard.Button(R.id.word_share, R.string.reader_share) { shareLine(mark.words) },
            WordCard.Button(R.id.word_all, R.string.marks_all) { close(); all() }
        ))
    }

    private fun mark() = ask("take()") { answer ->
        val parts = runCatching { JSONArray(answer) }.getOrNull() ?: return@ask
        val here = story() ?: return@ask
        val new = store.add(here, parts)
        ask("clear()") {}
        if (new == null) return@ask done(context.getString(R.string.mark_full), null)
        redraw()
        done(context.getString(R.string.mark_added)) { store.remove(new.id); redraw() }
    }

    private fun unmark(mark: Highlights.Mark) {
        val gone = store.remove(mark.id) ?: return
        ask("clear()") {}
        redraw()
        done(context.getString(R.string.mark_removed)) { store.back(gone); redraw() }
    }

    /** A few words for a moment, with a way back. */
    private fun done(words: String, undo: (() -> Unit)?) {
        val now = ++looking
        val shown = card() ?: return
        shown.show(words, false, "", null, listOfNotNull(
            undo?.let { WordCard.Button(R.id.word_undo, R.string.action_undo) { it(); close() } },
            WordCard.Button(R.id.word_all, R.string.marks_all) { close(); all() }
        ))
        main.postDelayed({ if (now == looking && card === shown) close() }, SHOW_MS)
    }

    private fun copy(text: String) {
        runCatching { context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText(context.getString(R.string.part_marks), text)) }
        close()
    }

    private fun shareLine(text: String) {
        val link = story()?.url ?: return
        close()
        share("\u201C$text\u201D", link)
    }

    private fun clear() { if (page() != null) ask("clear()") {} }

    /** False when there was none. */
    fun close(atOnce: Boolean = false): Boolean {
        val gone = card ?: return false
        card = null
        looking++
        picked = null
        if (!atOnce) clear()
        gone.leave()
        return true
    }

    private companion object {
        const val LED_MS = 700L
        const val SHOW_MS = 4_000L
        const val HINTS = "mark_hints"
    }
}
