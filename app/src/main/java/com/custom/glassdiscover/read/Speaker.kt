package com.custom.glassdiscover.read

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import com.custom.glassdiscover.R
import com.custom.glassdiscover.theme.ThemePreferences
import org.json.JSONObject
import java.text.BreakIterator
import java.util.Locale

/**
 * Reads an article aloud with the voice that the phone has. Only voices that work on the phone itself are used, so the
 * article isn't sent to a voice service. All calls come from the main thread.
 */
class Speaker(private val context: Context, private val onChange: () -> Unit) {
    enum class State { OFF, STARTING, PLAYING, PAUSED, TROUBLE }

    /** A few sentences, and where they stand: which block of the article, -1 for its headline, and the first letter in it. */
    class Part(val text: String, val block: Int, val from: Int)

    var state = State.OFF
        private set

    /** The part being read, from 0, and how many there are. */
    var at = 0
        private set
    var parts: List<Part> = emptyList()
        private set
    val pieces: List<String> get() = parts.map { it.text }
    val part: Part? get() = parts.getOrNull(at)

    /** Which letters of the part sound now. Not every voice says so. */
    var word: IntRange? = null
        private set
    var onWord: (() -> Unit)? = null

    /** What to tell the person when it can't read. */
    var trouble = ""
        private set

    /** The same in one word, for [com.custom.glassdiscover.listen.Radio]: engine, voice, busy, or broke. */
    var why = ""
        private set

    /** It read to the very end. Not after [stop]. */
    var onEnd: (() -> Unit)? = null

    private val main = Handler(Looper.getMainLooper())
    private val audio = context.getSystemService(AudioManager::class.java)
    private var voice: TextToSpeech? = null
    private var ready = false
    private var language: Locale = Locale.ENGLISH
    private var turn = 0
    private var interrupted = false
    private var listening = false

