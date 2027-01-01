package com.custom.glassdiscover.start

import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.custom.glassdiscover.R
import com.custom.glassdiscover.theme.FeedOptions
import com.custom.glassdiscover.theme.FeedSource
import com.custom.glassdiscover.theme.Looks
import com.custom.glassdiscover.theme.Motion
import com.custom.glassdiscover.theme.Palette
import com.custom.glassdiscover.theme.ThemePreferences

/**
 * A few short tips on the feed itself, one at a time on a small card. The feed can be used all the while, and doing what a
 * tip says counts as Next. They come after the quick start, or when somebody asks for them in Help.
 */
class Tips(private val context: Context, private val host: ViewGroup, private val targetOf: (Tip) -> View?, private val bottom: () -> Int) {
    enum class Tip { TABS, SAVE, ADD, SETTINGS }

    private val dp = context.resources.displayMetrics.density
    private fun px(size: Int) = (size * dp).toInt()
    private val wrap = ViewGroup.LayoutParams.WRAP_CONTENT
    private val card = LinearLayout(context).apply { id = R.id.tips; orientation = LinearLayout.VERTICAL; isClickable = true }
    private val ring = View(context).apply { importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO }
    private var target: View? = null
    private val follow = View.OnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
        // Not in the middle of the layout, where a new place would be forgotten
        host.post { if (isOpen) place() }
    }

    val isOpen get() = card.parent != null

    /** Once the feed is fully open. Does nothing when there is nothing to say. */
    fun show() {
        val now = next(context) ?: return hide()
        if (!isOpen) {
            host.addView(ring, FrameLayout.LayoutParams(0, 0))
            host.addView(card, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, wrap, Gravity.BOTTOM))
            host.addOnLayoutChangeListener(follow)
            shown = this
            Motion.comeIn(card)
        }
        draw(now)
    }

    /** For now. The tip that was open comes back with the feed. */
    fun hide() {
        if (shown === this) shown = null
        target?.removeOnLayoutChangeListener(follow)
        target = null
        host.removeOnLayoutChangeListener(follow)
        card.animate().cancel()
        host.removeView(card)
        host.removeView(ring)
    }

    private fun did(what: Tip) {
        if (next(context) == what) go()
    }

    private fun go() {
        val now = next(context) ?: return hide()
        ThemePreferences.prefs(context).edit().putInt(KEY, now.ordinal + 1).apply()
        if (next(context) == null) over() else show()
    }

    private fun over() {
        stop(context)
        hide()
    }

    private fun draw(tip: Tip) {
        val look = Looks.current(context)
        val all = due(context)
        card.removeAllViews()
        card.background = GradientDrawable().apply { cornerRadius = 20 * dp; setColor(look.card); setStroke(px(2), look.accent) }
        card.setPadding(px(18), px(14), px(8), px(4))
        card.addView(TextView(context).apply {
            id = R.id.tips_text
            text = words(tip)
            textSize = 16f
            setLineSpacing(0f, 1.15f)
            setTextColor(look.ink)
            setPadding(0, 0, px(10), 0)
            accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
        })
        val row = LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL }
        row.addView(TextView(context).apply {
            text = context.getString(R.string.tips_at, all.indexOf(tip) + 1, all.size)
            textSize = 13f
            setTextColor(look.soft)
        }, LinearLayout.LayoutParams(0, wrap, 1f))
        val last = tip == all.last()
        if (!last) row.addView(link(R.id.tips_skip, R.string.tips_skip, look) { over() })
        row.addView(link(R.id.tips_next, if (last) R.string.tips_done else R.string.start_next, look) { go() })
        card.addView(row)
        target?.removeOnLayoutChangeListener(follow)
        target = targetOf(tip)?.takeIf { it.visibility == View.VISIBLE }
        target?.addOnLayoutChangeListener(follow)
        ring.background = GradientDrawable().apply { cornerRadius = 16 * dp; setStroke(px(2), look.accent) }
        place()
    }

    /** The card stands at the bottom, above what is there already. What it speaks of gets a ring. */
    private fun place() {
        (card.layoutParams as? FrameLayout.LayoutParams)?.let {
            val low = bottom() + px(12)
            if (it.bottomMargin != low || it.leftMargin != px(12)) { it.setMargins(px(12), 0, px(12), low); card.layoutParams = it }
        }
        val at = target?.takeIf { it.isShown && it.width > 0 }
        ring.visibility = if (at == null) View.GONE else View.VISIBLE
        if (at == null) return
        val own = IntArray(2); val of = IntArray(2)
        host.getLocationInWindow(own); at.getLocationInWindow(of)
        (ring.layoutParams as? FrameLayout.LayoutParams)?.let {
            val x = of[0] - own[0]; val y = of[1] - own[1]
            if (it.leftMargin != x || it.topMargin != y || it.width != at.width || it.height != at.height) {
                it.width = at.width; it.height = at.height; it.leftMargin = x; it.topMargin = y
                ring.layoutParams = it
            }
        }
    }

    private fun words(tip: Tip): String = when (tip) {
        Tip.TABS -> context.getString(R.string.tip_tabs)
        Tip.SAVE -> context.getString(if (FeedOptions.get(context, FeedOptions.STORY_SWIPE) == 0) R.string.tip_save_hide else R.string.tip_save) +
            if (FeedOptions.shows(context, FeedSource.LATER)) " " + context.getString(R.string.tip_later) else ""
        Tip.ADD -> context.getString(R.string.tip_add)
        Tip.SETTINGS -> if (FeedOptions.hasTabs(context)) context.getString(R.string.tip_settings) else context.getString(R.string.tip_settings_app, com.custom.glassdiscover.bridge.Launcher.APP)
    }

    private fun link(name: Int, words: Int, look: Palette, press: () -> Unit) = TextView(context).apply {
        id = name
        setText(words)
        textSize = 15f
        typeface = Typeface.DEFAULT_BOLD
        gravity = Gravity.CENTER
        minHeight = px(48)
        minWidth = px(56)
        setPadding(px(12), 0, px(12), 0)
        isFocusable = true
        setTextColor(look.accent)
        Motion.touch(this, look, 12f)
        setOnClickListener { press() }
    }

    companion object {
        /** The tip that comes next. Without it there are none to show. */
        private const val KEY = "tips_at"
        private var shown: Tips? = null

        fun start(context: Context) = ThemePreferences.prefs(context).edit().putInt(KEY, 0).apply()
        fun stop(context: Context) = ThemePreferences.prefs(context).edit().remove(KEY).apply()

        /** The person did it, so its tip has done its work. */
        fun did(what: Tip) { shown?.did(what) }

        /** Nothing about a tab that is hidden, or a gesture that is off. */
        private fun due(context: Context) = Tip.values().filter {
            when (it) {
                Tip.TABS -> FeedOptions.hasTabs(context) && FeedOptions.shownTabs(context).size > 1
                Tip.SAVE -> FeedOptions.get(context, FeedOptions.STORY_SWIPE) != 2
                Tip.ADD -> FeedOptions.shows(context, FeedSource.MINE)
                Tip.SETTINGS -> true
            }
        }

        fun next(context: Context): Tip? {
            val at = ThemePreferences.prefs(context).getInt(KEY, -1)
            return if (at < 0) null else due(context).firstOrNull { it.ordinal >= at }
        }
    }
}
