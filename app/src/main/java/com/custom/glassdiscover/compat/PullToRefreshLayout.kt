package com.custom.glassdiscover.compat

import android.animation.ValueAnimator
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.drawable.GradientDrawable
import android.os.SystemClock
import android.util.AttributeSet
import android.view.Gravity
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.view.animation.LinearInterpolator
import android.webkit.WebView
import android.widget.FrameLayout
import android.widget.ProgressBar
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Holds the page: pull down at the top to refresh, and a soft spring at both ends. Only the page's
 * translation changes, so the page itself never notices and nothing in it moves.
 */
class PullToRefreshLayout @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : FrameLayout(context, attrs) {

    private val density = resources.displayMetrics.density
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    private val triggerDistance = 72f * density
    private val spinnerSize = (40 * density).toInt()

    private val badge = GradientDrawable().apply { shape = GradientDrawable.OVAL }
    private val spinner = ProgressBar(context).apply {
        isIndeterminate = true
        background = badge
        elevation = 4f * density
        val pad = (8 * density).toInt()
        setPadding(pad, pad, pad, pad)
        visibility = View.GONE
    }

    /** The page has the finger to itself until it's lifted: no pull, no spring, and no swipe further out. */
    fun keepOut() {
        if (!touching || mode != Mode.NONE) return
        keptOut = true
        parent?.requestDisallowInterceptTouchEvent(true)
    }
    private var keptOut = false

    private enum class Mode { NONE, PULLING, BOTTOM }

    /** Room at the top that a bar covers. The spinner comes out below it. */
    var coveredTop = 0

    private var refreshListener: (() -> Unit)? = null
    private var canScrollUp: () -> Boolean = { false }
    private var canScrollDown: () -> Boolean = { true }
    private var springy: () -> Boolean = { false }
    private var page: View? = null

    private var mode = Mode.NONE
    private var touching = false
    private var downX = 0f
    private var downY = 0f
    private var lastY = 0f
    private var topY = Float.NaN    // where the finger was when the page reached that end
    private var bottomY = Float.NaN
    private var tracker: VelocityTracker? = null

    private var spring: ValueAnimator? = null
    private val scrollTimes = LongArray(4)
    private val scrollPlaces = IntArray(4)
    private var scrollCount = 0

    var isRefreshing: Boolean = false
        set(value) {
            field = value
            if (value) showSpinner(triggerDistance) else hideSpinner()
        }

    override fun onFinishInflate() {
        super.onFinishInflate()
        addView(spinner, LayoutParams(spinnerSize, spinnerSize, Gravity.TOP or Gravity.CENTER_HORIZONTAL))
    }

    fun setOnRefreshListener(listener: () -> Unit) {
        refreshListener = listener
    }

    /** [up] and [down] say whether the page can still scroll that way; [spring] turns the bounce on. */
    fun setPage(view: View, up: () -> Boolean, down: () -> Boolean, spring: () -> Boolean) {
        page = view
        canScrollUp = up
        canScrollDown = down
        springy = spring
    }

