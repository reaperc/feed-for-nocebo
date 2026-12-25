package com.custom.glassdiscover.web

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import com.custom.glassdiscover.diagnostics.OverlayDiagnostics
import com.custom.glassdiscover.theme.ThemePreferences

/**
 * Google serves one batch of stories for each load of its page. So load the page once more, in a
 * web view behind the visible one, and hand its stories over. The visible page never reloads.
 */
class MoreStories(private val context: Context, private val front: WebView) {
    private val handler = Handler(Looper.getMainLooper())
    private var hidden: WebView? = null
    private var shade: View? = null
    private var done: ((String?) -> Unit)? = null
    private var startedMs = 0L
    private var ask: Runnable? = null

    private val shared by lazy { asset(DiscoverWebViewController.SHARED_SCRIPT_ASSET) }
    private val harvest by lazy { asset("feed_harvest.js") }
    private fun asset(name: String) = context.assets.open(name).bufferedReader().use { it.readText() }

    /** [knownStyles] is a list of numbers from the visible page. Calls [then] once, with JSON or null. */
    @SuppressLint("SetJavaScriptEnabled")
    fun load(url: String, knownStyles: String, then: (String?) -> Unit) {
        stop()
        val known = if (knownStyles.matches(Regex("\\[[-0-9,]*]"))) knownStyles else "[]"
        val web = WebView(context)
        hidden = web
        done = then
        startedMs = SystemClock.elapsedRealtime()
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
                val path = next.path.orEmpty()
                val home = path.isEmpty() || path == "/" || path == "/webhp" || path == "/setprefs"
                return !(next.scheme == "https" && home && next.host.orEmpty().matches(Regex("(www\\.)?google\\.[a-z.]{2,6}")))
            }

            override fun onPageCommitVisible(view: WebView, url: String?) = look(web, known)
        }
        // Behind the visible page and covered by it, at the same size, so that it lays out alike
        // A plain sheet between the two keeps it out of sight when the visible page bounces
        val sheet = View(context).apply {
            setBackgroundColor(if (ThemePreferences.isDarkResolved(context)) Color.BLACK else Color.WHITE)
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        shade = sheet
        (front.parent as? ViewGroup)?.let { parent ->
            val full = ViewGroup.LayoutParams.MATCH_PARENT
            parent.addView(web, 0, ViewGroup.LayoutParams(full, full))
            parent.addView(sheet, 1, ViewGroup.LayoutParams(full, full))
        }
        web.loadUrl(url, FeedOpener.languageHeaders())
        handler.postDelayed({ if (hidden === web) finish(null, "too slow") }, TIMEOUT_MS)
    }

    private fun look(web: WebView, known: String) {
        ask?.let(handler::removeCallbacks)
        val again = object : Runnable {
            override fun run() {
                if (hidden !== web) return
                web.evaluateJavascript("$shared\n$harvest($known)") { answer ->
                    if (hidden !== web) return@evaluateJavascript
                    if (answer != null && answer.startsWith("{")) finish(answer, "ok") else handler.postDelayed(this, POLL_MS)
                }
            }
        }
        ask = again
        handler.postDelayed(again, POLL_MS)
    }

    private fun finish(answer: String?, how: String) {
        val then = done
        val took = SystemClock.elapsedRealtime() - startedMs
        OverlayDiagnostics.recordMorePage(context, "$how in $took ms")
        stop()
        then?.invoke(answer)
    }

    fun stop() {
        done = null
        ask?.let(handler::removeCallbacks)
        ask = null
        val web = hidden ?: return
        hidden = null
        shade?.let { (it.parent as? ViewGroup)?.removeView(it) }
        shade = null
        web.stopLoading()
        (web.parent as? ViewGroup)?.removeView(web)
        // Not in the middle of one of its own callbacks
        handler.post { web.destroy() }
    }

    private companion object {
        const val POLL_MS = 250L
        const val TIMEOUT_MS = 15_000L
    }
}
