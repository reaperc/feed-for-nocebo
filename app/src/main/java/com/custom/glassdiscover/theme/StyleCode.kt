package com.custom.glassdiscover.theme

import android.content.Context
import android.content.ContextWrapper
import android.content.SharedPreferences
import org.json.JSONObject

/**
 * The look of the feed as a short code that other people can paste in: the colors, the feed style, the font, and the
 * rest of [FeedOptions.STYLE]. Nothing else is ever in it. A code can come from anybody, so it is only numbers that
 * point into the lists here, and what isn't in them is left out.
 *
 * After "FFN-" come groups of letters and digits, 5 bits each. The first byte holds the format and how many bytes
 * follow, then come the fields in [write]'s order, and the last two bytes are a check for typos. A later version may
 * add fields at the end, which this one passes over. The order here must never change.
 */
object StyleCode {
    private const val START = "FFN-"
    private const val FORMAT = 1
    private const val LETTERS = "0123456789ABCDEFGHJKMNPQRSTVWXYZ"
    private const val MOST_BYTES = 31

    /** By their place here, so new ones go at the end. */
    @JvmField val DARK = listOf("amoled", "phone_black", "phone_dark", "phone_deep", "graphite", "midnight", "lagoon", "forest", "plum", "cherry", "espresso", "ember", "arcade", "terminal", "contrast_dark", Looks.OWN_DARK)
    @JvmField val LIGHT = listOf("white", "phone_light", "phone_tint", "paper", "sky", "mint", "lavender", "rose", "sunrise", "stone", "contrast_light", Looks.OWN_LIGHT)
    private val MODES = listOf(ThemeMode.DARK, ThemeMode.LIGHT, ThemeMode.SYSTEM)
    @JvmField val OPTIONS = listOf(
        FeedOptions.SHAPE, FeedOptions.BAR, FeedOptions.GLASS, FeedOptions.BAR_THROUGH, FeedOptions.CORNERS,
        FeedOptions.FONT, FeedOptions.TEXT_STRENGTH, FeedOptions.TAB_MARK, FeedOptions.PICTURE_TONE
    )

    /** A look that isn't in use yet. [newer]: the code has something that this version doesn't know. */
    class Look(val mode: ThemeMode, val dark: String, val light: String, val ownDark: Int?, val ownLight: Int?, val accent: String, val options: List<Int>, val newer: Boolean = false) {
        val followsPhone get() = dark.startsWith("phone") || light.startsWith("phone") || accent == Looks.ACCENT_PHONE
    }

    /** Either a look or why there is none. */
    class Read(val look: Look?, val trouble: Trouble?)
    enum class Trouble { NO_CODE, TYPO, TOO_NEW }

    // ---- making ------------------------------------------------------------------------------

    /** What the feed looks like now, also when that is only for the morning or the night. */
    fun now(context: Context): Look {
        val shown = Modes.style(context)
        return Look(
            shown?.let { if (it.dark) ThemeMode.DARK else ThemeMode.LIGHT } ?: ThemePreferences.getThemeMode(context),
            Looks.chosen(context, true).id, Looks.chosen(context, false).id, Looks.ownColor(context, true), Looks.ownColor(context, false),
            Looks.accent(context), OPTIONS.map { FeedOptions.get(context, it) }
        )
    }

    fun write(look: Look): String {
        val bits = Bits()
        bits.put(MODES.indexOf(look.mode), 2)
        bits.put(DARK.indexOf(look.dark).coerceAtLeast(0), 6)
        bits.put(LIGHT.indexOf(look.light).coerceAtLeast(0), 6)
        look.options.forEach { bits.put(it, 4) }
        val accent = Tones.parse(look.accent)
        bits.put(if (accent != null) 2 else if (look.accent == Looks.ACCENT_PHONE) 1 else 0, 2)
        // Colors only where they count, to keep it short
        if (accent != null) bits.put(accent and 0xFFFFFF, 24)
        if (look.dark == Looks.OWN_DARK) bits.put((look.ownDark ?: 0) and 0xFFFFFF, 24)
        if (look.light == Looks.OWN_LIGHT) bits.put((look.ownLight ?: 0) and 0xFFFFFF, 24)
        val body = bits.bytes()
        val all = byteArrayOf((FORMAT shl 5 or body.size).toByte()) + body
        return START + letters(all + check(all)).chunked(4).joinToString("-")
    }

