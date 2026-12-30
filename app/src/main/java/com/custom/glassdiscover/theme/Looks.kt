package com.custom.glassdiscover.theme

import android.R.color as Phone
import android.content.Context
import android.graphics.Color
import com.custom.glassdiscover.R
import org.json.JSONArray
import org.json.JSONObject

/** The colors of one look, already checked so that every text on them can be read. */
class Palette @JvmOverloads constructor(
    val dark: Boolean, val page: Int, val card: Int, val line: Int,
    val ink: Int, val soft: Int, val accent: Int, val onAccent: Int,
    /** One of [Shape]. */
    val shape: Int = Shape.USUAL,
    /** For [Shape.BUBBLES] and [Shape.GLASS]: their own backgrounds, or the lights behind the glass. */
    val extra: List<Int> = emptyList(), val clear: Shape.Clear = Shape.NONE,
    /** One of [Edge], and how much of the page shows there. */
    val edge: Int = Edge.PLAIN, val through: Double = Shape.BAR
) {
    /** Changes when any color does, also when the phone's own colors follow a new wallpaper. */
    val key: String = listOf(page, card, line, ink, soft, accent).joinToString("") { Tones.hex(it) } + (if (dark) "d" else "l") +
        (if (shape == Shape.USUAL) "" else Shape.IDS[shape]) + (if (shape == Shape.GLASS) "${clear.glow}" else "") + Edge.IDS[edge] + through
}

/**
 * The ready-made styles, and what the person changed about them. There is one style for a dark feed and one for a
 * light feed, and [ThemeMode] says which of the two is used, or that the phone decides.
 */
object Looks {
    const val OWN_DARK = "own_dark"
    const val OWN_LIGHT = "own_light"

    class Style(val id: String, val name: Int, val dark: Boolean, val colors: (Context) -> IntArray)

    private fun style(id: String, name: Int, dark: Boolean, page: Int, card: Int, line: Int, ink: Int, soft: Int, accent: Int) =
        Style(id, name, dark) { intArrayOf(page, card, line, ink, soft, accent) }

    /** Android makes these from the wallpaper (Material You). */
    private fun phone(id: String, name: Int, dark: Boolean, page: Int, card: Int, line: Int, ink: Int, soft: Int, accent: Int) =
        Style(id, name, dark) { c -> intArrayOf(page, card, line, ink, soft, accent).map { if (it == 0) Color.BLACK else c.getColor(it) }.toIntArray() }

