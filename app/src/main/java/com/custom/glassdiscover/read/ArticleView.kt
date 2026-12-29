package com.custom.glassdiscover.read

import android.annotation.SuppressLint
import android.content.Context
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.webkit.WebView
import kotlin.math.abs

/** The page of an article. It says how long it is and how far down it stands, which a plain web view keeps to itself, and tells a finger that rests or taps from one that scrolls. */
class ArticleView(context: Context) : WebView(context) {
    var onTouch: (() -> Unit)? = null
    /** A finger rests there. True takes the rest of the touch away from the page. */
    var onHold: ((x: Float, y: Float) -> Boolean)? = null
    var onDrag: ((x: Float, y: Float) -> Unit)? = null
    var onLift: ((kept: Boolean) -> Unit)? = null
    var onTap: ((x: Float, y: Float) -> Unit)? = null

    private val slop = ViewConfiguration.get(context).scaledTouchSlop
    private var x0 = 0f
    private var y0 = 0f
    private var still = false
    private var held = false

    init {
        // The web view would pick text by itself here, but its own menu for it can't open outside of a normal app screen
        setOnLongClickListener { rests() }
    }

    private fun rests(): Boolean {
        if (!still || onHold?.invoke(x0, y0) != true) return false
        held = true
        parent?.requestDisallowInterceptTouchEvent(true)
        // Not in the middle of the web view's own call
        post {
            val end = MotionEvent.obtain(0, 0, MotionEvent.ACTION_CANCEL, x0, y0, 0)
            super.onTouchEvent(end)
            end.recycle()
        }
        return true
    }

    /** How far it can scroll, in pixels. 0 while there is nothing to scroll. */
    fun most(): Int = length(this).coerceAtLeast(0)

    /** From 0 at the top to 1 at the end. */
    fun place(): Double = most().let { if (it == 0) 0.0 else (scrollY.toDouble() / it).coerceIn(0.0, 1.0) }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                x0 = event.x
                y0 = event.y
                still = true
                held = false
                onTouch?.invoke()
            }
            MotionEvent.ACTION_POINTER_DOWN -> still = false
            MotionEvent.ACTION_MOVE -> if (abs(event.x - x0) > slop || abs(event.y - y0) > slop) still = false
        }
        if (held) {
            when (event.actionMasked) {
                MotionEvent.ACTION_MOVE -> if (!still) onDrag?.invoke(event.x, event.y)
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> { held = false; onLift?.invoke(event.actionMasked == MotionEvent.ACTION_UP) }
            }
            return true
        }
        if (event.actionMasked == MotionEvent.ACTION_UP && still && event.eventTime - event.downTime < ViewConfiguration.getLongPressTimeout()) onTap?.invoke(event.x, event.y)
        return super.onTouchEvent(event)
    }

    companion object {
        /** Replaced in tests, where no page is ever laid out. */
        @JvmField
        var length: (ArticleView) -> Int = { it.computeVerticalScrollRange() - it.computeVerticalScrollExtent() }
    }
}
