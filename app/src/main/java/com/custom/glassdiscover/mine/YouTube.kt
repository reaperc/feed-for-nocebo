package com.custom.glassdiscover.mine

import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener

/**
 * Finds a YouTube channel and its newest videos. YouTube has a feed for each channel, but that
 * service often stops for minutes or hours, so the channel's own page is the second way.
 */
object YouTube {
    class Page(val id: String?, val title: String, val videos: List<Story>)

    const val CHANNEL_FEED = "https://www.youtube.com/feeds/videos.xml?channel_id="
    const val LIST_FEED = "https://www.youtube.com/feeds/videos.xml?playlist_id="
    private const val ID = "(UC[\\w-]{22})"

    fun channelIn(feed: String): String? = Regex("[?&]channel_id=$ID").find(feed)?.groupValues?.get(1)
    /** One video. [tall]: made for an upright phone. [start]: the second to start at. */
    class Video(val id: String, val tall: Boolean, val start: Int) {
        val link: String get() = if (tall) "https://www.youtube.com/shorts/$id" else "https://www.youtube.com/watch?v=$id" + if (start > 0) "&t=${start}s" else ""
    }

    /** The video behind a link, or null for a channel, a list, music, or another site. */
    fun video(link: Uri): Video? {
        if (link.scheme != "https" && link.scheme != "http") return null
        val host = link.host.orEmpty().lowercase()
        val path = link.pathSegments
        val id = when (host) {
            "youtu.be" -> path.firstOrNull()
            "youtube.com", "www.youtube.com", "m.youtube.com", "www.youtube-nocookie.com" -> when (path.firstOrNull()) {
                "watch" -> link.getQueryParameter("v")
                "shorts", "live", "embed", "v" -> path.getOrNull(1)
                else -> null
            }
            else -> null
        } ?: return null
        if (!id.matches(Regex("[A-Za-z0-9_-]{11}"))) return null
        val at = Regex("^(?:(\\d{1,3})h)?(?:(\\d{1,4})m)?(?:(\\d{1,6})s?)?$").find((link.getQueryParameter("t") ?: link.getQueryParameter("start")).orEmpty())
        val start = at?.groupValues?.drop(1)?.map { it.toIntOrNull() ?: 0 }?.let { (h, m, s) -> h * 3600 + m * 60 + s } ?: 0
        return Video(id, path.firstOrNull() == "shorts", start)
    }

    fun isVideo(link: String): Boolean = video(Uri.parse(link)) != null

    fun videosPage(id: String) = "https://www.youtube.com/channel/$id/videos?hl=en"

    /** The page or feed to read for what was typed, or null when that isn't about YouTube. */
    fun address(typed: String): String? {
        val text = typed.trim().replace('\uFF20', '@').replace(Regex("^@\\s+"), "@")
        if (text.matches(Regex(ID))) return videosPage(text)
        Regex("^@([^\\s/?#@]{1,60})/?$").find(text)?.let { return handlePage(it.groupValues[1]) }
        val link = Regex("^(?:https?://)?(?:www\\.|m\\.|music\\.)?(youtube\\.com|youtu\\.be)(/.*)?$", RegexOption.IGNORE_CASE).find(text) ?: return null
        val path = link.groupValues[2]
        if (link.groupValues[1].equals("youtu.be", true)) return "https://www.youtube.com/watch?v=" + path.trim('/').substringBefore('?').substringBefore('/')
        if (path.startsWith("/feeds/videos.xml")) return "https://www.youtube.com$path"
        Regex("[?&]list=((?:PL|UU)[\\w-]+)").find(path)?.let { return LIST_FEED + it.groupValues[1] }
        Regex("^/channel/$ID").find(path)?.let { return videosPage(it.groupValues[1]) }
        Regex("^/@([^/?#]+)").find(path)?.let { return handlePage(Uri.decode(it.groupValues[1])) }
        Regex("^/(c|user)/([^/?#]+)").find(path)?.let { return "https://www.youtube.com/${it.groupValues[1]}/${it.groupValues[2]}/videos?hl=en" }
        Regex("^/(watch\\?.*v=[\\w-]+|shorts/[\\w-]+|live/[\\w-]+)").find(path)?.let { return "https://www.youtube.com/" + it.groupValues[1] }
        return "https://www.youtube.com$path"
    }

    private fun handlePage(name: String) = "https://www.youtube.com/@${Uri.encode(name, ".-_")}/videos?hl=en"

