package com.custom.glassdiscover.theme

import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.TextPaint
import android.text.TextUtils
import android.util.AttributeSet
import android.view.View
import com.custom.glassdiscover.R

/** A small drawing of the feed in one look: large with real words, or as a thumbnail with lines for text. */
class StylePreview @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : View(context, attrs) {
    private var look: Palette = Looks.current(context)
    private var small = false
    private var chosen = false
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val text = TextPaint(Paint.ANTI_ALIAS_FLAG)
    private val box = RectF()
    private val clip = Path()

    fun show(look: Palette, small: Boolean = false, chosen: Boolean = false) {
        this.look = look
        this.small = small
        this.chosen = chosen
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val dp = resources.displayMetrics.density
        val w = width.toFloat()
        val h = height.toFloat()
        val edge = (if (chosen) 3f else 1f) * dp
        box.set(edge / 2, edge / 2, w - edge / 2, h - edge / 2)
        val round = (if (small) 12f else 16f) * dp
        clip.reset()
        clip.addRoundRect(box, round, round, Path.Direction.CW)
        canvas.save()
        canvas.clipPath(clip)
        canvas.drawColor(look.page)
        if (small) thumbnail(canvas, w, h, dp) else feed(canvas, w, h, dp)
        canvas.restore()
        stroke.strokeWidth = edge
        stroke.color = if (chosen) look.accent else Tones.mix(look.line, look.soft, 0.5)
        canvas.drawRoundRect(box, round, round, stroke)
    }

    private fun corner(dp: Float, usual: Float): Float = Looks.corners(context).let { if (it < 0) usual else it.toFloat() } * dp * if (small) 0.4f else 1f

    /** Evening hills with a moon, in tones of the look. */
    private fun picture(canvas: Canvas, left: Float, top: Float, right: Float, bottom: Float, corner: Float) {
        val tone = FeedOptions.get(context, FeedOptions.PICTURE_TONE)
        fun toned(color: Int): Int = when (tone) {
            1 -> Tones.mix(color, 0xFF000000.toInt(), 0.25)
            2 -> (Tones.brightness(color).let { Math.pow(it, 1 / 2.2) } * 255).toInt().let { android.graphics.Color.rgb(it, it, it) }
            else -> color
        }
        val area = RectF(left, top, right, bottom)
        canvas.save()
        canvas.clipPath(Path().apply { addRoundRect(area, corner, corner, Path.Direction.CW) })
        fill.shader = LinearGradient(0f, top, 0f, bottom, toned(0xFF2B3A67.toInt()), toned(0xFFE0785A.toInt()), Shader.TileMode.CLAMP)
        canvas.drawRect(area, fill)
        fill.shader = null
        val high = bottom - top
        fill.color = toned(0xFFFFE9B8.toInt())
        canvas.drawCircle(left + (right - left) * 0.72f, top + high * 0.34f, high * 0.11f, fill)
        fill.color = toned(0xFF3E2F55.toInt())
        canvas.drawOval(left - high * 0.6f, top + high * 0.66f, left + (right - left) * 0.7f, bottom + high * 0.8f, fill)
        fill.color = toned(0xFF231C3A.toInt())
        canvas.drawOval(left + (right - left) * 0.35f, top + high * 0.76f, right + high * 0.8f, bottom + high * 0.9f, fill)
        canvas.restore()
    }

    private fun bar(canvas: Canvas, color: Int, left: Float, top: Float, right: Float, thick: Float) {
        fill.color = color
        canvas.drawRoundRect(left, top, right, top + thick, thick / 2, thick / 2, fill)
    }

