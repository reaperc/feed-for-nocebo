package com.custom.glassdiscover.web

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import com.custom.glassdiscover.diagnostics.OverlayDiagnostics
import com.custom.glassdiscover.theme.Looks
import com.custom.glassdiscover.theme.ThemePreferences
import org.json.JSONArray
import org.json.JSONObject

/**
 * Google serves one batch of stories for each load of its page. So load the page again, in a web view behind
 * the visible one, and hand the stories over. The visible page never reloads. How often is up to [Pace].
 */
class MoreStories(private val context: Context, private val front: WebView) {
    private val handler = Handler(Looper.getMainLooper())
    private var hidden: WebView? = null
    private var shade: View? = null
    private var done: ((JSONObject) -> Unit)? = null
    private var known = emptySet<Int>()
    private var startedMs = 0L
    private var ask: Runnable? = null
    private val tooSlow = Runnable { giveUp() }
    private val idle = Runnable { if (done == null) stop() }

    private val shared by lazy { asset(DiscoverWebViewController.SHARED_SCRIPT_ASSET) }
    private val harvest by lazy { asset("feed_harvest.js") }
    private val kind by lazy { asset("feed_kind.js") }
    private val reserve get() = kept(context)
    private val pace get() = pace(context)
    private fun asset(name: String) = context.assets.open(name).bufferedReader().use { it.readText() }

    /**
     * [request] is JSON from the visible page. Calls [then] once: with stories, or with a time to wait and why.
     * [refresh] asks Google for the newest, so what is kept doesn't count as an answer; [byHand] is a person's own wish.
     */
    fun load(url: String, request: String, refresh: Boolean = false, byHand: Boolean = false, then: (JSONObject) -> Unit) {
        cancel()
        val asked = runCatching { JSONObject(request) }.getOrDefault(JSONObject())
        known = asked.optJSONArray("styles")?.let { a -> (0 until minOf(a.length(), 600)).map { a.optInt(it) }.toSet() }.orEmpty()
        reserve.open(context)
        if (asked.optBoolean("first")) reserve.newPage()
        if (!refresh) reserve.take()?.let { return then(reserve.answer(it, known).put("kept", true)) }
        val now = Now.ms()
        val wait = pace.wait(now, byHand)
        if (wait > 0) {
            OverlayDiagnostics.recordMorePage(context, if (pace.resting(now) > 0) "resting" else "waiting for its turn")
            return then(JSONObject().put("wait", wait))
        }
        pace.loaded(now)
        done = then
        startedMs = SystemClock.elapsedRealtime()
        val web = hidden ?: open()
        web.loadUrl(url, FeedOpener.languageHeaders())
        handler.postDelayed(tooSlow, TIMEOUT_MS)
    }

    /** The feed is out of sight, where a page doesn't draw or load on. That is nobody's failure. */
    fun pause() {
        if (done != null) finish(JSONObject().put("wait", 4_000), "stopped, feed closed")
        stop()
    }

    /** The reader has had these on the screen, so they aren't new the next time. */
    fun seen(keys: String) {
        val list = runCatching { JSONArray(keys) }.getOrNull() ?: return
        for (i in 0 until minOf(list.length(), 200)) reserve.seen(list.optString(i))
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun open(): WebView {
        val web = WebView(context).also { com.custom.glassdiscover.web.SignIn.closePages() }
        hidden = web
        web.isFocusable = false
        web.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        web.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            useWideViewPort = true
            loadWithOverviewMode = true
            textZoom = front.settings.textZoom
            userAgentString = front.settings.userAgentString
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                isAlgorithmicDarkeningAllowed = front.settings.isAlgorithmicDarkeningAllowed
            }
        }
        web.webViewClient = object : WebViewClient() {
            // It may only move between addresses of Google's home page
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                val next = request.url ?: return true
                if (request.isForMainFrame && isRefusal(next)) refused("check")
                val path = next.path.orEmpty()
                val home = path.isEmpty() || path == "/" || path == "/webhp" || path == "/setprefs"
                return !(next.scheme == "https" && home && isGoogle(next))
            }

            override fun onReceivedHttpError(view: WebView, request: WebResourceRequest, response: WebResourceResponse) {
                if (!request.isForMainFrame) return
                if (response.statusCode == 429 || response.statusCode == 503) refused("code ${response.statusCode}")
                else failed("code ${response.statusCode}")
            }

