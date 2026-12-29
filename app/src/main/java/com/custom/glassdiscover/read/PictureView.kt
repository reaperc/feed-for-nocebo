package com.custom.glassdiscover.read

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.view.GestureDetector
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import com.custom.glassdiscover.R
import com.custom.glassdiscover.mine.MyFeed
import com.custom.glassdiscover.theme.FeedOptions
import kotlin.math.abs

/**
 * One picture of an article on the whole screen. Two fingers or a double tap zoom, and a pull up or down closes it.
 * It is drawn by a page of its own that runs no scripts, so whatever a site sends as a picture stays in there.
 */
@SuppressLint("ViewConstructor")
class PictureView(context: Context, private val insets: IntArray, private val address: String, words: String, private val gone: () -> Unit) : FrameLayout(context) {
    private val density = resources.displayMetrics.density
    private val slop = ViewConfiguration.get(context).scaledTouchSlop
    private val back = View(context).apply { setBackgroundColor(Color.BLACK) }
    private val picture = WebView(context).also { com.custom.glassdiscover.web.SignIn.closePages() }
    private val close = ImageView(context)
    private val caption = TextView(context)
    private var usual = 0f
    private var zoomed = false
    private var downX = 0f
    private var downY = 0f
    private var pulling = false
    private var several = false
    private var leaving = false

    private val taps = GestureDetector(context, object : GestureDetector.SimpleOnGestureListener() {
        override fun onDown(e: MotionEvent) = true
        override fun onDoubleTap(e: MotionEvent): Boolean {
            // The page is made for the screen's width, where a web view has no double tap of its own
            if (zoomed) while (picture.zoomOut()) Unit else picture.zoomBy(2.5f)
            return true
        }
        override fun onSingleTapConfirmed(e: MotionEvent): Boolean {
            dress(close.alpha < 0.5f)
            return true
        }
    })

