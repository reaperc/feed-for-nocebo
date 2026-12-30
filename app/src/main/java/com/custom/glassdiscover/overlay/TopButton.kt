package com.custom.glassdiscover.overlay

import android.content.res.ColorStateList
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import com.custom.glassdiscover.R
import com.custom.glassdiscover.theme.FeedOptions
import com.custom.glassdiscover.theme.Looks
import com.custom.glassdiscover.theme.Motion
import com.custom.glassdiscover.theme.Tones

/** Return to top: a round button at the lower right, once the reader is well down the feed. Off until the person wants it. */
class TopButton(private val host: ViewGroup, private val mayShow: () -> Boolean, private val press: () -> Unit) {
    private val context = host.context
    private val density = context.resources.displayMetrics.density
    private fun px(dp: Int) = (dp * density).toInt()
    private var view: ImageView? = null
    private var right = 0
    private var bottom = 0
    private var place = 0

    val isShown get() = view != null

    /** The page's place changed. */
    fun scrolledTo(now: Int) {
        place = now
        refresh()
    }

    /** Also when something else changed that it depends on. */
    fun refresh() {
        val high = host.height
        // It comes later than it goes, so that it never flickers at one place
        val far = high > 0 && place > high * (if (view == null) SHOW_AT else HIDE_AT)
        if (far && FeedOptions.isOn(context, FeedOptions.TOP_BUTTON) && mayShow()) show() else hide(false)
    }

    /** For a new page: from the top. */
    fun reset() {
        place = 0
        hide(true)
    }

    /** Above what else can stand at the bottom: the phone's own buttons and the player, and room for the bar with Undo. */
    fun put(right: Int, bottom: Int) {
        this.right = right
        this.bottom = bottom
        view?.let { it.layoutParams = room() }
        refresh()
    }

    private fun room() = FrameLayout.LayoutParams(px(SIZE_DP), px(SIZE_DP), Gravity.BOTTOM or Gravity.RIGHT).apply { setMargins(0, 0, right + px(SIDE_DP), bottom + px(LOW_DP)) }

    private fun show() {
        if (view != null) return
        val button = ImageView(context).apply {
            id = R.id.btn_top
            setImageResource(R.drawable.ic_top)
            scaleType = ImageView.ScaleType.CENTER
            contentDescription = context.getString(R.string.option_top_button)
            isClickable = true
            isFocusable = true
            // No elevation: that would lift it over the quick settings and the reading view
            setOnClickListener { press() }
        }
        view = button
        // Right over the page and what falls on it, and under everything else
        host.addView(button, minOf(2, host.childCount), room())
        style()
        Motion.comeIn(button)
    }

    private fun hide(atOnce: Boolean) {
        val gone = view ?: return
        view = null
        gone.isClickable = false
        if (atOnce) { gone.animate().cancel(); host.removeView(gone) } else Motion.leave(gone) { host.removeView(gone) }
    }

    /** In the colors and with the corners of now. */
    fun style() {
        val button = view ?: return
        val look = Looks.current(context)
        val corners = Looks.corners(context).let { if (it < 0) SIZE_DP / 2 else it.coerceAtMost(SIZE_DP / 2) }
        button.background = GradientDrawable().apply {
            cornerRadius = corners * density
            setColor(look.card)
            setStroke(px(1).coerceAtLeast(1), Tones.mix(look.line, look.soft, 0.4))
        }
        button.imageTintList = ColorStateList.valueOf(look.accent)
        Motion.touch(button, look, corners.toFloat())
    }

    private companion object {
        const val SIZE_DP = 48
        const val SIDE_DP = 16
        /** The bar with Undo is about 54 high and 16 from the edge. */
        const val LOW_DP = 80
        const val SHOW_AT = 1.5f
        const val HIDE_AT = 0.75f
    }
}
