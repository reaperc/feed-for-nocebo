package com.custom.glassdiscover.theme

import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import kotlin.math.roundToInt

/**
 * What the feed does below the status bar, and below the phone's own bar at the bottom. It goes with every feed style.
 * The color of the clock and its signs isn't the app's to choose: the launcher and Android do that.
 */
object Edge {
    /** The page starts below the bar. */
    const val PLAIN = 0
    /** The page goes on below it, blurred. */
    const val FROST = 1
    /** The same without the blur, with a shade that ends softly. */
    const val SHADE = 2
    /** The page alone, up to the edge of the screen. The tabs float over it. */
    const val CLEAR = 3

    /** For the page scripts, in the order of the numbers above. */
    val IDS = listOf("plain", "frost", "shade", "clear")

    /** The first choice is what every version before 28 did: only glass goes on below the bar. */
    fun of(chosen: Int, shape: Int): Int = if (chosen > 0) chosen - 1 else if (shape == Shape.GLASS) FROST else PLAIN

    /** How far a shade goes on below the bar, and the room around tabs that float, in dp. */
    const val SOFT_DP = 14
    const val SIDE_DP = 8
    const val GAP_DP = 6

    /** How much of the page shows at the edge of the screen: a little, the usual, or a lot. */
    fun through(page: Int, dark: Boolean, much: Int): Double = when (much) {
        0 -> minOf(0.30, Shape.strip(page, dark))
        1 -> Shape.strip(page, dark)
        else -> Shape.strip(page, dark, most = 80, least = 3.0) // enough for signs as large as the clock
    }

    fun veil(page: Int, through: Double): Int = page and 0xFFFFFF or (((1 - through) * 255).roundToInt() shl 24)

    /** A light feed on a phone in dark mode: Android's signs stay white there, and need something dark behind them. */
    fun whiteOnLight(context: Context, look: Palette): Boolean =
        !look.dark && context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES

    private const val DARK = 0xB3202124.toInt()
    private const val THIN = 0x73000000

    /** Behind the clock. [high] is the bar's own height in pixels, and [soft] what a shade gets on top of that. */
    fun top(look: Palette, whiteOnLight: Boolean, high: Int, soft: Int): Drawable? {
        val down = GradientDrawable.Orientation.TOP_BOTTOM
        return when (look.edge) {
            CLEAR -> if (whiteOnLight) GradientDrawable(down, intArrayOf(THIN, 0)) else null
            SHADE -> {
                val from = if (whiteOnLight) DARK else veil(look.page, look.through)
                val to = if (whiteOnLight) DARK else veil(look.page, minOf(look.through, Shape.BAR))
                GradientDrawable(down, intArrayOf(from, to, from and 0xFFFFFF)).apply { setColors(colors, floatArrayOf(0f, high.toFloat() / (high + soft).coerceAtLeast(1), 1f)) }
            }
            // Clearest at the very edge, and as thick as the tab bar where the two meet
            FROST -> if (whiteOnLight) ColorDrawable(DARK) else GradientDrawable(down, intArrayOf(veil(look.page, look.through), veil(look.page, minOf(look.through, Shape.BAR))))
            else -> null
        }
    }

    /** Behind the phone's own buttons, or the line for its gestures, which finds a color of its own. */
    fun low(look: Palette, whiteOnLight: Boolean): Drawable? = when (look.edge) {
        FROST, SHADE -> ColorDrawable(if (whiteOnLight) DARK else veil(look.page, look.through))
        else -> null
    }

    /** The same for an article, which is a page of its own: a strip that stays while the text runs below it. */
    fun css(look: Palette, whiteOnLight: Boolean, high: Int): String {
        if (look.edge == PLAIN || high <= 0) return ""
        fun see(color: Int) = "rgba(${Color.red(color)},${Color.green(color)},${Color.blue(color)},${"%.2f".format(java.util.Locale.ROOT, Color.alpha(color) / 255.0)})"
        val soft = if (look.edge == SHADE) SOFT_DP else 0
        val from = if (whiteOnLight) DARK else veil(look.page, look.through)
        val to = if (whiteOnLight) DARK else veil(look.page, minOf(look.through, Shape.BAR))
        val paint = when (look.edge) {
            CLEAR -> if (whiteOnLight) "linear-gradient(${see(THIN)},${see(0)})" else return ""
            SHADE -> "linear-gradient(${see(from)},${see(to)} ${high}px,${see(from and 0xFFFFFF)})"
            else -> "linear-gradient(${see(from)},${see(to)})"
        }
        val blur = if (look.edge == FROST) "-webkit-backdrop-filter:blur(18px) saturate(1.5);backdrop-filter:blur(18px) saturate(1.5);" else ""
        return ".edge{position:fixed;left:0;right:0;top:0;height:${high + soft}px;z-index:2;pointer-events:none;${blur}background:$paint}"
    }
}