    val DARK = listOf(
        style("amoled", R.string.style_amoled, true, 0x000000, 0x141414, 0x2C2D30, 0xE8EAED, 0x9AA0A6, 0x8AB4F8),
        phone("phone_black", R.string.style_phone_black, true, 0, Phone.system_neutral1_900, Phone.system_neutral2_700, Phone.system_neutral1_50, Phone.system_neutral2_200, Phone.system_accent1_200),
        phone("phone_dark", R.string.style_phone, true, Phone.system_neutral1_900, Phone.system_neutral1_800, Phone.system_neutral2_700, Phone.system_neutral1_50, Phone.system_neutral2_200, Phone.system_accent1_200),
        phone("phone_deep", R.string.style_phone_strong, true, Phone.system_accent1_900, Phone.system_accent1_800, Phone.system_accent1_700, Phone.system_accent1_50, Phone.system_accent2_200, Phone.system_accent3_200),
        style("graphite", R.string.style_graphite, true, 0x202124, 0x303134, 0x3C4043, 0xE8EAED, 0xAAB0B6, 0x8AB4F8),
        style("midnight", R.string.style_midnight, true, 0x0B1220, 0x151F33, 0x26334D, 0xE6EDF7, 0x9FB0C8, 0x7AB8FF),
        style("lagoon", R.string.style_lagoon, true, 0x07191A, 0x0F2729, 0x1E3D40, 0xE2F3F1, 0x93B5B2, 0x5EE0C8),
        style("forest", R.string.style_forest, true, 0x0D1710, 0x17241A, 0x283A2C, 0xE7F0E6, 0xA0B5A2, 0x8FD694),
        style("plum", R.string.style_plum, true, 0x170F1F, 0x241930, 0x3A2B4A, 0xF0E8F7, 0xB5A3C6, 0xD0A2FF),
        style("cherry", R.string.style_cherry, true, 0x160A0D, 0x251317, 0x40242A, 0xF7E8EA, 0xC2A2A7, 0xFF8C9B),
        style("espresso", R.string.style_espresso, true, 0x1B1411, 0x2A201B, 0x40322B, 0xF3E9E2, 0xBBA89C, 0xE8B98A),
        style("ember", R.string.style_ember, true, 0x000000, 0x1A110B, 0x3A261A, 0xF6E9DF, 0xBFA594, 0xFF9E5E),
        style("arcade", R.string.style_arcade, true, 0x0A0614, 0x170F29, 0x33235A, 0xF1EAFF, 0xA99BCB, 0xFF5FD2),
        style("terminal", R.string.style_terminal, true, 0x000000, 0x08140A, 0x1D3A22, 0xC9F7D0, 0x7FB98A, 0x4CF07A),
        style("contrast_dark", R.string.style_contrast, true, 0x000000, 0x000000, 0xFFFFFF, 0xFFFFFF, 0xE6E6E6, 0xFFE94A),
        Style(OWN_DARK, R.string.style_own, true) { own(it, true) }
    )
    val LIGHT = listOf(
        style("white", R.string.style_white, false, 0xFFFFFF, 0xF1F3F4, 0xDADCE0, 0x202124, 0x5F6368, 0x1A73E8),
        phone("phone_light", R.string.style_phone, false, Phone.system_neutral1_10, Phone.system_neutral1_100, Phone.system_neutral2_200, Phone.system_neutral1_900, Phone.system_neutral2_700, Phone.system_accent1_600),
        phone("phone_tint", R.string.style_phone_strong, false, Phone.system_accent1_50, Phone.system_accent1_100, Phone.system_accent1_200, Phone.system_accent1_900, Phone.system_accent2_700, Phone.system_accent3_600),
        style("paper", R.string.style_paper, false, 0xFAF4E8, 0xF1E8D6, 0xDDCFB4, 0x2E2618, 0x675B45, 0x9A4F10),
        style("sky", R.string.style_sky, false, 0xF2F8FF, 0xE1EEFC, 0xC3D9F0, 0x12263A, 0x4B6178, 0x0B63B0),
        style("mint", R.string.style_mint, false, 0xF1FAF5, 0xE0F2E8, 0xC0DECD, 0x14291E, 0x4A6456, 0x0B7A4B),
        style("lavender", R.string.style_lavender, false, 0xF7F4FE, 0xEBE4FB, 0xD3C8EE, 0x251C3A, 0x5F5578, 0x6A3FC4),
        style("rose", R.string.style_rose, false, 0xFFF5F6, 0xFBE4E8, 0xEFC9D0, 0x37181F, 0x7A525B, 0xB3264A),
        style("sunrise", R.string.style_sunrise, false, 0xFFF7EE, 0xFFE9D2, 0xF2D0AA, 0x3A2412, 0x75593F, 0xB84A00),
        style("stone", R.string.style_stone, false, 0xF3F3F1, 0xE6E6E2, 0xCFCFC9, 0x232320, 0x5C5C55, 0x4A5F2F),
        style("contrast_light", R.string.style_contrast, false, 0xFFFFFF, 0xFFFFFF, 0x000000, 0x000000, 0x1A1A1A, 0x0000C8),
        Style(OWN_LIGHT, R.string.style_own, false) { own(it, false) }
    )

    /** For the accent: the color of tabs, links, and buttons. */
    val SWATCHES = intArrayOf(
        0x8AB4F8, 0x4F8CFF, 0x35C2E8, 0x3FD6B8, 0x5BD16A, 0xB4D94A, 0xFFD54A, 0xFFA63D,
        0xFF7A4D, 0xFF5A5F, 0xFF6FB1, 0xD07BFF, 0x9A7BFF, 0xC9A27A, 0xB0BEC5
    )

