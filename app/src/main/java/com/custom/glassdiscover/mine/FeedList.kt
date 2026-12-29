package com.custom.glassdiscover.mine

import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.io.StringWriter

/**
 * A list of feeds in the form that feed readers pass on to each other (OPML). A file that comes in may be anything,
 * so only addresses of feeds on the internet, their names, and the names of folders are taken from it.
 */
object FeedList {
    const val FILE_NAME = "${com.custom.glassdiscover.bridge.Launcher.FILES}-feeds.opml"
    private const val MOST_BYTES = 3_000_000
    private const val MOST_FEEDS = 2_000

    /** [reddit]: how many were left out because Reddit ended its feeds. */
    class Found(val feeds: List<MySites.Feed>, val reddit: Int)

    /** Null when it isn't such a list. */
    fun read(input: InputStream): Found? {
        val body = input.use { from ->
            val out = java.io.ByteArrayOutputStream()
            val part = ByteArray(16_384)
            while (true) {
                val n = from.read(part)
                if (n < 0) break
                out.write(part, 0, n)
                if (out.size() > MOST_BYTES) return null
            }
            FeedParser.withoutDefinitions(out.toByteArray()) ?: return null
        }
        val xml = Xml.newPullParser()
        runCatching { xml.setFeature("http://xmlpull.org/v1/doc/features.html#relaxed", true) }
        val start = body.indexOfFirst { it == '<'.code.toByte() }
        if (start < 0) return null
        val feeds = LinkedHashMap<String, MySites.Feed>()
        val folders = ArrayList<Pair<Int, String>>()
        var ours = false
        var reddit = 0
        try {
            xml.setInput(ByteArrayInputStream(body, start, body.size - start), null)
            while (xml.next() != XmlPullParser.END_DOCUMENT && feeds.size < MOST_FEEDS) {
                if (xml.eventType == XmlPullParser.END_TAG) {
                    if (folders.isNotEmpty() && folders.last().first == xml.depth) folders.removeAt(folders.size - 1)
                    continue
                }
                if (xml.eventType != XmlPullParser.START_TAG) continue
                val name = xml.name.orEmpty().lowercase()
                if (name == "opml") ours = true
                if (name != "outline") continue
                val said = (0 until xml.attributeCount).associate { xml.getAttributeName(it).lowercase() to xml.getAttributeValue(it).orEmpty() }
                val title = words(said["title"].orEmpty().ifBlank { said["text"].orEmpty() }, 80)
                val address = said["xmlurl"].orEmpty().trim().replaceFirst(Regex("^(http|feed)://", RegexOption.IGNORE_CASE), "https://")
                if (address.isEmpty()) {
                    if (folders.size < 50) folders.add(xml.depth to title)
                    continue
                }
                if (address.length >= 2_000 || !Net.allowed(address)) continue
                val host = java.net.URL(address).host.lowercase()
                if (host == "reddit.com" || host.endsWith(".reddit.com")) { reddit++; continue }
                feeds.getOrPut(address) { MySites.Feed(address, title, MySites.groupName(folders.lastOrNull { it.second.isNotEmpty() }?.second.orEmpty())) }
            }
        } catch (_: Exception) {
            // What was read before it broke off still counts
        }
        return if (ours) Found(feeds.values.toList(), reddit) else null
    }

    fun write(sites: List<MySites.Site>): String {
        val out = StringWriter()
        Xml.newSerializer().apply {
            setOutput(out)
            startDocument("UTF-8", true)
            startTag(null, "opml").attribute(null, "version", "2.0")
            startTag(null, "head").startTag(null, "title").text("My feed").endTag(null, "title").endTag(null, "head")
            startTag(null, "body")
            fun one(site: MySites.Site) {
                startTag(null, "outline").attribute(null, "type", "rss").attribute(null, "text", clean(site.title)).attribute(null, "title", clean(site.title)).attribute(null, "xmlUrl", site.feed).endTag(null, "outline")
            }
            sites.filter { it.group.isEmpty() }.forEach(::one)
            sites.filter { it.group.isNotEmpty() }.groupBy { it.group }.forEach { (group, inside) ->
                startTag(null, "outline").attribute(null, "text", clean(group)).attribute(null, "title", clean(group))
                inside.forEach(::one)
                endTag(null, "outline")
            }
            endTag(null, "body").endTag(null, "opml").endDocument()
        }
        return out.toString()
    }

    /** Without the few characters that XML can't hold. */
    private fun clean(text: String) = text.filter { it >= ' ' && !it.isSurrogate() && it < '\uFFFE' }

    private fun words(text: String, most: Int) = text.replace(Regex("[\\s\\p{Cntrl}]+"), " ").trim().take(most)
}