    private fun letters(bytes: ByteArray): String {
        val out = StringBuilder()
        var held = 0
        var many = 0
        bytes.forEach { b ->
            held = held shl 8 or (b.toInt() and 0xFF)
            many += 8
            while (many >= 5) { many -= 5; out.append(LETTERS[held shr many and 31]) }
            held = held and ((1 shl many) - 1)
        }
        if (many > 0) out.append(LETTERS[held shl (5 - many) and 31])
        return out.toString()
    }

    /** CRC-16, as in many file formats. */
    private fun check(bytes: ByteArray): ByteArray {
        var sum = 0xFFFF
        bytes.forEach { b ->
            sum = sum xor ((b.toInt() and 0xFF) shl 8)
            repeat(8) { sum = (if (sum and 0x8000 != 0) sum shl 1 xor 0x1021 else sum shl 1) and 0xFFFF }
        }
        return byteArrayOf((sum shr 8).toByte(), sum.toByte())
    }

    // ---- reading -----------------------------------------------------------------------------

    /** Finds the code in whatever was pasted, also with words around it. */
    fun read(pasted: String): Read {
        val text = pasted.take(5_000).uppercase(java.util.Locale.ROOT).replace(Regex("[\u2010-\u2015\u2212]"), "-")
        val starts = Regex("FFN").findAll(text).map { it.range.last + 1 }.take(20).toList()
        if (starts.isEmpty()) return Read(null, Trouble.NO_CODE)
        val tries = starts.map(text::substring).map(::readFrom)
        return tries.firstOrNull { it.look != null } ?: tries.firstOrNull { it.trouble == Trouble.TOO_NEW } ?: tries.first()
    }

    private fun readFrom(text: String): Read {
        val bytes = ArrayList<Int>()
        var held = 0
        var many = 0
        var need = Int.MAX_VALUE
        for (c in text) {
            if (c == '-' || c.isWhitespace()) continue
            // Letters that are easily mixed up count as the digits they look like
            val value = LETTERS.indexOf(when (c) { 'O' -> '0'; 'I', 'L' -> '1'; else -> c })
            if (value < 0) break
            held = held shl 5 or value
            many += 5
            if (many >= 8) { many -= 8; bytes.add(held shr many and 0xFF); held = held and ((1 shl many) - 1) }
            if (bytes.size == 1) need = (bytes[0] and MOST_BYTES) + 3
            if (bytes.size >= need) break
        }
        if (bytes.size < need) return Read(null, Trouble.TYPO)
        val all = ByteArray(need) { bytes[it].toByte() }
        val body = all.copyOf(need - 2)
        if (!check(body).contentEquals(all.copyOfRange(need - 2, need))) return Read(null, Trouble.TYPO)
        if (bytes[0] shr 5 != FORMAT) return Read(null, Trouble.TOO_NEW)
        return Read(look(Bits(body.copyOfRange(1, body.size))), null)
    }

    private fun look(bits: Bits): Look {
        var newer = false
        fun <T> one(of: List<T>, size: Int): T = (bits.take(size) ?: 0).let { of.getOrNull(it) ?: of.first().also { newer = true } }
        val mode = one(MODES, 2)
        val dark = one(DARK, 6)
        val light = one(LIGHT, 6)
        val options = OPTIONS.map { o -> bits.take(4).let { if (it == null) o.usual else if (it in o.labels.indices) it else o.usual.also { newer = true } } }
        val accent = when (bits.take(2) ?: 0) {
            0 -> Looks.ACCENT_STYLE
            1 -> Looks.ACCENT_PHONE
            2 -> bits.take(24)?.let { Tones.hex(it or (0xFF shl 24)) } ?: Looks.ACCENT_STYLE
            else -> Looks.ACCENT_STYLE.also { newer = true }
        }
        fun color(of: String, own: String) = if (of == own) bits.take(24)?.let { it or (0xFF shl 24) } else null
        val ownDark = color(dark, Looks.OWN_DARK)
        val ownLight = color(light, Looks.OWN_LIGHT)
        return Look(mode, dark, light, ownDark, ownLight, accent, options, newer || bits.left() >= 8)
    }

