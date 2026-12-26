package com.custom.glassdiscover.theme

import android.content.res.ColorStateList
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.view.View
import android.view.animation.AccelerateInterpolator
import android.view.animation.DecelerateInterpolator

/** The small things that tell a finger it was felt, and how something comes and goes. All of it keeps to the Animations switch. */
object Motion {
    /** A soft glow under the finger, cut off at [corner] dp. With [round], a circle as large as the view. */
    fun touch(view: View, look: Palette, corner: Float = 0f, round: Boolean = false) {
        val glow = ColorStateList.valueOf(look.ink and 0xFFFFFF or 0x2E000000)
        view.foreground = if (round) RippleDrawable(glow, null, null).apply { radius = (22 * view.resources.displayMetrics.density).toInt() }
        else RippleDrawable(glow, null, GradientDrawable().apply {
            cornerRadius = corner * view.resources.displayMetrics.density
            setColor(-1)
        })
    }

    /** From [below] dp further down, or further up when that is negative. */
    fun comeIn(view: View, below: Float = 24f) {
        view.animate().cancel()
        if (!FeedOptions.animate(view.context)) return
        view.alpha = 0f
        view.translationY = below * view.resources.displayMetrics.density
        view.animate().alpha(1f).translationY(0f).setStartDelay(0).setDuration(200).setInterpolator(DecelerateInterpolator(1.6f)).withEndAction(null).start()
    }

    /** [then] runs once it is gone, and at once without animations. */
    fun leave(view: View, below: Float = 24f, then: () -> Unit) {
        view.animate().cancel()
        if (!FeedOptions.animate(view.context) || !view.isAttachedToWindow) return then()
        view.animate().alpha(0f).translationY(below * view.resources.displayMetrics.density).setStartDelay(0).setDuration(130)
            .setInterpolator(AccelerateInterpolator()).withEndAction(then).start()
    }
}
