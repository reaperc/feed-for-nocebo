package com.custom.glassdiscover.theme

import android.graphics.Color

/** The shape of the feed: what a story stands on, and how much room its picture gets. It goes with every color style. */
object Shape {
    const val USUAL = 0
    const val CARDS = 1
    const val OUTLINED = 2
    const val BUBBLES = 3
    const val GLASS = 4
    const val BIG = 5
    const val TIGHT = 6
    const val LINES = 7

    /** For the page scripts, in the order of the numbers above. */
    val IDS = listOf("", "cards", "outlined", "bubbles", "glass", "big", "tight", "lines")

    /** How much of the light behind the glass comes through: a little, the usual, or a lot. */
    private val GLOW = doubleArrayOf(0.18, 0.30, 0.46)
    private val PICTURE = doubleArrayOf(0.16, 0.26, 0.45)

    /** What the glass of one look lets through: [glow] of the lights, and [shine] of a story's own picture. */
    class Clear(val glow: Double, val shine: Double)
    val NONE = Clear(0.0, 0.0)

    /** As much as was asked for, or less where words could no longer be read: bright lights behind a pale page. */
    fun clear(page: Int, accent: Int, dark: Boolean, glass: Int): Clear {
        val end = if (dark) Color.WHITE else Color.BLACK
        for (step in 10 downTo 1) {
            val tried = Clear(GLOW[glass] * step / 10, PICTURE[glass] * (step + 10) / 20)
            if (behindGlass(page, accent, dark, tried).all { Tones.contrast(end, it) >= 5.5 }) return tried
        }
        return Clear(0.03, 0.08)
    }

    /** The tab bar over glass lets this much of the page through. */
    const val BAR = 0.22

    /** The strip behind the clock lets more through, as long as white or black signs can be read on whatever passes there. */
    @JvmOverloads
    fun strip(page: Int, dark: Boolean, most: Int = 55, least: Double = 4.5): Double {
        val end = if (dark) Color.WHITE else Color.BLACK
        return (most downTo 22).map { it / 100.0 }.firstOrNull { Tones.contrast(end, Tones.mix(page, end, it)) >= least } ?: BAR
    }

    /** [color] with its hue turned by [by] degrees. A grey one stays as it is. */
    fun turned(color: Int, by: Float): Int {
        val hsv = FloatArray(3)
        Color.colorToHSV(color, hsv)
        hsv[0] = (hsv[0] + by + 360) % 360
        return Color.HSVToColor(hsv)
    }

    /** Three soft backgrounds for the bubbles, each with a touch of its own color. */
    fun tints(card: Int, accent: Int, dark: Boolean): List<Int> = listOf(0f to 0.12, 60f to 0.17, -60f to 0.14).map { (by, part) ->
        Tones.background(Tones.mix(card, turned(accent, by), part), dark)
    }

    /** The colors of the lights behind the glass. */
    fun glows(accent: Int): List<Int> = listOf(0f, 70f, -70f).map { turned(accent, it) }

    /** The pane itself: a thin layer of white, thicker on a light page. */
    fun pane(dark: Boolean) = if (dark) 0.07 else 0.55

    /**
     * Everything that can lie behind words on glass, at its worst: the lights where two of them meet, a bright page
     * below the tab bar, and, with [pictures], a white or a black one shining through. The page scripts keep to the
     * same numbers. Colored words never stand on a story, only its headline and source do.
     */
    fun behindGlass(page: Int, accent: Int, dark: Boolean, clear: Clear, pictures: Boolean = true): List<Int> {
        val lights = glows(accent)
        val bare = lights.flatMap { a -> lights.map { b -> Tones.mix(Tones.mix(page, a, clear.glow), b, clear.glow / 2) } } + page
        val worst = if (dark) 0xFFB3B3B3.toInt() else 0xFF404040.toInt()
        val panes = bare.map { Tones.mix(it, Color.WHITE, pane(dark)) }
        return bare + panes + (if (pictures) panes.map { Tones.mix(it, worst, clear.shine) } else emptyList()) + Tones.mix(page, if (dark) Color.WHITE else Color.BLACK, BAR)
    }
}