    private val sound = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()
    private val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN).setAudioAttributes(sound).setWillPauseWhenDucked(true)
        .setOnAudioFocusChangeListener({ change -> focusChanged(change) }, main).build()

    /** Headphones came out: nobody wants the article on the speaker then. */
    private val unplugged = object : BroadcastReceiver() {
        override fun onReceive(c: Context?, i: Intent?) = pause()
    }

    @JvmOverloads
    fun play(article: JSONObject, from: Int = 0) {
        stop()
        parts = partsOf(article)
        if (parts.isEmpty()) return
        at = from.coerceIn(0, parts.lastIndex)
        language = languageOf(article.optString("lang"), pieces.joinToString(" ").take(3000))
        state = State.STARTING
        val now = turn
        if (ready) start()
        else if (voice == null) {
            voice = TextToSpeech(context.applicationContext ?: context) { answer ->
                main.post {
                    if (answer == TextToSpeech.SUCCESS && voice != null) {
                        ready = true
                        if (state == State.STARTING) start()
                    } else {
                        voice?.shutdown()
                        voice = null
                        if (state == State.STARTING) fail("engine", context.getString(R.string.listen_no_engine))
                    }
                }
            }
        }
        // An engine that never answers
        main.postDelayed({ if (now == turn && state == State.STARTING) fail("engine", context.getString(R.string.listen_no_engine)) }, 10_000L)
        onChange()
    }

    private fun start() {
        val tts = voice ?: return
        if (!chooseVoice(tts)) return fail("voice", context.getString(R.string.listen_no_voice, language.getDisplayLanguage(context.resources.configuration.locales[0])))
        tts.setAudioAttributes(sound)
        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(id: String) = told(id) { at = it; word = null; onChange() }
            override fun onRangeStart(id: String, start: Int, end: Int, frame: Int) = told(id) {
                val said = parts[it].text.length
                if (it == at && start in 0 until end && end <= said) { word = start until end; onWord?.invoke() }
            }
            override fun onDone(id: String) = told(id) { if (it == parts.lastIndex) { stop(); onEnd?.invoke() } }

            @Deprecated("Older engines call this one")
            override fun onError(id: String) = told(id) { fail("broke", context.getString(R.string.listen_broke)) }
            override fun onError(id: String, code: Int) = told(id) { fail("broke", context.getString(R.string.listen_broke)) }
        })
        speak()
    }

    private fun told(id: String, then: (Int) -> Unit) {
        main.post {
            val (of, piece) = id.split(":").map { it.toIntOrNull() ?: -1 }.let { it.getOrElse(0) { -1 } to it.getOrElse(1) { -1 } }
            if (of == turn && state == State.PLAYING && piece in parts.indices) then(piece)
        }
    }

    /** False when the phone has no voice of its own for the language. */
    private fun chooseVoice(tts: TextToSpeech): Boolean = runCatching {
        if (tts.setLanguage(language) < TextToSpeech.LANG_AVAILABLE) return false
        val now = tts.voice ?: return true
        if (onPhone(now)) return true
        val other = tts.voices.orEmpty().filter { onPhone(it) && it.locale.language == now.locale.language }.maxByOrNull { it.quality } ?: return false
        tts.voice = other
        true
    }.getOrDefault(false)

    private fun onPhone(v: Voice) = !v.isNetworkConnectionRequired && TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED !in v.features.orEmpty()

    private fun speak() {
        val tts = voice ?: return
        turn++
        word = null
        tts.stop()
        if (audio?.requestAudioFocus(focus) == AudioManager.AUDIOFOCUS_REQUEST_FAILED) return fail("busy", context.getString(R.string.listen_busy))
        listenForUnplugging(true)
        tts.setSpeechRate(speed() / 100f)
        state = State.PLAYING
        // All at once, so that the engine goes on by itself while the screen is off
        for (i in at..parts.lastIndex) {
            val how = if (i == at) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
            if (tts.speak(parts[i].text, how, Bundle(), "$turn:$i") != TextToSpeech.SUCCESS) return fail("broke", context.getString(R.string.listen_broke))
        }
        onChange()
    }

    private fun focusChanged(change: Int) {
        when (change) {
            AudioManager.AUDIOFOCUS_GAIN -> if (interrupted && state == State.PAUSED) { interrupted = false; speak() }
            AudioManager.AUDIOFOCUS_LOSS -> pause()
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT, AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> if (state == State.PLAYING) {
                hold()
                interrupted = true // a call or a direction: go on afterwards
            }
        }
    }

    /** The voice can't stop in the middle of a sentence and go on there, so the part starts over later. */
    private fun hold() {
        turn++
        voice?.stop()
        state = State.PAUSED
        onChange()
    }

    fun pause() {
        interrupted = false
        if (state != State.PLAYING) return
        hold()
        quiet()
    }

    fun toggle() {
        when (state) {
            State.PLAYING -> pause()
            State.PAUSED -> { interrupted = false; speak() }
            else -> {}
        }
    }

    /** To another part of it. */
    fun goTo(piece: Int) {
        if (state != State.PLAYING && state != State.PAUSED) return
        at = piece.coerceIn(0, parts.lastIndex)
        if (state == State.PLAYING) speak() else onChange()
    }

    fun speed(): Int = ThemePreferences.prefs(context).getInt(SPEED, 100).coerceIn(50, 300)

    fun nextSpeed() {
        val next = SPEEDS.firstOrNull { it > speed() } ?: SPEEDS.first()
        ThemePreferences.prefs(context).edit().putInt(SPEED, next).apply()
        if (state == State.PLAYING) speak() else onChange()
    }

    private fun fail(why: String, words: String) {
        turn++
        voice?.stop()
        quiet()
        this.why = why
        trouble = words
        state = State.TROUBLE
        onChange()
    }

    fun stop() {
        turn++
        interrupted = false
        if (ready) voice?.stop()
        quiet()
        at = 0
        word = null
        val was = state
        state = State.OFF
        if (was != State.OFF) onChange()
    }

    private fun quiet() {
        audio?.abandonAudioFocusRequest(focus)
        listenForUnplugging(false)
    }

    private fun listenForUnplugging(on: Boolean) {
        if (on == listening) return
        listening = on
        val app = context.applicationContext ?: context
        runCatching {
            if (!on) app.unregisterReceiver(unplugged)
            else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) app.registerReceiver(unplugged, IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY), Context.RECEIVER_NOT_EXPORTED)
            else app.registerReceiver(unplugged, IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY))
        }
    }

    fun destroy() {
        stop()
        main.removeCallbacksAndMessages(null)
        voice?.shutdown()
        voice = null
        ready = false
    }

    companion object {
        private const val SPEED = "listen_speed"
        private val SPEEDS = intArrayOf(80, 100, 120, 150, 200)
        private const val LONG = 400
        private const val TOO_LONG = 1500

        /** The headline and the text, in parts of a few sentences. Code and pictures are left out. */
        fun piecesOf(article: JSONObject): List<String> = partsOf(article).map { it.text }

        fun partsOf(article: JSONObject): List<Part> {
            val out = ArrayList<Part>()
            article.optString("title").trim().takeIf { it.isNotEmpty() }?.let { out.add(Part(it, -1, 0)) }
            val blocks = article.optJSONArray("blocks") ?: return out
            for (i in 0 until blocks.length()) {
                val block = blocks.optJSONObject(i) ?: continue
                if (block.optString("k") !in setOf("p", "h", "li", "q")) continue
                val runs = block.optJSONArray("r") ?: continue
                val text = (0 until runs.length()).joinToString("") { runs.optJSONArray(it)?.optString(0).orEmpty() }.replace(Regex("\\s+"), " ").trim()
                if (text.any { it.isLetterOrDigit() }) split(text, i, out)
            }
            return out
        }

        private fun split(text: String, block: Int, out: MutableList<Part>) {
            fun add(from: Int, to: Int) {
                var a = from
                var b = to
                while (a < b && text[a].isWhitespace()) a++
                while (b > a && text[b - 1].isWhitespace()) b--
                if (b > a) out.add(Part(text.substring(a, b), block, a))
            }
            val ends = BreakIterator.getSentenceInstance()
            ends.setText(text)
            var from = 0
            var last = 0
            while (true) {
                val end = ends.next()
                if (end == BreakIterator.DONE) break
                if (end - from > LONG && last > from) { add(from, last); from = last }
                last = end
            }
            while (from < text.length) { add(from, minOf(from + TOO_LONG, text.length)); from += TOO_LONG }
        }

        /** What the page says it is in, unless its letters say otherwise. */
        fun languageOf(said: String, text: String): Locale {
            val letters = text.count { it.isLetter() }.coerceAtLeast(1)
            val kana = text.count { it in '\u3040'..'\u30FF' }
            val hangul = text.count { it in '\uAC00'..'\uD7AF' }
            val han = text.count { it in '\u4E00'..'\u9FFF' }
            if (kana * 10 > letters) return Locale.JAPAN
            if (hangul * 10 > letters) return Locale.KOREA
            val phone = Locale.getDefault()
            val page = Locale.forLanguageTag(said.replace('_', '-')).takeIf { it.language.isNotEmpty() && it.language != "und" }
            if (han * 2 > letters) return page?.takeIf { it.language == "zh" } ?: Locale.CHINA
            // A page in Latin letters that calls itself Japanese has the wrong label
            val fits = page?.takeIf { it.language !in setOf("ja", "ko", "zh") }
            if (fits != null) return if (fits.country.isEmpty() && fits.language == phone.language) phone else fits
            return if (phone.language in setOf("ja", "ko", "zh")) Locale.US else phone
        }
    }
}
