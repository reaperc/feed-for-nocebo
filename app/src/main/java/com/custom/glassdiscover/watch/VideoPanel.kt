package com.custom.glassdiscover.watch

import android.annotation.SuppressLint
import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.webkit.ConsoleMessage
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.custom.glassdiscover.R
import com.custom.glassdiscover.diagnostics.OverlayDiagnostics
import com.custom.glassdiscover.mine.YouTube
import com.custom.glassdiscover.theme.FeedOptions
import com.custom.glassdiscover.theme.Looks

/**
 * One YouTube video at the top of the feed, in YouTube's own embedded player, while the feed goes on below it. The
 * player has a web view of its own, which knows nothing of the feed. Nothing in it is blocked, changed or covered.
 * When a video is over, the next one of [WatchNext] starts in the same player.
 */
class VideoPanel(
    private val context: Context,
    private val host: ViewGroup,
    private val insets: () -> IntArray,
    /** How much of the feed's top the player takes, in pixels. */
    private val room: (Int) -> Unit,
    private val openOutside: (Uri) -> Unit,
    private val share: (String, Uri) -> Unit
) {
    private val main = Handler(Looper.getMainLooper())
    private val density = context.resources.displayMetrics.density
    private var view: LinearLayout? = null
    private var frame: FrameLayout? = null
    private var web: WebView? = null
    private var words: TextView? = null
    private var video: YouTube.Video? = null
    private var title = ""
    private var trouble = 0
    private var full: FrameLayout? = null
    private var fullDone: WebChromeClient.CustomViewCallback? = null
    private var size = 0 to 0
    private val line = WatchNext(context)
    private var next: ImageView? = null
    /** YouTube's player is there and can take another video. */
    private var ready = false
    /** The feed is open. A closed one goes on to nothing. */
    private var there = true

    val isOpen get() = view != null
    val isFull get() = full != null
    fun shows(id: String) = isOpen && video?.id == id

    /** After the person tapped a video, and never by itself. */
    fun play(what: YouTube.Video) {
        val same = video?.id == what.id && trouble == 0 && isOpen
        if (same) return resume()
        main.removeCallbacks(passOver)
        leaveFull()
        video = what
        title = ""
        trouble = 0
        ready = false
        if (view == null) build() else place()
        showWords()
        showNext()
        val player = web ?: return
        player.onResume()
        player.loadDataWithBaseURL(BASE, page(what), "text/html", "utf-8", null)
        main.removeCallbacks(noAnswer)
        main.postDelayed(noAnswer, ANSWER_MS)
        OverlayDiagnostics.recordVideo(context, "asked")
    }

    // ---- one after the other -------------------------------------------------------------------

    /** On with the next in line. It comes in the same player, so the whole screen stays the whole screen. False when nothing is in line. */
    private fun goOn(): Boolean {
        val item = line.after(video?.id)?.takeIf { there && isOpen } ?: return false
        main.removeCallbacks(passOver)
        line.remove(video?.id)
        val what = item.video
        val player = web ?: return false
        if (!ready) { play(what); title = item.title; showWords(); return true }
        if (isFull && what.tall != video?.tall) leaveFull()
        video = what
        title = item.title
        trouble = 0
        if (!isFull) place()
        showWords()
        showNext()
        player.evaluateJavascript("next('${what.id}', ${what.start})", null)
        main.removeCallbacks(noAnswer)
        main.postDelayed(noAnswer, ANSWER_MS)
        OverlayDiagnostics.recordVideo(context, "asked, next in line")
        return true
    }

    /** One that can't be played here doesn't hold up the others. Its words stand there for a moment first. */
    private val passOver = Runnable { goOn() }

    private val follow: () -> Unit = { showNext() }

    private fun showNext() {
        val item = line.after(video?.id)
        next?.visibility = if (item == null) View.GONE else View.VISIBLE
        next?.contentDescription = context.getString(R.string.video_next_says, item?.title.orEmpty())
    }

    private val noAnswer = Runnable { failed("no answer") }

    private fun failed(why: String) {
        main.removeCallbacks(noAnswer)
        OverlayDiagnostics.recordVideo(context, "error $why")
        trouble = when (why) {
            "100" -> R.string.video_gone
            "101", "150" -> R.string.video_not_here
            "offline", "no answer" -> R.string.video_no_answer
            else -> R.string.video_refused
        }
        view?.keepScreenOn = false
        showWords()
        // Without an answer it may work another time, so then it and everything after it waits
        if (trouble != R.string.video_no_answer) {
            line.remove(video?.id)
            main.removeCallbacks(passOver)
            if (line.after(video?.id) != null) main.postDelayed(passOver, PASS_MS)
        }
    }

    private fun showWords() {
        words?.text = if (trouble != 0) context.getString(trouble) else title.ifEmpty { context.getString(R.string.video_loading) }
        words?.maxLines = if (trouble != 0) 3 else 2
    }

    private fun heard(what: String) {
        when {
            what == "ready" -> { ready = true; main.removeCallbacks(noAnswer) }
            what.startsWith("title ") -> { title = what.substring(6).trim().take(200); if (trouble == 0) showWords() }
            what.startsWith("error ") -> failed(what.substring(6).take(12))
            what.startsWith("state ") -> {
                val playing = what == "state 1" || what == "state 3"
                view?.keepScreenOn = playing
                // It's on its way, maybe with an ad in front
                if (what != "state 0") main.removeCallbacks(noAnswer)
                if (what == "state 1") {
                    main.removeCallbacks(noAnswer)
                    main.removeCallbacks(passOver)
                    trouble = 0
                    showWords()
                    line.remove(video?.id)
                    OverlayDiagnostics.recordVideo(context, "played")
                }
                if (what == "state 0" && !goOn()) leaveFull()
            }
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun build() {
        val look = Looks.current(context)
        val player = WebView(context).also { com.custom.glassdiscover.web.SignIn.closePages() }.apply {
            id = R.id.video_web
            setBackgroundColor(android.graphics.Color.BLACK)
            overScrollMode = View.OVER_SCROLL_NEVER
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            // The tap on the story was the person's word to play it
            settings.mediaPlaybackRequiresUserGesture = false
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                    if (!request.isForMainFrame) return false
                    // "Watch on YouTube", the channel, or an ad: its page opens outside, like from any site
                    if (request.hasGesture() && (request.url.scheme == "https" || request.url.scheme == "http")) outside(request.url)
                    return true
                }

                override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
                    main.post { close() }
                    return true
                }
            }
            webChromeClient = object : WebChromeClient() {
                override fun onConsoleMessage(message: ConsoleMessage?): Boolean {
                    said(message)?.let(::heard)
                    return true
                }

                override fun onShowCustomView(shown: View, callback: CustomViewCallback) = goFull(shown, callback)
                override fun onHideCustomView() = endFull()
            }
        }
        fun button(id: Int, text: Int, says: Int, press: () -> Unit) = TextView(context).apply {
            this.id = id
            setText(text)
            contentDescription = context.getString(says)
            gravity = Gravity.CENTER
            textSize = 14f
            maxLines = 1
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            setTextColor(look.accent)
            setPadding((10 * density).toInt(), 0, (10 * density).toInt(), 0)
            isClickable = true
            isFocusable = true
            setOnClickListener { press() }
        }
        val line = TextView(context).apply {
            id = R.id.video_words
            textSize = 13f
            setTextColor(look.ink)
            ellipsize = TextUtils.TruncateAt.END
            gravity = Gravity.CENTER_VERTICAL
            setPadding((16 * density).toInt(), 0, (4 * density).toInt(), 0)
            accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
            setOnClickListener { if (trouble == R.string.video_no_answer) video?.let { play(it) } }
        }
        val full = LinearLayout.LayoutParams.MATCH_PARENT
        val wrap = LinearLayout.LayoutParams.WRAP_CONTENT
        val row = LinearLayout(context).apply {
            gravity = Gravity.CENTER_VERTICAL
            addView(line, LinearLayout.LayoutParams(0, full, 1f))
            addView(ImageView(context).apply {
                id = R.id.video_next
                setImageResource(R.drawable.ic_next)
                imageTintList = android.content.res.ColorStateList.valueOf(look.accent)
                scaleType = ImageView.ScaleType.FIT_CENTER
                val pad = (12 * density).toInt()
                setPadding(pad, pad, pad, pad)
                isFocusable = true
                visibility = View.GONE
                setOnClickListener { goOn() }
                next = this
            }, LinearLayout.LayoutParams((44 * density).toInt(), full))
            addView(button(R.id.video_share, R.string.reader_share, R.string.video_share_says) { video?.let { share(title, Uri.parse(it.link)) } }, LinearLayout.LayoutParams(wrap, full))
            addView(button(R.id.video_outside, R.string.video_outside, R.string.video_outside_says) { video?.let { outside(Uri.parse(it.link)) } }, LinearLayout.LayoutParams(wrap, full))
            addView(button(R.id.video_close, R.string.video_close, R.string.video_close_says) { close() }, LinearLayout.LayoutParams(wrap, full))
        }
        val screen = FrameLayout(context).apply {
            setBackgroundColor(android.graphics.Color.BLACK)
            addView(player, FrameLayout.LayoutParams(full, full))
        }
        web = player
        frame = screen
        words = line
        view = LinearLayout(context).apply {
            id = R.id.video_panel
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(look.page)
            elevation = 8 * density // below an open article
            isClickable = true
            addView(screen, LinearLayout.LayoutParams(full, 0))
            addView(row, LinearLayout.LayoutParams(full, (ROW_DP * density).toInt()))
        }
        host.addView(view, FrameLayout.LayoutParams(full, wrap, Gravity.TOP))
        host.addOnLayoutChangeListener(resized)
        com.custom.glassdiscover.listen.UpNext.listen(follow)
        place()
    }

    private val resized = View.OnLayoutChangeListener { _, l, t, r, b, _, _, _, _ ->
        if (r - l to b - t != size) host.post { if (isOpen) place() }
    }

    /** As wide as the screen, in the video's own shape, but never most of the screen's height. */
    private fun place() {
        val panel = view ?: return
        val screen = context.resources.displayMetrics
        size = host.width to host.height
        val (left, top, right, _) = insets().toList()
        val wide = (if (host.width > 0) host.width else screen.widthPixels) - left - right
        val high = if (host.height > 0) host.height else screen.heightPixels
        val shape = if (video?.tall == true) wide * 16 / 9 else wide * 9 / 16
        val tall = shape.coerceAtMost((high * 0.58f).toInt()).coerceAtLeast((200 * density).toInt()) // YouTube asks for 200 at least
        frame?.layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, tall)
        panel.setPadding(left, top, right, 0)
        room(tall + (ROW_DP * density).toInt())
    }

    // ---- the whole screen ----------------------------------------------------------------------

    /** The feed's window can't turn the phone's screen, so on an upright phone a wide video is turned instead. */
    private fun goFull(shown: View, callback: WebChromeClient.CustomViewCallback) {
        if (full != null || view == null) return callback.onCustomViewHidden()
        val all = FrameLayout.LayoutParams.MATCH_PARENT
        val turned = host.height > host.width && video?.tall != true
        val cover = FrameLayout(context).apply {
            id = R.id.video_full
            setBackgroundColor(android.graphics.Color.BLACK)
            elevation = 20 * density
            isClickable = true
            clipChildren = false
            keepScreenOn = true
            addView(shown, if (turned) FrameLayout.LayoutParams(host.height, host.width, Gravity.CENTER) else FrameLayout.LayoutParams(all, all))
        }
        shown.rotation = if (turned) 90f else 0f
        full = cover
        fullDone = callback
        host.addView(cover, FrameLayout.LayoutParams(all, all))
        host.windowInsetsController?.apply {
            systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsets.Type.systemBars())
        }
    }

    private fun endFull() {
        val cover = full ?: return
        full = null
        fullDone = null
        (cover.getChildAt(0))?.rotation = 0f
        cover.removeAllViews()
        host.removeView(cover)
        host.windowInsetsController?.show(WindowInsets.Type.systemBars())
    }

    private fun leaveFull() {
        val done = fullDone ?: return
        endFull()
        done.onCustomViewHidden()
    }

    // ---- pausing and ending --------------------------------------------------------------------

    private fun outside(link: Uri) {
        pause()
        leaveFull()
        openOutside(link)
    }

    fun pause() {
        web?.evaluateJavascript("window.player && player.pauseVideo && player.pauseVideo()", null)
        view?.keepScreenOn = false
    }

    private fun resume() {
        web?.evaluateJavascript("window.player && player.playVideo && player.playVideo()", null)
    }

    private val sleep = Runnable { web?.onPause() }
    private val forget = Runnable { close() }

    /** A closed feed plays nothing. The video waits a while for the person to come back. */
    fun feedShown(now: Boolean) {
        main.removeCallbacks(sleep)
        main.removeCallbacks(forget)
        there = now
        if (!isOpen) return
        if (!now) main.removeCallbacks(passOver)
        if (now) {
            web?.onResume()
            return
        }
        pause()
        leaveFull()
        main.postDelayed(sleep, 600L) // so that the player still hears it
        main.postDelayed(forget, FORGET_MS)
    }

    /** What Back does: first out of the whole screen, then the video goes. False when there was none. */
    fun back(): Boolean {
        if (!isOpen) return false
        if (isFull) leaveFull() else close()
        return true
    }

    /** Sliding along the video's own bar must not slide the feed away. */
    fun holds(y: Float): Boolean {
        if (isFull) return true
        val screen = frame?.takeIf { isOpen } ?: return false
        val at = IntArray(2).also(screen::getLocationOnScreen)
        return y >= at[1] && y < at[1] + screen.height
    }

    fun close() {
        if (!isOpen) return
        leaveFull()
        main.removeCallbacks(noAnswer)
        main.removeCallbacks(sleep)
        main.removeCallbacks(forget)
        main.removeCallbacks(passOver)
        com.custom.glassdiscover.listen.UpNext.forget(follow)
        host.removeOnLayoutChangeListener(resized)
        view?.let(host::removeView)
        val old = web
        view = null
        frame = null
        web = null
        words = null
        next = null
        ready = false
        video = null
        old?.let { it.stopLoading(); host.post { it.destroy() } }
        room(0)
    }

    companion object {
        private const val ROW_DP = 48
        private const val ANSWER_MS = 15_000L
        private const val PASS_MS = 6_000L
        private const val FORGET_MS = 10 * 60_000L
        private const val SAYS = "[Video] "

        /** YouTube asks every app that shows its player to name itself this way: https and the app's own id. */
        const val BASE = com.custom.glassdiscover.bridge.Launcher.ORIGIN

        /** What the page below says to the app, and not what YouTube's own page writes there. */
        fun said(message: ConsoleMessage?): String? {
            val from = message?.sourceId().orEmpty()
            return message?.message()?.takeIf { it.startsWith(SAYS) && (from.startsWith(BASE) || !from.startsWith("http")) }?.substring(SAYS.length)
        }

        /** YouTube's documented way to show its player. The id is checked before it gets here. [quiet]: waits, without sound. */
        fun page(video: YouTube.Video, quiet: Boolean = false): String = """<!doctype html><html><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<meta name="referrer" content="strict-origin-when-cross-origin"><style>html,body{margin:0;height:100%;background:#000;overflow:hidden}#player{position:absolute;left:0;top:0;width:100%;height:100%;border:0}</style></head>
<body><div id="player"></div><script>
const say = t => console.log('$SAYS' + t);
let player;
function onYouTubeIframeAPIReady() {
  player = window.player = new YT.Player('player', {
    host: 'https://www.youtube-nocookie.com', width: '100%', height: '100%', videoId: '${video.id}',
    playerVars: { autoplay: ${if (quiet) 0 else 1}, mute: ${if (quiet) 1 else 0}, playsinline: 1, rel: 0, start: ${video.start}, origin: location.origin },
    events: {
      onReady: () => { if (${quiet}) player.mute(); say('ready'); called(); },
      onStateChange: e => { say('state ' + e.data); called(); },
      onError: e => say('error ' + e.data)
    }
  });
}
function next(id, at) { player.loadVideoById({ videoId: id, startSeconds: at }); }
function begin(id, at) { player.mute(); player.loadVideoById({ videoId: id, startSeconds: at }); }
function called() { try { const t = player.getVideoData().title; if (t) say('title ' + t); } catch (_) {} }
</script><script src="https://www.youtube.com/iframe_api" onerror="say('error offline')"></script></body></html>"""
    }
}
