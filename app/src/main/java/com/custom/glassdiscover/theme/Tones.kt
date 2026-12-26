package com.custom.glassdiscover.theme

import android.graphics.Color
import kotlin.math.pow
import kotlin.math.roundToInt

/** Color arithmetic for the styles. Contrast is the ratio that the web's accessibility rules (WCAG) use, from 1 to 21. */
object Tones {
    private fun light(part: Int): Double {
        val c = part / 255.0
        return if (c <= 0.03928) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
    }

    /** 0 for black to 1 for white, as the eye sees it. */
    fun brightness(color: Int): Double =
        0.2126 * light(Color.red(color)) + 0.7152 * light(Color.green(color)) + 0.0722 * light(Color.blue(color))

    fun contrast(a: Int, b: Int): Double {
        val x = brightness(a)
        val y = brightness(b)
        return (maxOf(x, y) + 0.05) / (minOf(x, y) + 0.05)
    }

    fun mix(from: Int, to: Int, part: Double): Int {
        fun one(a: Int, b: Int) = (a + (b - a) * part).roundToInt().coerceIn(0, 255)
        return Color.rgb(one(Color.red(from), Color.red(to)), one(Color.green(from), Color.green(to)), one(Color.blue(from), Color.blue(to)))
    }

    /** [color], moved toward white on a dark style or black on a light one until it reads well on all of [on]. */
    fun readable(color: Int, on: List<Int>, least: Double, dark: Boolean): Int {
        val solid = Color.rgb(Color.red(color), Color.green(color), Color.blue(color))
        val end = if (dark) Color.WHITE else Color.BLACK
        for (step in 0..50) {
            val tried = mix(solid, end, step / 50.0)
            if (on.all { contrast(tried, it) >= least }) return tried
        }
        return end
    }

    /** A background that leaves room for readable text: dark enough for white, or light enough for black. */
    fun background(color: Int, dark: Boolean): Int {
        val end = if (dark) Color.BLACK else Color.WHITE
        for (step in 0..50) {
            val tried = mix(color, end, step / 50.0)
            if (if (dark) brightness(tried) <= 0.06 else brightness(tried) >= 0.45) return tried
        }
        return end
    }

    fun hex(color: Int): String = String.format("#%06X", color and 0xFFFFFF)

    fun parse(text: String?): Int? {
        val digits = text?.trim()?.removePrefix("#") ?: return null
        val full = if (digits.length == 3) digits.map { "$it$it" }.joinToString("") else digits
        return if (full.matches(Regex("[0-9a-fA-F]{6}"))) full.toInt(16) or (0xFF shl 24) else null
    }
}
