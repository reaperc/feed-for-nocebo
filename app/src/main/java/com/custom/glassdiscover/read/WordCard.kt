package com.custom.glassdiscover.read

import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.TextUtils
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import android.view.Gravity
import android.view.View
import android.view.View.MeasureSpec
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.custom.glassdiscover.R
import com.custom.glassdiscover.theme.Looks
import com.custom.glassdiscover.theme.Motion

/** The card at the bottom of an article: what a word means, or what can be done with the lines that were picked. */
class WordCard(private val context: Context, private val host: FrameLayout, private val insets: IntArray) {
    class Button(val id: Int, val text: Int, val press: () -> Unit)

    private val look = Looks.current(context)
    private val density = context.resources.displayMetrics.density
    private fun px(dp: Int) = (dp * density).toInt()

    private val title = TextView(context).apply {
        id = R.id.word_title
        setTextColor(look.ink)
        maxLines = 3
        ellipsize = TextUtils.TruncateAt.END
        isAccessibilityHeading = true
    }
    private val body = TextView(context).apply {
        id = R.id.word_body
        textSize = 15f
        setTextColor(look.ink)
        setLineSpacing(0f, 1.18f)
    }
    private val source = TextView(context).apply {
        id = R.id.word_source
        textSize = 13f
        setTextColor(look.accent)
        gravity = Gravity.CENTER_VERTICAL
        minHeight = px(44)
        Motion.touch(this, look, 8f)
    }
    private val row = Flow(context)
    /** As high as its text, up to a part of the screen. */
    private val scroll = object : ScrollView(context) {
        override fun onMeasure(w: Int, h: Int) = super.onMeasure(w, MeasureSpec.makeMeasureSpec((host.height * 0.34f).toInt().coerceAtLeast(px(120)), MeasureSpec.AT_MOST))
    }.apply { addView(body); isVerticalFadingEdgeEnabled = true; setFadingEdgeLength(px(14)) }

    private val view = LinearLayout(context).apply {
        id = R.id.word_card
        orientation = LinearLayout.VERTICAL
        isClickable = true
        elevation = 10 * density
        val round = Looks.corners(context).let { if (it < 0) 20 else it.coerceAtMost(28) } * density
        background = GradientDrawable().apply {
            cornerRadii = floatArrayOf(round, round, round, round, 0f, 0f, 0f, 0f)
            setColor(look.card)
            setStroke(px(1).coerceAtLeast(1), if (look.dark) 0x33FFFFFF else 0x1F000000)
        }
        setPadding(px(20) + insets[0], px(16), px(20) + insets[2], px(4) + insets[3])
        addView(title)
        addView(scroll, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = px(6) })
        addView(source)
        addView(row, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = px(4); marginStart = -px(10) })
    }

    init {
        host.addView(view, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM))
        Motion.comeIn(view, 40f)
    }

    /** [isWord]: one word in large letters, rather than a line that was picked. */
    fun show(words: String, isWord: Boolean, text: CharSequence, from: Pair<CharSequence, () -> Unit>?, buttons: List<Button>) {
        title.text = words
        title.textSize = if (isWord) 21f else 16f
        title.setTypeface(null, if (isWord) Typeface.BOLD else Typeface.ITALIC)
        body.text = text
        scroll.scrollTo(0, 0)
        scroll.visibility = if (text.isEmpty()) View.GONE else View.VISIBLE
        source.visibility = if (from == null) View.GONE else View.VISIBLE
        source.text = from?.first
        source.setOnClickListener { from?.second?.invoke() }
        row.removeAllViews()
        buttons.forEach { b ->
            row.addView(TextView(context).apply {
                id = b.id
                setText(b.text)
                textSize = 14f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                setTextColor(look.accent)
                setPadding(px(10), 0, px(10), 0)
                isFocusable = true
                Motion.touch(this, look, 12f)
                setOnClickListener { b.press() }
            }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, px(48)))
        }
    }

    /** The meanings as a list, each heading in the soft color. */
    fun list(entry: Dictionary.Entry): CharSequence = SpannableStringBuilder().apply {
        entry.groups.forEach { g ->
            if (isNotEmpty()) append("\n")
            val from = length
            append(listOf(g.word, entry.language.takeIf { g === entry.groups[0] }.orEmpty(), g.kind).filter { it.isNotEmpty() }.joinToString(", "))
            setSpan(ForegroundColorSpan(look.soft), from, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            setSpan(StyleSpan(Typeface.ITALIC), from, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            if (g.word.isNotEmpty()) setSpan(StyleSpan(Typeface.BOLD_ITALIC), from, from + g.word.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            g.meanings.forEachIndexed { i, m -> append("\n").append(if (g.meanings.size > 1) "${i + 1}. $m" else m) }
        }
    }

    fun withHint(text: CharSequence, hint: String): CharSequence = SpannableStringBuilder(text).append("\n\n").append(hint).apply {
        setSpan(ForegroundColorSpan(look.soft), length - hint.length, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        setSpan(android.text.style.RelativeSizeSpan(0.88f), length - hint.length, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
    }

    /** How much of the page it covers, in the page's own pixels. */
    fun high(): Int {
        if (view.height == 0) view.measure(MeasureSpec.makeMeasureSpec(host.width, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(host.height, MeasureSpec.AT_MOST))
        return Math.round(maxOf(view.height, view.measuredHeight) / density)
    }

    fun leave() = Motion.leave(view, 40f) { host.removeView(view) }

    /** Buttons beside each other, and on a second line where they don't fit. */
    private class Flow(context: Context) : LinearLayout(context) {
        override fun onMeasure(w: Int, h: Int) {
            val wide = MeasureSpec.getSize(w)
            walk(wide) { v, _, _ -> v.measure(MeasureSpec.makeMeasureSpec(wide, MeasureSpec.AT_MOST), MeasureSpec.makeMeasureSpec(v.layoutParams.height, MeasureSpec.EXACTLY)) }
            setMeasuredDimension(wide, walk(wide) { _, _, _ -> })
        }

        override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
            val back = layoutDirection == View.LAYOUT_DIRECTION_RTL
            walk(r - l) { v, x, y -> (if (back) r - l - x - v.measuredWidth else x).let { v.layout(it, y, it + v.measuredWidth, y + v.measuredHeight) } }
        }

        private fun walk(wide: Int, each: (View, Int, Int) -> Unit): Int {
            var x = 0
            var y = 0
            var high = 0
            for (i in 0 until childCount) {
                val v = getChildAt(i)
                if (v.measuredWidth == 0) each(v, x, y)
                if (x > 0 && x + v.measuredWidth > wide) { x = 0; y += high; high = 0 }
                each(v, x, y)
                x += v.measuredWidth
                high = maxOf(high, v.measuredHeight)
            }
            return y + high
        }
    }
}
