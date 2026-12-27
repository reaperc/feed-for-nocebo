package com.custom.glassdiscover.settings

import android.content.Context
import android.graphics.drawable.Drawable
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.widget.LinearLayout
import android.widget.ScrollView
import kotlin.math.abs

/** Lines that can be put in another order: hold one, and it follows the finger while the others make room. */
class DragLines(context: Context) : LinearLayout(context) {
    /** The line at the first place was let go at the second one. */
    var onMoved: ((from: Int, to: Int) -> Unit)? = null
    var smooth: () -> Boolean = { true }
    /** What a line stands on while it is in the hand. */
    var raised: Drawable? = null

    private val slop = ViewConfiguration.get(context).scaledTouchSlop
    private val edge = 56 * resources.displayMetrics.density
    private var line: View? = null
    private var from = -1
    private var to = -1
    private var settling = false
    private var downX = 0f
    private var downY = 0f
    private var fingerY = 0f // from the top of the lines, which can scroll under the finger
    private var screenY = 0f

    init { orientation = VERTICAL }

    private val lift = Runnable {
        val i = (0 until childCount).firstOrNull { downY >= getChildAt(it).top && downY < getChildAt(it).bottom } ?: return@Runnable
        if (childCount < 2) return@Runnable
        from = i
        to = i
        line = getChildAt(i).apply {
            background = raised
            translationZ = 8 * resources.displayMetrics.density
            if (smooth()) animate().scaleX(1.02f).scaleY(1.02f).setDuration(140L).start()
        }
        parent?.requestDisallowInterceptTouchEvent(true)
        performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        postOnAnimation(along)
    }

    /** Near the top or the end of what shows, the list goes along. */
    private val along = object : Runnable {
        override fun run() {
            if (line == null || settling) return
            scroller()?.let { box ->
                val place = IntArray(2).also(box::getLocationOnScreen)[1]
                val up = place + edge - screenY
                val down = screenY - (place + box.height - edge)
                val was = box.scrollY
                if (abs(fingerY - downY) > slop) {
                    if (up > 0) box.scrollBy(0, -(2 + up / 6).toInt()) else if (down > 0) box.scrollBy(0, (2 + down / 6).toInt())
                }
                if (box.scrollY != was) { fingerY += box.scrollY - was; follow() }
            }
            postOnAnimation(this)
        }
    }

    private fun scroller(): ScrollView? = generateSequence(parent) { it.parent }.firstOrNull { it is ScrollView } as ScrollView?

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        watch(ev)
        return line != null
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        // What began on nothing that can be pressed comes here from the start, and [onInterceptTouchEvent] saw only its beginning
        if (event.actionMasked != MotionEvent.ACTION_DOWN) watch(event)
        return true
    }

    private fun watch(ev: MotionEvent) {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> if (!settling) {
                downX = ev.x
                downY = ev.y
                fingerY = ev.y
                screenY = ev.rawY
                removeCallbacks(lift)
                postDelayed(lift, ViewConfiguration.getLongPressTimeout().toLong())
            }
            MotionEvent.ACTION_MOVE -> {
                fingerY = ev.y
                screenY = ev.rawY
                if (line != null) follow() else if (abs(ev.x - downX) > slop || abs(ev.y - downY) > slop) removeCallbacks(lift)
            }
            MotionEvent.ACTION_POINTER_DOWN -> removeCallbacks(lift)
            MotionEvent.ACTION_UP -> { removeCallbacks(lift); letGo(to) }
            MotionEvent.ACTION_CANCEL -> { removeCallbacks(lift); letGo(from) }
        }
    }

    private fun follow() {
        val one = line ?: return
        if (settling) return
        val top = (one.top + fingerY - downY).coerceIn(0f, (height - one.height).coerceAtLeast(0).toFloat())
        one.translationY = top - one.top
        var place = from
        while (place < childCount - 1 && getChildAt(place + 1).let { top + one.height > it.top + it.height / 2f }) place++
        while (place > 0 && getChildAt(place - 1).let { top < it.top + it.height / 2f }) place--
        if (place == to) return
        to = place
        performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        makeRoom()
    }

    private fun makeRoom() {
        val high = line?.height ?: return
        for (i in 0 until childCount) if (i != from) {
            val by = if (i in (from + 1)..to) -high else if (i in to until from) high else 0
            val other = getChildAt(i)
            if (smooth()) other.animate().translationY(by.toFloat()).setDuration(180L).start() else other.translationY = by.toFloat()
        }
    }

    private fun letGo(place: Int) {
        val one = line ?: return
        if (settling) return
        settling = true
        if (to != place) { to = place; makeRoom() }
        // Where it comes to rest: past the lines that made room for it
        val rest = if (to > from) getChildAt(to).bottom - one.height - one.top else getChildAt(to).top - one.top
        val (start, end) = from to to
        fun over() {
            for (i in 0 until childCount) getChildAt(i).apply { animate().cancel(); translationY = 0f }
            one.apply { scaleX = 1f; scaleY = 1f; translationZ = 0f; background = null }
            line = null
            settling = false
            if (start != end) onMoved?.invoke(start, end)
        }
        if (smooth() && isAttachedToWindow) one.animate().translationY(rest.toFloat()).scaleX(1f).scaleY(1f).setDuration(160L).withEndAction(::over).start() else over()
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(lift)
        removeCallbacks(along)
        super.onDetachedFromWindow()
    }
}