            override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                if (request.isForMainFrame) failed("no connection")
            }

            override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
                if (hidden === web) {
                    pace.empty(Now.ms())
                    val then = done
                    finish(JSONObject(), "page crashed")
                    if (then == null) stop()
                }
                return true
            }

            override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
                ask?.let(handler::removeCallbacks)
            }

            override fun onPageCommitVisible(view: WebView, url: String?) = look(web)
        }
        // Behind the visible page and covered by it, at the same size, so that it lays out alike
        // A plain sheet between the two keeps it out of sight when the visible page bounces
        val sheet = View(context).apply {
            setBackgroundColor(Looks.current(context).page)
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        shade = sheet
        (front.parent as? ViewGroup)?.let { parent ->
            val full = ViewGroup.LayoutParams.MATCH_PARENT
            parent.addView(web, 0, ViewGroup.LayoutParams(full, full))
            parent.addView(sheet, 1, ViewGroup.LayoutParams(full, full))
        }
        return web
    }

    /** Google asks for fewer visits, so there are none for half an hour or more. */
    private fun refused(how: String) {
        val now = Now.ms()
        pace.empty(now, refused = true)
        record(how)
        if (done != null) finish(JSONObject().put("wait", pace.resting(now)), "refused")
    }

    private fun failed(how: String) {
        if (done == null) return
        val now = Now.ms()
        pace.noAnswer(now)
        record(how)
        finish(JSONObject().put("wait", pace.resting(now)).put("why", "no answer"), how)
    }

    /** The time is up. What kind of page came decides how long Google is left alone. */
    private fun giveUp() {
        val web = hidden ?: return
        web.evaluateJavascript("$shared\n$kind") { found ->
            if (hidden !== web || done == null) return@evaluateJavascript
            val what = kindOf(found)
            record(what)
            val now = Now.ms()
            if (what.startsWith("still loading")) pace.noAnswer(now) else pace.empty(now)
            finish(JSONObject().put("wait", pace.resting(now)).put("why", "no stories"), "no stories")
        }
        // A page that doesn't even answer this
        handler.postDelayed({ if (hidden === web && done != null) failed("no reply") }, 2_000)
    }

    private fun record(what: String) = OverlayDiagnostics.recordGoogle(context, "more", what)

    private fun look(web: WebView) {
        ask?.let(handler::removeCallbacks)
        if (done == null) return
        val ids = JSONArray(reserve.styleIds().toList()).toString()
        val again = object : Runnable {
            override fun run() {
                if (hidden !== web || done == null) return
                web.evaluateJavascript("$shared\n$harvest($ids)") { answer ->
                    if (hidden !== web || done == null) return@evaluateJavascript
                    val batch = if (answer != null && answer.startsWith("{")) runCatching { JSONObject(answer) }.getOrNull() else null
                    if (batch != null) {
                        val some = reserve.add(batch)
                        pace.worked()
                        record("stories ${some.size}")
                        finish(reserve.answer(some, known), "ok")
                    } else handler.postDelayed(this, POLL_MS)
                }
            }
        }
        ask = again
        handler.postDelayed(again, POLL_MS)
    }

    private fun finish(answer: JSONObject, how: String) {
        val then = done ?: return
        OverlayDiagnostics.recordMorePage(context, "$how in ${SystemClock.elapsedRealtime() - startedMs} ms")
        cancel()
        // One that failed may be stuck. A working one stays for the next page, which starts sooner in it
        if (how != "ok") stop() else handler.postDelayed(idle, IDLE_MS)
        then(answer)
    }

    private fun cancel() {
        done = null
        ask?.let(handler::removeCallbacks)
        ask = null
        handler.removeCallbacks(tooSlow)
        handler.removeCallbacks(idle)
    }

    fun stop() {
        cancel()
        val web = hidden ?: return
        hidden = null
        shade?.let { (it.parent as? ViewGroup)?.removeView(it) }
        shade = null
        web.stopLoading()
        (web.parent as? ViewGroup)?.removeView(web)
        // Not in the middle of one of its own callbacks
        handler.post { web.destroy() }
    }

    companion object {
        private const val POLL_MS = 100L
        private const val TIMEOUT_MS = 12_000L
        private const val IDLE_MS = 20_000L

        fun isGoogle(uri: Uri) = uri.host.orEmpty().matches(Regex("(www\\.)?google\\.[a-z.]{2,6}"))

        /** The page on which Google asks whether someone is a person. It is never worked around. */
        fun isRefusal(uri: Uri) = isGoogle(uri) && uri.path.orEmpty().startsWith("/sorry")

        fun kindOf(answer: String?) = answer.orEmpty().trim('"').filter { it.isLetterOrDigit() || it in " =" }.take(60).ifEmpty { "no reply" }

        // For all feeds of this app, since they share one Google account. Only used on the main thread.
        private var keptStories: KeptStories? = null
        private var sharedPace: Pace? = null
        fun kept(context: Context): KeptStories = keptStories ?: KeptStories().also { keptStories = it }
        fun pace(context: Context): Pace = sharedPace ?: Pace(ThemePreferences.prefs(context)).also { sharedPace = it }

        /** For tests: as after a restart of the app. */
        fun restart() { keptStories = null; sharedPace = null }
    }
}
