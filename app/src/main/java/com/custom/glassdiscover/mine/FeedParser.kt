package com.custom.glassdiscover.mine

import android.text.Html
import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import java.io.ByteArrayInputStream
import java.net.URL
import java.text.SimpleDateFormat
import java.time.OffsetDateTime
import java.util.Locale

/** [rough]: the time comes from words like "3 days ago". [sound]: the episode itself, when it is a podcast.
 * [whole]: the picture is all there is, like in a web comic, and [caption] is what its site shows when you point at it.
 * [words]: what the feed says besides the headline, as it came, for [People]. */
class Story(val title: String, val link: String, val image: String?, val time: Long, val rough: Boolean = false, val source: String = "", val sound: String = "", val seconds: Int = 0, val whole: Boolean = false, val caption: String = "", val words: String = "")
/** [language]: what the feed says that it's written in. */
class ParsedFeed(val title: String, val stories: List<Story>, val language: String = "")

/** Reads RSS, RDF and Atom. Everything in a feed is only text, links and picture addresses to us. */
object FeedParser {
    private const val MAX_STORIES = 60
    private val PICTURE = Regex("""<img\b[^>]*?\bsrc\s*=\s*["']([^"']+)["'][^>]*>""", RegexOption.IGNORE_CASE)
    private val ANY_PICTURE = Regex("<img\\b[^>]*>", RegexOption.IGNORE_CASE)
    private val TITLE = Regex("\\btitle\\s*=\\s*([\"'])(.*?)\\1", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val TINY = Regex("""\b(width|height)\s*=\s*["']?[0-9]{1,2}["'\s>]""", RegexOption.IGNORE_CASE)

    private val KNOWN_LETTERS = Regex("(utf-?8|us-ascii|ascii|iso-8859-\\d+|latin-?1|windows-\\d+|(x-)?s(hift[_-]?)?jis|windows-31j|ms932|euc-\\w+|iso-2022-\\w+|gb\\w+|big5\\w*|koi8-\\w)", RegexOption.IGNORE_CASE)

    /**
     * A page may define its own abbreviations at the top, and those can be built to unfold into
     * gigabytes. Feeds don't need them, so that part is blanked out before anything reads it.
     */
    internal fun withoutDefinitions(body: ByteArray): ByteArray? {
        val text = String(body, Charsets.ISO_8859_1)
        if (text.take(200).contains('\u0000')) return null
        val named = Regex("^\\s*(?:\u00EF\u00BB\u00BF)?\\s*<\\?xml[^>]*encoding\\s*=\\s*[\"']([^\"']+)").find(text)?.groupValues?.get(1)
        if (named != null && !KNOWN_LETTERS.matches(named)) return null
        if (!text.contains("<!ENTITY", ignoreCase = true)) return body
        val from = text.indexOf("<!DOCTYPE", ignoreCase = true)
        val to = if (from < 0) -1 else text.indexOf("]", text.lastIndexOf("<!ENTITY", ignoreCase = true)).let { if (it < 0) -1 else text.indexOf('>', it) }
        if (from < 0 || to < 0) return null
        return body.copyOf().also { java.util.Arrays.fill(it, from, to + 1, ' '.code.toByte()) }
    }

    fun parse(raw: ByteArray, type: String, address: String): ParsedFeed? = runCatching {
        val body = withoutDefinitions(raw) ?: return null
        val xml = Xml.newPullParser()
        xml.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, true)
        runCatching { xml.setFeature("http://xmlpull.org/v1/doc/features.html#relaxed", true) }
        // Some feeds start with blank lines, which XML does not allow
        val start = body.indexOfFirst { it == '<'.code.toByte() }.coerceAtLeast(0)
        val skipped = if (body.take(start).all { it in 0..32 }) start else 0
        val charset = Regex("charset=\"?([\\w-]+)", RegexOption.IGNORE_CASE).find(type)?.groupValues?.get(1)?.takeIf(KNOWN_LETTERS::matches)
        xml.setInput(ByteArrayInputStream(body, skipped, body.size - skipped), charset)
        read(xml, address)
    }.getOrNull()

