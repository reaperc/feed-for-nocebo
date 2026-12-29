package com.custom.glassdiscover.read

import android.animation.ValueAnimator
import android.view.View
import android.view.animation.DecelerateInterpolator

/** Slides the buttons at the bottom of an article away on the way down: see [ScrollAway]. Only their own place changes, so the text never moves. */
class LowBar(private val bar: View, hides: () -> Boolean, private val animate: () -> Boolean) {
    private var animator: ValueAnimator? = null
    private val away = ScrollAway(bar.resources.displayMetrics.density, hides, ::move)

    val shown get() = away.shown
    fun scrolledTo(place: Int, most: Int) = away.scrolledTo(place, most)
    fun jumpedTo(place: Int) = away.jumpedTo(place)
    fun show(atOnce: Boolean = false) = away.show(atOnce)

    private fun move(show: Boolean, atOnce: Boolean) {
        val far = (bar.height + ((bar.layoutParams as? android.view.ViewGroup.MarginLayoutParams)?.bottomMargin ?: 0)).toFloat()
        val target = if (show) 0f else far
        animator?.cancel()
        if (atOnce || !animate()) {
            bar.translationY = target
        } else {
            animator = ValueAnimator.ofFloat(bar.translationY, target).apply {
                duration = SLIDE_MS
                interpolator = DecelerateInterpolator(1.4f)
                addUpdateListener { bar.translationY = it.animatedValue as Float }
                start()
            }
        }
    }

    private companion object {
        const val SLIDE_MS = 200L
    }
}
