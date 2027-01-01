package com.custom.glassdiscover.mine

import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder

/**
 * What isn't a website but has a feed all the same: people on Bluesky and Mastodon, and projects on GitHub. Each of
 * these services gives its public feeds to anyone, so nobody needs an account, and nothing is asked with a name.
 */
object People {
    /** What a story from such a feed is. The names are kept with the stories. */
    const val POST = "post"
    const val RELEASE = "release"

    private const val BLUESKY = "https://bsky.app/profile/"
    private const val FIND_PEOPLE = "https://public.api.bsky.app/xrpc/app.bsky.actor.searchActorsTypeahead?limit=8&q="
    private const val FIND_PROJECTS = "https://api.github.com/search/repositories?per_page=8&q="
    private const val HOST = "[\\w-]+(?:\\.[\\w-]+)+"
    private val ON_BLUESKY = Regex("^(?:https?://)?(?:www\\.)?bsky\\.app/profile/(did:[a-z]+:[\\w.:%-]{3,200}|$HOST)(?:[/?#].*)?$", RegexOption.IGNORE_CASE)
    private val OF_BLUESKY = Regex("^@?([\\w-]+\\.bsky\\.social)$", RegexOption.IGNORE_CASE)
    private val OWN_NAME = Regex("^@($HOST)$")
    private val ON_MASTODON = Regex("^(?:https?://)?($HOST)/(?:web/)?@([\\w.-]+)(?:@($HOST))?(?:[/?#].*)?$", RegexOption.IGNORE_CASE)
    private val OF_MASTODON = Regex("^@?([\\w.-]+)@($HOST)$")
    private val ON_GITHUB = Regex("^(?:https?://)?(?:www\\.)?github\\.com/([\\w-]{1,39})/([\\w.-]{1,100}?)(?:\\.git)?(?:[/?#].*)?$", RegexOption.IGNORE_CASE)
    private val OF_GITHUB = Regex("^([\\w-]{1,39})\\s*/\\s*([\\w.-]{1,100})$")
    /** What stands where an owner would, on GitHub's own pages. */
    private val NOBODY = setOf("features", "topics", "orgs", "settings", "marketplace", "sponsors", "collections", "explore", "about", "login", "apps", "trending", "search", "security", "enterprise", "customer-stories", "readme", "site", "users")

    private fun bluesky(who: String) = "$BLUESKY${who.trimEnd('.')}/rss"
    private fun mastodon(host: String, who: String) = "https://${host.lowercase()}/@$who.rss"

    /** The feed of a person, when it's clear who is meant. Null for plain words. */
    fun person(typed: String): String? {
        val text = typed.trim().replace('\uFF20', '@').take(400)
        ON_BLUESKY.find(text)?.let { return bluesky(it.groupValues[1]) }
        OF_BLUESKY.find(text)?.let { return bluesky(it.groupValues[1].lowercase()) }
        OF_MASTODON.find(text)?.let { return mastodon(it.groupValues[2], it.groupValues[1]) }
        // Someone from another server, as seen from this one
        ON_MASTODON.find(text)?.let { return mastodon(it.groupValues[3].ifEmpty { it.groupValues[1] }, it.groupValues[2]) }
        // On Bluesky a name can be a whole address, like @nytimes.com
        OWN_NAME.find(text)?.let { return bluesky(it.groupValues[1].lowercase()) }
        return null
    }

    /** The feed of a project's releases, or null for plain words. */
    fun project(typed: String): String? {
        val text = typed.trim().take(400)
        val (owner, name) = (ON_GITHUB.find(text) ?: OF_GITHUB.find(text))?.destructured ?: return null
        if (owner.lowercase() in NOBODY || name.trim('.').isEmpty()) return null
        return "https://github.com/$owner/$name/releases.atom"
    }

    /** What nobody could mean any other way, for the box that takes websites. "@name" alone is a YouTube channel there. */
    fun address(typed: String): String? {
        val text = typed.trim()
        if (ON_GITHUB.containsMatchIn(text)) return if (text.contains(".atom")) null else project(text)
        return if (ON_BLUESKY.containsMatchIn(text) || OF_BLUESKY.containsMatchIn(text) || text.startsWith("@") && OF_MASTODON.containsMatchIn(text)) person(text) else null
    }

    /** Some servers live at another address than their people's names say. The server itself tells which. */
    fun elsewhere(feed: String): String? {
        val (host, who) = Regex("^https://($HOST)/@([\\w.-]+)\\.rss$").find(feed)?.destructured ?: return null
        return runCatching {
            val answer = Net.get("https://$host/.well-known/webfinger?resource=acct:$who@$host")
            if (answer.code != 200) return null
            val links = JSONObject(String(answer.body, Charsets.UTF_8)).optJSONArray("links") ?: return null
            (0 until links.length()).mapNotNull { links.optJSONObject(it) }.firstOrNull { it.optString("rel").endsWith("/profile-page") }?.optString("href")
                ?.let { ON_MASTODON.find(it) }?.let { mastodon(it.groupValues[1], it.groupValues[2]) }?.takeIf { it != feed && Net.allowed(it) }
        }.getOrNull()
    }

    // ---- looking someone up ------------------------------------------------------------------