    private fun read(xml: XmlPullParser, address: String): ParsedFeed? {
        var feedTitle = ""
        var feedImage = ""
        var language = ""
        var isFeed = false
        val stories = mutableListOf<Story>()
        // A feed that breaks off or goes wrong halfway still gives the stories before that
        runCatching {
            while (xml.next() != XmlPullParser.END_DOCUMENT && stories.size < MAX_STORIES) {
                if (xml.eventType != XmlPullParser.START_TAG) continue
                when (xml.name.lowercase()) {
                    "rss", "rdf", "feed" -> { isFeed = true; language = xml.getAttributeValue("http://www.w3.org/XML/1998/namespace", "lang").orEmpty() }
                    "language" -> if (isFeed) language = text(xml).trim()
                    "html" -> return null
                    "image" -> {
                        xml.getAttributeValue(null, "href")?.let { feedImage = it }
                        val inside = text(xml) // has a title of its own
                        if (feedImage.isEmpty()) feedImage = Regex("https?://\\S+\\.(jpe?g|png|webp)\\S*", RegexOption.IGNORE_CASE).find(inside)?.value.orEmpty()
                    }
                    "textinput" -> text(xml)
                    "title" -> if (isFeed && feedTitle.isEmpty()) feedTitle = plain(text(xml))
                    "item", "entry" -> if (isFeed) story(xml, address)?.let(stories::add) else return null
                }
            }
        }
        if (!isFeed) return null
        // Many shows have one picture for all their episodes
        val usual = secure(web(feedImage, address).takeIf { feedImage.isNotEmpty() })
        return ParsedFeed(feedTitle.take(80), stories.map { if (it.sound.isEmpty() || it.image != null || usual == null) it else Story(it.title, it.link, usual, it.time, it.rough, it.source, it.sound, it.seconds, words = it.words) }, language.take(12))
    }

    private fun story(xml: XmlPullParser, address: String): Story? {
        val depth = xml.depth
        var title = ""
        var link = ""
        var guid = ""
        var time = 0L
        var image: String? = null
        var html = ""
        var source = ""
        var sound = ""
        var seconds = 0
        var adult = false
        while (!(xml.next() == XmlPullParser.END_TAG && xml.depth == depth)) {
            if (xml.eventType == XmlPullParser.END_DOCUMENT) return null
            if (xml.eventType != XmlPullParser.START_TAG) continue
            val media = xml.namespace.orEmpty().contains("search.yahoo.com/mrss")
            when (xml.name.lowercase()) {
                "title" -> if (!media || title.isEmpty()) title = text(xml).ifBlank { title }
                "link" -> {
                    val href = xml.getAttributeValue(null, "href")
                    val rel = xml.getAttributeValue(null, "rel")
                    if (href == null) link = text(xml).trim().ifEmpty { link }
                    else if (rel == null || rel == "alternate") link = href.trim()
                    else if (rel == "enclosure" && xml.getAttributeValue(null, "type").orEmpty().startsWith("image/")) image = image ?: href
                }
                "guid" -> {
                    val permanent = xml.getAttributeValue(null, "isPermaLink") != "false"
                    val value = text(xml).trim()
                    if (permanent) guid = value
                }
                "pubdate", "published", "date" -> time = date(text(xml)).takeIf { it > 0 } ?: time
                "updated" -> { val at = date(text(xml)); if (time == 0L) time = at }
                // Who wrote it, in feeds that collect from many sites
                "source" -> source = plain(text(xml)).take(60)
                "image" -> { val href = xml.getAttributeValue(null, "href").orEmpty(); val at = text(xml).trim().ifEmpty { href }; if (at.startsWith("http")) image = image ?: at }
                "thumbnail" -> image = image ?: xml.getAttributeValue(null, "url")
                "content" -> {
                    if (media) {
                        val url = xml.getAttributeValue(null, "url")
                        val kind = xml.getAttributeValue(null, "type").orEmpty() + xml.getAttributeValue(null, "medium").orEmpty()
                        if (url != null && kind.startsWith("image")) image = image ?: url
                    } else html += text(xml)
                }
                // What is said about a picture isn't what the story says
                "encoded", "description", "summary" -> text(xml).let { if (!media && html.length < 200_000) html += it }
                "rating" -> if (media && text(xml).trim() == "adult") adult = true
                "duration" -> seconds = seconds(text(xml))
                "enclosure" -> if (sound.isEmpty() && isSound(xml.getAttributeValue(null, "type").orEmpty(), xml.getAttributeValue(null, "url").orEmpty())) sound = xml.getAttributeValue(null, "url").orEmpty().trim()
                    else if (xml.getAttributeValue(null, "type").orEmpty().startsWith("image/")) image = image ?: xml.getAttributeValue(null, "url")
            }
        }
        val heard = if (sound.isEmpty()) "" else secure(web(sound, address)).orEmpty().takeIf(Net::allowed).orEmpty()
        val target = web(link.ifEmpty { guid }, address)?.takeIf { link.isNotEmpty() || guid.startsWith("http") } ?: heard.ifEmpty { null } ?: return null
        val picture = if (adult) null else image ?: PICTURE.findAll(html).firstOrNull { !TINY.containsMatchIn(it.value) }?.groupValues?.get(1)
        val name = plain(title).ifEmpty { plain(html).take(120) }
        if (name.isEmpty()) return null
        // Nothing but one picture: that is the story, so it is never cut to fit
        val drawn = if (heard.isEmpty() && html.length < 4_000) ANY_PICTURE.findAll(html).toList().singleOrNull()?.value else null
        val whole = drawn != null && picture != null && plain(html.replace(ANY_PICTURE, " ")).isEmpty()
        val caption = if (whole) TITLE.find(drawn!!)?.let { plain(it.groupValues[2]) }.orEmpty() else ""
        return Story(name.take(300), target, picture?.let { secure(web(plain(it), address)) }, time, source = source, sound = heard, seconds = seconds, whole = whole, caption = caption.take(600), words = html.take(6_000))
    }

