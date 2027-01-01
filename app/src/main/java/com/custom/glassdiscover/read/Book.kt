package com.custom.glassdiscover.read

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.net.Uri
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import com.custom.glassdiscover.mine.Net
import com.custom.glassdiscover.mine.Offline
import com.custom.glassdiscover.mine.ReadLater
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.OutputStream
import java.text.DateFormat
import java.util.Date
import java.util.UUID
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Makes one e-book (EPUB) of the stories in Read later, and puts it in the phone's Downloads. A story that isn't on the
 * phone yet is asked for now. Those for subscribers, and those from sites that ask for no copies, stay out. Nothing is
 * sent anywhere unless the person shares the file.
 */
class Book(context: Context) {
    private val app = context.applicationContext ?: context
    private val main = Handler(Looper.getMainLooper())

    /** One story: what the list knows about it, and its article. */
    class Chapter(val item: ReadLater.Item, val article: JSONObject)

    /** Why stories stayed out. */
    class Out { var paid = 0; var closed = 0; var sound = 0; var lost = 0
        fun json(): JSONObject = JSONObject().put("paid", paid).put("closed", closed).put("sound", sound).put("lost", lost) }

    @Volatile private var turn = 0
    /** The last one that was made, and its name. */
    var made: Uri? = null
        private set

    val isBusy get() = busy
    @Volatile private var busy = false

    fun stop() { turn++; busy = false }

    /** [folder]: only the stories in there, or null for all. [said] hears on the main thread how far it is, and how it ended. */
    fun make(folder: String?, unread: Boolean, pictures: Boolean, said: (JSONObject) -> Unit) {
        if (busy) return
        busy = true
        val mine = ++turn
        fun tell(what: JSONObject) = main.post { if (turn == mine) said(what) }
        Thread {
            val end = runCatching { work(folder, unread, pictures, { turn != mine }) { n, of -> tell(JSONObject().put("step", "go").put("n", n).put("of", of)) } }
                .getOrElse { JSONObject().put("step", "failed") }
            main.post {
                if (turn != mine) return@post
                busy = false
                said(end)
            }
        }.start()
    }

    private fun work(folder: String?, unread: Boolean, pictures: Boolean, stop: () -> Boolean, at: (Int, Int) -> Unit): JSONObject {
        val later = ReadLater(app)
        val offline = Offline(app)
        val sounds = offline.episodes().keys
        val items = later.list().filter { (folder == null || it.folder == folder) && !(unread && it.opened) }
        val out = Out()
        val chapters = ArrayList<Chapter>()
        items.forEachIndexed { i, item ->
            if (stop()) return JSONObject().put("step", "stopped")
            at(i + 1, items.size)
            if (item.url in sounds || !Offline.canRead(item.url)) { out.sound++; return@forEachIndexed }
            if (Paid.isKnown(app, item.url)) { out.paid++; return@forEachIndexed }
            var article = later.text(item.url) ?: offline.text(item.url)
            if (article == null) {
                val answer = Offline.articles(app, item.url)
                article = answer.article
                if (article == null) { if (answer.why == "subscribers") out.paid++ else out.lost++; return@forEachIndexed }
                if (article.optBoolean("keep")) later.keepText(item.url, article)
            }
            if (article.optBoolean("keep")) chapters += Chapter(item, article) else out.closed++
        }
        if (chapters.isEmpty()) return JSONObject().put("step", "none").put("out", out.json())
        val title = folder?.takeIf { it.isNotEmpty() } ?: "Read later"
        val part = File(app.cacheDir, "book.epub")
        try {
            part.outputStream().buffered().use { write(it, title, Date(), chapters, if (pictures) { u -> if (stop()) null else pictureFor(offline, u) } else null) }
            if (stop()) return JSONObject().put("step", "stopped")
            val name = save(part, title) ?: return JSONObject().put("step", "failed")
            return JSONObject().put("step", "done").put("name", name).put("n", chapters.size).put("size", part.length()).put("out", out.json())
        } finally {
            part.delete()
        }
    }