    /** People on Bluesky whose names fit. Mastodon has no list of everybody. Null when there was no answer. */
    fun named(typed: String): JSONArray? = find(FIND_PEOPLE, typed.trim().trimStart('@'), "actors") { one ->
        val handle = one.optString("handle").takeIf { Regex("^$HOST$").matches(it) } ?: return@find null
        JSONObject().put("feed", bluesky(handle)).put("t", words(one.optString("displayName")).ifEmpty { "@$handle" }).put("by", "@$handle")
    }

    fun projects(typed: String): JSONArray? = find(FIND_PROJECTS, typed.trim(), "items") { one ->
        val name = one.optString("full_name")
        val feed = project(name) ?: return@find null
        JSONObject().put("feed", feed).put("t", name).put("by", if (one.isNull("description")) "" else words(one.optString("description")))
    }

    private fun words(text: String) = text.replace(Regex("[\\s\\p{Cntrl}]+"), " ").trim().take(120)

    private fun find(at: String, typed: String, list: String, each: (JSONObject) -> JSONObject?): JSONArray? {
        val asked = Topics.clean(typed)
        if (asked.isEmpty()) return JSONArray()
        return runCatching {
            val answer = Net.get(at + URLEncoder.encode(asked, "UTF-8"))
            if (answer.code != 200) return null
            val all = JSONObject(String(answer.body, Charsets.UTF_8)).optJSONArray(list) ?: JSONArray()
            JSONArray((0 until all.length()).mapNotNull { all.optJSONObject(it)?.let(each) })
        }.getOrNull()
    }

    // ---- what their feeds hold ---------------------------------------------------------------

    private val PERSON = Regex("^https://(?:bsky\\.app/profile/[^/]+/rss|$HOST/(?:@|users/)[\\w.-]+\\.rss)$", RegexOption.IGNORE_CASE)
    private val PROJECT = Regex("^https://github\\.com/([^/]+)/([^/]+)/releases\\.atom$", RegexOption.IGNORE_CASE)

    fun kind(feed: String): String = if (PERSON.matches(feed)) POST else if (PROJECT.matches(feed)) RELEASE else ""

    /** What the site is called in the list and under each story. */
    fun title(feed: String, title: String): String {
        PROJECT.find(feed)?.let { return it.groupValues[2] }
        // "@bsky.app - Bluesky" is how Bluesky writes a handle and a name
        if (feed.startsWith(BLUESKY)) Regex("^@(\\S+) - (.+)$").find(title)?.let { return it.groupValues[2] }
        return title
    }

    /** Which service, for the line under a post. */
    fun service(feed: String): String = if (feed.startsWith(BLUESKY)) "Bluesky" else if (kind(feed) == POST) "Mastodon" else ""

    private const val EMBEDDED = "[contains quote post or other embedded content]"
    private val LINK = Regex("https?://(?:www\\.)?([^\\s<>\"]+)")
    const val LONGEST = 600

    /** A post has no headline, so its words are the story. A release often only has a number, so the project's name goes along. */
    fun story(feed: String, s: Story): Story = when (kind(feed)) {
        POST -> post(feed, s)
        RELEASE -> release(feed, s)
        else -> s
    }

    private fun post(feed: String, s: Story): Story {
        var image = s.image
        val text = if (feed.startsWith(BLUESKY)) {
            // Plain text, where a smaller-than sign is only that
            lines(s.words.replace(EMBEDDED, "")).ifEmpty { "Shared a picture, a video, or another post." }
        } else {
            val html = s.words
            val warned = Regex("^\\s*<p><strong>[^<]{2,40}</strong>.*?</p>\\s*<hr\\s*/?>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)).find(html)
            // The writer wants people to choose whether they see the rest
            if (warned != null) image = null
            lines(android.text.Html.fromHtml(warned?.value ?: html, android.text.Html.FROM_HTML_MODE_COMPACT).toString().replace('\uFFFC', ' ')).ifEmpty { s.title }.ifEmpty { "Shared a picture or a video." }
        }
        return Story(short(text), s.link, image, s.time, s.rough, s.source, words = "")
    }

    private fun lines(text: String): String = LINK.replace(text) { m -> m.groupValues[1].let { if (it.length > 34) it.take(32) + "\u2026" else it } }
        .lines().joinToString("\n") { it.replace(Regex("[ \\t\\u00A0\\u200B\\uFEFF]+"), " ").trim() }.replace(Regex("\n{2,}"), "\n").trim()

    private fun short(text: String): String {
        if (text.length <= LONGEST) return text
        val cut = text.take(LONGEST)
        return cut.take(cut.lastIndexOf(' ').takeIf { it > LONGEST - 60 } ?: LONGEST).trimEnd() + "\u2026"
    }

    private fun release(feed: String, s: Story): Story {
        val (owner, name) = PROJECT.find(feed)!!.destructured
        fun plain(text: String) = text.lowercase().filter(Char::isLetterOrDigit)
        // "v2.1" says nothing by itself, and "Jellyfin 2.1" says it all
        val title = if (plain(name) in plain(s.title) || s.title.length > 24) s.title else "$name ${s.title}"
        val notes = FeedParser.plain(s.words).let { if (it.length > 170) it.take(168).trimEnd() + "\u2026" else it }
        return Story(title, s.link, "https://github.com/$owner.png?size=240", s.time, s.rough, s.source, caption = notes, words = "")
    }
}