    private fun isSound(type: String, url: String) = type.startsWith("audio/") || type.isEmpty() && Regex("\\.(mp3|m4a|aac|ogg|opus)(\\?|$)", RegexOption.IGNORE_CASE).containsMatchIn(url)

    /** "1:02:03", "62:03" or "3723". */
    fun seconds(text: String): Int {
        val parts = text.trim().split(':').map { it.trim().substringBefore('.').toIntOrNull() ?: return 0 }
        if (parts.size > 3 || parts.any { it < 0 }) return 0
        return parts.fold(0L) { all, part -> all * 60 + part }.takeIf { it < 200_000 }?.toInt() ?: 0
    }

    /** All text inside the element, also when it holds more elements, and moves to its end. */
    private fun text(xml: XmlPullParser): String {
        val depth = xml.depth
        val out = StringBuilder()
        while (true) {
            when (xml.next()) {
                XmlPullParser.TEXT -> if (out.length < 400_000) out.append(xml.text)
                XmlPullParser.END_TAG -> if (xml.depth <= depth) return out.toString()
                XmlPullParser.START_TAG -> if (xml.name.equals("img", true)) {
                    out.append("<img src=\"").append(xml.getAttributeValue(null, "src").orEmpty()).append("\">")
                }
                XmlPullParser.END_DOCUMENT -> return out.toString()
            }
        }
    }

    fun plain(text: String): String =
        Html.fromHtml(text.trim(), Html.FROM_HTML_MODE_COMPACT).toString().replace('\uFFFC', ' ').replace(Regex("[\\s\u00A0\u200B\uFEFF]+"), " ").trim()

    private fun web(link: String, address: String): String? =
        runCatching { URL(URL(address), link).toString() }.getOrNull()
            ?.takeIf { it.length < 2_000 && (it.startsWith("https://", true) || it.startsWith("http://", true)) }

    private fun secure(link: String?): String? = link?.replaceFirst(Regex("^http://", RegexOption.IGNORE_CASE), "https://")

    private val PATTERNS = listOf(
        "EEE, d MMM yyyy HH:mm:ss Z", "EEE, d MMM yyyy HH:mm:ss zzz", "EEE, d MMM yyyy HH:mm Z", "EEE, d MMM yyyy HH:mm zzz",
        "d MMM yyyy HH:mm:ss Z", "d MMM yyyy HH:mm:ss zzz", "d MMM yyyy HH:mm Z", "yyyy-MM-dd'T'HH:mm:ssZ", "yyyy-MM-dd HH:mm:ss Z", "yyyy-MM-dd"
    )

    fun date(text: String): Long {
        val value = text.trim()
        if (value.isEmpty()) return 0
        runCatching { return OffsetDateTime.parse(value).toInstant().toEpochMilli() }
        PATTERNS.forEach { pattern ->
            runCatching { SimpleDateFormat(pattern, Locale.US).apply { isLenient = false }.parse(value)?.let { return it.time } }
        }
        return 0
    }
}