    fun read(html: String): Page {
        val data = initialData(html)
        val about = data?.optJSONObject("metadata")?.optJSONObject("channelMetadataRenderer")
        val plain = unescape(html)
        val id = about?.optString("externalId")?.takeIf { it.matches(Regex(ID)) } ?: PLACES.firstNotNullOfOrNull { it.find(plain)?.groupValues?.get(1) } ?: onlyOne(plain)
        val title = about?.optString("title").orEmpty()
            .ifEmpty { Regex("<meta[^>]+property=[\"']og:title[\"'][^>]+content=[\"']([^\"']+)").find(html)?.groupValues?.get(1).orEmpty() }
            .ifEmpty { Regex("\"ownerChannelName\"\\s*:\\s*\"([^\"]+)").find(plain)?.groupValues?.get(1).orEmpty() }
        val videos = ArrayList<Story>()
        // Only on the channel's own page; next to a single video there are other people's
        if (about != null) data.let { collect(it, videos, 0) }
        return Page(id, FeedParser.plain(title).removeSuffix(" - YouTube").take(80), videos.distinctBy { it.link }.take(30))
    }

    // Each place that names the channel the page is about, the surest first
    private val PLACES = listOf(
        "\"externalId\"\\s*:\\s*\"$ID\"", "<link[^>]+rel=[\"']?canonical[\"']?[^>]+/channel/$ID", "<meta[^>]+og:url[^>]+/channel/$ID",
        "itemprop=[\"']?(?:identifier|channelId)[\"']?[^>]+content=[\"']?$ID", "feeds/videos\\.xml\\?channel_id=$ID", "\"externalChannelId\"\\s*:\\s*\"$ID\"",
        "\"urlCanonical\"\\s*:\\s*\"[^\"]*/channel/$ID"
    ).map { Regex(it, RegexOption.IGNORE_CASE) }

    /** With no such place, an ID counts only when it's the only one on the page. */
    private fun onlyOne(text: String): String? =
        Regex("\"(?:channelId|browseId)\"\\s*:\\s*\"$ID\"").findAll(text).map { it.groupValues[1] }.distinct().take(2).toList().singleOrNull()

    /** The page's own data: plain on the desktop site, and written as \x22 and the like on the mobile site. */
    private fun initialData(html: String): JSONObject? {
        Regex("ytInitialData[\"']?\\]?\\s*=\\s*").findAll(html).forEach { at ->
            val from = at.range.last + 1
            val text = when (html.getOrNull(from)) {
                '{' -> html.substring(from)
                '\'', '"' -> {
                    var end = from + 1
                    while (end < html.length && html[end] != html[from]) end += if (html[end] == '\\') 2 else 1
                    unescape(html.substring(from + 1, end.coerceAtMost(html.length)))
                }
                else -> return@forEach
            }
            runCatching { (JSONTokener(text).nextValue() as? JSONObject)?.let { return it } }
        }
        return null
    }

    private fun unescape(text: String): String {
        if (!text.contains("\\x") && !text.contains("\\u00") && !text.contains("\\/")) return text
        return Regex("\\\\(?:x([0-9a-fA-F]{2})|u00([0-9a-fA-F]{2})|([/\\\\]))").replace(text) { m ->
            val code = m.groupValues[1].ifEmpty { m.groupValues[2] }
            if (code.isEmpty()) m.groupValues[3] else code.toInt(16).toChar().toString()
        }
    }

    // YouTube changes the names around a video now and then, so look for the video itself anywhere
    private fun collect(node: Any?, into: MutableList<Story>, depth: Int) {
        if (depth > 40 || into.size >= 60) return
        when (node) {
            is JSONArray -> for (i in 0 until node.length()) collect(node.opt(i), into, depth + 1)
            is JSONObject -> {
                val id = node.optString("videoId").ifEmpty { if (node.optString("contentType").contains("VIDEO")) node.optString("contentId") else "" }
                val title = words(node.opt("title")).ifEmpty { words(node.opt("headline")) }
                    .ifEmpty { words(node.optJSONObject("metadata")?.optJSONObject("lockupMetadataViewModel")?.opt("title")) }
                if (id.matches(Regex("[\\w-]{11}")) && title.isNotEmpty()) {
                    val ago = AGO.find(node.toString())
                    val time = ago?.let { System.currentTimeMillis() - it.groupValues[1].toLong() * LENGTH.getValue(it.groupValues[2]) - into.size * 1000L } ?: 0L
                    into.add(Story(title.take(300), "https://www.youtube.com/watch?v=$id", "https://i.ytimg.com/vi/$id/hqdefault.jpg", time, rough = true))
                } else {
                    node.keys().forEach { collect(node.opt(it), into, depth + 1) }
                }
            }
        }
    }

    private fun words(node: Any?): String = when (node) {
        is String -> node
        is JSONObject -> node.optString("simpleText").ifEmpty { node.optString("content") }.ifEmpty {
            node.optJSONArray("runs")?.let { runs -> (0 until runs.length()).joinToString("") { runs.optJSONObject(it)?.optString("text").orEmpty() } }.orEmpty()
        }
        else -> ""
    }.trim()

    private val LENGTH = mapOf("second" to 1000L, "minute" to 60_000L, "hour" to 3_600_000L, "day" to 86_400_000L, "week" to 604_800_000L, "month" to 2_592_000_000L, "year" to 31_536_000_000L)
    private val AGO = Regex("(\\d{1,3}) (second|minute|hour|day|week|month|year)s? ago")
}
