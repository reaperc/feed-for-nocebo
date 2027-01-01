package com.custom.glassdiscover.web

import android.net.Uri
import com.custom.glassdiscover.mine.FeedParser
import com.custom.glassdiscover.mine.Keywords
import com.custom.glassdiscover.mine.Net
import com.custom.glassdiscover.mine.YouTube
import org.json.JSONObject

/**
 * A story that another app shared, such as the Google app. Mostly that is a headline and a short link that leads to the
 * article. Any app can send anything here, so all of it is only text until the person presses something.
 */
class SharedStory(val title: String, val link: String, val source: String = "", val image: String = "", val topics: List<String> = emptyList(), /** Where its site or channel is found. */ val home: String = "") {
    companion object {
        private val LINK = Regex("https?://[^\\s\"<>\\\\]+", RegexOption.IGNORE_CASE)
        private const val MOST_TOPICS = 4

        /** What was sent, without asking anyone. Null when there is nothing in it. */
        fun read(text: String?, subject: String?): SharedStory? {
            val all = text.orEmpty().take(4_000)
            val link = LINK.find(all)?.value?.trimEnd('.', ',', ')', ']', '\'', '\u201D', '\u2019', '!', ';').orEmpty().take(2_900)
            val said = clean(all.replace(LINK, " "))
            val name = clean(subject.orEmpty())
            // Some send a sentence of their own around it. The subject is the headline then
            val title = if (link.isEmpty()) said.ifEmpty { name } else if (name.length > 8) name else said
            if (link.isEmpty() && title.isEmpty()) return null
            val to = if (link.isEmpty()) "" else open(link)
            return SharedStory(title, to, hostOf(to), topics = ideas(title, emptyList(), ""), home = homeOf(to))
        }

        private fun clean(text: String) = text.replace(Regex("[\\s\\p{Cntrl}]+"), " ").trim().trim('"', '\u201C', '\u201D', '-', '|', ' ').take(300).trim()

        /** The address inside one of Google's own that only leads on. */
        private fun open(link: String): String {
            val uri = Uri.parse(link)
            val host = uri.host?.lowercase().orEmpty().removePrefix("www.")
            val inside = when {
                !host.matches(Regex("google\\.[a-z.]{2,6}")) -> null
                uri.path == "/url" -> uri.getQueryParameter("q") ?: uri.getQueryParameter("url")
                uri.path.orEmpty().startsWith("/amp/s/") -> "https://" + uri.path!!.removePrefix("/amp/s/")
                else -> null
            }?.takeIf { it.matches(Regex("https?://\\S{4,2900}")) }
            return (inside ?: link).substringBefore("#:~:").removeSuffix("#")
        }

        fun hostOf(link: String): String = runCatching { java.net.URL(link).host.lowercase() }.getOrDefault("").replace(Regex("^(www|m|amp)\\.(?=.+\\.)"), "")
        private fun homeOf(link: String): String = if (YouTube.isVideo(link)) "" else runCatching { "https://" + java.net.URL(link).host.lowercase() }.getOrDefault("")

        /**
         * With what the article's own page says about itself: its real address, headline, picture and subjects. The text
         * isn't read. Asks the site, so not on the screen's own thread. What the page doesn't say stays as it was sent.
         */
        fun lookUp(from: SharedStory): SharedStory {
            if (from.link.isEmpty()) return from
            YouTube.video(Uri.parse(from.link))?.let { return video(from, it) }
            val answer = runCatching { Net.get(from.link.replaceFirst(Regex("^http://", RegexOption.IGNORE_CASE), "https://")) }.getOrNull() ?: return from
            // One of Google's that didn't lead on: nothing to learn from that page
            val link = if (ArticleFinder.leadsOn(Uri.parse(answer.url))) from.link else answer.url.substringBefore("#")
            if (ArticleFinder.leadsOn(Uri.parse(link))) return from
            val html = if (answer.code == 200 && (answer.type.isEmpty() || answer.type.contains("html", ignoreCase = true))) String(answer.body, 0, minOf(answer.body.size, 600_000), Charsets.UTF_8) else ""
            val meta = metas(html)
            val title = clean(meta["og:title"] ?: meta["twitter:title"] ?: "").ifEmpty { from.title }
            val source = clean(meta["og:site_name"] ?: "").take(60).ifEmpty { hostOf(link) }
            val image = meta["og:image:secure_url"] ?: meta["og:image"] ?: ""
            val tags = (meta["news_keywords"] ?: meta["article:tag"] ?: meta["keywords"] ?: "").split(',', ';').map(::clean)
            return SharedStory(title, link, source, image.takeIf { it.matches(Regex("https://\\S{4,1900}")) }.orEmpty(), ideas(title, tags, source), homeOf(link))
        }

        /** YouTube says in a few words whose video it is. */
        private fun video(from: SharedStory, video: YouTube.Video): SharedStory {
            val told = runCatching { Net.get("https://www.youtube.com/oembed?format=json&url=" + Uri.encode("https://www.youtube.com/watch?v=" + video.id)) }.getOrNull()?.takeIf { it.code == 200 }
                ?.let { runCatching { JSONObject(String(it.body, Charsets.UTF_8)) }.getOrNull() }
            val title = clean(told?.optString("title").orEmpty()).ifEmpty { from.title }
            val name = clean(told?.optString("author_name").orEmpty())
            val home = told?.optString("author_url").orEmpty().takeIf { it.matches(Regex("https://www\\.youtube\\.com/\\S{2,200}")) }.orEmpty()
            return SharedStory(title, video.link, name.ifEmpty { "YouTube" }, "https://i.ytimg.com/vi/${video.id}/hqdefault.jpg", ideas(title, emptyList(), name), home)
        }

        private val META = Regex("<meta\\b[^>]{5,3000}>", RegexOption.IGNORE_CASE)
        private val NAME = Regex("\\b(?:property|name)\\s*=\\s*(?:\"([^\"]+)\"|'([^']+)')", RegexOption.IGNORE_CASE)
        private val CONTENT = Regex("\\bcontent\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)')", RegexOption.IGNORE_CASE)

        /** The first of each, but every tag of an article. */
        private fun metas(html: String): Map<String, String> {
            val out = HashMap<String, String>()
            META.findAll(html).take(300).forEach { m ->
                val name = NAME.find(m.value)?.let { it.groupValues[1] + it.groupValues[2] }?.lowercase() ?: return@forEach
                val content = CONTENT.find(m.value)?.let { it.groupValues[1] + it.groupValues[2] }?.let(FeedParser::plain)?.take(2_000)?.takeIf { it.isNotEmpty() } ?: return@forEach
                if (name == "article:tag") out[name] = out[name]?.let { "$it,$content" } ?: content else out.putIfAbsent(name, content)
            }
            return out
        }

        /** Topics to offer: names in the headline first, then what the site says that the story is about. */
        private fun ideas(title: String, tags: List<String>, source: String): List<String> {
            val found = Keywords.of(title)
            val names = found.filter { it.sure }.sortedByDescending { it.name.count { c -> c == ' ' } } + found.filter { !it.sure && ' ' in it.name }
            val out = ArrayList<String>()
            (names.map { it.name } + tags.filter { it.length in 3..32 && it.count { c -> c == ' ' } < 4 && it.any(Char::isLetter) && ':' !in it && '_' !in it }).forEach { t ->
                val key = " ${t.lowercase()} "
                if (out.size < MOST_TOPICS && !t.equals(source, ignoreCase = true) && out.none { " ${it.lowercase()} ".contains(key) || key.contains(" ${it.lowercase()} ") }) out += t
            }
            return out
        }
    }
}
