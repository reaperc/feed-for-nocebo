package com.custom.glassdiscover.read

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.LinearLayout
import android.widget.TextView
import com.custom.glassdiscover.R
import com.custom.glassdiscover.diagnostics.OverlayDiagnostics
import com.custom.glassdiscover.mine.MyFeed
import com.custom.glassdiscover.mine.Offline
import com.custom.glassdiscover.mine.ReadLater
import com.custom.glassdiscover.theme.Edge
import com.custom.glassdiscover.theme.FeedOptions
import com.custom.glassdiscover.theme.Looks
import com.custom.glassdiscover.theme.Motion
import com.custom.glassdiscover.theme.ThemePreferences
import org.json.JSONObject

/** An article over the feed, in the look of the feed. The feed under it stays as it is. Its page runs no scripts. */
class ReaderPanel(
    private val context: Context,
    private val host: ViewGroup,
    private val insets: () -> IntArray,
    private val openPage: (Uri) -> Unit,
    private val share: (String, String) -> Unit,
    /** Another screen opens over the feed, which comes back afterwards. */
    private val leaveTo: ((Context) -> Boolean) -> Unit = { it(context) },
    private val later: (Story, Boolean) -> Unit
) {
    class Story(val title: String, val url: String, val source: String, val image: String)

    private val reader = Reader(context)
    private val saved = ReadLater(context)
    private var view: LinearLayout? = null
    private var web: WebView? = null
    private var saveButton: TextView? = null
    private var story: Story? = null
    private var turn = 0
    private var article: JSONObject? = null
    private var listenButton: TextView? = null
    private var listenRow: LinearLayout? = null
    private val speaker = Speaker(context) { showListening() }

    val isOpen get() = view != null

    /** Shows it from the phone when it is kept there, or else gets it from its site. */
    fun open(what: Story) {
        silence()
        story = what
        val now = ++turn
        if (view == null) build()
        showSaved()
        (saved.text(what.url) ?: Offline(context).text(what.url))?.let {
            saved.opened(what.url)
            if (what.title.isEmpty()) story = Story(it.optString("title"), what.url, it.optString("site"), what.image)
            given(it)
            return show(ArticlePage.article(it, style()))
        }
        show(ArticlePage.note(what.title, context.getString(R.string.reader_loading), style()))
        reader.get(what.url) { result ->
            if (now != turn || view == null) return@get
            val article = result.article
            OverlayDiagnostics.recordReading(context, if (article == null) result.why else "ok")
            if (article == null) return@get show(ArticlePage.note(what.title, words(result.why), style()))
            if (saved.has(what.url)) {
                saved.opened(what.url)
                if (article.optBoolean("keep")) saved.keepText(what.url, article)
            }
            val title = article.optString("title").ifEmpty { what.title }
            story = Story(what.title.ifEmpty { title }, what.url, what.source.ifEmpty { article.optString("site") }, what.image)
            given(article.put("title", title))
            show(ArticlePage.article(article, style()))
        }
    }

    /** While Google News still says where the article is. */
    fun wait(what: Story) {
        silence()
        story = what
        turn++
        if (view == null) build()
        showSaved()
        show(ArticlePage.note(what.title, context.getString(R.string.reader_loading), style()))
    }

    /** Nothing else was opened since, and the panel wasn't closed. */
    fun isWaitingFor(url: String) = isOpen && story?.url == url

    /** For a story that was just saved: its text, if the site allows that. */
    fun keepText(url: String, then: () -> Unit = {}) = reader.get(url) { result ->
        result.article?.let { article ->
            val blocks = article.optJSONArray("blocks")
            (0 until (blocks?.length() ?: 0)).firstNotNullOfOrNull { i -> blocks?.optJSONObject(i)?.takeIf { it.optString("k") == "img" }?.optString("u") }?.let { saved.picture(url, it) }
            if (article.optBoolean("keep")) saved.keepText(url, article)
        }
        then()
    }

    // ---- listening ---------------------------------------------------------------------------

    fun quiet() = speaker.pause()

    private fun silence() {
        speaker.stop()
        given(null)
    }

    private fun given(what: JSONObject?) {
        article = what
        listenButton?.isEnabled = what != null
        listenButton?.alpha = if (what != null) 1f else 0.4f
    }

    private fun listen() {
        val now = article ?: return
        if (speaker.state == Speaker.State.OFF || speaker.state == Speaker.State.TROUBLE) speaker.play(now) else speaker.toggle()
    }

    private fun showListening() {
        val row = listenRow ?: return
        val state = speaker.state
        row.visibility = if (state == Speaker.State.OFF) View.GONE else View.VISIBLE
        row.findViewById<TextView>(R.id.listen_play)?.apply {
            setText(if (state == Speaker.State.PLAYING) R.string.listen_pause else R.string.listen_play)
            visibility = if (state == Speaker.State.PLAYING || state == Speaker.State.PAUSED) View.VISIBLE else View.GONE
        }
        row.findViewById<TextView>(R.id.listen_speed)?.apply {
            text = "${java.text.DecimalFormat("0.#").format(speaker.speed() / 100.0)}\u00D7"
            contentDescription = context.getString(R.string.listen_speed_says, text)
            visibility = if (state == Speaker.State.TROUBLE) View.GONE else View.VISIBLE
        }
        row.findViewById<TextView>(R.id.listen_words)?.text = when (state) {
            Speaker.State.STARTING -> context.getString(R.string.listen_starting)
            Speaker.State.TROUBLE -> speaker.trouble
            else -> context.getString(R.string.listen_at, speaker.at + 1, speaker.pieces.size)
        }
    }

    private fun voiceSettings() {
        if (speaker.state != Speaker.State.TROUBLE) return
        leaveTo { from -> runCatching { from.startActivity(Intent("com.android.settings.TTS_SETTINGS").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess }
    }

    private fun words(why: String) = context.getString(
        when {
            why == Reader.NO_ADDRESS -> if (FeedOptions.isConnected(context)) R.string.reader_no_address else R.string.reader_no_answer
            why == Reader.NOTHING || why.startsWith(Reader.FAILED) -> R.string.reader_fault
            why == "subscribers" -> R.string.reader_subscribers
            why == "refused" -> R.string.reader_refused
            why == "gone" -> R.string.reader_gone
            why == "no answer" -> R.string.reader_no_answer
            else -> R.string.reader_short
        }
    )

    private fun style() = ArticlePage.Style(
        Looks.current(context), Looks.font(context), Looks.corners(context),
        arrayOf("", "soft", "grey")[FeedOptions.get(context, FeedOptions.PICTURE_TONE)], FeedOptions.isOn(context, FeedOptions.PICTURES),
        under(), Looks.current(context).let { Edge.css(it, Edge.whiteOnLight(context, it), under()) }
    )

    /** How much of the article's page lies below the status bar, in the page's own pixels. */
    private fun under(): Int = if (Looks.current(context).edge == Edge.PLAIN) 0 else Math.round(insets()[1] / context.resources.displayMetrics.density)

    private fun show(html: String) {
        web?.loadDataWithBaseURL("https://${MyFeed.HOST}/article", html, "text/html", "utf-8", null)
    }

    private fun zoom() = ThemePreferences.prefs(context).getInt(ZOOM, FeedOptions.textZoom(context)).coerceIn(60, 220)

    private fun changeZoom(by: Int) {
        val now = (zoom() + by).coerceIn(60, 220)
        ThemePreferences.prefs(context).edit().putInt(ZOOM, now).apply()
        web?.settings?.textZoom = now
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun build() {
        val look = Looks.current(context)
        val density = context.resources.displayMetrics.density
        val article0 = article
        val article = WebView(context).apply {
            setBackgroundColor(look.page)
            isVerticalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            settings.javaScriptEnabled = false
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            settings.textZoom = zoom()
            CookieManager.getInstance().setAcceptThirdPartyCookies(this, false)
            webViewClient = object : WebViewClient() {
                override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest) = MyFeed.savedPicture(context, request)

                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                    request.url?.takeIf { it.scheme == "https" || it.scheme == "http" }?.let(openPage)
                    return true
                }

                override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
                    if (web === view) close()
                    return true
                }
            }
        }
        val bar = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(look.card)
        }
        val row = LinearLayout(context).apply {
            id = R.id.listen_row
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(look.card)
            visibility = View.GONE
        }
        row.addView(TextView(context).apply {
            id = R.id.listen_words
            textSize = 13f
            setTextColor(look.ink)
            setPadding((20 * density).toInt(), (10 * density).toInt(), (8 * density).toInt(), (6 * density).toInt())
            accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_NONE
            setOnClickListener { voiceSettings() }
        }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        fun button(id: Int, text: Int, says: Int, weight: Float, into: LinearLayout = bar, press: () -> Unit) = TextView(context).apply {
            this.id = id
            setText(text)
            contentDescription = context.getString(says)
            gravity = Gravity.CENTER
            textSize = 14f
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            setTextColor(look.accent)
            isClickable = true
            isFocusable = true
            setOnClickListener { press() }
            Motion.touch(this, look, 12f)
            if (into === bar) bar.addView(this, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, (52 * density).toInt(), weight))
            else into.addView(this, LinearLayout.LayoutParams((72 * density).toInt(), (48 * density).toInt()))
        }
        button(R.id.reader_close, R.string.reader_close, R.string.reader_close_says, 1f) { close() }
        button(R.id.reader_smaller, R.string.reader_smaller, R.string.reader_smaller_says, 1f) { changeZoom(-10) }
        button(R.id.reader_larger, R.string.reader_larger, R.string.reader_larger_says, 1f) { changeZoom(10) }
        listenButton = button(R.id.reader_listen, R.string.reader_listen, R.string.reader_listen_says, 1f) { listen() }
        button(R.id.listen_speed, R.string.listen_play, R.string.listen_play, 0f, row) { speaker.nextSpeed() }
        button(R.id.listen_play, R.string.listen_play, R.string.listen_play, 0f, row) { speaker.toggle() }.contentDescription = null
        button(R.id.listen_stop, R.string.listen_stop, R.string.listen_stop_says, 0f, row) { speaker.stop() }
        listenRow = row
        given(article0)
        saveButton = button(R.id.reader_save, R.string.reader_save, R.string.reader_save_says, 1f) {
            story?.let { s ->
                later(s, !saved.has(s.url))
                showSaved()
            }
        }
        button(R.id.reader_share, R.string.reader_share, R.string.share_story, 1f) { story?.let { share(it.title, it.url) } }
        button(R.id.reader_page, R.string.reader_page, R.string.reader_page_says, 1f) { story?.let { saved.opened(it.url); openPage(Uri.parse(it.url)) } }
        val panel = LinearLayout(context).apply {
            id = R.id.reader_panel
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(look.page)
            elevation = 12 * density // above the notice about an empty feed
            isClickable = true
            addView(article, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
            addView(row)
            addView(bar)
            val (left, top, right, bottom) = insets().toList()
            setPadding(left, if (look.edge == Edge.PLAIN) top else 0, right, 0)
            bar.setPadding(0, 0, 0, bottom) // its color goes on below the phone's own buttons
        }
        web = article
        view = panel
        host.addView(panel, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        Motion.comeIn(panel)
    }

    private fun showSaved() {
        val on = story?.let { saved.has(it.url) } == true
        saveButton?.setText(if (on) R.string.reader_saved else R.string.reader_save)
        saveButton?.contentDescription = context.getString(if (on) R.string.reader_saved_says else R.string.reader_save_says)
    }

    fun close() {
        silence()
        turn++
        story = null
        val old = web
        view?.let { leaving ->
            leaving.isClickable = false
            Motion.leave(leaving) {
                host.removeView(leaving)
                // Not in the middle of one of its own callbacks
                old?.let { it.stopLoading(); host.post { it.destroy() } }
            }
        }
        view = null
        web = null
        saveButton = null
        listenButton = null
        listenRow = null
    }

    fun stop() {
        close()
        speaker.destroy()
        reader.stop()
    }

    private companion object {
        const val ZOOM = "reader_zoom"
    }
}