    init {
        id = R.id.reader_picture
        elevation = 20 * density
        isClickable = true
        contentDescription = words.ifEmpty { context.getString(R.string.picture_says) }
        addView(back, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        picture.apply {
            setBackgroundColor(Color.TRANSPARENT)
            isVerticalScrollBarEnabled = false
            isHorizontalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            settings.javaScriptEnabled = false
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            settings.useWideViewPort = true
            settings.setSupportZoom(true)
            settings.builtInZoomControls = true
            settings.displayZoomControls = false
            CookieManager.getInstance().setAcceptThirdPartyCookies(this, false)
            webViewClient = object : WebViewClient() {
                override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest) = MyFeed.savedPicture(context, request)
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) = true
                override fun onScaleChanged(view: WebView, oldScale: Float, newScale: Float) {
                    if (usual == 0f || newScale < usual) usual = minOf(oldScale, newScale)
                    val now = newScale > usual * 1.04f
                    if (now != zoomed) { zoomed = now; dress(!now) }
                }
                override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
                    leave()
                    return true
                }
            }
            loadDataWithBaseURL("https://${MyFeed.HOST}/picture", page(address), "text/html", "utf-8", null)
        }
        addView(picture, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        caption.apply {
            text = words
            textSize = 14f
            setTextColor(0xFFEDEDED.toInt())
            setBackgroundColor(0xB3000000.toInt())
            maxLines = 6
            setPadding((20 * density).toInt(), (12 * density).toInt(), (20 * density).toInt(), (12 * density).toInt() + insets[3])
            visibility = if (words.isEmpty()) View.GONE else View.VISIBLE
        }
        addView(caption, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, Gravity.BOTTOM))
        close.apply {
            id = R.id.picture_close
            setImageResource(R.drawable.ic_close)
            imageTintList = android.content.res.ColorStateList.valueOf(Color.WHITE)
            background = android.graphics.drawable.GradientDrawable().apply { shape = android.graphics.drawable.GradientDrawable.OVAL; setColor(0x99000000.toInt()) }
            val pad = (12 * density).toInt()
            setPadding(pad, pad, pad, pad)
            contentDescription = context.getString(R.string.picture_close)
            setOnClickListener { leave() }
        }
        addView(close, LayoutParams((48 * density).toInt(), (48 * density).toInt(), Gravity.TOP or Gravity.END).apply {
            topMargin = insets[1] + (8 * density).toInt()
            marginEnd = insets[2] + (12 * density).toInt()
        })
    }

    fun openIn(host: ViewGroup) {
        host.addView(this, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        if (!FeedOptions.animate(context)) return
        alpha = 0f
        picture.scaleX = 0.92f
        picture.scaleY = 0.92f
        animate().alpha(1f).setDuration(180).start()
        picture.animate().scaleX(1f).scaleY(1f).setDuration(220).setInterpolator(android.view.animation.DecelerateInterpolator(1.6f)).start()
    }

    /** [toward]: further the way it was pulled. */
    fun leave(toward: Float = 0f) {
        if (leaving) return
        leaving = true
        val end = {
            (parent as? ViewGroup)?.removeView(this)
            picture.stopLoading()
            // Not in the middle of one of its own callbacks. A view that has left the screen has no queue of its own
            android.os.Handler(android.os.Looper.getMainLooper()).post { picture.destroy() }
            gone()
        }
        if (!FeedOptions.animate(context) || !isAttachedToWindow) return end()
        if (toward != 0f) picture.animate().translationY(picture.translationY + toward * height / 3).setDuration(150).start()
        animate().alpha(0f).setDuration(150).withEndAction(end).start()
    }

    /** The cross and the words under the picture. They make room while someone looks closer. */
    private fun dress(on: Boolean) {
        val to = if (on) 1f else 0f
        close.isClickable = on
        listOf(close, caption).forEach { if (FeedOptions.animate(context)) it.animate().alpha(to).setDuration(150).start() else it.alpha = to }
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        taps.onTouchEvent(ev)
        return super.dispatchTouchEvent(ev)
    }

    /** A web view asks for this as soon as it moves. The swipe has to be seen all the same. */
    override fun requestDisallowInterceptTouchEvent(disallowIntercept: Boolean) {
        if (!zoomed) parent?.requestDisallowInterceptTouchEvent(disallowIntercept) else super.requestDisallowInterceptTouchEvent(disallowIntercept)
    }

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> { downX = ev.rawX; downY = ev.rawY; pulling = false; several = false }
            MotionEvent.ACTION_POINTER_DOWN -> several = true
            MotionEvent.ACTION_MOVE -> if (!zoomed && !several && abs(ev.rawY - downY) > slop * 1.5f && abs(ev.rawY - downY) > abs(ev.rawX - downX) * 1.4f) {
                pulling = true
                downY = ev.rawY
                return true
            }
        }
        return false
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (!pulling) return super.onTouchEvent(event)
        val by = event.rawY - downY
        when (event.actionMasked) {
            MotionEvent.ACTION_MOVE -> {
                picture.translationY = by
                back.alpha = (1f - abs(by) / (height * 0.7f).coerceAtLeast(1f)).coerceIn(0.25f, 1f)
                caption.alpha = 0f
                close.alpha = 0f
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                pulling = false
                if (event.actionMasked == MotionEvent.ACTION_UP && abs(by) > 90 * density) return true.also { leave(if (by > 0) 1f else -1f) }
                dress(true)
                back.alpha = 1f
                if (FeedOptions.animate(context)) picture.animate().translationY(0f).setDuration(200).setInterpolator(android.view.animation.DecelerateInterpolator(1.6f)).start() else picture.translationY = 0f
            }
        }
        return true
    }

    private fun page(url: String) = "<!doctype html><html><head><meta charset=\"utf-8\"><meta http-equiv=\"Content-Security-Policy\" content=\"default-src 'none'; img-src https:; style-src 'unsafe-inline'; base-uri 'none'; form-action 'none'\">" +
        "<meta name=\"viewport\" content=\"width=device-width,initial-scale=1,minimum-scale=1,maximum-scale=8\"><meta name=\"referrer\" content=\"no-referrer\"><style>html,body{margin:0;height:100%;background:transparent;overflow:hidden}" +
        "img{display:block;width:100%;height:100%;object-fit:contain}</style></head><body><img alt=\"\" src=\"${ArticlePage.safe(url)}\"></body></html>"
}