    const val ACCENT_STYLE = ""
    const val ACCENT_PHONE = "phone"
    private const val KEY_ACCENT = "look_accent"
    private fun slot(dark: Boolean) = if (dark) "look_dark" else "look_light"
    private fun ownKey(dark: Boolean) = if (dark) "look_own_dark" else "look_own_light"

    fun of(dark: Boolean): List<Style> = if (dark) DARK else LIGHT

    /** What shows now, or would if the feed went dark or light. */
    fun chosen(context: Context, dark: Boolean): Style = Modes.style(context)?.takeIf { it.dark == dark } ?: usual(context, dark)

    /** What the person chose for the whole day. */
    fun usual(context: Context, dark: Boolean): Style {
        val id = ThemePreferences.prefs(context).getString(slot(dark), null)
        return of(dark).firstOrNull { it.id == id } ?: of(dark).first()
    }

    fun choose(context: Context, style: Style) = put(context, slot(style.dark), style.id)

    /** A tap on a style: it changes what shows now, so during a mode with its own colors it goes there. True if it did. */
    fun pick(context: Context, style: Style): Boolean = Modes.takeLook(context, style.id).also { if (!it) choose(context, style) }

    fun accent(context: Context): String = ThemePreferences.prefs(context).getString(KEY_ACCENT, ACCENT_STYLE).orEmpty()
    fun setAccent(context: Context, value: String) = put(context, KEY_ACCENT, value)

    fun ownColor(context: Context, dark: Boolean): Int =
        Tones.parse(ThemePreferences.prefs(context).getString(ownKey(dark), null)) ?: if (dark) 0xFF10242E.toInt() else 0xFFF3EDE2.toInt()

    fun setOwnColor(context: Context, dark: Boolean, color: Int) = put(context, ownKey(dark), Tones.hex(color))

    private fun put(context: Context, key: String, value: String) {
        ThemePreferences.prefs(context).edit().putString(key, value).apply()
        ThemePreferences.noteWebChange(context)
    }

    private fun own(context: Context, dark: Boolean) = fromBackground(ownColor(context, dark), dark)

    /** A whole set of colors that belongs to one background. */
    fun fromBackground(color: Int, dark: Boolean): IntArray {
        val page = Tones.background(color, dark)
        val end = if (dark) Color.WHITE else Color.BLACK
        return intArrayOf(
            page, Tones.mix(page, end, 0.06), Tones.mix(page, end, 0.18), Tones.mix(page, end, 0.92),
            Tones.mix(page, end, 0.64), if (dark) 0x8AB4F8 else 0x1A73E8
        )
    }

    /** What the feed and the setup screen use now. */
    fun current(context: Context): Palette = ThemePreferences.isDarkResolved(context).let { palette(context, chosen(context, it)) }

    @JvmOverloads
    fun palette(context: Context, style: Style, accent: String = accent(context), shape: Int = FeedOptions.get(context, FeedOptions.SHAPE), bar: Int = FeedOptions.get(context, FeedOptions.BAR)): Palette =
        make(style.colors(context), style.dark, accentColor(context, accent, style.dark), FeedOptions.get(context, FeedOptions.TEXT_STRENGTH), shape, FeedOptions.get(context, FeedOptions.GLASS), Edge.of(bar, shape), FeedOptions.get(context, FeedOptions.BAR_THROUGH))

    fun accentColor(context: Context, accent: String, dark: Boolean): Int? = when (accent) {
        ACCENT_STYLE -> null
        ACCENT_PHONE -> context.getColor(if (dark) Phone.system_accent1_200 else Phone.system_accent1_600)
        else -> Tones.parse(accent)
    }