    private fun thumbnail(canvas: Canvas, w: Float, h: Float, dp: Float) {
        val side = 8 * dp
        bar(canvas, look.accent, side + 2 * dp, 9 * dp, side + 20 * dp, 4 * dp)
        bar(canvas, look.soft, side + 28 * dp, 9 * dp, side + 44 * dp, 4 * dp)
        bar(canvas, look.soft, side + 52 * dp, 9 * dp, w - side, 4 * dp)
        fill.color = look.card
        canvas.drawRoundRect(side, 20 * dp, w - side, h - 30 * dp, 6 * dp, 6 * dp, fill)
        picture(canvas, side, 20 * dp, w - side, 20 * dp + (h - 50 * dp) * 0.52f, corner(dp, 12f))
        val line = 20 * dp + (h - 50 * dp) * 0.52f + 7 * dp
        bar(canvas, look.ink, side + 5 * dp, line, w - side - 8 * dp, 4 * dp)
        bar(canvas, look.ink, side + 5 * dp, line + 8 * dp, w - side - 24 * dp, 4 * dp)
        bar(canvas, look.soft, side + 5 * dp, line + 17 * dp, side + 30 * dp, 3 * dp)
        bar(canvas, look.line, side, h - 25 * dp, w - side, 1 * dp)
        bar(canvas, look.ink, side + 2 * dp, h - 18 * dp, w - side - 26 * dp, 4 * dp)
        bar(canvas, look.accent, w - side - 18 * dp, h - 19 * dp, w - side - 2 * dp, 8 * dp)
    }

    private fun words(canvas: Canvas, what: String, x: Float, y: Float, wide: Float, color: Int, size: Float, bold: Boolean) {
        text.color = color
        text.textSize = size * resources.displayMetrics.density * FeedOptions.textZoom(context).coerceAtMost(130) / 100f
        text.typeface = Typeface.create(Looks.font(context).ifEmpty { "sans-serif" }, if (bold) Typeface.BOLD else Typeface.NORMAL)
        canvas.drawText(TextUtils.ellipsize(what, text, wide, TextUtils.TruncateAt.END).toString(), x, y, text)
    }

    private fun feed(canvas: Canvas, w: Float, h: Float, dp: Float) {
        val side = 14 * dp
        // The bar with its tabs, the first one chosen
        val names = listOf(R.string.tab_discover, R.string.action_switch_to_news, R.string.tab_mine).map { context.getString(it) }
        val each = (w - 2 * side) / 3
        val mark = FeedOptions.get(context, FeedOptions.TAB_MARK)
        names.forEachIndexed { i, name ->
            text.typeface = Typeface.create(Looks.font(context).ifEmpty { "sans-serif" }, Typeface.BOLD)
            text.textSize = 12 * dp
            val middle = side + each * (i + 0.5f)
            val half = text.measureText(name) / 2
            if (i == 0 && mark == 1) bar(canvas, look.accent, middle - half - 12 * dp, 8 * dp, middle + half + 12 * dp, 24 * dp)
            if (i == 0 && mark == 0) bar(canvas, look.accent, middle - 20 * dp, 33 * dp, middle + 20 * dp, 3 * dp)
            text.color = if (i != 0) look.soft else if (mark == 1) look.onAccent else look.accent
            canvas.drawText(name, middle - half, 24 * dp, text)
        }
        val story = FeedOptions.get(context, FeedOptions.STORY_BOX)
        val top = 44 * dp
        val split = h - 58 * dp
        val pictures = FeedOptions.isOn(context, FeedOptions.PICTURES)
        val low = if (pictures) split - 58 * dp else top - 8 * dp
        if (story == 1) {
            fill.color = look.card
            val r = corner(dp, 16f)
            canvas.drawRoundRect(6 * dp, top - 4 * dp, w - 6 * dp, split - 6 * dp, r, r, fill)
            canvas.drawRoundRect(6 * dp, split, w - 6 * dp, h + r, r, r, fill)
        }
        if (pictures) picture(canvas, side, top, w - side, low, corner(dp, 12f))
        words(canvas, context.getString(R.string.preview_headline), side, low + 24 * dp, w - 2 * side, look.ink, 15f, true)
        words(canvas, context.getString(R.string.preview_source), side, low + 42 * dp, w * 0.6f, look.soft, 12f, false)
        for (i in 0..2) {
            fill.color = look.soft
            canvas.drawCircle(w - side - 3 * dp - i * 6 * dp, low + 38 * dp, 1.7f * dp, fill)
        }
        if (story != 1) bar(canvas, look.line, if (story == 2) 0f else side, split - 6 * dp, if (story == 2) w else w - side, dp)
        words(canvas, context.getString(R.string.preview_second), side, split + 24 * dp, w - 2 * side - 56 * dp, look.ink, 14f, true)
        words(canvas, context.getString(R.string.option_accent), side, split + 42 * dp, w * 0.6f, look.accent, 12f, true)
        if (pictures) picture(canvas, w - side - 44 * dp, split + 4 * dp, w - side, split + 48 * dp, corner(dp, 10f))
    }
}
