package com.custom.glassdiscover.play

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import com.custom.glassdiscover.R
import com.custom.glassdiscover.theme.FeedOptions
import com.custom.glassdiscover.theme.Looks
import com.custom.glassdiscover.theme.ThemePreferences
import com.custom.glassdiscover.theme.Tones

/**
 * A small secret: stories come down the screen and break into pieces. It draws copies over the feed and takes every
 * touch, so nothing under it is opened, hidden or marked. Nothing about it leaves the phone; only the best score is kept.
 */
@SuppressLint("ViewConstructor")
class PlayView(
    context: Context,
    private val insets: IntArray,
    private val stories: List<Story>,
    /** A picture of the page as it is now, and how much smaller it is. Null when there is none. */
    private val page: Bitmap?,
    private val pageScale: Float,
    private val onSound: () -> Unit,
    private val onClosed: () -> Unit
) : View(context) {
    /** [place] is where it is on the page: x, y, width and height in this view's pixels. Null when it isn't in view. */
    class Story(val title: String, val source: String, val place: FloatArray?)

    private val dp = resources.displayMetrics.density
    private val look = Looks.current(context)
    private val calm = !FeedOptions.animate(context)
    private val arts = HashMap<String, Bitmap>()
    private val inView = stories.filter { it.place != null }.take(5)
    private val order = inView + (stories - inView.toSet())
    private var rules: Rules? = null
    private var last = 0L
    private var paused = false
    private var ended = 0f
    private var record = ThemePreferences.prefs(context).getInt(BEST, 0)
    private var newRecord = false
    private var played = 0f
    private var buzzed = 0L
    private var noise: Noise? = null
    private var finger = 0f

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    /** Without soft edges, or thin lines would show between the pieces. */
    private val ink = Paint(Paint.FILTER_BITMAP_FLAG)
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    private val text = TextPaint(Paint.ANTI_ALIAS_FLAG)
    private val from = Rect()
    private val to = RectF()
    private val path = Path()
    private val closeAt = RectF()
    private val soundAt = RectF()
    private val againAt = RectF()
    private val doneAt = RectF()
    private var pressed: RectF? = null
    private val dust = java.util.Random(5).let { random -> FloatArray(56) { random.nextFloat() } }

    val game get() = rules

    init {
        id = R.id.hidden_game
        isClickable = true
        isFocusable = true
        contentDescription = context.getString(R.string.game_name)
    }

    /** Whether a sideways finger that began here steers, and so must not close the feed. */
    fun steers(y: Float): Boolean = !paused && rules?.over == false && y > height * STEER_FROM

    fun pause() {
        if (rules?.over == false) paused = true
        last = 0L
        invalidate()
    }

    fun end() {
        noise?.close()
        noise = null
        arts.values.forEach { it.recycle() }
        arts.clear()
        rules = null
    }

    private fun begin() {
        val top = insets[1].toFloat()
        ended = 0f; newRecord = false; paused = false; last = 0L; played = 0f
        rules = Rules(width.toFloat(), height.toFloat() - insets[3], top, dp, calm, System.nanoTime()).apply {
            heard = ::hear
            start(inView.map { it.place!! }, order.size)
        }
        invalidate()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w <= 0 || h <= 0) return
        val again = rules != null
        begin()
        // The phone was turned, or the feed was closed meanwhile: a new start, once the person is ready
        paused = again
    }

    private fun hear(what: Rules.Sound) {
        noise?.play(what)
        val now = System.nanoTime() / 1_000_000
        if ((what == Rules.Sound.BURST || what == Rules.Sound.HURT) && now - buzzed > 90) {
            buzzed = now
            performHapticFeedback(if (what == Rules.Sound.HURT) HapticFeedbackConstants.REJECT else HapticFeedbackConstants.CLOCK_TICK)
        }
        if (what == Rules.Sound.OVER) {
            val score = rules?.score ?: 0
            if (score > record) {
                record = score
                newRecord = true
                ThemePreferences.prefs(context).edit().putInt(BEST, score).apply()
            }
        }
    }

    // ---- touch ---------------------------------------------------------------------------------

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        val r = rules ?: return true
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                finger = event.x
                pressed = buttons().firstOrNull { it.contains(event.x, event.y) }
            }
            MotionEvent.ACTION_MOVE -> if (pressed == null && !paused && !r.over) {
                r.aim = (r.aim + (event.x - finger) * 1.3f).coerceIn(0f, width.toFloat())
                finger = event.x
            }
            MotionEvent.ACTION_UP -> {
                val at = pressed
                pressed = null
                when {
                    at != null && !at.contains(event.x, event.y) -> Unit
                    at === closeAt || at === doneAt -> onClosed()
                    at === soundAt -> if (noise == null) { noise = Noise(); onSound() } else { noise?.close(); noise = null }
                    at === againAt -> begin()
                    paused -> { paused = false; last = 0L }
                }
                invalidate()
            }
            MotionEvent.ACTION_CANCEL -> pressed = null
        }
        return true
    }

    private fun buttons() = if (rules?.over == true && ended > 0.6f) listOf(closeAt, soundAt, againAt, doneAt) else listOf(closeAt, soundAt)

    // ---- drawing -------------------------------------------------------------------------------

    override fun onDraw(canvas: Canvas) {
        val r = rules ?: return
        val now = System.nanoTime()
        val dt = if (last == 0L) 0f else (now - last) / 1e9f
        last = now
        if (!paused) {
            r.step(dt)
            played += dt
            if (r.over) ended += dt
        }
        canvas.drawColor(look.page)
        if (!calm) specks(canvas)
        canvas.save()
        if (r.shake > 0) canvas.translate(kotlin.math.sin(played * 91) * 5 * dp * r.shake, kotlin.math.cos(played * 77) * 4 * dp * r.shake)
        r.cards.forEach { card(canvas, r, it) }
        r.bits.forEach { bit(canvas, it) }
        line.color = look.accent
        line.strokeWidth = 3 * dp
        r.shots.forEach { canvas.drawLine(it.x, it.y, it.x - it.vx * 0.012f, it.y + 11 * dp, line) }
        r.gifts.forEach { gift(canvas, it) }
        fill.color = Tones.mix(look.accent, Color.RED, 0.6)
        r.blobs.forEach { canvas.drawCircle(it.x, it.y, 6 * dp, fill) }
        if (r.shred > 0) shredder(canvas, r)
        if (!r.over && !(r.safe > 0 && (played * 8).toInt() % 2 == 0 && !calm)) plane(canvas, r.plane, r.planeY, 1f, r.lean)
        text.textAlign = Paint.Align.CENTER
        text.typeface = Typeface.DEFAULT_BOLD
        r.words.forEach {
            text.color = Color.argb((255 * it.life.coerceIn(0f, 1f)).toInt(), Color.red(look.accent), Color.green(look.accent), Color.blue(look.accent))
            text.textSize = 18 * dp
            canvas.drawText(it.text, it.x.coerceIn(60 * dp, width - 60 * dp), it.y, text)
        }
        canvas.restore()
        top(canvas, r)
        if (paused) note(canvas, context.getString(R.string.game_paused), context.getString(R.string.game_go_on))
        else if (r.intro == 0f && played < 6f && r.wave == 1 && !r.over) note(canvas, context.getString(R.string.game_name), context.getString(R.string.game_how))
        if (r.over && ended > 0.6f) finish(canvas, r)
        if (!paused && (!r.over || ended < 2.5f)) postInvalidateOnAnimation()
    }

    private fun specks(canvas: Canvas) {
        fill.color = Tones.mix(look.page, look.soft, 0.35)
        for (i in 0 until dust.size / 2) {
            val y = (dust[i * 2 + 1] + played * (0.01f + 0.012f * (i % 3))) % 1f
            canvas.drawCircle(dust[i * 2] * width, y * height, (0.8f + i % 3 * 0.5f) * dp, fill)
        }
    }

    private fun card(canvas: Canvas, r: Rules, c: Rules.Card) {
        var x = c.x; var y = c.y; var w = c.w; var h = c.h
        if (r.intro > 0 && c.fromW > 0) {
            val t = r.intro * r.intro * (3 - 2 * r.intro)
            x += (c.fromX - x) * t; y += (c.fromY - y) * t; w += (c.fromW - w) * t; h += (c.fromH - h) * t
        }
        if (y > height || y + h < 0) return
        val art = art(c.art, c.boss, c.w, c.h)
        if (c.left == c.cells.size) {
            from.set(0, 0, art.width, art.height)
            to.set(x, y, x + w, y + h)
            canvas.drawBitmap(art, from, to, ink.apply { alpha = 255 })
            return
        }
        for (i in c.cells.indices) if (c.cells[i]) {
            val col = i % c.cols; val row = i / c.cols
            cell(art, col, row, c.cols, c.rows)
            to.set(x + w * col / c.cols, y + h * row / c.rows, x + w * (col + 1) / c.cols, y + h * (row + 1) / c.rows)
            ink.alpha = if (c.boss && c.worn[i] > 0) 150 else 255
            canvas.drawBitmap(art, from, to, ink)
        }
        ink.alpha = 255
    }

    private fun cell(art: Bitmap, col: Int, row: Int, cols: Int, rows: Int) =
        from.set(art.width * col / cols, art.height * row / rows, art.width * (col + 1) / cols, art.height * (row + 1) / rows)

    private fun bit(canvas: Canvas, b: Rules.Bit) {
        val art = arts["${b.art}"] ?: arts["${b.art}!"] ?: return
        cell(art, b.col, b.row, b.cols, b.rows)
        canvas.save()
        canvas.translate(b.x, b.y)
        canvas.rotate(b.turn)
        to.set(-b.w / 2, -b.h / 2, b.w / 2, b.h / 2)
        fill.alpha = (255 * (b.life * 2).coerceIn(0f, 1f)).toInt()
        canvas.drawBitmap(art, from, to, fill)
        fill.alpha = 255
        canvas.restore()
    }

    /** The picture of a story: cut from the page when it was in view, or else its headline on a card of our own. */
    private fun art(index: Int, boss: Boolean, w: Float, h: Float): Bitmap = arts.getOrPut(if (boss) "$index!" else "$index") {
        val story = order.getOrNull(index) ?: Story(context.getString(R.string.game_name), "", null)
        (if (boss) null else cut(story)) ?: written(story, boss, w.toInt().coerceAtLeast(8), h.toInt().coerceAtLeast(8))
    }

    private fun cut(story: Story): Bitmap? {
        val p = story.place ?: return null
        val all = page ?: return null
        val x = (p[0] * pageScale).toInt().coerceIn(0, all.width - 1)
        val y = (p[1] * pageScale).toInt().coerceIn(0, all.height - 1)
        val w = (p[2] * pageScale).toInt().coerceAtMost(all.width - x)
        val h = (p[3] * pageScale).toInt().coerceAtMost(all.height - y)
        if (w < 16 || h < 16) return null
        // A page that can't be drawn this way comes out in one color
        val first = all.getPixel(x + w / 2, y + h / 2)
        if ((0 until 400).all { all.getPixel(x + (it * 37) % w, y + (it * 53) % h) == first }) return null
        return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { out ->
            Canvas(out).apply {
                drawColor(look.card)
                drawBitmap(all, Rect(x, y, x + w, y + h), Rect(0, 0, w, h), null)
                line.color = Tones.mix(look.line, look.soft, 0.5)
                line.strokeWidth = 2 * dp
                drawRect(0f, 0f, w.toFloat(), h.toFloat(), line)
            }
        }
    }

    private fun written(story: Story, boss: Boolean, w: Int, h: Int): Bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { out ->
        val c = Canvas(out)
        val back = if (boss) Tones.mix(look.card, Color.RED, 0.45) else look.card
        c.drawColor(back)
        fill.color = if (boss) Color.RED else Tones.mix(look.card, look.accent, 0.55)
        c.drawRect(0f, 0f, w.toFloat(), (if (boss) 26 else 5) * dp, fill)
        val pad = 9 * dp
        text.textAlign = Paint.Align.LEFT
        text.typeface = Typeface.DEFAULT_BOLD
        if (boss) {
            text.color = Color.WHITE
            text.textSize = 15 * dp
            c.drawText(context.getString(R.string.game_boss), pad, 18.5f * dp, text)
        }
        text.color = Tones.readable(look.ink, listOf(back), 4.5, look.dark)
        text.textSize = (if (boss) 18 else 13) * dp
        val room = (w - pad * 2).toInt().coerceAtLeast(1)
        val lines = ((h - (if (boss) 40 else 30) * dp) / (text.textSize * 1.2f)).toInt().coerceIn(1, 4)
        c.save()
        c.translate(pad, (if (boss) 34 else 11) * dp)
        StaticLayout.Builder.obtain(story.title, 0, story.title.length, text, room).setMaxLines(lines).setEllipsize(TextUtils.TruncateAt.END).setAlignment(Layout.Alignment.ALIGN_NORMAL).build().draw(c)
        c.restore()
        if (!boss && story.source.isNotEmpty()) {
            text.typeface = Typeface.DEFAULT
            text.textSize = 10 * dp
            text.color = look.soft
            c.drawText(TextUtils.ellipsize(story.source, text, room.toFloat(), TextUtils.TruncateAt.END).toString(), pad, h - 7 * dp, text)
        }
        line.color = Tones.mix(look.line, look.soft, 0.5)
        line.strokeWidth = 2 * dp
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), line)
    }

    /** A folded paper plane, seen from above, that leans into a turn. */
    private fun plane(canvas: Canvas, x: Float, y: Float, size: Float, lean: Float) {
        val u = dp * size
        canvas.save()
        canvas.translate(x, y)
        canvas.rotate(lean * 16)
        val narrow = 1 - 0.28f * kotlin.math.abs(lean)
        fun wing(side: Float, color: Int) {
            path.reset()
            path.moveTo(0f, -26 * u)
            path.lineTo(side * 23 * u * narrow, 16 * u)
            path.lineTo(side * 5 * u, 10 * u)
            path.close()
            fill.color = color
            canvas.drawPath(path, fill)
        }
        wing(-1f, Tones.mix(look.ink, look.page, if (lean < 0) 0.12 else 0.28))
        wing(1f, Tones.mix(look.ink, look.page, if (lean > 0) 0.12 else 0.4))
        path.reset()
        path.moveTo(0f, -26 * u); path.lineTo(-5 * u, 10 * u); path.lineTo(0f, 19 * u); path.lineTo(5 * u, 10 * u); path.close()
        fill.color = look.accent
        canvas.drawPath(path, fill)
        canvas.restore()
    }

    private fun gift(canvas: Canvas, g: Rules.Fall) {
        fill.color = look.accent
        canvas.drawCircle(g.x, g.y, 17 * dp, fill)
        line.color = look.onAccent
        line.strokeWidth = 2.4f * dp
        val u = dp
        when (g.gift) {
            // Three drops of ink
            Rules.Gift.TRIPLE -> for (i in -1..1) canvas.drawLine(g.x + i * 6 * u, g.y - 6 * u + kotlin.math.abs(i) * 3 * u, g.x + i * 6 * u, g.y + 5 * u, line)
            // A cup
            Rules.Gift.HEART -> {
                path.reset()
                path.moveTo(g.x - 7 * u, g.y - 5 * u); path.lineTo(g.x - 5 * u, g.y + 7 * u); path.lineTo(g.x + 3 * u, g.y + 7 * u); path.lineTo(g.x + 5 * u, g.y - 5 * u); path.close()
                canvas.drawPath(path, line)
                to.set(g.x + 3 * u, g.y - 3 * u, g.x + 10 * u, g.y + 4 * u)
                canvas.drawArc(to, -80f, 170f, false, line)
            }
            // Strips
            Rules.Gift.SHRED -> {
                canvas.drawLine(g.x - 8 * u, g.y - 5 * u, g.x + 8 * u, g.y - 5 * u, line)
                for (i in -1..1) canvas.drawLine(g.x + i * 5 * u, g.y - 1 * u, g.x + i * 5 * u, g.y + 8 * u, line)
            }
        }
    }

    /** A line that sweeps up. Never a flash of the whole screen. */
    private fun shredder(canvas: Canvas, r: Rules) {
        val y = r.top + (r.planeY - r.top) * (r.shred / 0.5f)
        line.color = look.accent
        line.strokeWidth = 4 * dp
        canvas.drawLine(0f, y, width.toFloat(), y, line)
    }

    private fun top(canvas: Canvas, r: Rules) {
        val y = insets[1] + 8 * dp
        fill.color = Color.argb(215, Color.red(look.page), Color.green(look.page), Color.blue(look.page))
        canvas.drawRect(0f, 0f, width.toFloat(), y + 44 * dp, fill)
        text.textAlign = Paint.Align.LEFT
        text.typeface = Typeface.DEFAULT_BOLD
        text.color = look.ink
        text.textSize = 22 * dp
        canvas.drawText("%,d".format(r.score), 16 * dp + insets[0], y + 24 * dp, text)
        text.typeface = Typeface.DEFAULT
        text.textSize = 12 * dp
        text.color = look.soft
        canvas.drawText(if (r.times() > 1) context.getString(R.string.game_times, r.times(), r.combo) else context.getString(R.string.game_best, "%,d".format(maxOf(record, r.score))), 16 * dp + insets[0], y + 40 * dp, text)
        for (i in 0 until r.hearts.coerceAtLeast(0)) plane(canvas, width / 2f + (i - (r.hearts - 1) / 2f) * 24 * dp, y + 20 * dp, 0.36f, 0f)
        closeAt.set(width - insets[2] - 52 * dp, y - 4 * dp, width - insets[2] - 4 * dp, y + 44 * dp)
        soundAt.set(closeAt.left - 48 * dp, closeAt.top, closeAt.left, closeAt.bottom)
        line.color = look.soft
        line.strokeWidth = 2.2f * dp
        val x = closeAt.centerX(); val m = closeAt.centerY(); val s = 7 * dp
        canvas.drawLine(x - s, m - s, x + s, m + s, line)
        canvas.drawLine(x - s, m + s, x + s, m - s, line)
        val a = soundAt.centerX() - 4 * dp
        path.reset()
        path.moveTo(a - 6 * dp, m - 3 * dp); path.lineTo(a - 2 * dp, m - 3 * dp); path.lineTo(a + 3 * dp, m - 8 * dp); path.lineTo(a + 3 * dp, m + 8 * dp); path.lineTo(a - 2 * dp, m + 3 * dp); path.lineTo(a - 6 * dp, m + 3 * dp); path.close()
        canvas.drawPath(path, line)
        if (noise == null) canvas.drawLine(a + 7 * dp, m - 4 * dp, a + 14 * dp, m + 4 * dp, line).also { canvas.drawLine(a + 7 * dp, m + 4 * dp, a + 14 * dp, m - 4 * dp, line) }
        else { to.set(a, m - 7 * dp, a + 13 * dp, m + 7 * dp); canvas.drawArc(to, -45f, 90f, false, line) }
    }

    private fun note(canvas: Canvas, title: String, words: String) {
        val y = height * 0.66f
        text.textAlign = Paint.Align.CENTER
        text.typeface = Typeface.DEFAULT_BOLD
        text.color = look.accent
        text.textSize = 28 * dp
        canvas.drawText(title, width / 2f, y, text)
        text.typeface = Typeface.DEFAULT
        text.color = look.ink
        text.textSize = 14 * dp
        text.textAlign = Paint.Align.LEFT
        val room = (width - 64 * dp).toInt().coerceAtLeast(1)
        canvas.save()
        canvas.translate(32 * dp, y + 12 * dp)
        StaticLayout.Builder.obtain(words, 0, words.length, text, room).setAlignment(Layout.Alignment.ALIGN_CENTER).build().draw(canvas)
        canvas.restore()
    }

    private fun finish(canvas: Canvas, r: Rules) {
        val w = minOf(width - 48 * dp, 340 * dp)
        val x = (width - w) / 2
        val y = height * 0.3f
        to.set(x, y, x + w, y + 236 * dp)
        fill.color = look.card
        canvas.drawRoundRect(to, 20 * dp, 20 * dp, fill)
        line.color = Tones.mix(look.line, look.soft, 0.5)
        line.strokeWidth = 1.5f * dp
        canvas.drawRoundRect(to, 20 * dp, 20 * dp, line)
        val m = width / 2f
        text.textAlign = Paint.Align.CENTER
        text.typeface = Typeface.DEFAULT
        text.textSize = 14 * dp
        text.color = look.soft
        canvas.drawText(context.getString(if (newRecord) R.string.game_record else R.string.game_over), m, y + 34 * dp, text)
        text.typeface = Typeface.DEFAULT_BOLD
        text.textSize = 42 * dp
        text.color = if (newRecord) look.accent else look.ink
        canvas.drawText("%,d".format(r.score), m, y + 82 * dp, text)
        text.typeface = Typeface.DEFAULT
        text.textSize = 13 * dp
        text.color = look.soft
        canvas.drawText(context.getString(R.string.game_sum, r.broken, r.wave, r.best), m, y + 110 * dp, text)
        canvas.drawText(if (newRecord) context.getString(R.string.game_safe) else context.getString(R.string.game_best, "%,d".format(record)), m, y + 132 * dp, text)
        if (!newRecord) canvas.drawText(context.getString(R.string.game_safe), m, y + 152 * dp, text)
        val half = (w - 44 * dp) / 2
        againAt.set(x + 16 * dp, y + 170 * dp, x + 16 * dp + half, y + 218 * dp)
        doneAt.set(againAt.right + 12 * dp, againAt.top, againAt.right + 12 * dp + half, againAt.bottom)
        fill.color = look.accent
        canvas.drawRoundRect(againAt, 24 * dp, 24 * dp, fill)
        canvas.drawRoundRect(doneAt, 24 * dp, 24 * dp, line)
        text.typeface = Typeface.DEFAULT_BOLD
        text.textSize = 15 * dp
        text.color = look.onAccent
        canvas.drawText(context.getString(R.string.game_again), againAt.centerX(), againAt.centerY() + 5 * dp, text)
        text.color = look.ink
        canvas.drawText(context.getString(R.string.game_done), doneAt.centerX(), doneAt.centerY() + 5 * dp, text)
    }

    companion object {
        const val BEST = "game_best"
        private const val STEER_FROM = 0.33f
    }
}
