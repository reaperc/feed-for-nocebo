package com.custom.glassdiscover.read

import android.content.Context
import com.custom.glassdiscover.theme.FeedOptions
import com.custom.glassdiscover.theme.Palette
import com.custom.glassdiscover.theme.Tones
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** The lines that the person marked in articles, newest first. Only on the phone, and in the backup file. */
class Highlights(context: Context) {
    private val file = File((context.applicationContext ?: context).filesDir, "highlights.json")

    /** Some words of one block of an article: which block, and where they begin in it. */
    class Part(val block: Int, val from: Int, val words: String) {
        fun json(): JSONObject = JSONObject().put("b", block).put("f", from).put("q", words)
    }

    class Mark(val id: String, val title: String, val url: String, val source: String, val image: String, val at: Long, val parts: List<Part>) {
        val words get() = parts.joinToString("\n") { it.words }
        fun json(): JSONObject = JSONObject().put("id", id).put("t", title).put("u", url).put("s", source).put("i", image).put("at", at).put("p", JSONArray(parts.map { it.json() }))
    }

    fun list(): List<Mark> = synchronized(LOCK) { tidy(runCatching { JSONArray(file.readText()) }.getOrNull()) }
    fun of(url: String): List<Mark> = key(url).let { k -> list().filter { key(it.url) == k } }
    fun get(id: String): Mark? = list().firstOrNull { it.id == id }

    /** Null when there is nothing to mark, or no room. What lies wholly inside the new one goes into it. */
    fun add(story: ReaderPanel.Story, parts: JSONArray): Mark? = synchronized(LOCK) {
        val new = mark(JSONObject().put("t", story.title).put("u", story.url).put("s", story.source).put("i", story.image).put("at", System.currentTimeMillis()).put("p", parts)) ?: return null
        val all = list()
        val rest = all.filterNot { key(it.url) == key(new.url) && it.parts.all { old -> new.parts.any { p -> p.block == old.block && p.from <= old.from && p.from + p.words.length >= old.from + old.words.length } } }
        if (rest.size >= MOST) return null
        write(listOf(new) + rest)
        new
    }

    fun remove(id: String): Mark? = synchronized(LOCK) {
        val all = list()
        all.firstOrNull { it.id == id }?.also { gone -> write(all.filter { it.id != gone.id }) }
    }

    /** For an undo: where it was before. */
    fun back(mark: Mark) = synchronized(LOCK) { if (get(mark.id) == null) write((list() + mark).sortedByDescending { it.at }) }

    /** From a backup: what isn't here yet. Returns how many were new. */
    fun merge(others: JSONArray?): Int = synchronized(LOCK) {
        val here = list()
        val known = here.mapTo(HashSet()) { key(it.url) + "\n" + it.words }
        val ids = here.mapTo(HashSet()) { it.id }
        val new = tidy(others).filter { known.add(key(it.url) + "\n" + it.words) }.map { if (ids.add(it.id)) it else Mark(newId(), it.title, it.url, it.source, it.image, it.at, it.parts) }
        if (new.isNotEmpty()) write((here + new).sortedByDescending { it.at })
        new.size
    }

    private fun write(all: List<Mark>) {
        val part = File(file.path + ".new")
        part.writeText(JSONArray(all.take(MOST).map { it.json() }).toString())
        part.renameTo(file)
    }

