package com.custom.glassdiscover.read

import android.annotation.SuppressLint
import android.app.ActivityManager
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import com.custom.glassdiscover.mine.MyFeed
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.InputStream

/**
 * Translates an article on the phone, with the translator that Firefox uses. It runs in a web view that shows nothing
 * and gets everything from the app itself: whatever else its page could ask for is refused, so no word of the article
 * can leave the phone from there.
 */
class Translator(private val context: Context) {
    /** Hears about one article, on the main thread. [part] gives some of its blocks, by their numbers. */
    class Ears(val part: (blocks: List<Pair<Int, JSONArray>>, done: Int, all: Int) -> Unit, val done: () -> Unit, val fault: (why: String) -> Unit)

    private val main = Handler(Looper.getMainLooper())
    private var web: WebView? = null
    private var ready = false
    private var turn = 0
    private var ears: Ears? = null
    private var job: String? = null
    val isBusy get() = ears != null

    /** Room for one language, or for the two that lie between other languages. */
    private fun hasMemory(steps: Int): Boolean {
        val now = ActivityManager.MemoryInfo()
        (context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager)?.getMemoryInfo(now) ?: return true
        return !now.lowMemory && (now.availMem == 0L || now.availMem > if (steps > 1) 1_300_000_000L else 750_000_000L)
    }

    /** [parts]: the number and the runs of each block, as in the article. [polite]: another one that works goes first. */
    @JvmOverloads
    fun start(way: List<String>, from: String, to: String, parts: List<Pair<Int, JSONArray>>, ears: Ears, polite: Boolean = false) {
        stop()
        // Two of them at once would take more memory than most phones can spare
        holder?.takeIf { it !== this }?.let { if (polite && it.isBusy) return ears.fault(GAVE_WAY) else it.fail(GAVE_WAY) }
        holder = this
        if (!hasMemory(way.size)) return ears.fault(MEMORY)
        val now = ++turn
        this.ears = ears
        main.removeCallbacks(rest)
        val pairs = JSONObject().apply { way.forEach { put(it, JSONArray(Languages.parts(context, it))) } }
        val what = JSONObject().put("pairs", pairs).put("from", from).put("to", to).put("parts", JSONArray(parts.map { JSONArray().put(it.first).put(it.second) }))
        job = "window.__translate.go($now, $what)"
        if (web == null) build()
        if (ready) run()
        waitFor()
    }

    private fun run() {
        web?.evaluateJavascript(job ?: return, null)
        job = null
    }

    /** No word from it for this long means that it won't come. */
    private val late = Runnable { fail("no answer") }
    private fun waitFor() {
        main.removeCallbacks(late)
        if (ears != null) main.postDelayed(late, 90_000L)
    }

    private fun fail(why: String) {
        val e = ears
        destroy()
        e?.fault?.invoke(why)
    }

    fun stop() {
        if (ears == null) return
        ears = null
        job = null
        turn++
        main.removeCallbacks(late)
        web?.evaluateJavascript("window.__translate && window.__translate.stop()", null)
        restSoon()
    }

    /** It takes a lot of memory, so it only stays while another story may follow. */
    private val rest = Runnable { if (ears == null) destroy() }
    private fun restSoon() {
        main.removeCallbacks(rest)
        main.postDelayed(rest, 45_000L)
    }

    fun destroy() {
        ears = null
        job = null
        ready = false
        turn++
        main.removeCallbacks(late)
        main.removeCallbacks(rest)
        web?.let { it.stopLoading(); it.removeJavascriptInterface(NAME); it.destroy() }
        web = null
        if (holder === this) holder = null
    }

    private inner class Bridge {
        @JavascriptInterface
        fun said(which: Int, what: String, value: String) { main.post { heard(which, what, value) } }
    }

    fun heard(which: Int, what: String, value: String) {
        if (web == null) return
        if (what == "ready") {
            ready = true
            return run()
        }
        val e = ears ?: return
        if (which != turn) return
        waitFor()
        when (what) {
            "part" -> {
                val from = runCatching { JSONObject(value) }.getOrNull() ?: return
                val back = from.optJSONArray("back") ?: return
                e.part((0 until back.length()).mapNotNull { i -> back.optJSONArray(i)?.let { b -> b.optJSONArray(1)?.let { b.optInt(0) to it } } }, from.optInt("done"), from.optInt("all"))
            }
            "done" -> {
                ears = null
                main.removeCallbacks(late)
                restSoon()
                e.done()
            }
            "fault" -> fail(value.trim('"').take(200))
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun build() {
        ready = false
        web = WebView(context).apply {
            settings.javaScriptEnabled = true
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            settings.setGeolocationEnabled(false)
            addJavascriptInterface(Bridge(), NAME)
            webViewClient = object : WebViewClient() {
                override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest) = answer(context, request.method, request.url?.toString().orEmpty())
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) = true
                override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
                    if (web === view) fail(MEMORY)
                    return true
                }
            }
            loadUrl(PAGE)
        }
    }

    companion object {
        private const val NAME = "Translating"
        const val MEMORY = "memory"
        const val GAVE_WAY = "gave way"
        /** The one that has the engine right now. */
        private var holder: Translator? = null
        const val PAGE = "https://${MyFeed.HOST}/translate/"
        /** Nothing but its own files. The engine is built from bytes, which counts as "eval" for a browser. */
        const val RULES = "default-src 'none'; script-src ${PAGE}page.js blob: 'unsafe-eval'; worker-src blob:; connect-src $PAGE; base-uri 'none'; form-action 'none'; frame-ancestors 'none'"

        /** Every request of that page ends here, and never on the internet. */
        fun answer(context: Context, method: String, url: String): WebResourceResponse {
            val path = url.takeIf { method == "GET" && it.startsWith(PAGE) }?.removePrefix(PAGE)
            val found: Pair<String, InputStream>? = runCatching {
                when {
                    path == null -> null
                    path.isEmpty() -> "text/html" to ByteArrayInputStream("<!doctype html><html><head><meta charset=\"utf-8\"><script src=\"/translate/page.js\"></script></head><body></body></html>".toByteArray())
                    path == "page.js" || path == "worker.js" || path == "engine.js" -> "text/javascript" to context.assets.open("translate/$path")
                    path == "engine.wasm" -> "application/octet-stream" to context.assets.open("translate/$path")
                    else -> path.split('/').takeIf { it.size == 2 }?.let { (pair, name) -> Languages.file(context, pair, name) }?.let { "application/octet-stream" to it.inputStream() }
                }
            }.getOrNull()
            val out = WebResourceResponse(found?.first ?: "text/plain", "utf-8", found?.second ?: ByteArrayInputStream(ByteArray(0)))
            if (found == null) out.setStatusCodeAndReasonPhrase(404, "Not found") else out.setStatusCodeAndReasonPhrase(200, "OK")
            out.responseHeaders = mapOf("Content-Security-Policy" to RULES, "Cache-Control" to "no-store")
            return out
        }
    }
}
