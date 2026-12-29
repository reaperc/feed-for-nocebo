package com.custom.glassdiscover.read

import android.annotation.SuppressLint
import android.content.Context
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.ViewConfiguration
import android.widget.FrameLayout
import kotlin.math.abs

/** Holds the article and tells a swipe to the side from a scroll. It does nothing while [may] says no. */
class SideSwipe(context: Context) : FrameLayout(context) {
    var may: () -> Boolean = { false }
    var onStart: (toLeft: Boolean) -> Unit = {}
    var onMove: (by: Float) -> Unit = {}
    var onEnd: (by: Float, speed: Float, kept: Boolean) -> Unit = { _, _, _ -> }

    private val slop = ViewConfiguration.get(context).scaledTouchSlop
    private var downX = 0f
    private var downY = 0f
    private var from = 0f
    private var swiping = false
    private var refused = false
    private var tracker: VelocityTracker? = null

    /** A web view asks for this as soon as it moves. The swipe has to be seen all the same. */
    override fun requestDisallowInterceptTouchEvent(disallowIntercept: Boolean) {
        if (may()) parent?.requestDisallowInterceptTouchEvent(disallowIntercept) else super.requestDisallowInterceptTouchEvent(disallowIntercept)
    }

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = ev.rawX
                downY = ev.rawY
                swiping = false
                refused = !may()
                tracker?.recycle()
                tracker = VelocityTracker.obtain().apply { addMovement(ev) }
            }
            MotionEvent.ACTION_POINTER_DOWN -> refused = true
            MotionEvent.ACTION_MOVE -> {
                tracker?.addMovement(ev)
                val dx = ev.rawX - downX
                val dy = ev.rawY - downY
                if (refused || !may()) return false // a finger that picks words is no swipe
                // Once it is a scroll it stays one
                if (abs(dy) > slop * 1.5f && abs(dy) > abs(dx)) refused = true
                else if (abs(dx) > slop * 1.5f && abs(dx) > abs(dy) * 1.8f) {
                    swiping = true
                    from = ev.rawX
                    onStart(dx < 0)
                    return true
                }
            }
        }
        return false
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (!swiping) return false
        tracker?.addMovement(event)
        when (event.actionMasked) {
            MotionEvent.ACTION_MOVE -> onMove(event.rawX - from)
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                swiping = false
                tracker?.computeCurrentVelocity(1000)
                onEnd(event.rawX - from, tracker?.xVelocity ?: 0f, event.actionMasked == MotionEvent.ACTION_UP)
                tracker?.recycle()
                tracker = null
            }
        }
        return true
    }
}