    companion object {
        private val LOCK = Any()
        const val MOST = 500
        private const val LONGEST = 1500
        private const val MOST_PARTS = 12
        private val COLORS = intArrayOf(0, 0xFFFFD54A.toInt(), 0xFF5AD17A.toInt(), 0xFF5BB6FF.toInt(), 0xFFFF7FB2.toInt())

        fun isOn(context: Context) = FeedOptions.isOn(context, FeedOptions.READ_MARKS)
        fun fileName() = "Highlights ${java.time.LocalDate.now()}.html"

        /** All of them as one page that any browser opens, with a link to every article. It asks nothing of the web by itself. */
        fun page(all: List<Mark>, title: String): String {
            fun safe(text: String) = text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")
            val day = java.text.DateFormat.getDateInstance(java.text.DateFormat.LONG)
            val out = StringBuilder("<!doctype html>\n<html><head><meta charset=\"utf-8\"><meta name=\"viewport\" content=\"width=device-width,initial-scale=1\"><meta http-equiv=\"Content-Security-Policy\" content=\"default-src 'none';style-src 'unsafe-inline'\"><meta name=\"referrer\" content=\"no-referrer\"><title>${safe(title)}</title>\n")
                .append("<style>:root{color-scheme:light dark}body{font:17px/1.55 system-ui,sans-serif;max-width:42em;margin:0 auto;padding:24px 20px 60px;overflow-wrap:break-word}h2{font-size:1.15em;line-height:1.35;margin:2em 0 .2em}p{margin:0 0 .8em;opacity:.7;font-size:.85em}blockquote{margin:0 0 .9em;padding:0 0 0 14px;border-left:4px solid #d9a400;white-space:pre-line}</style></head>\n<body><h1>${safe(title)}</h1>\n")
            all.groupBy { key(it.url) }.values.forEach { same ->
                val one = same.first()
                val host = runCatching { java.net.URL(one.url).host.removePrefix("www.") }.getOrDefault("")
                out.append("<h2><a href=\"${safe(one.url)}\">${safe(one.title)}</a></h2>\n<p>${safe("${one.source.ifEmpty { host }} \u00b7 ${day.format(java.util.Date(same.maxOf { it.at }))}")}</p>\n")
                same.sortedWith(compareBy({ it.parts[0].block }, { it.parts[0].from })).forEach { out.append("<blockquote>${safe(it.words)}</blockquote>\n") }
            }
            return out.append("</body></html>\n").toString()
        }

        /** Puts that page in the phone's Downloads. Returns the name that it got there, or null. */
        fun saveFile(context: Context, all: List<Mark>, title: String): String? = runCatching {
            val to = context.contentResolver
            val about = android.content.ContentValues().apply {
                put(android.provider.MediaStore.MediaColumns.DISPLAY_NAME, fileName())
                put(android.provider.MediaStore.MediaColumns.MIME_TYPE, "text/html")
                put(android.provider.MediaStore.MediaColumns.RELATIVE_PATH, android.os.Environment.DIRECTORY_DOWNLOADS)
            }
            val at = to.insert(android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI, about) ?: return null
            runCatching { to.openOutputStream(at)!!.use { it.write(page(all, title).toByteArray()) } }.onFailure { runCatching { to.delete(at, null, null) }; return null }
            // A second one on the same day gets a number from Android
            to.query(at, arrayOf(android.provider.MediaStore.MediaColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null } ?: fileName()
        }.getOrNull()

        private fun newId() = java.util.UUID.randomUUID().toString().take(8)

        /** The same article, however its link was shared. */
        fun key(url: String): String = url.substringBefore('#').replaceFirst(Regex("^http://", RegexOption.IGNORE_CASE), "https://").let { u ->
            val kept = u.substringAfter('?', "").split('&').filter { it.isNotEmpty() && !it.startsWith("utm_") && !it.startsWith("fbclid=") && !it.startsWith("gclid=") }
            u.substringBefore('?').trimEnd('/') + if (kept.isEmpty()) "" else kept.joinToString("&", "?")
        }

        /** The color behind marked lines: strong enough to see, and never so strong that the text on it is hard to read. */
        fun color(look: Palette, choice: Int): Int {
            val full = COLORS.getOrNull(choice)?.takeIf { it != 0 } ?: look.accent
            for (step in 10 downTo 1) Tones.mix(look.page, full, step * 0.05).let { if (Tones.contrast(it, look.ink) >= 5.0) return it }
            return look.card
        }

        /** Only whole entries, with nothing in them but what belongs there. A backup can bring anything. */
        private fun tidy(from: JSONArray?): List<Mark> = (0 until minOf(from?.length() ?: 0, MOST)).mapNotNull { from!!.optJSONObject(it)?.let(::mark) }.distinctBy { it.id }

        private fun mark(from: JSONObject): Mark? {
            fun line(name: String, most: Int) = from.optString(name).replace(Regex("[\\s\\p{Cntrl}]+"), " ").trim().take(most)
            fun web(name: String) = from.optString(name).trim().takeIf { it.length in 10..3000 && it.matches(Regex("https?://[^\\s/\"<>\\\\]+(/\\S*)?")) }
            val url = web("u") ?: return null
            var room = LONGEST
            val parts = from.optJSONArray("p").let { p -> (0 until minOf(p?.length() ?: 0, MOST_PARTS)).mapNotNull { p!!.optJSONObject(it) } }.mapNotNull { p ->
                val words = p.optString("q").replace(Regex("[ \\t\\n\\x0B\\f\\r]+"), " ").filter { it >= ' ' }.take(room)
                room -= words.length
                if (words.isBlank()) null else Part(p.optInt("b").coerceIn(-1, 10_000), p.optInt("f").coerceIn(0, 1_000_000), words)
            }
            if (parts.isEmpty()) return null
            val id = from.optString("id").filter { it.isLetterOrDigit() || it == '-' }.take(40).ifEmpty { newId() }
            val at = from.optLong("at").takeIf { it in 1..System.currentTimeMillis() + 86_400_000L } ?: System.currentTimeMillis()
            return Mark(id, line("t", 300).ifEmpty { url }, url, line("s", 80), web("i")?.takeIf { it.startsWith("https:") }.orEmpty(), at, parts)
        }
    }
}