    private class Bits(private val from: ByteArray = ByteArray(0)) {
        private val out = ArrayList<Boolean>()
        private var at = 0

        fun put(value: Int, size: Int) { for (i in size - 1 downTo 0) out.add(value shr i and 1 == 1) }
        fun bytes() = ByteArray((out.size + 7) / 8) { b -> (0 until 8).fold(0) { sum, i -> sum shl 1 or if (out.getOrElse(b * 8 + i) { false }) 1 else 0 }.toByte() }

        fun left() = from.size * 8 - at
        /** Null where the code ends: it's from a version that didn't have this yet. */
        fun take(size: Int): Int? {
            if (left() < size) { at = from.size * 8; return null }
            var value = 0
            repeat(size) { value = value shl 1 or (from[at / 8].toInt() shr (7 - at % 8) and 1); at++ }
            return value
        }
    }

    // ---- using it ----------------------------------------------------------------------------

    private const val BEFORE = "style_before"
    private val STRINGS = listOf("theme_mode", "look_dark", "look_light", "look_own_dark", "look_own_light", "look_accent")

    /** The rest of the day's look. A mode of the day keeps its own. */
    fun use(context: Context, look: Look) {
        ThemePreferences.setThemeMode(context, look.mode)
        Looks.of(true).firstOrNull { it.id == look.dark }?.let { Looks.choose(context, it) }
        Looks.of(false).firstOrNull { it.id == look.light }?.let { Looks.choose(context, it) }
        look.ownDark?.let { Looks.setOwnColor(context, true, it) }
        look.ownLight?.let { Looks.setOwnColor(context, false, it) }
        Looks.setAccent(context, look.accent)
        ThemePreferences.prefs(context).edit().apply { OPTIONS.forEachIndexed { i, o -> putInt(o.key, look.options[i]) } }.apply()
        ThemePreferences.noteWebChange(context)
    }

    /** Uses it and remembers the look from before, for [back]. */
    fun change(context: Context, look: Look) {
        val old = snapshot(context)
        use(context, look)
        ThemePreferences.prefs(context).edit().putString(BEFORE, old).apply()
    }

    fun hasBefore(context: Context) = ThemePreferences.prefs(context).contains(BEFORE)

    /** The look from before a code was used. The one of now takes its place, so that this can be turned around too. */
    fun back(context: Context) {
        val prefs = ThemePreferences.prefs(context)
        val old = runCatching { JSONObject(prefs.getString(BEFORE, null)!!) }.getOrNull() ?: return
        val now = snapshot(context)
        val edit = prefs.edit()
        STRINGS.forEach { if (old.has(it)) edit.putString(it, old.optString(it)) else edit.remove(it) }
        OPTIONS.forEach { if (old.has(it.key)) edit.putInt(it.key, old.optInt(it.key)) else edit.remove(it.key) }
        edit.putString(BEFORE, now).apply()
        ThemePreferences.noteWebChange(context)
    }

    private fun snapshot(context: Context): String = ThemePreferences.prefs(context).let { p ->
        JSONObject().apply { (STRINGS + OPTIONS.map { it.key }).forEach { if (p.contains(it)) put(it, p.all[it]) } }.toString()
    }

    /** Everything that draws a look asks the settings. Here they are others, with only [look] in them, so that nothing real changes. */
    class Trial(base: Context, look: Look) : ContextWrapper(base) {
        init {
            real().edit().clear().commit()
            use(this, look)
            if (ThemePreferences.prefs(base).contains(FeedOptions.TEXT_SIZE.key)) real().edit().putInt(FeedOptions.TEXT_SIZE.key, FeedOptions.get(base, FeedOptions.TEXT_SIZE)).apply()
        }
        private fun real(): SharedPreferences = baseContext.getSharedPreferences("style_trial", MODE_PRIVATE)
        override fun getApplicationContext(): Context = this
        override fun getSharedPreferences(name: String?, mode: Int): SharedPreferences = real()
    }
}