    /** [strength]: 0 is usual, 1 is softer text, and 2 is stronger text. */
    @JvmOverloads
    fun make(c: IntArray, dark: Boolean, accent: Int?, strength: Int, shape: Int = Shape.USUAL, glass: Int = 1, edge: Int = Edge.PLAIN, much: Int = 1): Palette {
        val all = c.map { it or (0xFF shl 24) }
        val page = Tones.background(all[0], dark)
        val card = Tones.background(all[1], dark)
        // The lights and tints come from the plain accent, before it is made to read well on them
        val plain = Tones.readable(accent ?: all[5], listOf(page, card), 4.5, dark)
        val extra = when (shape) {
            Shape.BUBBLES -> Shape.tints(card, plain, dark)
            Shape.GLASS -> Shape.glows(plain)
            else -> emptyList()
        }
        val clear = if (shape == Shape.GLASS) Shape.clear(page, plain, dark, glass) else Shape.NONE
        val backs = listOf(page, card) + when (shape) {
            Shape.BUBBLES -> extra
            Shape.GLASS -> Shape.behindGlass(page, plain, dark, clear)
            else -> emptyList()
        }
        val end = if (dark) Color.WHITE else Color.BLACK
        val ink = when (strength) {
            1 -> Tones.mix(all[3], page, 0.2)
            2 -> end
            else -> all[3]
        }
        val soft = if (strength == 2) Tones.mix(all[4], end, 0.5) else all[4]
        val shade = Tones.readable(accent ?: all[5], if (shape == Shape.GLASS) listOf(page, card) + Shape.behindGlass(page, plain, dark, clear, pictures = false) else backs, 4.5, dark)
        val on = if (Tones.contrast(shade, Color.BLACK) >= Tones.contrast(shade, Color.WHITE)) Color.BLACK else Color.WHITE
        return Palette(
            dark, page, card, all[2], Tones.readable(ink, backs, 7.0, dark), Tones.readable(soft, backs, 4.5, dark), shade, on, shape, extra, clear,
            edge, Edge.through(page, dark, much)
        )
    }

    private val FONTS = arrayOf("", "serif", "sans-serif-condensed", "monospace", "casual")
    fun font(context: Context): String = FONTS[FeedOptions.get(context, FeedOptions.FONT)]
    private val CORNERS = intArrayOf(-1, 0, 8, 24)

    /** In dp, or -1 to leave corners as each page has them. */
    fun corners(context: Context): Int = cornersOf(FeedOptions.get(context, FeedOptions.CORNERS))
    fun cornersOf(value: Int): Int = CORNERS[value]

    /** For the page scripts. */
    fun forPage(context: Context): String {
        val p = current(context)
        return JSONObject().put("key", p.key).put("dark", p.dark)
            .put("page", Tones.hex(p.page)).put("card", Tones.hex(p.card)).put("line", Tones.hex(p.line))
            .put("ink", Tones.hex(p.ink)).put("soft", Tones.hex(p.soft)).put("accent", Tones.hex(p.accent)).put("onAccent", Tones.hex(p.onAccent))
            // Google's own colors for text and links fit its own page, so then they stay as they are
            .put("text", p.extra.isNotEmpty() || !(p.ink and 0xFFFFFF == (if (p.dark) 0xE8EAED else 0x202124) && Tones.brightness(p.page).let { if (p.dark) it < 0.001 else it > 0.999 }))
            .put("links", accent(context) != ACCENT_STYLE || chosen(context, p.dark).colors(context)[5] and 0xFFFFFF != (if (p.dark) 0x8AB4F8 else 0x1A73E8))
            .put("font", font(context)).put("corners", corners(context))
            .put("shape", Shape.IDS[p.shape]).put("box", if (p.shape == Shape.CARDS) "filled" else if (p.shape == Shape.LINES) "lines" else "")
            .put("extra", JSONArray(p.extra.map(Tones::hex))).put("glow", p.clear.glow).put("shine", p.clear.shine).put("pane", Shape.pane(p.dark))
            .put("tone", arrayOf("", "soft", "grey")[FeedOptions.get(context, FeedOptions.PICTURE_TONE)])
            .toString()
    }
}
