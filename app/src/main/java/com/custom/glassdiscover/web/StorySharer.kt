package com.custom.glassdiscover.web

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient

/** Hands a story's title and link to Android's share menu. The app itself sends nothing. */
class StorySharer(private val context: Context, private val beforeOpening: () -> Unit) {
    private val handler = Handler(Looper.getMainLooper())
    private var finder: WebView? = null

    fun share(title: String, link: Uri) {
        if (isGoogleNews(link)) findArticle(link) { show(title, it) } else show(title, link)
    }

    private fun isGoogleNews(link: Uri) = link.host?.lowercase() == "news.google.com"

    /**
     * Google News only gives its own address for a story, which forwards to the article. Follow it
     * out of sight, take the article's address, and stop before that page loads. If that takes too
     * long, share Google's address, which opens the same article.
     */
    @SuppressLint("SetJavaScriptEnabled")
    private fun findArticle(link: Uri, done: (Uri) -> Unit) {
        stop()
        val web = WebView(context)
        finder = web
        var finished = false
        fun finish(found: Uri) {
            if (finished) return
            finished = true
            handler.post { stop() }
            done(found)
        }
        web.settings.javaScriptEnabled = true
        web.settings.blockNetworkImage = true
        web.settings.userAgentString = DiscoverWebViewController.buildMobileChromeUserAgent(context)
        web.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                val next = request.url ?: return true
                if (!request.isForMainFrame) return false
                if (next.scheme != "https" && next.scheme != "http") return true
                if (isGoogle(next.host)) return false
                finish(next)
                return true
            }
        }
        web.loadUrl(link.toString())
        handler.postDelayed({ if (finder === web) finish(link) }, FIND_TIMEOUT_MS)
    }

    private fun isGoogle(host: String?): Boolean {
        val h = host?.lowercase() ?: return true
        return h == "google.com" || h.endsWith(".google.com") || h.startsWith("consent.google.")
    }

    private fun show(title: String, link: Uri) {
        val send = Intent(Intent.ACTION_SEND).setType("text/plain")
            .putExtra(Intent.EXTRA_SUBJECT, title)
            .putExtra(Intent.EXTRA_TITLE, title)
            .putExtra(Intent.EXTRA_TEXT, if (title.isEmpty()) link.toString() else "$title\n$link")
        beforeOpening()
        runCatching {
            context.startActivity(Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    fun stop() {
        finder?.apply { stopLoading(); destroy() }
        finder = null
    }

    private companion object {
        const val FIND_TIMEOUT_MS = 4_000L
    }
}
