package com.custom.glassdiscover.read

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Handler
import android.os.Looper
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
import android.widget.FrameLayout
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
import com.custom.glassdiscover.theme.Palette
import com.custom.glassdiscover.theme.Shape
import com.custom.glassdiscover.theme.ThemePreferences
import org.json.JSONObject

/** An article over the feed, in the look of the feed. The feed under it stays as it is. Nothing from a site runs on its page. */
class ReaderPanel(
    private val context: Context,
    private val host: ViewGroup,
    private val insets: () -> IntArray,
    private val openPage: (Uri) -> Unit,
    private val share: (String, String) -> Unit,
    /** Another screen opens over the feed, which comes back afterwards. */
    private val leaveTo: ((Context) -> Boolean) -> Unit = { it(context) },
    /** The story one further ([step] 1) or one back in the feed that this one came from. With [go], the feed moves there too. */
    private val beside: (step: Int, go: Boolean, then: (Story?) -> Unit) -> Unit = { _, _, then -> then(null) },
    /** Opens another story of the feed in here, however its address is found. */
    private val openBeside: (Story) -> Unit = {},
    /** It has left the screen. */
    private val onClosed: () -> Unit = {},
    private val later: (Story, Boolean) -> Unit
) {
    class Story(val title: String, val url: String, val source: String, val image: String)

    private val reader = Reader(context)
    private val saved = ReadLater(context)
    private val places = Places(context)
    private val main = Handler(Looper.getMainLooper())
    private var view: FrameLayout? = null
    private var web: ArticleView? = null
    private var pages: SideSwipe? = null
    private var line: View? = null
    private var low: LinearLayout? = null
    private var bar: LowBar? = null
    private var picture: PictureView? = null
    /** Where the article was left, until the page stands there again or the person touches it. */
    private var going = 0.0
    /** An article is on the screen, not a note about one. */
    private var reads = false
    private var saveButton: TextView? = null
    private var story: Story? = null
    private var turn = 0
    private var article: JSONObject? = null
    private var listenButton: TextView? = null
    private var listenRow: LinearLayout? = null
    private val speaker = Speaker(context) { showListening(); light() }.also { it.onWord = ::light }
    private val follow = Follow(context, { web }) { Math.round((low?.height ?: 0) / density()) }
    /** My radio can be reading this very article. */
    private val radio: () -> Unit = { light() }

    val isOpen get() = view != null

    /** Shows it from the phone when it is kept there, or else gets it from its site. */
    fun open(what: Story) {
        silence()
        keepPlace()
        story = what
        val now = ++turn
        if (view == null) build()
        fresh()
        lookBeside()
        showSaved()
        (saved.text(what.url) ?: Offline(context).text(what.url))?.let {
            saved.opened(what.url)
            if (what.title.isEmpty()) story = Story(it.optString("title"), what.url, it.optString("site"), what.image)
            given(it)
            return showArticle(it, what.url)
        }
        show(ArticlePage.waiting(what.title, context.getString(R.string.reader_loading), style()))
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
            showArticle(article, what.url)
        }
    }

    /** While Google News still says where the article is. */
    fun wait(what: Story) {
        silence()
        keepPlace()
        story = what
        turn++
        if (view == null) build()
        fresh()
        lookBeside()
        showSaved()
        show(ArticlePage.waiting(what.title, context.getString(R.string.reader_loading), style()))
    }

    // ---- where the person is in the article ----------------------------------------------------

    /** Another page is about to come: nothing of the last one goes on. */
    private fun fresh() {
        reads = false
        going = 0.0
        starts = null
        web?.animate()?.cancel()
        web?.alpha = 1f
        line?.scaleX = 0f
        follow.fresh()
        bar?.show(atOnce = true)
        picture?.leave()
    }

    private fun showArticle(what: JSONObject, url: String) {
        reads = true
        going = if (FeedOptions.isOn(context, FeedOptions.READ_PLACE)) places.of(url) else 0.0
        show(ArticlePage.article(what, style(going)))
        if (going > 0) {
            // Out of sight for the moment that the page needs to get there
            if (FeedOptions.animate(context)) web?.alpha = 0f
            val now = turn
            starts = { goThere(now, 0) }
            main.postDelayed({ if (now == turn) hasPage() }, 700L)
        }
        // Once the page is there, for an article that My radio has begun
        val now = turn
        if (com.custom.glassdiscover.listen.Radio.voice(url) != null) main.postDelayed({ if (now == turn) light() }, 900L)
    }

    /** The part that the voice reads now lights up, whether it was started here or by My radio. */
    private fun light() {
        if (!reads) return
        val voice = speaker.takeIf { it.state == Speaker.State.PLAYING || it.state == Speaker.State.PAUSED } ?: story?.let { com.custom.glassdiscover.listen.Radio.voice(it.url) }
        voice?.let { if (it !== speaker) it.onWord = radio }
        val part = voice?.part ?: return follow.off()
        // Its own place comes first while the page still goes there
        if (going == 0.0) follow.show(part, voice.word)
    }

    private var starts: (() -> Unit)? = null

    /** The new page is there. Until then the old one would be the one that moves. */
    private fun hasPage() {
        val go = starts ?: return
        starts = null
        go()
    }

    /** The page grows while its pictures come, so it's looked at a few times, until a finger takes over. */
    private fun goThere(now: Int, tries: Int) {
        main.postDelayed({
            val page = web
            if (now != turn || page == null || going == 0.0) return@postDelayed appear()
            val most = page.most()
            if (most > 0) {
                val to = (going * most).toInt()
                if (kotlin.math.abs(page.scrollY - to) > 2) {
                    bar?.jumpedTo(to)
                    page.scrollTo(0, to)
                }
                appear()
            } else if (tries > 5) appear()
            if (tries < 24) goThere(now, tries + 1) else going = 0.0
        }, if (tries == 0) 60L else 125L)
    }

    private fun appear() {
        val page = web ?: return
        if (page.alpha == 0f) page.animate().alpha(1f).setDuration(180).start()
    }

    /** Also when the feed closes, because the phone may end the app at any time after that. */
    fun keepPlace() {
        val url = story?.url ?: return
        val page = web ?: return
        if (!reads || page.most() == 0) return
        if (FeedOptions.isOn(context, FeedOptions.READ_PLACE)) places.keep(url, if (going > 0) going else page.place())
    }

    private fun scrolled(page: ArticleView, y: Int) {
        val most = page.most()
        line?.scaleX = if (reads && most > 0) (y.toFloat() / most).coerceIn(0f, 1f) else 0f
        if (going > 0 || follow.leads) bar?.jumpedTo(y) else bar?.scrolledTo(y, most)
    }

    // ---- to the side, to the next story ----------------------------------------------------------

    private var peek: TextView? = null
    private val near = arrayOfNulls<Story>(2) // the one before, and the next one
    private var step = 0

    /** Asks the feed which stories stand before and after this one, so that a finger finds them there at once. */
    private fun lookBeside() {
        near.fill(null)
        if (!sideways()) return
        val now = turn
        for (i in 0..1) beside(if (i == 0) -1 else 1, false) { if (now == turn) near[i] = it }
    }

    private fun sideways() = FeedOptions.isOn(context, FeedOptions.READ_SWIPE)

    /** Whether swipes to the side belong to what is open here, and not to the feed's own way out. */
    val holdsSwipes get() = isOpen && (picture != null || sideways())

    private fun swipeStart(toLeft: Boolean) {
        step = if (toLeft) 1 else -1
        val look = Looks.current(context)
        val side = (24 * density()).toInt()
        val at = peek ?: TextView(context).also {
            it.id = R.id.reader_peek
            it.textSize = 27f
            it.typeface = android.graphics.Typeface.DEFAULT_BOLD
            it.setLineSpacing(0f, 1.05f)
            pages?.addView(it, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
            peek = it
        }
        at.animate().cancel()
        at.alpha = 1f
        at.setPadding(side, (24 * density()).toInt() + if (look.edge == Edge.PLAIN) 0 else insets()[1], side, side)
        at.setBackgroundColor(look.page)
        at.setTextColor(look.ink)
        at.text = near[if (toLeft) 1 else 0]?.title ?: context.getString(if (toLeft) R.string.reader_last else R.string.reader_first)
        at.visibility = View.VISIBLE
        swipeMove(0f)
    }

    private fun known() = near[if (step > 0) 1 else 0] != null

    private fun swipeMove(by: Float) {
        val wide = (pages?.width ?: 0).toFloat()
        // Never past the middle in the other direction, and only a little where nothing follows
        val way = if (step > 0) by.coerceAtMost(0f) else by.coerceAtLeast(0f)
        val x = if (known()) way else way * 0.28f
        web?.translationX = x
        peek?.translationX = x + step * wide
    }

    private fun swipeEnd(by: Float, speed: Float, kept: Boolean) {
        val wide = (pages?.width ?: 0).toFloat()
        val far = by * -step
        val go = kept && (far > wide * 0.28f || far > 24 * density() && speed * -step > 500 * density())
        if (!go) return settle(false) {}
        val now = turn
        beside(step, true) { found ->
            if (now != turn || view == null) return@beside
            if (found == null) {
                // The feed may have more by then
                main.postDelayed({ if (now == turn) lookBeside() }, 1200L)
                return@beside settle(false) {}
            }
            peek?.text = found.title
            settle(true) {
                web?.translationX = 0f
                openBeside(found)
                val away = peek ?: return@settle
                if (FeedOptions.animate(context)) away.animate().alpha(0f).setStartDelay(90).setDuration(160).withEndAction { away.visibility = View.GONE }.start() else away.visibility = View.GONE
            }
        }
    }

    /** The two pages slide to where they belong: the next story in, or this one back. */
    private fun settle(next: Boolean, then: () -> Unit) {
        val wide = (pages?.width ?: 0).toFloat()
        val page = web ?: return
        val other = peek ?: return
        val end = {
            if (!next) other.visibility = View.GONE
            then()
        }
        if (!FeedOptions.animate(context)) {
            page.translationX = if (next) -step * wide else 0f
            other.translationX = if (next) 0f else step * wide
            return end()
        }
        val soft = android.view.animation.DecelerateInterpolator(1.7f)
        page.animate().translationX(if (next) -step * wide else 0f).setStartDelay(0).setDuration(220).setInterpolator(soft).start()
        other.animate().translationX(if (next) 0f else step * wide).setStartDelay(0).setDuration(220).setInterpolator(soft).withEndAction(end).start()
    }

    // ---- a picture on the whole screen -------------------------------------------------------------

    private fun showPicture(number: Int) {
        if (!FeedOptions.isOn(context, FeedOptions.READ_PICTURES) || picture != null) return
        val (url, words) = article?.let { ArticlePage.pictures(it) }?.getOrNull(number) ?: return
        var mine: PictureView? = null
        mine = PictureView(context, insets(), url, words) { if (picture === mine) picture = null }
        picture = mine
        mine.openIn(view ?: return)
    }

    /** For Back. False when nothing lies over the article. */
    fun back(): Boolean {
        val open = picture ?: return false
        open.leave()
        return true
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

    fun quiet() {
        speaker.pause()
        keepPlace()
    }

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

    private fun style(place: Double = 0.0) = Looks.current(context).let { look ->
        ArticlePage.Style(
            look, Looks.font(context), Looks.corners(context),
            arrayOf("", "soft", "grey")[FeedOptions.get(context, FeedOptions.PICTURE_TONE)], FeedOptions.isOn(context, FeedOptions.PICTURES),
            under(), Edge.css(look, Edge.whiteOnLight(context, look), under()),
            shape = if (styled()) look.shape else Shape.USUAL,
            low = Math.round((BAR_DP * density() + insets()[3] + if (floats(look)) 2 * Edge.GAP_DP * density() else 0f) / density()),
            animate = FeedOptions.animate(context),
            time = if (FeedOptions.isOn(context, FeedOptions.READ_LINE)) ({ context.resources.getQuantityString(R.plurals.reader_minutes, it, it) }) else null,
            opens = FeedOptions.isOn(context, FeedOptions.READ_PICTURES),
            place = place,
            follows = Follow.isOn(context)
        )
    }

    private fun density() = context.resources.displayMetrics.density
    private fun styled() = FeedOptions.isOn(context, FeedOptions.READ_STYLE)

    /** With a clear status bar the tabs of the feed float, and so do the buttons here. */
    private fun floats(look: Palette) = styled() && look.edge == Edge.CLEAR

    /** How much of the article's page lies below the status bar, in the page's own pixels. */
    private fun under(): Int = if (Looks.current(context).edge == Edge.PLAIN) 0 else Math.round(insets()[1] / context.resources.displayMetrics.density)

    private fun show(html: String) {
        bar?.jumpedTo(0)
        // Only for Follow along. The page's own rules still let nothing on it run by itself
        web?.settings?.javaScriptEnabled = Follow.isOn(context)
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
        val article = ArticleView(context).also { com.custom.glassdiscover.web.SignIn.closePages() }.apply {
            setBackgroundColor(look.page)
            isVerticalScrollBarEnabled = false
            // Android's own stretch at both ends
            overScrollMode = if (FeedOptions.animate(context)) View.OVER_SCROLL_IF_CONTENT_SCROLLS else View.OVER_SCROLL_NEVER
            onTouch = { going = 0.0; follow.touch() }
            setOnScrollChangeListener { _, _, y, _, _ -> if (web === this) scrolled(this, y) }
            settings.javaScriptEnabled = false
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            settings.textZoom = zoom()
            CookieManager.getInstance().setAcceptThirdPartyCookies(this, false)
            webViewClient = object : WebViewClient() {
                override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest) = MyFeed.savedPicture(context, request)

                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                    val to = request.url ?: return true
                    val number = ArticlePage.pictureOf(to.host, to.path)
                    if (number != null) showPicture(number) else if ((to.scheme == "https" || to.scheme == "http") && to.host != MyFeed.HOST) openPage(to)
                    return true
                }

                override fun onPageCommitVisible(view: WebView, url: String?) {
                    if (web === view) hasPage()
                }

                override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
                    if (web === view) close()
                    return true
                }
            }
        }
        val bar = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        val row = LinearLayout(context).apply {
            id = R.id.listen_row
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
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
            if (into === bar) bar.addView(this, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, (BAR_DP * density).toInt(), weight))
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
        val low = LinearLayout(context).apply {
            id = R.id.reader_low
            orientation = LinearLayout.VERTICAL
            isClickable = true // a tap between two buttons isn't one on the text
            addView(row)
            addView(bar)
        }
        val (left, top, right, bottom) = insets().toList()
        val float = floats(look)
        // What passes below shows a little, as with the tabs of the feed
        val glass = styled() && (look.shape == Shape.GLASS || look.edge != Edge.PLAIN)
        val paint = if (glass) Edge.veil(look.page, Shape.BAR) else look.card
        if (float) {
            val round = Looks.corners(context).let { if (it < 0) BAR_DP / 2f else it.toFloat().coerceAtMost(BAR_DP / 2f) }
            low.background = GradientDrawable().apply {
                cornerRadius = round * density
                setColor(paint)
                setStroke(density.toInt().coerceAtLeast(1), if (look.dark) 0x33FFFFFF else 0x1F000000)
            }
            low.clipToOutline = true
        } else {
            low.setBackgroundColor(paint)
            low.setPadding(0, 0, 0, bottom) // its color goes on below the phone's own buttons
        }
        val pages = SideSwipe(context).apply {
            addView(article, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
            may = { sideways() && picture == null }
            onStart = ::swipeStart
            onMove = ::swipeMove
            onEnd = ::swipeEnd
        }
        val line = View(context).apply {
            id = R.id.reader_line
            setBackgroundColor(look.accent)
            pivotX = 0f
            scaleX = 0f
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            visibility = if (FeedOptions.isOn(context, FeedOptions.READ_LINE)) View.VISIBLE else View.GONE
        }
        val panel = FrameLayout(context).apply {
            id = R.id.reader_panel
            setBackgroundColor(look.page)
            elevation = 12 * density // above the notice about an empty feed
            isClickable = true
            val inside = if (look.edge == Edge.PLAIN) top else 0
            addView(pages, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT).apply { setMargins(left, inside, right, 0) })
            addView(line, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, (2.5f * density).toInt().coerceAtLeast(2), Gravity.TOP).apply { setMargins(left, top, right, 0) })
            addView(low, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM).apply {
                val side = if (float) (Edge.SIDE_DP * density).toInt() else 0
                setMargins(left + side, 0, right + side, if (float) bottom + (Edge.GAP_DP * density).toInt() else 0)
            })
        }
        this.pages = pages
        this.line = line
        this.low = low
        this.bar = LowBar(low, hides = {
            reads && FeedOptions.isOn(context, FeedOptions.READ_HIDE) && context.getSystemService(android.view.accessibility.AccessibilityManager::class.java)?.isTouchExplorationEnabled != true
        }, animate = { FeedOptions.animate(context) })
        web = article
        view = panel
        host.addView(panel, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        Motion.comeIn(panel)
        com.custom.glassdiscover.listen.Podcast.listen(radio)
    }

    private fun showSaved() {
        val on = story?.let { saved.has(it.url) } == true
        saveButton?.setText(if (on) R.string.reader_saved else R.string.reader_save)
        saveButton?.contentDescription = context.getString(if (on) R.string.reader_saved_says else R.string.reader_save_says)
    }

    fun close() {
        com.custom.glassdiscover.listen.Podcast.forget(radio)
        story?.let { com.custom.glassdiscover.listen.Radio.voice(it.url) }?.onWord = null
        silence()
        keepPlace()
        picture?.leave()
        turn++
        story = null
        reads = false
        going = 0.0
        near.fill(null)
        val old = web
        view?.let { leaving ->
            leaving.isClickable = false
            Motion.leave(leaving) {
                host.removeView(leaving)
                // Not in the middle of one of its own callbacks
                old?.let { it.stopLoading(); host.post { it.destroy() } }
                onClosed()
            }
        }
        view = null
        web = null
        pages = null
        peek = null
        line = null
        low = null
        bar = null
        saveButton = null
        listenButton = null
        listenRow = null
    }

    fun stop() {
        close()
        main.removeCallbacksAndMessages(null)
        speaker.destroy()
        reader.stop()
    }

    private companion object {
        const val ZOOM = "reader_zoom"
        const val BAR_DP = 52
    }
}
