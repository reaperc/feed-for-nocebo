package com.custom.glassdiscover.read

import android.annotation.SuppressLint
import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.webkit.WebView
import android.webkit.WebViewClient
import com.custom.glassdiscover.mine.MyFeed
import com.custom.glassdiscover.mine.Net
import com.custom.glassdiscover.web.ArticleFinder
import org.json.JSONObject
import org.json.JSONTokener
import java.nio.charset.Charset
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * Fetches a page without cookies and takes the article out of it. The page is parsed in a web view that shows
 * nothing, where its scripts can't run and nothing of it loads. What a site doesn't give, stays out.
 */
class Reader(private val context: Context) {
    /** Either the article or the reason why there is none. */
    class Result(val article: JSONObject?, val why: String)

    private val main = Handler(Looper.getMainLooper())
    private val jobs: ExecutorService = Executors.newFixedThreadPool(2)
    private var parser: WebView? = null
    private var ready = false
    private val waiting = ArrayList<() -> Unit>()
    private val script by lazy { context.assets.open("reader.js").bufferedReader().use { it.readText() } }

    /** Calls [then] once, on the main thread. */
    fun get(url: String, then: (Result) -> Unit) {
        val address = url.replaceFirst(Regex("^http://", RegexOption.IGNORE_CASE), "https://")
        var over = false
        fun finish(result: Result) {
            if (over) return
            over = true
            then(result)
        }
        main.postDelayed({ finish(Result(null, "no answer")) }, TIMEOUT_MS)
        // Google's own address only leads to the article. What stands there is no article
        if (ArticleFinder.isGoogleNews(Uri.parse(address))) return finish(Result(null, NO_ADDRESS))
        if (jobs.isShutdown) return finish(Result(null, "no answer"))
        jobs.execute {
            val answer = runCatching { Net.get(address) }.getOrNull()
            val why = when {
                answer == null -> "no answer"
                answer.code == 401 || answer.code == 403 || answer.code == 451 -> "refused"
                answer.code == 402 -> SUBSCRIBERS
                answer.code == 404 || answer.code == 410 -> "gone"
                answer.code != 200 -> "no answer"
                !answer.type.contains("html", ignoreCase = true) && answer.type.isNotEmpty() -> NOT_HTML
                else -> null
            }
            val html = if (why == null) letters(answer!!) else ""
            main.post {
                if (over) return@post
                if (why == SUBSCRIBERS) Paid.note(context, address, true)
                if (why != null) finish(Result(null, why))
                else parse(html, answer!!.url) {
                    if (it.article != null || it.why == SUBSCRIBERS) listOf(address, answer.url).distinct().forEach { u -> Paid.note(context, u, it.article == null) }
                    finish(it)
                }
            }
        }
    }

    private fun letters(answer: Net.Answer): String {
        val body = if (answer.body.size > MOST_BYTES) answer.body.copyOf(MOST_BYTES) else answer.body
        val named = CHARSET.find(answer.type) ?: CHARSET.find(String(body, 0, minOf(body.size, 4096), Charsets.ISO_8859_1))
        val charset = named?.groupValues?.get(1)?.let { runCatching { Charset.forName(it) }.getOrNull() } ?: Charsets.UTF_8
        return String(body, charset)
    }

    private fun parse(html: String, address: String, then: (Result) -> Unit) = withParser {
        val web = parser ?: return@withParser then(Result(null, "no answer"))
        // The brackets matter: after a bare return, the line break in the script's first comment would end it all
        web.evaluateJavascript("(() => { try { return ($script\n)(${JSONObject.quote(html)}, ${JSONObject.quote(address)}); } catch (e) { return JSON.stringify({ why: '$FAILED (' + String(e && e.name).replace(/[^A-Za-z]/g, '').slice(0, 30) + ')' }); } })()") { answer ->
            val found = runCatching { JSONObject(JSONTokener(answer).nextValue() as String) }.getOrNull()
            then(when {
                found == null -> Result(null, NOTHING)
                found.has("why") -> Result(null, found.optString("why"))
                else -> Result(found.put("url", address), "")
            })
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun withParser(then: () -> Unit) {
        if (ready) return then()
        waiting.add(then)
        if (parser != null) return
        parser = WebView(context).also { com.custom.glassdiscover.web.SignIn.closePages() }.apply {
            settings.javaScriptEnabled = true
            settings.blockNetworkLoads = true
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView, url: String?) {
                    if (ready) return
                    ready = true
                    waiting.toList().also { waiting.clear() }.forEach { it() }
                }

                override fun onRenderProcessGone(view: WebView, detail: android.webkit.RenderProcessGoneDetail): Boolean {
                    forget()
                    return true
                }
            }
            loadDataWithBaseURL("https://${MyFeed.HOST}/parser", "<!doctype html><meta http-equiv=\"Content-Security-Policy\" content=\"default-src 'none'\"><title>.</title>", "text/html", "utf-8", null)
        }
    }

    private fun forget() {
        parser?.destroy()
        parser = null
        ready = false
        waiting.clear()
    }

    fun stop() {
        jobs.shutdownNow()
        main.removeCallbacksAndMessages(null)
        forget()
    }

    companion object {
        /** Reasons that lie with the app or the way there, not with the page. They go into the diagnostics as they are. */
        const val NOTHING = "the script gave nothing"
        const val FAILED = "the script failed"
        const val NOT_HTML = "not HTML"
        const val SUBSCRIBERS = "subscribers"
        const val NO_ADDRESS = "no address from Google News"

        /** Whether another try could end better. */
        fun again(why: String) = why == "no answer" || why == NOTHING || why == NO_ADDRESS || why.startsWith(FAILED)

        private const val TIMEOUT_MS = 20_000L
        private const val MOST_BYTES = 3_000_000
        private val CHARSET = Regex("charset\\s*=\\s*[\"']?([\\w-]+)", RegexOption.IGNORE_CASE)
    }
}