    fun setColors(spinnerColor: Int, badgeColor: Int) {
        spinner.indeterminateTintList = ColorStateList.valueOf(spinnerColor)
        badge.setColor(badgeColor)
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                touching = true
                keptOut = false
                scrollCount = 0
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> touching = false
        }
        return super.dispatchTouchEvent(ev)
    }

    /**
     * The page asks its parents to keep out while it scrolls. That holds for the sideways swipe that
     * closes the feed; this layout must go on watching for the moment the page runs out.
     */
    override fun requestDisallowInterceptTouchEvent(disallowIntercept: Boolean) {
        parent?.requestDisallowInterceptTouchEvent(disallowIntercept)
    }

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = ev.x
                downY = ev.y
                topY = if (canScrollUp()) Float.NaN else ev.y
                bottomY = if (canScrollDown()) Float.NaN else ev.y
                mode = Mode.NONE
            }

            MotionEvent.ACTION_MOVE -> {
                if (keptOut || ev.pointerCount != 1) return false
                val dy = ev.y - downY
                val upright = abs(dy) > abs(ev.x - downX) * 1.5f
                // Each end takes over only once the finger keeps going, counted from where the page
                // got there, so a scroll that arrives at an end never makes the page jump
                if (canScrollUp()) topY = Float.NaN else if (topY.isNaN()) topY = ev.y
                if (canScrollDown()) bottomY = Float.NaN else if (bottomY.isNaN()) bottomY = ev.y
                if (isEnabled && !isRefreshing && upright && !topY.isNaN() && ev.y - topY > touchSlop) {
                    mode = Mode.PULLING
                    spring?.cancel()
                    return true
                }
                if (upright && dy < 0 && springy() && !bottomY.isNaN() && bottomY - ev.y > touchSlop) {
                    mode = Mode.BOTTOM
                    bottomY = ev.y
                    lastY = ev.y
                    spring?.cancel()
                    return true
                }
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> mode = Mode.NONE
        }
        return false
    }

    override fun onTouchEvent(ev: MotionEvent): Boolean = when (mode) {
        Mode.PULLING -> onPull(ev)
        Mode.BOTTOM -> onBottom(ev)
        Mode.NONE -> false
    }

    private fun onPull(ev: MotionEvent): Boolean {
        val pulled = (ev.y - topY - touchSlop) * 0.5f
        when (ev.actionMasked) {
            MotionEvent.ACTION_MOVE -> {
                showSpinner(pulled)
                if (springy()) page?.translationY = stretch(pulled.coerceAtLeast(0f))
            }

            MotionEvent.ACTION_UP -> {
                mode = Mode.NONE
                settle()
                if (pulled >= triggerDistance) {
                    isRefreshing = true
                    refreshListener?.invoke()
                } else {
                    hideSpinner()
                }
            }

            MotionEvent.ACTION_CANCEL -> {
                mode = Mode.NONE
                settle()
                hideSpinner()
            }
        }
        return true
    }

    private fun onBottom(ev: MotionEvent): Boolean {
        val speed = tracker ?: VelocityTracker.obtain().also { tracker = it }
        speed.addMovement(ev)
        when (ev.actionMasked) {
            MotionEvent.ACTION_MOVE -> {
                val beyond = bottomY - ev.y
                if (beyond >= 0f) {
                    page?.translationY = -stretch(beyond)
                } else {
                    // The finger turned back: the page follows it, as it would have by itself
                    page?.translationY = 0f
                    page?.let { it.scrollTo(0, (it.scrollY + (lastY - ev.y).roundToInt()).coerceAtLeast(0)) }
                }
                lastY = ev.y
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                mode = Mode.NONE
                // Turned back and flicked: the page goes on by itself, as it would have
                if (ev.actionMasked == MotionEvent.ACTION_UP && ev.y > bottomY) {
                    speed.computeCurrentVelocity(1000, ViewConfiguration.get(context).scaledMaximumFlingVelocity.toFloat())
                    val v = speed.yVelocity
                    if (v > ViewConfiguration.get(context).scaledMinimumFlingVelocity) (page as? WebView)?.flingScroll(0, -v.toInt())
                }
                speed.recycle()
                tracker = null
                settle()
            }
        }
        return true
    }

    /** The further the finger goes, the less the page gives. */
    private fun stretch(distance: Float): Float {
        val most = MOST_DP * density
        return most * (1f - 1f / (distance * 0.5f / most + 1f))
    }

    /** Back to rest with one small swing past it. */
    private fun settle() {
        val view = page ?: return
        val from = view.translationY
        if (from == 0f) return
        swing { t -> from * exp(-DAMPING * t) * (cos(SPEED * t) + DAMPING / SPEED * sin(SPEED * t)) }
    }

    /** Called for each scroll step of the page: a fling that runs into an end makes it give a little. */
    fun onPageScrolled(place: Int) {
        val now = SystemClock.uptimeMillis()
        if (scrollCount > 0 && now - scrollTimes[(scrollCount - 1) % 4] > 60) scrollCount = 0
        scrollTimes[scrollCount % 4] = now
        scrollPlaces[scrollCount % 4] = place
        scrollCount++
        if (touching || mode != Mode.NONE || scrollCount < 4 || spring?.isRunning == true || !springy()) return
        val first = scrollCount % 4 // the oldest of the last four
        val took = now - scrollTimes[first]
        if (took <= 0) return
        val speed = (place - scrollPlaces[first]) * 1000f / took
        val atEnd = if (speed > 0) !canScrollDown() else place <= 0
        if (!atEnd || abs(speed) < SLOWEST_DP * density) return
        scrollCount = 0
        val reach = min(abs(speed) * 0.011f, FLING_MOST_DP * density) * if (speed > 0) -1f else 1f
        // Scaled so that the page goes out by [reach] and then comes back
        swing { t -> reach * PEAK * exp(-DAMPING * t) * sin(SPEED * t) }
    }

    private fun swing(place: (Float) -> Float) {
        val view = page ?: return
        spring?.cancel()
        if (!springy()) {
            view.translationY = 0f
            return
        }
        spring = ValueAnimator.ofFloat(0f, SWING_MS / 1000f).apply {
            duration = SWING_MS
            interpolator = LinearInterpolator()
            addUpdateListener {
                val t = it.animatedValue as Float
                view.translationY = if (it.animatedFraction >= 1f) 0f else place(t)
            }
            start()
        }
    }

    /** For when the feed closes or loads another page. */
    fun rest() {
        spring?.cancel()
        mode = Mode.NONE
        scrollCount = 0
        page?.translationY = 0f
    }

    private fun showSpinner(pulled: Float) {
        val fraction = (pulled / triggerDistance).coerceIn(0f, 1f)
        spinner.animate().cancel()
        spinner.visibility = View.VISIBLE
        spinner.alpha = fraction
        spinner.scaleX = 0.6f + 0.4f * fraction
        spinner.scaleY = 0.6f + 0.4f * fraction
        spinner.translationY = min(pulled, triggerDistance * 1.3f).coerceAtLeast(0f) - spinnerSize / 2f + coveredTop
    }

    private fun hideSpinner() {
        if (spinner.visibility != View.VISIBLE) return
        spinner.animate().cancel()
        spinner.animate().alpha(0f).scaleX(0.6f).scaleY(0.6f).setDuration(150L)
            .withEndAction { spinner.visibility = View.GONE }.start()
    }

    private companion object {
        const val MOST_DP = 110f
        const val FLING_MOST_DP = 26f
        const val SLOWEST_DP = 350f
        const val SWING_MS = 520L
        const val SPEED = 15f    // radians per second
        const val DAMPING = 11f  // gone after about half a second
        const val PEAK = 2.47f   // makes the highest point of the fling swing equal to its reach
    }
}
