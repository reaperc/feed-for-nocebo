package com.custom.glassdiscover.read

import android.animation.ValueAnimator
import android.view.View
import android.view.animation.DecelerateInterpolator

/**
 * Slides the buttons at the bottom of an article away on the way down. A small scroll up, the top, or the end brings
 * them back. Only their own place changes, so the text never moves.
 */
class LowBar(private val bar: View, private val hides: () -> Boolean, private val animate: () -> Boolean) {
    private val density = bar.resources.displayMetrics.density
    private var animator: ValueAnimator? = null
    private var last = 0
    private var travel = 0

    var shown = true
        private set

    fun scrolledTo(place: Int, most: Int) {
        val by = place - last
        last = place
        if (!hides() || place < 8 * density || place > most - 12 * density) {
            travel = 0
            return show()
        }
        if (by == 0) return
        if ((by > 0) != (travel > 0)) travel = 0
        travel += by
        if (travel > DOWN_DP * density) move(false, atOnce = false) else if (travel < -UP_DP * density) show()
    }

    /** The page went somewhere by itself. That is no scroll. */
    fun jumpedTo(place: Int) {
        last = place
        travel = 0
    }

    fun show(atOnce: Boolean = false) = move(true, atOnce)

    private fun move(show: Boolean, atOnce: Boolean) {
        val changed = shown != show
        shown = show
        if (changed) travel = 0
        val away = (bar.height + ((bar.layoutParams as? android.view.ViewGroup.MarginLayoutParams)?.bottomMargin ?: 0)).toFloat()
        val target = if (show) 0f else away
        if (atOnce || !animate()) {
            animator?.cancel()
            bar.translationY = target
        } else if (changed) {
            animator?.cancel()
            animator = ValueAnimator.ofFloat(bar.translationY, target).apply {
                duration = SLIDE_MS
                interpolator = DecelerateInterpolator(1.4f)
                addUpdateListener { bar.translationY = it.animatedValue as Float }
                start()
            }
        }
    }

    private companion object {
        const val DOWN_DP = 10f
        const val UP_DP = 14f
        const val SLIDE_MS = 200L
    }
}
