package com.custom.glassdiscover.overlay

import android.animation.ValueAnimator
import android.graphics.Rect
import android.view.View
import android.view.animation.DecelerateInterpolator

/**
 * Slides the tab bar away while the reader scrolls down and brings it back on a small scroll up.
 * The bar lies over the page and only its own translation changes, so no story ever moves.
 */
class TabBarHider(
    private val bar: View,
    private val animate: () -> Boolean,
    private val mayHide: () -> Boolean,
    private val onChange: (shown: Boolean) -> Unit
) {
    private val density = bar.resources.displayMetrics.density
    private var animator: ValueAnimator? = null
    private var offset = 0f
    private var last = 0
    private var travel = 0

    var shown = true
        private set

    /** The bar's height in pixels, which is also the empty room at the top of the page. */
    var height = 0

    /** A bar that floats over the page fades on its way, since there is no edge to go behind. */
    var floats = false
        set(value) {
            if (field == value) return
            field = value
            place(offset)
        }

    /** False while the page keeps itself below the bar, because hiding it would leave a gap. */
    var enabled = false
        set(value) {
            field = value
            if (!value) {
                held = false
                show(atOnce = true)
            }
        }

    /** True while the reader types in a box on the page: the bar stays away. */
    var held = false
        set(value) {
            if (field == value) return
            field = value
            if (value && enabled) move(false, atOnce = false) else if (!value) show()
        }

    /** The page's place changed. A bounce moves the view and not this place, so it never counts. */
    fun scrolledTo(place: Int) {
        val by = place - last
        last = place
        if (!enabled || held) return
        if (place < height) {
            // The empty room is in view, and that belongs to the bar
            travel = 0
            show()
            return
        }
        if (by == 0) return
        if ((by > 0) != (travel > 0)) travel = 0
        travel += by
        if (travel > DOWN_DP * density && mayHide()) move(false, atOnce = false)
        else if (travel < -UP_DP * density) show()
    }

    /** For a new page or a newly opened feed: from the top, with the bar in place. */
    fun reset() {
        last = 0
        held = false
        show(atOnce = true)
    }

    fun show(atOnce: Boolean = false) = move(true, atOnce)

    private fun move(show: Boolean, atOnce: Boolean) {
        val changed = shown != show
        shown = show
        if (changed) travel = 0
        val target = if (show) 0f else height.toFloat()
        if (atOnce || !animate()) {
            animator?.cancel()
            place(target)
        } else if (changed) {
            animator?.cancel()
            animator = ValueAnimator.ofFloat(offset, target).apply {
                duration = SLIDE_MS
                interpolator = DecelerateInterpolator()
                addUpdateListener { place(it.animatedValue as Float) }
                start()
            }
        }
        if (changed) onChange(show)
    }

    private fun place(up: Float) {
        offset = up
        bar.translationY = -up
        bar.alpha = if (floats && height > 0) (1f - 1.4f * up / height).coerceIn(0f, 1f) else 1f
        // Cut off at the status bar's edge, so the names never pass behind the clock
        bar.clipBounds = if (up <= 0f || floats) null else Rect(0, up.toInt(), bar.width, bar.height)
    }

    private companion object {
        const val DOWN_DP = 10f
        const val UP_DP = 14f
        const val SLIDE_MS = 180L
    }
}
