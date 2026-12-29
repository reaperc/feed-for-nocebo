@file:Suppress("DEPRECATION")

package com.custom.glassdiscover.watch

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.webkit.ConsoleMessage
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.AbsoluteLayout
import android.widget.FrameLayout
import com.custom.glassdiscover.diagnostics.OverlayDiagnostics
import com.custom.glassdiscover.mine.YouTube
import kotlin.math.abs

/**
 * YouTube's player in the place of a video's picture on the My feed page, playing without sound. There is only ever
 * one. It is a view on top of the page and scrolls along with it, but the page and the player know nothing of each
 * other: the page only says where the picture is.
 */
class InlineVideo(
    private val context: Context,
    private val page: WebView,
    /** The page hears which video plays, or that it is over. */
    private val tell: (what: String, id: String) -> Unit,
    private val openOutside: (Uri) -> Unit
) {
    private val main = Handler(Looper.getMainLooper())
    private var box: Slide? = null
    private var web: WebView? = null
    private var ready = false
    private var now: YouTube.Video? = null

    fun shows(id: String) = now?.id == id

    /** The place is in the page's own pixels, counted from its top. */
    fun show(video: YouTube.Video, x: Int, y: Int, w: Int, h: Int) {
        if (box == null) build(video)
        val place = AbsoluteLayout.LayoutParams(w, h, x, y)
        val old = box?.layoutParams as? AbsoluteLayout.LayoutParams
        if (old == null || old.x != x || old.y != y || old.width != w || old.height != h) box?.layoutParams = place
        main.removeCallbacks(sleep)
        main.removeCallbacks(forget)
        if (now?.id == video.id) return
        now = video
        web?.onResume()
        if (ready) begin()
        main.removeCallbacks(noAnswer)
        main.postDelayed(noAnswer, 15_000L)
    }

    /** YouTube wants its player to be in view before it starts by itself. */
    private fun begin() {
        val video = now ?: return
        box?.visibility = View.VISIBLE
        web?.evaluateJavascript("begin('${video.id}', ${video.start})", null)
    }

    private val noAnswer = Runnable { over("no answer") }

    private fun over(why: String) {
        val id = now?.id ?: return
        OverlayDiagnostics.recordVideo(context, "by itself: $why")
        hide()
        tell("over", id)
    }

    private fun heard(what: String) {
        when {
            what == "ready" -> { ready = true; if (now != null) begin() }
            now == null -> {}
            what == "state 1" -> {
                main.removeCallbacks(noAnswer)
                OverlayDiagnostics.recordVideo(context, "by itself: played")
                now?.let { tell("playing", it.id) }
            }
            what == "state 0" -> over("to the end")
            what.startsWith("error ") -> over(what.take(20))
        }
    }

    fun sound(on: Boolean) {
        web?.evaluateJavascript(if (on) "player.unMute(); player.setVolume(100)" else "player.mute()", null)
    }

    /** Where it is, for the bigger player to go on from. */
    fun place(then: (Int) -> Unit) {
        val player = web ?: return then(0)
        player.evaluateJavascript("Math.floor(player.getCurrentTime())") { then(it?.toDoubleOrNull()?.toInt()?.coerceIn(0, 200_000) ?: 0) }
    }

    fun hide(say: Boolean = true) {
        val was = now ?: return
        now = null
        main.removeCallbacks(noAnswer)
        box?.visibility = View.GONE
        web?.evaluateJavascript("window.player && player.pauseVideo && player.pauseVideo()", null)
        main.postDelayed(sleep, 600L) // so that the player still hears it
        main.postDelayed(forget, 5 * 60_000L)
        if (say) tell("stopped", was.id)
    }

    private val sleep = Runnable { web?.onPause() }
    private val forget = Runnable { destroy() }

    fun destroy() {
        now = null
        ready = false
        listOf(sleep, forget, noAnswer).forEach(main::removeCallbacks)
        box?.let { page.removeView(it) }
        val old = web
        box = null
        web = null
        old?.let { it.stopLoading(); main.post { it.destroy() } }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun build(first: YouTube.Video) {
        val player = WebView(context).also { com.custom.glassdiscover.web.SignIn.closePages() }.apply {
            setBackgroundColor(Color.BLACK)
            overScrollMode = View.OVER_SCROLL_NEVER
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.mediaPlaybackRequiresUserGesture = false
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                    if (!request.isForMainFrame) return false
                    if (request.hasGesture() && (request.url.scheme == "https" || request.url.scheme == "http")) {
                        hide()
                        openOutside(request.url)
                    }
                    return true
                }

                override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
                    main.post { hide(); destroy() }
                    return true
                }
            }
            webChromeClient = object : WebChromeClient() {
                override fun onConsoleMessage(message: ConsoleMessage?): Boolean {
                    VideoPanel.said(message)?.let(::heard)
                    return true
                }
            }
        }
        web = player
        box = Slide(context, page).apply {
            visibility = View.GONE
            setBackgroundColor(Color.BLACK)
            addView(player, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        }
        page.addView(box, AbsoluteLayout.LayoutParams(0, 0, 0, 0))
        player.loadDataWithBaseURL(VideoPanel.BASE, VideoPanel.page(first, quiet = true), "text/html", "utf-8", null)
    }

    /** Taps belong to the player, but a finger that moves up or down scrolls the page, as on any other picture. */
    @SuppressLint("ViewConstructor", "ClickableViewAccessibility")
    class Slide(context: Context, private val page: WebView) : FrameLayout(context) {
        private val slop = ViewConfiguration.get(context).scaledTouchSlop
        private var downX = 0f
        private var downY = 0f
        private var scrolling = false

        override fun requestDisallowInterceptTouchEvent(disallow: Boolean) {
            // The player asks for every touch to itself, which would hold the page in place
        }

        override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
            if (ev.actionMasked == MotionEvent.ACTION_DOWN) {
                downX = ev.rawX
                downY = ev.rawY
                scrolling = false
            } else if (ev.actionMasked == MotionEvent.ACTION_MOVE && !scrolling) {
                val up = abs(ev.rawY - downY)
                if (up > slop && up > abs(ev.rawX - downX)) {
                    scrolling = true
                    pass(ev, MotionEvent.ACTION_DOWN, downX, downY)
                    return true
                }
            }
            return scrolling
        }

        override fun onTouchEvent(ev: MotionEvent): Boolean {
            if (scrolling) {
                pass(ev, ev.actionMasked, ev.rawX, ev.rawY)
                if (ev.actionMasked == MotionEvent.ACTION_UP || ev.actionMasked == MotionEvent.ACTION_CANCEL) scrolling = false
            }
            return true
        }

        private fun pass(ev: MotionEvent, action: Int, rawX: Float, rawY: Float) {
            if (action != MotionEvent.ACTION_DOWN && action != MotionEvent.ACTION_MOVE && action != MotionEvent.ACTION_UP && action != MotionEvent.ACTION_CANCEL) return
            val at = IntArray(2).also(page::getLocationOnScreen)
            val copy = MotionEvent.obtain(if (action == MotionEvent.ACTION_DOWN) ev.eventTime else ev.downTime, ev.eventTime, action, rawX - at[0], rawY - at[1], ev.metaState)
            page.onTouchEvent(copy)
            copy.recycle()
        }
    }
}
