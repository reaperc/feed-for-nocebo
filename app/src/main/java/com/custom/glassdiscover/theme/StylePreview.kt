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
        if (look.shape == Shape.GLASS) lights(canvas, w, h)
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
        fill.color = WHITE // a gradient takes over how see-through the last color was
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

    /** The soft lights behind the glass, where the page has them. */
    private fun lights(canvas: Canvas, w: Float, h: Float) {
        listOf(Triple(0.12f, 0.34f, 1f), Triple(0.96f, 0.6f, 1f), Triple(0.28f, 0.96f, 0.8f)).forEachIndexed { i, (x, y, part) ->
            val color = look.extra[i] and 0xFFFFFF
            fill.color = WHITE
            fill.shader = android.graphics.RadialGradient(w * x, h * y, w * 0.78f, color or ((look.clear.glow * part * 255).toInt() shl 24), color, Shader.TileMode.CLAMP)
            canvas.drawRect(0f, 0f, w, h, fill)
            fill.shader = null
        }
    }

    /** What the [index]th story stands on. False when that is nothing at all. */
    private fun ground(canvas: Canvas, left: Float, top: Float, right: Float, bottom: Float, index: Int, dp: Float): Boolean {
        val area = RectF(left, top, right, bottom)
        val r = corner(dp, if (look.shape == Shape.BUBBLES) 28f else if (look.shape == Shape.GLASS) 22f else 16f)
        when (look.shape) {
            Shape.CARDS -> fill.color = look.card
            Shape.BUBBLES -> fill.color = look.extra[index % 3]
            Shape.GLASS -> {
                // The picture's own colors shine through the pane
                val shine = (look.clear.shine * 200).toInt() shl 24
                fill.color = WHITE
                fill.shader = LinearGradient(0f, top, 0f, bottom, 0x2B3A67 or shine, 0xE0785A or shine, Shader.TileMode.CLAMP)
                canvas.drawRoundRect(area, r, r, fill)
                fill.shader = null
                fill.color = 0xFFFFFF or ((Shape.pane(look.dark) * 255).toInt() shl 24)
            }
            Shape.OUTLINED -> Unit
            else -> return false
        }
        if (look.shape != Shape.OUTLINED) canvas.drawRoundRect(area, r, r, fill)
        if (look.shape == Shape.OUTLINED || look.shape == Shape.GLASS) {
            stroke.strokeWidth = dp
            stroke.color = if (look.shape == Shape.OUTLINED) look.line else if (look.dark) 0x33FFFFFF else 0x22000000
            canvas.drawRoundRect(area, r, r, stroke)
        }
        return true
    }

    /** A picture that fills its story, with a shade at its foot for the words. */
    private fun poster(canvas: Canvas, left: Float, top: Float, right: Float, bottom: Float, dp: Float) {
        val r = corner(dp, 20f)
        picture(canvas, left, top, right, bottom, r)
        canvas.save()
        canvas.clipPath(Path().apply { addRoundRect(RectF(left, top, right, bottom), r, r, Path.Direction.CW) })
        fill.color = WHITE
        fill.shader = LinearGradient(0f, top + (bottom - top) * 0.35f, 0f, top + (bottom - top) * 0.75f, 0, 0xB8000000.toInt(), Shader.TileMode.CLAMP)
        canvas.drawRect(left, top + (bottom - top) * 0.35f, right, bottom, fill)
        fill.shader = null
        canvas.restore()
    }

    private fun thumbnail(canvas: Canvas, w: Float, h: Float, dp: Float) {
        val side = 8 * dp
        bar(canvas, look.accent, side + 2 * dp, 9 * dp, side + 20 * dp, 4 * dp)
        bar(canvas, look.soft, side + 28 * dp, 9 * dp, side + 44 * dp, 4 * dp)
        bar(canvas, look.soft, side + 52 * dp, 9 * dp, w - side, 4 * dp)
        if (look.shape == Shape.BIG) {
            val foot = h - 16 * dp
            poster(canvas, side, 19 * dp, w - side, foot, dp)
            bar(canvas, WHITE, side + 6 * dp, foot - 27 * dp, w - side - 8 * dp, 4 * dp)
            bar(canvas, WHITE, side + 6 * dp, foot - 19 * dp, w - side - 26 * dp, 4 * dp)
            bar(canvas, 0xFFDDDDDD.toInt(), side + 6 * dp, foot - 10 * dp, side + 30 * dp, 3 * dp)
            return picture(canvas, side, foot + 4 * dp, w - side, h + 20 * dp, corner(dp, 20f))
        }
        if (look.shape == Shape.TIGHT) {
            for (i in 0..4) {
                val y = 21 * dp + i * 21 * dp
                bar(canvas, look.ink, side, y + 2 * dp, w - side - (20 + i % 2 * 8) * dp, 4 * dp)
                bar(canvas, look.soft, side, y + 10 * dp, side + 24 * dp, 3 * dp)
                picture(canvas, w - side - 15 * dp, y, w - side, y + 15 * dp, corner(dp, 8f))
                bar(canvas, look.line, side, y + 17.5f * dp, w - side, 0.8f * dp)
            }
            return
        }
        val low = h - 30 * dp
        val on = ground(canvas, side, 20 * dp, w - side, low, 0, dp)
        if (!on) {
            fill.color = look.card
            canvas.drawRoundRect(side, 20 * dp, w - side, low, 6 * dp, 6 * dp, fill)
        }
        val split = 20 * dp + (h - 50 * dp) * 0.52f
        val inset = if (look.shape == Shape.BUBBLES) 3 * dp else 0f
        if (on && inset == 0f) { // the story cuts off its picture
            canvas.save()
            val r = corner(dp, if (look.shape == Shape.GLASS) 22f else 16f)
            canvas.clipPath(Path().apply { addRoundRect(RectF(side, 20 * dp, w - side, low), r, r, Path.Direction.CW) })
            picture(canvas, side, 20 * dp, w - side, split, 0f)
            canvas.restore()
        } else picture(canvas, side + inset, 20 * dp + inset, w - side - inset, split, corner(dp, if (inset > 0f) 20f else 12f))
        val line = split + 7 * dp
        bar(canvas, look.ink, side + 5 * dp, line, w - side - 8 * dp, 4 * dp)
        bar(canvas, look.ink, side + 5 * dp, line + 8 * dp, w - side - 24 * dp, 4 * dp)
        bar(canvas, look.soft, side + 5 * dp, line + 17 * dp, side + 30 * dp, 3 * dp)
        if (on) ground(canvas, side, h - 25 * dp, w - side, h + 14 * dp, 1, dp)
        else bar(canvas, look.line, if (look.shape == Shape.LINES) 0f else side, h - 25 * dp, if (look.shape == Shape.LINES) w else w - side, if (look.shape == Shape.LINES) 1.6f * dp else dp)
        val pad = if (on) 5 * dp else 2 * dp
        bar(canvas, look.ink, side + pad, h - 18 * dp, w - side - 28 * dp, 4 * dp)
        bar(canvas, look.accent, w - side - 18 * dp - pad / 2, h - 19 * dp, w - side - pad, 8 * dp)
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
        val top = 44 * dp
        val split = h - 58 * dp
        val pictures = FeedOptions.isOn(context, FeedOptions.PICTURES)
        val low = if (pictures) split - 58 * dp else top - 8 * dp
        if (look.shape == Shape.TIGHT) return tight(canvas, w, h, dp, side, top - 4 * dp, pictures)
        if (look.shape == Shape.BIG && pictures) {
            val foot = h - 14 * dp
            poster(canvas, 6 * dp, top - 4 * dp, w - 6 * dp, foot, dp)
            words(canvas, context.getString(R.string.preview_headline), side + 4 * dp, foot - 32 * dp, w - 2 * side - 8 * dp, WHITE, 17f, true)
            words(canvas, context.getString(R.string.preview_source), side + 4 * dp, foot - 13 * dp, w * 0.6f, 0xFFDDDDDD.toInt(), 12f, false)
            return picture(canvas, 6 * dp, foot + 6 * dp, w - 6 * dp, h + 60 * dp, corner(dp, 20f))
        }
        val on = ground(canvas, 6 * dp, top - 4 * dp, w - 6 * dp, split - 6 * dp, 0, dp)
        if (on) ground(canvas, 6 * dp, split, w - 6 * dp, h + 40 * dp, 1, dp)
        if (pictures) picture(canvas, side, top + (if (on) 4 * dp else 0f), w - side, low, corner(dp, if (look.shape == Shape.BUBBLES) 20f else 12f))
        words(canvas, context.getString(R.string.preview_headline), side, low + 24 * dp, w - 2 * side, look.ink, 15f, true)
        words(canvas, context.getString(R.string.preview_source), side, low + 42 * dp, w * 0.6f, look.soft, 12f, false)
        for (i in 0..2) {
            fill.color = look.soft
            canvas.drawCircle(w - side - 3 * dp - i * 6 * dp, low + 38 * dp, 1.7f * dp, fill)
        }
        val lines = look.shape == Shape.LINES
        if (!on) bar(canvas, look.line, if (lines) 0f else side, split - 6 * dp, if (lines) w else w - side, dp)
        words(canvas, context.getString(R.string.preview_second), side, split + 24 * dp, w - 2 * side - 56 * dp, look.ink, 14f, true)
        words(canvas, context.getString(R.string.option_accent), side, split + 42 * dp, w * 0.6f, look.accent, 12f, true)
        if (pictures) picture(canvas, w - side - 44 * dp, split + 4 * dp, w - side, split + 48 * dp, corner(dp, 10f))
    }

    private fun tight(canvas: Canvas, w: Float, h: Float, dp: Float, side: Float, top: Float, pictures: Boolean) {
        val each = 62 * dp
        listOf(R.string.preview_headline to look.soft, R.string.preview_second to look.accent, R.string.preview_headline to look.soft, R.string.preview_second to look.soft).forEachIndexed { i, (name, under) ->
            val y = top + i * each
            if (y > h) return
            words(canvas, context.getString(name), side, y + 24 * dp, w - 2 * side - 60 * dp, look.ink, 15f, true)
            words(canvas, context.getString(if (under == look.accent) R.string.option_accent else R.string.preview_source), side, y + 43 * dp, w * 0.6f, under, 12f, under == look.accent)
            if (pictures) picture(canvas, w - side - 46 * dp, y + 7 * dp, w - side, y + 53 * dp, corner(dp, 10f))
            bar(canvas, look.line, side, y + 60 * dp, w - side, dp)
        }
    }

    private companion object {
        const val WHITE = -1
    }
}
