package com.custom.glassdiscover.read

import android.content.Context
import android.os.SystemClock
import android.webkit.WebView
import com.custom.glassdiscover.theme.FeedOptions
import org.json.JSONObject

/**
 * Follow along: the part of an article that is being read aloud lights up on its page, and the page moves with it. The
 * page keeps still for a while after a finger was on it.
 */
class Follow(private val context: Context, private val page: () -> WebView?, private val low: () -> Int) {
    private val script by lazy { listOf("article_words.js", "follow.js").joinToString("\n;") { name -> context.assets.open(name).bufferedReader().use { it.readText() } } }
    private var touched = -FREE_MS
    private var led = -LED_MS
    private var lit = false

    /** The page moves by itself right now, so that isn't the person's own scroll. */
    val leads get() = SystemClock.uptimeMillis() - led < LED_MS

    fun touch() {
        touched = SystemClock.uptimeMillis()
        led = -LED_MS
    }

    /** Another article is on the page. */
    fun fresh() {
        touched = -FREE_MS
        led = -LED_MS
        lit = false
    }

    /** [word]: from where to where in the part the voice is right now, once it says so. */
    fun show(part: Speaker.Part, word: IntRange?) {
        val how = FeedOptions.get(context, FeedOptions.READ_FOLLOW)
        if (how == OFF) return off()
        val go = how != LIGHT_ONLY && SystemClock.uptimeMillis() - touched >= FREE_MS
        val at = word?.let { "[${it.first},${it.last + 1},${how == WITH_WORDS}]" } ?: "null"
        val call = "window.__follow.show(${part.block},${part.from},${JSONObject.quote(part.text)},$at,${low()},$go,${FeedOptions.animate(context)})"
        lit = true
        run(call)
    }

    fun off() {
        if (!lit) return
        lit = false
        page()?.evaluateJavascript("window.__follow && window.__follow.off()", null)
    }

    private fun run(call: String) {
        val on = page() ?: return
        on.evaluateJavascript("window.__follow ? $call : 'none'") { answer ->
            if (page() !== on || !lit) return@evaluateJavascript
            if (answer == "\"none\"") on.evaluateJavascript("$script\n;$call") { if (it == "true") led = SystemClock.uptimeMillis() }
            else if (answer == "true") led = SystemClock.uptimeMillis()
        }
    }

    companion object {
        private const val FREE_MS = 8_000L
        /** A smooth scroll takes about this long. */
        private const val LED_MS = 1_200L
        // The values of the option, in its order
        private const val LIGHT_ONLY = 1
        const val WITH_WORDS = 2
        const val OFF = 3
        fun isOn(context: Context) = FeedOptions.get(context, FeedOptions.READ_FOLLOW) != OFF
    }
}