    private fun pictureFor(offline: Offline, url: String): ByteArray? {
        val bytes = offline.picture(url)?.first ?: if (!url.startsWith("https:")) null else runCatching { Net.get(url) }.getOrNull()?.takeIf { it.code == 200 && it.body.size < MOST_PICTURE && Offline.typeOf(it.body) != null }?.body
        return bytes?.let(::small)
    }

    /** As a JPEG that every e-reader can show, and no larger than one needs it. */
    private fun small(bytes: ByteArray): ByteArray? = runCatching {
        val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, size)
        if (size.outWidth < 80 || size.outHeight < 60) return null
        var step = 1
        while (maxOf(size.outWidth, size.outHeight) / (step * 2) >= WIDE) step *= 2
        val full = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = step }) ?: return null
        val part = minOf(1f, WIDE.toFloat() / maxOf(full.width, full.height))
        val to = Bitmap.createBitmap((full.width * part).toInt().coerceAtLeast(1), (full.height * part).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        // What can be seen through is white on paper
        Canvas(to).apply { drawColor(Color.WHITE); scale(part, part); drawBitmap(full, 0f, 0f, Paint(Paint.FILTER_BITMAP_FLAG)) }
        ByteArrayOutputStream().also { to.compress(Bitmap.CompressFormat.JPEG, 82, it) }.toByteArray().also { full.recycle(); to.recycle() }
    }.getOrNull()?.takeIf { Offline.typeOf(it) == "image/jpeg" }

    private fun save(from: File, title: String): String? = runCatching {
        val to = app.contentResolver
        val name = fileName(title)
        val about = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, TYPE)
            put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
        }
        val at = to.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, about) ?: return null
        runCatching { to.openOutputStream(at)!!.use { out -> from.inputStream().use { it.copyTo(out) } } }.onFailure { runCatching { to.delete(at, null, null) }; return null }
        made = at
        // A second one on the same day gets a number from Android
        to.query(at, arrayOf(MediaStore.MediaColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null } ?: name
    }.getOrNull()

    /** To another app, as with any file, or null when there is none. */
    fun sharing(): Intent? = made?.let { Intent.createChooser(Intent(Intent.ACTION_SEND).setType(TYPE).putExtra(Intent.EXTRA_STREAM, it).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION).apply { clipData = android.content.ClipData.newRawUri("", it) }, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
    fun opening(): Intent? = made?.let { Intent(Intent.ACTION_VIEW).setDataAndType(it, TYPE).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK) }

    companion object {
        const val TYPE = "application/epub+zip"
        private const val WIDE = 1100
        private const val MOST_PICTURE = 6_000_000
        private const val EACH_PICTURES = 20

        fun fileName(title: String) = title.replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]+"), " ").replace(Regex("\\s+"), " ").trim().trimStart('.').take(60).ifEmpty { "Read later" } + " ${java.time.LocalDate.now()}.epub"

        /** As [ArticlePage.safe], and without what XML doesn't allow at all: one such sign, and a strict reader refuses the whole book. */
        private fun safe(text: String): String {
            val out = StringBuilder(text.length)
            var i = 0
            while (i < text.length) {
                val c = text.codePointAt(i)
                i += Character.charCount(c)
                if (c in 0xD800..0xDFFF || c and 0xFFFE == 0xFFFE || c in 0x7F..0x9F) continue
                out.appendCodePoint(c)
            }
            return ArticlePage.safe(out.toString())
        }

        private fun web(url: String): String? = url.takeIf { it.matches(Regex("https?://[^\\s\"<>]+")) }

        private fun runs(block: JSONObject): String = buildString {
            val all = block.optJSONArray("r") ?: return@buildString
            for (i in 0 until all.length()) {
                val run = all.optJSONArray(i) ?: continue
                val flags = run.optInt(1)
                val link = web(run.optString(2))
                val tags = listOfNotNull("b".takeIf { flags and 1 != 0 }, "i".takeIf { flags and 2 != 0 }, "code".takeIf { flags and 4 != 0 })
                if (link != null) append("<a href=\"").append(safe(link)).append("\">")
                tags.forEach { append("<$it>") }
                append(safe(run.optString(0)).replace("\n", "<br/>"))
                tags.reversed().forEach { append("</$it>") }
                if (link != null) append("</a>")
            }
        }

        private fun tongue(of: String) = of.takeIf { it.matches(Regex("[a-zA-Z]{2,3}(-[a-zA-Z0-9]{2,8})*")) }.orEmpty()

        private fun page(title: String, lang: String, rtl: Boolean, body: String, more: String = "") =
            "<?xml version=\"1.0\" encoding=\"utf-8\"?>\n<!DOCTYPE html>\n<html xmlns=\"http://www.w3.org/1999/xhtml\" xmlns:epub=\"http://www.idpf.org/2007/ops\"" +
                (if (lang.isEmpty()) "" else " lang=\"$lang\" xml:lang=\"$lang\"") + (if (rtl) " dir=\"rtl\"" else "") +
                "><head><meta charset=\"utf-8\"/><title>${safe(title)}</title><link rel=\"stylesheet\" type=\"text/css\" href=\"book.css\"/>$more</head><body>$body</body></html>\n"

        private const val CSS = "body{margin:5%;line-height:1.5}h1{font-size:1.5em;line-height:1.25;margin:0 0 .4em}h2{font-size:1.15em;line-height:1.35;margin:1.4em 0 .4em}p{margin:0 0 .9em}.by{font-size:.85em;margin:0 0 1.5em}" +
            "div.pic{margin:1.2em 0;text-align:center;page-break-inside:avoid;break-inside:avoid}div.pic img{max-width:100%;height:auto}div.pic p{font-size:.8em;margin:.4em 0 0}blockquote{margin:0 0 .9em 1em;padding-left:.8em;border-left:2px solid #888}" +
            "pre{white-space:pre-wrap;font-size:.85em}.end{font-size:.85em;margin-top:2em}nav ol{list-style:none;margin:0;padding:0}nav li{margin:0 0 .9em}\n"

        private fun from(c: Chapter) = c.item.source.ifEmpty { c.article.optString("site") }.ifEmpty { runCatching { java.net.URL(c.item.url).host.removePrefix("www.") }.getOrDefault("") }
        private fun titleOf(c: Chapter) = c.article.optString("title").ifBlank { c.item.title }

        /** The whole file. [picture] brings a JPEG for an address, or null for a book without pictures. */
        fun write(to: OutputStream, title: String, now: Date, chapters: List<Chapter>, picture: ((String) -> ByteArray?)?) {
            val day = DateFormat.getDateInstance(DateFormat.LONG)
            val name = "$title, ${day.format(now)}"
            val id = "urn:uuid:${UUID.randomUUID()}"
            val zip = ZipOutputStream(to)
            fun put(path: String, bytes: ByteArray) { zip.putNextEntry(ZipEntry(path)); zip.write(bytes); zip.closeEntry() }
            // The type goes first and isn't packed: that is how a reader knows an e-book
            val type = TYPE.toByteArray()
            zip.putNextEntry(ZipEntry("mimetype").apply { method = ZipEntry.STORED; size = type.size.toLong(); compressedSize = size; crc = CRC32().apply { update(type) }.value })
            zip.write(type)
            zip.closeEntry()
            put("META-INF/container.xml", "<?xml version=\"1.0\" encoding=\"utf-8\"?>\n<container version=\"1.0\" xmlns=\"urn:oasis:names:tc:opendocument:xmlns:container\"><rootfiles><rootfile full-path=\"book/book.opf\" media-type=\"application/oebps-package+xml\"/></rootfiles></container>\n".toByteArray())
            put("book/book.css", CSS.toByteArray())
            val cover = runCatching { cover(title, day.format(now), chapters) }.getOrNull()
            if (cover != null) put("book/cover.jpg", cover)

            val files = ArrayList<String>()
            val got = HashMap<String, String?>()
            fun pictureAt(url: String): String? = if (picture == null || url.isEmpty()) null else got.getOrPut(url) {
                picture(url)?.let { bytes -> "p${files.size + 1}.jpg".also { files += it; put("book/$it", bytes) } }
            }
            chapters.forEachIndexed { i, c ->
                val blocks = c.article.optJSONArray("blocks")
                val body = StringBuilder("<h1>${safe(titleOf(c))}</h1>")
                val said = c.article.optLong("when").takeIf { it > 0 }?.let { day.format(Date(it)) }
                body.append("<p class=\"by\">${safe(listOfNotNull(from(c), c.article.optString("by").ifBlank { null }, said).filter { it.isNotBlank() }.distinct().joinToString(" · "))}</p>")
                var inList = false
                var shown = 0
                for (n in 0 until (blocks?.length() ?: 0)) {
                    val b = blocks!!.optJSONObject(n) ?: continue
                    val kind = b.optString("k")
                    if ((kind == "li") != inList) { inList = kind == "li"; body.append(if (inList) "<ul>" else "</ul>") }
                    when (kind) {
                        "img" -> if (shown < EACH_PICTURES) pictureAt(b.optString("u"))?.let { file ->
                            shown++
                            val says = b.optString("c")
                            body.append("<div class=\"pic\"><img src=\"$file\" alt=\"${safe(b.optString("a"))}\"/>${if (says.isBlank()) "" else "<p>${safe(says)}</p>"}</div>")
                        }
                        "h" -> body.append("<h2>${runs(b)}</h2>")
                        "q" -> body.append("<blockquote><p>${runs(b)}</p></blockquote>")
                        "li" -> body.append("<li>${runs(b)}</li>")
                        "pre" -> body.append("<pre>${runs(b).replace("<br/>", "\n")}</pre>")
                        else -> body.append("<p>${runs(b)}</p>")
                    }
                }
                if (inList) body.append("</ul>")
                web(c.item.url)?.let { body.append("<p class=\"end\"><a href=\"${safe(it)}\">Read it on ${safe(from(c).ifEmpty { "the web" })}</a></p>") }
                put("book/s${i + 1}.xhtml", page(titleOf(c), tongue(c.article.optString("lang")), c.article.optBoolean("rtl"), body.toString()).toByteArray())
            }
            val list = chapters.withIndex().joinToString("") { (i, c) -> "<li><a href=\"s${i + 1}.xhtml\">${safe(titleOf(c))}</a></li>" }
            put("book/contents.xhtml", page("Contents", "en", false, "<nav epub:type=\"toc\" id=\"toc\"><h1>${safe(name)}</h1><ol>$list</ol></nav>").toByteArray())
            // For older readers
            put("book/toc.ncx", ("<?xml version=\"1.0\" encoding=\"utf-8\"?>\n<ncx xmlns=\"http://www.daisy.org/z3986/2005/ncx/\" version=\"2005-1\"><head><meta name=\"dtb:uid\" content=\"$id\"/><meta name=\"dtb:depth\" content=\"1\"/><meta name=\"dtb:totalPageCount\" content=\"0\"/><meta name=\"dtb:maxPageNumber\" content=\"0\"/></head><docTitle><text>${safe(name)}</text></docTitle><navMap>" +
                chapters.withIndex().joinToString("") { (i, c) -> "<navPoint id=\"n${i + 1}\" playOrder=\"${i + 1}\"><navLabel><text>${safe(titleOf(c))}</text></navLabel><content src=\"s${i + 1}.xhtml\"/></navPoint>" } + "</navMap></ncx>\n").toByteArray())
            val lang = chapters.map { tongue(it.article.optString("lang")) }.filter { it.isNotEmpty() }.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key ?: "en"
            val stamp = java.time.Instant.ofEpochMilli(now.time).truncatedTo(java.time.temporal.ChronoUnit.SECONDS)
            put("book/book.opf", ("<?xml version=\"1.0\" encoding=\"utf-8\"?>\n<package xmlns=\"http://www.idpf.org/2007/opf\" version=\"3.0\" unique-identifier=\"id\"><metadata xmlns:dc=\"http://purl.org/dc/elements/1.1/\"><dc:identifier id=\"id\">$id</dc:identifier><dc:title>${safe(name)}</dc:title><dc:language>$lang</dc:language><dc:creator>${safe(chapters.map(::from).filter { it.isNotEmpty() }.distinct().let { s -> s.take(3).joinToString(", ") + if (s.size > 3) " and ${s.size - 3} more" else "" }.ifEmpty { "Read later" })}</dc:creator><dc:date>$stamp</dc:date><meta property=\"dcterms:modified\">$stamp</meta>" +
                (if (cover != null) "<meta name=\"cover\" content=\"cover\"/>" else "") + "</metadata><manifest><item id=\"contents\" href=\"contents.xhtml\" media-type=\"application/xhtml+xml\" properties=\"nav\"/><item id=\"ncx\" href=\"toc.ncx\" media-type=\"application/x-dtbncx+xml\"/><item id=\"css\" href=\"book.css\" media-type=\"text/css\"/>" +
                (if (cover != null) "<item id=\"cover\" href=\"cover.jpg\" media-type=\"image/jpeg\" properties=\"cover-image\"/>" else "") +
                chapters.indices.joinToString("") { "<item id=\"s${it + 1}\" href=\"s${it + 1}.xhtml\" media-type=\"application/xhtml+xml\"/>" } + files.withIndex().joinToString("") { (i, f) -> "<item id=\"p${i + 1}\" href=\"$f\" media-type=\"image/jpeg\"/>" } +
                "</manifest><spine toc=\"ncx\"><itemref idref=\"contents\"/>" + chapters.indices.joinToString("") { "<itemref idref=\"s${it + 1}\"/>" } + "</spine></package>\n").toByteArray())
            zip.finish()
        }

        /** Plain and black, with what is in it, so that it can be told from the others on a shelf. */
        private fun cover(title: String, day: String, chapters: List<Chapter>): ByteArray? {
            val w = 1000
            val to = Bitmap.createBitmap(w, 1500, Bitmap.Config.ARGB_8888)
            val at = Canvas(to)
            at.drawColor(Color.BLACK)
            fun ink(size: Float, color: Int, bold: Boolean) = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = size; this.color = color; typeface = Typeface.create(Typeface.SANS_SERIF, if (bold) Typeface.BOLD else Typeface.NORMAL) }
            fun cut(text: String, p: Paint) = if (p.measureText(text) <= w - 180) text else text.take(p.breakText(text, true, w - 220f, null)).trimEnd() + "…"
            val big = ink(112f, Color.WHITE, true).also { while (it.measureText(title) > w - 180 && it.textSize > 56f) it.textSize -= 4f }
            at.drawText(cut(title, big), 90f, 330f, big)
            at.drawRect(90f, 380f, 250f, 390f, Paint().apply { color = 0xFF8AB4F8.toInt() })
            at.drawText(day, 90f, 470f, ink(46f, 0xFFBDC1C6.toInt(), false))
            at.drawText(if (chapters.size == 1) "1 story" else "${chapters.size} stories", 90f, 535f, ink(46f, 0xFFBDC1C6.toInt(), false))
            val names = chapters.map(::from).filter { it.isNotEmpty() }.distinct()
            val small = ink(40f, 0xFF9AA0A6.toInt(), false)
            (names.take(8) + listOfNotNull(if (names.size > 8) "and ${names.size - 8} more" else null)).forEachIndexed { i, n -> at.drawText(cut(n, small), 90f, 900f + i * 62, small) }
            val out = ByteArrayOutputStream()
            to.compress(Bitmap.CompressFormat.JPEG, 88, out)
            to.recycle()
            return out.toByteArray().takeIf { Offline.typeOf(it) == "image/jpeg" }
        }
    }
}
