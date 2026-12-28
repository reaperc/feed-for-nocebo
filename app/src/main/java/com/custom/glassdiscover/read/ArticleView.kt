package com.custom.glassdiscover.read

import android.annotation.SuppressLint
import android.content.Context
import android.view.MotionEvent
import android.webkit.WebView

/** The page of an article. It says how long it is and how far down it stands, which a plain web view keeps to itself. */
class ArticleView(context: Context) : WebView(context) {
    var onTouch: (() -> Unit)? = null

    /** How far it can scroll, in pixels. 0 while there is nothing to scroll. */
    fun most(): Int = length(this).coerceAtLeast(0)

    /** From 0 at the top to 1 at the end. */
    fun place(): Double = most().let { if (it == 0) 0.0 else (scrollY.toDouble() / it).coerceIn(0.0, 1.0) }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN) onTouch?.invoke()
        return super.onTouchEvent(event)
    }

    companion object {
        /** Replaced in tests, where no page is ever laid out. */
        @JvmField
        var length: (ArticleView) -> Int = { it.computeVerticalScrollRange() - it.computeVerticalScrollExtent() }
    }
}
