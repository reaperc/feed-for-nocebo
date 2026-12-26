package com.custom.glassdiscover.overlay

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.BlendMode
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.os.PowerManager
import android.view.View
import com.custom.glassdiscover.theme.Palette
import com.custom.glassdiscover.theme.Tones
import java.util.Random
import kotlin.math.sin

/**
 * Snow or rain over the feed. It is mixed with what lies under it so that it shows on the background and all but
 * vanishes on letters: on a dark page it only adds light, and on a light page it only takes some away. So it looks as
 * if it falls behind the text. It moves only while the feed is on the screen.
 */
@SuppressLint("ViewConstructor")
class FallView(context: Context, private val covered: () -> Boolean) : View(context) {
    enum class Kind { SNOW, RAIN }

    private val density = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }
    private var kind: Kind? = null
    private var many = 0
    private var last = 0L
    private var clock = 0f

    /** For each piece: place across and down as shares of the view, its size class, and where it is in its sway. */
    private var across = FloatArray(0)
    private var down = FloatArray(0)
    private var phase = FloatArray(0)
    private val dots = Array(CLASSES) { FloatArray(0) }

    /** Whether the feed is on the screen. */
    var awake = false
        set(value) {
            field = value
            last = 0L
            if (value) wake()
        }

    val falls: Kind? get() = kind

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        visibility = GONE
    }

    /** [strength]: 0 is light, 1 is usual, and 2 is heavy. */
    fun show(what: Kind?, strength: Int, look: Palette) {
        visibility = if (what == null) GONE else VISIBLE
        if (what == null) { kind = null; return }
        val count = (if (what == Kind.SNOW) SNOW else RAIN)[strength.coerceIn(0, 2)]
        if (what != kind || count != many) {
            kind = what
            many = count
            val random = Random(7)
            across = FloatArray(count) { random.nextFloat() }
            down = FloatArray(count) { random.nextFloat() }
            phase = FloatArray(count) { random.nextFloat() * 6.28f }
            for (c in 0 until CLASSES) dots[c] = FloatArray((count + CLASSES - 1 - c) / CLASSES * if (what == Kind.SNOW) 2 else 4)
        }
        paint.color = tint(look)
        paint.blendMode = if (look.dark) BlendMode.SCREEN else BlendMode.MODULATE
        wake()
    }

    /** The page moved, and what is further away moves less. */
    fun scrolled(by: Int) {
        if (kind == null || height == 0) return
        for (i in down.indices) down[i] = wrap(down[i] - by * (0.12f + 0.06f * (i % CLASSES)) / height)
    }

    private val again = Runnable { wake() }

    private fun wake() {
        removeCallbacks(again)
        if (!awake || kind == null || !isAttachedToWindow) return
        // Under an article, or while the phone saves its battery, it rests
        if (covered() || context.getSystemService(PowerManager::class.java)?.isPowerSaveMode == true) {
            last = 0L
            postDelayed(again, 1_000L)
        } else invalidate()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        wake()
    }

    override fun onDraw(canvas: Canvas) {
        val what = kind ?: return
        val now = System.nanoTime() / 1_000_000
        val passed = if (last == 0L) 0L else now - last
        last = now
        move(what, minOf(passed, 60L) / 1000f)
        for (c in 0 until CLASSES) {
            if (what == Kind.SNOW) {
                paint.strokeWidth = FLAKE_DP[c] * density
                canvas.drawPoints(dots[c], paint)
            } else {
                paint.strokeWidth = (0.9f + 0.35f * c) * density
                canvas.drawLines(dots[c], paint)
            }
        }
        // Whatever the screen can do, this many pictures in a second are enough: about 40 for snow and 60 for rain
        removeCallbacks(again)
        postDelayed(again, if (what == Kind.SNOW) 20L else 11L)
    }

    private fun move(what: Kind, seconds: Float) {
        if (width == 0 || height == 0) return
        clock += seconds
        val at = IntArray(CLASSES)
        for (i in across.indices) {
            val c = i % CLASSES
            val speed = (if (what == Kind.SNOW) SNOW_DP else RAIN_DP)[c] * density
            down[i] = wrap(down[i] + speed * (0.85f + 0.3f * (phase[i] / 6.28f)) * seconds / height)
            // A little beyond both edges, so nothing appears or ends in view
            val y = down[i] * (height + 60 * density) - 30 * density
            val out = dots[c]
            if (what == Kind.SNOW) {
                val x = across[i] * width + sin(clock * (0.5f + 0.15f * c) + phase[i]) * (10 + 6 * c) * density
                out[at[c]++] = x
                out[at[c]++] = y
            } else {
                val long = (12 + 5 * c) * density
                val x = across[i] * (width + 40 * density) - y * 0.08f
                out[at[c]++] = x
                out[at[c]++] = y
                out[at[c]++] = x - long * 0.08f
                out[at[c]++] = y + long
            }
        }
    }

    private fun wrap(place: Float) = place - kotlin.math.floor(place)

    companion object {
        private const val CLASSES = 3
        private val SNOW = intArrayOf(30, 54, 90)
        private val RAIN = intArrayOf(36, 66, 108)
        private val FLAKE_DP = floatArrayOf(2.2f, 3.4f, 4.8f)
        private val SNOW_DP = floatArrayOf(26f, 38f, 54f)
        private val RAIN_DP = floatArrayOf(420f, 520f, 640f)

        /** How one color of the page looks where a piece lies over it. */
        fun under(color: Int, tint: Int, dark: Boolean): Int {
            fun one(shift: Int): Int {
                val a = color shr shift and 255
                val b = tint shr shift and 255
                return if (dark) a + b - a * b / 255 else a * b / 255
            }
            return Color.rgb(one(16), one(8), one(0))
        }

        /** As clear as can be while the softest text still reads well right on top of a piece. */
        fun tint(look: Palette): Int {
            for (level in (if (look.dark) 110 else 78) downTo 22 step 4) {
                val grey = if (look.dark) level else 255 - level
                // A touch of the look's own accent
                val color = Tones.mix(Color.rgb(grey, grey, grey), look.accent, 0.12)
                val fine = listOf(look.page, look.card).all { back ->
                    val spot = under(back, color, look.dark)
                    Tones.contrast(under(look.soft, color, look.dark), spot) >= 3.6 && Tones.contrast(under(look.ink, color, look.dark), spot) >= 5.0
                }
                if (fine) return color
            }
            return if (look.dark) Color.rgb(24, 24, 24) else Color.rgb(231, 231, 231)
        }
    }
}
