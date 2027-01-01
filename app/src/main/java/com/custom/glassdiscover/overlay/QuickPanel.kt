package com.custom.glassdiscover.overlay

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.custom.glassdiscover.R
import com.custom.glassdiscover.theme.FeedOptions
import com.custom.glassdiscover.theme.Looks
import com.custom.glassdiscover.theme.Modes
import com.custom.glassdiscover.theme.Motion
import com.custom.glassdiscover.theme.Palette
import com.custom.glassdiscover.theme.Profiles
import com.custom.glassdiscover.theme.ThemeMode
import com.custom.glassdiscover.theme.ThemePreferences
import com.custom.glassdiscover.theme.Tones

/** The settings people change most, over the lower half of the feed. Each change shows on the feed at once. */
class QuickPanel(
    private val context: Context,
    private val host: ViewGroup,
    /** Left, top, right, bottom. */
    private val insets: IntArray,
    private val onChange: (What) -> Unit,
    /** Opens the settings, at the page with this name or at their list. */
    private val onAll: (String) -> Unit,
    private val onClosed: () -> Unit,
    /** Why nothing falls right now, or nothing to say. */
    private val fallNote: () -> String = { "" },
    private val onSurprise: () -> Unit = {},
    /** Another profile was chosen. The panel is gone by then. */
    private val onProfile: () -> Unit = {}
) {
    enum class What { TEXT, LOOK, VIDEOS, FALL }

    private val density = context.resources.displayMetrics.density
    private fun px(dp: Int) = (dp * density).toInt()
    private val full = ViewGroup.LayoutParams.MATCH_PARENT
    private val wrap = ViewGroup.LayoutParams.WRAP_CONTENT

    private val cover = FrameLayout(context)
    private val sheet = LinearLayout(context)
    private var styles: HorizontalScrollView? = null
    private var isOpen = false

    /** Set when the page under it can only take the new look after closing. */
    var later = false
        set(value) {
            if (field == value) return
            field = value
            draw()
        }

    fun open() {
        if (isOpen) return
        isOpen = true
        cover.id = R.id.quick_panel
        cover.setBackgroundColor(0x66000000)
        cover.contentDescription = context.getString(R.string.quick_done)
        cover.setOnClickListener { close() }
        sheet.orientation = LinearLayout.VERTICAL
        sheet.isClickable = true // a tap between two buttons doesn't close it
        sheet.setPadding(px(20) + insets[0], px(16), px(20) + insets[2], px(12) + insets[3])
        val holder = ScrollView(context).apply { addView(sheet) }
        cover.addView(holder, FrameLayout.LayoutParams(full, wrap, Gravity.BOTTOM).apply { topMargin = insets[1] + px(56) })
        draw()
        host.addView(cover, FrameLayout.LayoutParams(full, full))
        if (FeedOptions.animate(context)) {
            cover.alpha = 0f
            cover.animate().alpha(1f).setDuration(140).start()
            holder.translationY = px(80).toFloat()
            holder.animate().translationY(0f).setDuration(200).setInterpolator(DecelerateInterpolator()).start()
        }
    }

    /** False when it wasn't open. */
    fun close(atOnce: Boolean = false): Boolean {
        if (!isOpen) return false
        isOpen = false
        cover.animate().cancel()
        if (atOnce || !FeedOptions.animate(context)) host.removeView(cover)
        else cover.animate().alpha(0f).setDuration(120).withEndAction { host.removeView(cover) }.start()
        onClosed()
        return true
    }

    private fun change(what: What) {
        onChange(what)
        draw()
    }

    private fun draw() {
        val look = Looks.current(context)
        val place = styles?.scrollX
        sheet.removeAllViews()
        sheet.background = GradientDrawable().apply {
            val r = 20 * density
            cornerRadii = floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f)
            setColor(look.card)
            setStroke(px(1).coerceAtLeast(1), Tones.mix(look.line, look.soft, 0.4))
        }
        profileRow(look)
        textRow(look)
        title(R.string.option_shape, look, R.id.quick_style_more, R.string.quick_more_look, "look")
        shapeRow(look)
        title(R.string.option_corners, look)
        cornerRow(look)
        title(R.string.option_bar, look)
        barRow(look)
        title(R.string.quick_colors, look)
        styleRow(look, place)
        Modes.now(context)?.takeIf { Modes.style(context) != null }?.let { small(context.getString(if (it == Modes.Mode.MORNING) R.string.quick_mode_morning else R.string.quick_mode_night), look) }
        if (later) small(context.getString(R.string.quick_look_later), look)
        title(R.string.quick_videos, look, R.id.quick_videos_more, R.string.quick_more_videos, "videos")
        videoRow(look)
        title(R.string.option_fall, look)
        val falls = FeedOptions.get(context, FeedOptions.FALL)
        pills(FeedOptions.FALL.labels, falls, look) {
            FeedOptions.set(context, FeedOptions.FALL, it)
            change(What.FALL)
        }
        val note = if (falls == 0) fallNote() else if (falls < 3 && !FeedOptions.animate(context)) context.getString(R.string.fall_still) else ""
        if (note.isNotEmpty()) small(note, look)
        if (FeedOptions.get(context, FeedOptions.SURPRISE) != 2) sheet.addView(pill(context.getString(R.string.quick_surprise), false, look) { close(atOnce = true); onSurprise() }.apply { id = R.id.quick_surprise },
            LinearLayout.LayoutParams(full, px(44)).apply { topMargin = px(16) })
        val last = LinearLayout(context).apply { setPadding(0, px(8), 0, 0) }
        last.addView(link(R.id.quick_all, R.string.quick_all, look) { close(atOnce = true); onAll("all") }.apply { setPadding(0, 0, px(12), 0) })
        last.addView(View(context), LinearLayout.LayoutParams(0, 1, 1f))
        last.addView(link(R.id.quick_done, R.string.quick_done, look) { close() }.apply { setPadding(px(12), 0, 0, 0) })
        sheet.addView(last)
    }

    private fun small(words: String, look: Palette) = sheet.addView(TextView(context).apply {
        text = words
        textSize = 12f
        setPadding(0, px(6), 0, 0)
        setTextColor(look.soft)
    })

    private fun title(words: Int, look: Palette) = sheet.addView(name(words, look).apply { setPadding(0, px(12), 0, px(8)) })

    private fun name(words: Int, look: Palette) = TextView(context).apply {
        setText(words)
        textSize = 14f
        setTextColor(look.soft)
        isAccessibilityHeading = true
    }

    /** With a way to that page of the full settings at its end. */
    private fun title(words: Int, look: Palette, viewId: Int, says: Int, page: String) = sheet.addView(LinearLayout(context).apply {
        gravity = Gravity.CENTER_VERTICAL
        addView(name(words, look), LinearLayout.LayoutParams(0, wrap, 1f))
        addView(link(viewId, R.string.quick_more, look) { close(atOnce = true); onAll(page) }.apply {
            textSize = 14f
            contentDescription = context.getString(says)
            setPadding(px(16), 0, 0, 0)
        })
    })

    private fun link(viewId: Int, words: Int, look: Palette, press: () -> Unit) = TextView(context).apply {
        id = viewId
        setText(words)
        textSize = 15f
        typeface = Typeface.DEFAULT_BOLD
        gravity = Gravity.CENTER_VERTICAL
        minHeight = px(48)
        setPadding(px(4), 0, px(4), 0)
        isFocusable = true
        setTextColor(look.accent)
        Motion.touch(this, look, 12f)
        setOnClickListener { press() }
    }

    private fun pill(words: CharSequence, chosen: Boolean, look: Palette, press: () -> Unit) = TextView(context).apply {
        text = words
        textSize = 14f
        typeface = Typeface.DEFAULT_BOLD
        gravity = Gravity.CENTER
        minHeight = px(44)
        setPadding(px(6), 0, px(6), 0)
        isFocusable = true
        isSelected = chosen
        setTextColor(if (chosen) look.onAccent else look.ink)
        background = GradientDrawable().apply {
            cornerRadius = 999 * density
            if (chosen) setColor(look.accent) else setStroke(px(1).coerceAtLeast(1), Tones.mix(look.line, look.soft, 0.4))
        }
        Motion.touch(this, look, 999f)
        setOnClickListener { press() }
    }

    /** Only for somebody who has more than one. */
    private fun profileRow(look: Palette) {
        if (!Profiles.hasMore(context)) return
        title(R.string.quick_profile, look, R.id.quick_profiles, R.string.quick_more_profiles, "profiles")
        val row = LinearLayout(context)
        Profiles.list(context).forEachIndexed { i, p ->
            row.addView(pill(p.name, p.inUse, look) {
                if (p.inUse) return@pill
                close(atOnce = true)
                if (Profiles.switchTo(context, p.id)) onProfile()
            }.apply { setPadding(px(18), 0, px(18), 0) }, LinearLayout.LayoutParams(wrap, px(44)).apply { if (i > 0) marginStart = px(8) })
        }
        sheet.addView(HorizontalScrollView(context).apply { isHorizontalScrollBarEnabled = false; addView(row) }, LinearLayout.LayoutParams(full, wrap).apply { bottomMargin = px(12) })
    }

    private fun textRow(look: Palette) {
        val sizes = FeedOptions.TEXT_SIZE.order
        val now = sizes.indexOf(FeedOptions.get(context, FeedOptions.TEXT_SIZE))
        val row = LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL }
        row.addView(TextView(context).apply {
            setText(R.string.option_text_size)
            textSize = 14f
            setTextColor(look.soft)
        }, LinearLayout.LayoutParams(0, wrap, 1f))
        fun step(viewId: Int, by: Int, size: Float, says: Int) = pill("A", false, look) {
            sizes.getOrNull(now + by)?.let {
                FeedOptions.set(context, FeedOptions.TEXT_SIZE, it)
                change(What.TEXT)
            }
        }.apply {
            id = viewId
            textSize = size
            contentDescription = context.getString(says)
            isEnabled = now + by in sizes.indices
            alpha = if (isEnabled) 1f else 0.35f
        }
        row.addView(step(R.id.quick_smaller, -1, 13f, R.string.quick_smaller), LinearLayout.LayoutParams(px(56), px(44)))
        row.addView(TextView(context).apply {
            text = "${FeedOptions.textZoom(context)}%"
            textSize = 15f
            gravity = Gravity.CENTER
            setTextColor(look.ink)
        }, LinearLayout.LayoutParams(px(68), wrap))
        row.addView(step(R.id.quick_larger, 1, 20f, R.string.quick_larger), LinearLayout.LayoutParams(px(56), px(44)))
        sheet.addView(row)
    }

    /** Dark styles first in a dark feed, and light ones first in a light one. */
    private fun styleRow(look: Palette, place: Int?) {
        val row = LinearLayout(context)
        var at = 0
        listOf(look.dark, !look.dark).flatMap { Looks.of(it) }.forEachIndexed { i, style ->
            val colors = Looks.palette(context, style)
            val chosen = style.dark == look.dark && style.id == Looks.chosen(context, style.dark).id
            if (chosen) at = i
            val name = context.getString(style.name)
            row.addView(LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                isFocusable = true
                isSelected = chosen
                tag = style.id
                contentDescription = if (chosen) context.getString(R.string.style_chosen, name) else name
                Motion.touch(this, look, 14f)
                addView(View(context).apply {
                    val ring = GradientDrawable().apply {
                        shape = GradientDrawable.OVAL
                        setColor(colors.page)
                        setStroke(px(if (chosen) 3 else 1), if (chosen) look.accent else Tones.mix(look.line, look.soft, 0.6))
                    }
                    val dot = GradientDrawable().apply {
                        shape = GradientDrawable.OVAL
                        setColor(colors.accent)
                    }
                    background = LayerDrawable(arrayOf(ring, dot)).apply { setLayerInset(1, px(15), px(15), px(15), px(15)) }
                }, LinearLayout.LayoutParams(px(46), px(46)))
                addView(TextView(context).apply {
                    text = name
                    textSize = 11f
                    gravity = Gravity.CENTER_HORIZONTAL
                    minLines = 2
                    maxLines = 2
                    setTextColor(if (chosen) look.accent else look.ink)
                    setPadding(0, px(4), 0, 0)
                }, LinearLayout.LayoutParams(full, wrap))
                setOnClickListener {
                    // Following the phone's own dark and light only stays while the style belongs to what it shows now
                    if (!Looks.pick(context, style) && (style.dark != look.dark || ThemePreferences.getThemeMode(context) != ThemeMode.SYSTEM)) {
                        ThemePreferences.setThemeMode(context, if (style.dark) ThemeMode.DARK else ThemeMode.LIGHT)
                    }
                    change(What.LOOK)
                }
            }, LinearLayout.LayoutParams(px(STYLE_DP), wrap))
        }
        styles = HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            addView(row)
            val to = place ?: (at * px(STYLE_DP) - px(STYLE_DP)).coerceAtLeast(0)
            post { scrollTo(to, 0) }
        }
        sheet.addView(styles)
    }

    private val sliders = HashMap<Int, HorizontalScrollView>()

    private fun shapeRow(look: Palette) = slider(R.id.shapes, FeedOptions.SHAPE, look)
    private fun cornerRow(look: Palette) = slider(R.id.corners, FeedOptions.CORNERS, look)
    private fun barRow(look: Palette) = slider(R.id.bars, FeedOptions.BAR, look)

    /** A row of buttons that slides, for an option of the look with more of them than fit side by side. */
    private fun slider(viewId: Int, option: FeedOptions.Option, look: Palette) {
        val row = LinearLayout(context)
        val before = sliders[viewId]?.scrollX
        val now = FeedOptions.get(context, option)
        option.labels.forEachIndexed { value, name ->
            row.addView(pill(context.getString(name), value == now, look) {
                FeedOptions.set(context, option, value)
                change(What.LOOK)
            }.apply { setPadding(px(16), 0, px(16), 0) }, LinearLayout.LayoutParams(wrap, px(44)).apply { marginEnd = px(8) })
        }
        val view = HorizontalScrollView(context).apply {
            id = viewId
            isHorizontalScrollBarEnabled = false
            addView(row)
            post { scrollTo(before ?: (row.getChildAt(now).left - px(60)).coerceAtLeast(0), 0) }
        }
        sliders[viewId] = view
        sheet.addView(view)
    }

    private fun videoRow(look: Palette) {
        val now = if (!FeedOptions.playsHere(context)) 3 else FeedOptions.get(context, FeedOptions.AUTOPLAY)
        pills(intArrayOf(R.string.quick_wifi, R.string.quick_always, R.string.quick_tap, R.string.quick_youtube), now, look) { value ->
            FeedOptions.set(context, FeedOptions.VIDEOS, if (value == 3) 1 else 0)
            if (value < 3) FeedOptions.set(context, FeedOptions.AUTOPLAY, value)
            change(What.VIDEOS)
        }
    }

    /** Two on a line. */
    private fun pills(words: IntArray, now: Int, look: Palette, choose: (Int) -> Unit) {
        words.toList().chunked(2).forEachIndexed { line, two ->
            val row = LinearLayout(context)
            two.forEachIndexed { i, name ->
                val value = line * 2 + i
                row.addView(pill(context.getString(name), value == now, look) { choose(value) }, LinearLayout.LayoutParams(0, px(44), 1f).apply { if (i == 1) marginStart = px(8) })
            }
            sheet.addView(row, LinearLayout.LayoutParams(full, wrap).apply { if (line == 1) topMargin = px(8) })
        }
    }

    private companion object {
        const val STYLE_DP = 72
    }
}
