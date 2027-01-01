package com.custom.glassdiscover.web

import android.annotation.SuppressLint
import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient

/**
 * Google News only gives its own address for a story, which forwards to the article. This follows it
 * out of sight, takes the article's address, and stops before that page loads. If that takes too
 * long, the answer is Google's address, which opens the same article. One at a time, in order.
 */
class ArticleFinder(private val context: Context) {
    private val handler = Handler(Looper.getMainLooper())
    private val waiting = ArrayDeque<Triple<Uri, Long, (Uri) -> Unit>>()
    private var web: WebView? = null

    /** [patience]: how long this one may take. To share a link a little is enough, but without the address there is nothing to read. */
    fun find(link: Uri, patience: Long = SOON_MS, done: (Uri) -> Unit) {
        if (!leadsOn(link)) return done(link)
        waiting.addLast(Triple(link, patience, done))
        if (web == null) next()
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun next() {
        val (link, patience, done) = waiting.removeFirstOrNull() ?: return
        val finder = WebView(context).also { com.custom.glassdiscover.web.SignIn.closePages() }
        web = finder
        var finished = false
        fun finish(found: Uri) {
            if (finished || web !== finder) return
            finished = true
            handler.post {
                if (web === finder) {
                    drop()
                    next()
                }
            }
            done(found)
        }
        finder.settings.javaScriptEnabled = true
        finder.settings.blockNetworkImage = true
        finder.settings.userAgentString = DiscoverWebViewController.buildMobileChromeUserAgent(context)
        finder.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                val next = request.url ?: return true
                if (!request.isForMainFrame) return false
                if (next.scheme != "https" && next.scheme != "http") return true
                if (isGoogle(next.host)) return false
                finish(next)
                return true
            }

            override fun onRenderProcessGone(view: WebView, detail: android.webkit.RenderProcessGoneDetail): Boolean {
                finish(link)
                return true
            }
        }
        finder.loadUrl(link.toString())
        handler.postDelayed({ finish(link) }, patience)
    }

    private fun isGoogle(host: String?): Boolean {
        val h = host?.lowercase() ?: return true
        return h == "google.com" || h.endsWith(".google.com") || h.startsWith("consent.google.") || h in SHORT
    }

    private fun drop() {
        web?.apply { stopLoading(); destroy() }
        web = null
    }

    fun stop() {
        waiting.clear()
        drop()
    }

    companion object {
        const val SOON_MS = 4_000L
        const val TO_READ_MS = 12_000L
        fun isGoogleNews(link: Uri) = link.host?.lowercase() == "news.google.com"
        /** What the Google app writes when a story is shared from it. */
        private val SHORT = setOf("search.app", "search.app.goo.gl", "share.google", "g.co")
        /** An address that only forwards to the article. */
        fun leadsOn(link: Uri) = isGoogleNews(link) || link.host?.lowercase() in SHORT || link.host?.lowercase()?.removePrefix("www.") == "google.com" && link.path == "/share.google"
    }
}
