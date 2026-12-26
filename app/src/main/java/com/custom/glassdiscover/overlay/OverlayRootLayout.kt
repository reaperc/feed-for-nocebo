package com.custom.glassdiscover.overlay

import android.content.Context
import android.util.AttributeSet
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.ViewConfiguration
import android.widget.FrameLayout
import kotlin.math.abs

/**
 * Root container for the overlay window that:
 * 1. Intercepts the system Back key to smoothly close the overlay back to the launcher.
 * 2. Detects horizontal swipe-left gestures (finger sliding from right to left)
 *    so the user can interactively drag the feed back to the home screen.
 * 3. Detects swipes to the right on a story, which save or hide it.
 */
class OverlayRootLayout @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : FrameLayout(context, attrs, defStyleAttr) {

    var onBackPressed: (() -> Unit)? = null
    var onSwipeCloseStart: (() -> Unit)? = null
    var onSwipeCloseProgress: ((deltaX: Float) -> Unit)? = null
    var onSwipeCloseEnd: ((deltaX: Float, velocityX: Float) -> Unit)? = null
    var blockSwipeCloseForTouch: ((localY: Float) -> Boolean)? = null

    /** Whether a swipe to the right that began here is for a story. It never competes with the one that closes the feed. */
    var storySwipeFor: ((rawX: Float, rawY: Float) -> Boolean)? = null
    var onStorySwipeStart: ((rawX: Float, rawY: Float) -> Unit)? = null
    var onStorySwipeMove: ((deltaX: Float) -> Unit)? = null
    var onStorySwipeEnd: ((kept: Boolean) -> Unit)? = null

    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    private var downX = 0f
    private var downY = 0f
    private var isDraggingToClose = false
    private var isSwipingStory = false
    private var storyFrom = 0f
    private var velocityTracker: VelocityTracker? = null

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode == KeyEvent.KEYCODE_BACK && event.action == KeyEvent.ACTION_UP && !event.isCanceled) {
            val callback = onBackPressed
            if (callback != null) {
                callback.invoke()
                return true
            }
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        if (onSwipeCloseProgress == null) return super.onInterceptTouchEvent(ev)

        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = ev.rawX
                downY = ev.rawY
                isDraggingToClose = false
                isSwipingStory = false
                recycleVelocityTracker()
                velocityTracker = VelocityTracker.obtain().apply { addMovement(ev) }
            }

            MotionEvent.ACTION_MOVE -> {
                velocityTracker?.addMovement(ev)
                val dx = ev.rawX - downX
                val dy = ev.rawY - downY
                // Intercept only deliberate leftward horizontal drags so vertical feed scrolling
                // and horizontal web carousels / category bars stay untouched
                if (blockSwipeCloseForTouch?.invoke(downY) == true) {
                    return super.onInterceptTouchEvent(ev)
                }
                if (dx < -touchSlop && abs(dx) > abs(dy) * 1.4f) {
                    isDraggingToClose = true
                    onSwipeCloseStart?.invoke()
                    return true
                }
                // To the right, and further before it counts, so that a scroll with a slanted finger stays a scroll
                if (ev.pointerCount == 1 && dx > touchSlop * 2 && dx > abs(dy) * 2f && storySwipeFor?.invoke(downX, downY) == true) {
                    isSwipingStory = true
                    storyFrom = ev.rawX
                    onStorySwipeStart?.invoke(downX, downY)
                    return true
                }
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                isDraggingToClose = false
                recycleVelocityTracker()
            }
        }
        return super.onInterceptTouchEvent(ev)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (isSwipingStory) {
            when (event.actionMasked) {
                MotionEvent.ACTION_MOVE -> if (event.pointerCount == 1) onStorySwipeMove?.invoke((event.rawX - storyFrom).coerceAtLeast(0f))
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    isSwipingStory = false
                    recycleVelocityTracker()
                    onStorySwipeEnd?.invoke(event.actionMasked == MotionEvent.ACTION_UP)
                }
            }
            return true
        }
        if (!isDraggingToClose) return super.onTouchEvent(event)

        velocityTracker?.addMovement(event)
        when (event.actionMasked) {
            MotionEvent.ACTION_MOVE -> {
                val dx = (event.rawX - downX).coerceAtMost(0f)
                onSwipeCloseProgress?.invoke(dx)
                return true
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                val dx = (event.rawX - downX).coerceAtMost(0f)
                velocityTracker?.computeCurrentVelocity(1000)
                val vx = velocityTracker?.xVelocity ?: 0f
                isDraggingToClose = false
                recycleVelocityTracker()
                onSwipeCloseEnd?.invoke(dx, vx)
                return true
            }
        }
        return true
    }

    private fun recycleVelocityTracker() {
        velocityTracker?.recycle()
        velocityTracker = null
    }
}
