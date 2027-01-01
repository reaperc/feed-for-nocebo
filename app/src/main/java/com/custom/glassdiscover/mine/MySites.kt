package com.custom.glassdiscover.mine

import android.content.Context
import com.custom.glassdiscover.diagnostics.OverlayDiagnostics
import com.custom.glassdiscover.theme.FeedOptions
import com.custom.glassdiscover.theme.ThemePreferences
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.URL

/** The sites and channels that the person added, and the stories last read from each. Kept only on the phone. */
class MySites(private val context: Context, private val openPage: (String) -> String? = { null }) {
    /**
     * [group]: the person's own name for some of their sites, or nothing. [since]: for a topic that [Interests] found,
     * the day that it came. It's 0 for everything the person added or kept, which never leaves by itself.
     */
    class Site(val id: String, val feed: String, val title: String, val group: String = "", val since: Long = 0L) {
        val auto get() = since > 0
    }

    /** A site from a file, which has no place here yet. */
    class Feed @JvmOverloads constructor(val feed: String, val title: String, val group: String = "", val auto: Boolean = false)

    /** Why a site could not be added. The page has the words for each. */
    enum class Added { OK, ALREADY, REDDIT, NO_FEED, NO_ANSWER, NO_CHANNEL, CHANNEL_UNREADABLE, NOT_AN_ADDRESS, TOO_MANY, NO_NEWS, NO_PERSON, NO_PROJECT }

    private val folder = File(context.filesDir, "my_feed").apply { mkdirs() }

    /** A second copy of the list. Both always change together, so an empty list beside a full copy is a loss. */
    private val spare = File(context.filesDir, "my_sites_spare.json")

    fun list(): List<Site> = synchronized(LOCK) {
        val now = read(prefs().getString(KEY, null))
        if (now.isNotEmpty()) {
            if (!spare.exists()) runCatching { writeSpare(now) } // from before there was one
            return now
        }
        val before = if (spare.exists()) read(runCatching { spare.readText() }.getOrNull()) else emptyList()
        if (before.isNotEmpty()) save(before, "brought back")
        before
    }

    /** False when no site was ever added here. */
    fun everHad(): Boolean = prefs().contains(KEY) || spare.exists()

    fun remove(id: String) {
        val elsewhere = id in com.custom.glassdiscover.theme.Profiles.waitingSites(context)
        synchronized(LOCK) { remove(id, elsewhere) }
    }

    private fun remove(id: String, elsewhere: Boolean) {
        save(list().filter { it.id != id }, "removed")
        // Another profile may have it too
        if (!elsewhere) file(id).delete()
    }

    /** Waits until the list is really on the phone, since the app can be stopped at any moment. */
    private fun save(sites: List<Site>, why: String) {
        val before = read(prefs().getString(KEY, null)).size
        runCatching { writeSpare(sites) }
        prefs().edit().putString(KEY, text(sites)).commit()
        OverlayDiagnostics.recordSites(context, "$why $before>${sites.size}")
    }

    /**
     * Another profile takes over: its list instead of this one. The second copy goes first, so that a list that is meant
     * to be empty isn't taken for one that was lost.
     */
    fun trade(sites: List<Site>, write: () -> Unit) = synchronized(LOCK) {
        val before = read(prefs().getString(KEY, null)).size
        runCatching { writeSpare(sites) }
        write()
        OverlayDiagnostics.recordSites(context, "profile $before>${sites.size}")
    }

    /** The stories of sites that nobody has any more. */
    fun forget(ids: List<String>) = synchronized(LOCK) { ids.forEach { file(it).delete() } }

    private fun writeSpare(sites: List<Site>) {
        val part = File(spare.path + ".part")
        part.writeText(text(sites))
        part.renameTo(spare)
    }

    private fun prefs() = ThemePreferences.prefs(context)
    private fun file(id: String) = File(folder, id.filter { it.isLetterOrDigit() } + ".json")

    // ---- adding ----------------------------------------------------------------------------

    /** Finds the feed behind what the person typed: a site, a channel, or the feed's own address. */
    fun add(typed: String): Added {
        var text = typed.trim().take(500)
        People.address(text)?.let { return follow(it) }
        YouTube.address(text)?.let { return addChannel(it) }
        if (text.matches(Regex("/?(r|u|user)/[\\w-]+/?", RegexOption.IGNORE_CASE))) return Added.REDDIT
        text = text.replaceFirst(Regex("^(feed:(//)?|http://)", RegexOption.IGNORE_CASE), "https://")
            .replace("https://https://", "https://")
        if (!text.contains("://")) text = "https://$text"
        if (text.contains(' ') || !Net.allowed(text)) return Added.NOT_AN_ADDRESS
        val host = URL(text).host.lowercase()
        FindPodcast.behind(text)?.let { feed -> if (feed.isNotEmpty() && feed != text) return add(feed) }
        // Reddit ended its feeds in November 2026
        if (host == "reddit.com" || host.endsWith(".reddit.com") || host == "redd.it") return Added.REDDIT
        if (list().size >= MAX_SITES) return Added.TOO_MANY

        val page = runCatching { Net.get(text) }.getOrNull()
        val found = page?.takeIf { it.code == 200 }?.let { fromPage(it) } ?: usualPlaces(text, page)
        if (found == null) {
            note("site page=${page?.code ?: "none"} feed=none")
            return if (page == null) Added.NO_ANSWER else Added.NO_FEED
        }

        val (answer, feed) = found
        synchronized(LOCK) {
            val now = list()
            if (now.any { it.feed == answer.url }) return Added.ALREADY
            val title = feed.title.ifEmpty { URL(answer.url).host.removePrefix("www.") }
            put(Site(newId(), answer.url, title), answer, feed)
        }
        note("site ok stories=${feed.stories.size}")
        return Added.OK
    }

    /** A person or a project, by the feed that [People] found for them. One that hasn't said anything yet can be followed, too. */
    fun follow(address: String): Added {
        if (list().size >= MAX_SITES) return Added.TOO_MANY
        if (list().any { it.feed.equals(address, ignoreCase = true) }) return Added.ALREADY
        val nobody = if (People.kind(address) == People.RELEASE) Added.NO_PROJECT else Added.NO_PERSON
        var answer = runCatching { Net.get(address) }.getOrNull()
        var at = address
        if (answer?.code != 200) People.elsewhere(address)?.let { other -> answer = runCatching { Net.get(other) }.getOrNull(); at = other }
        val feed = answer?.takeIf { it.code == 200 }?.let { FeedParser.parse(it.body, it.type, it.url) }
        note("${if (nobody == Added.NO_PROJECT) "project" else "person"} answer=${answer?.code ?: "none"} stories=${feed?.stories?.size ?: 0}")
        val got = answer ?: return Added.NO_ANSWER
        if (feed == null) return if (got.code in 500..599) Added.NO_ANSWER else nobody
        return synchronized(LOCK) {
            if (list().any { it.feed.equals(at, ignoreCase = true) }) return Added.ALREADY
            put(Site(newId(), at, People.title(at, feed.title).ifEmpty { URL(at).host }), got, feed)
            Added.OK
        }
    }

    /**
     * News about a subject from many sites, which Bing News finds. It gets the topic's words and nothing else.
     * [auto]: the day, when [Interests] found it. Otherwise the person asked for it.
     */
    @JvmOverloads
    fun addTopic(typed: String, auto: Long = 0L): Added {
        val topic = Topics.clean(typed)
        if (topic.isEmpty()) return Added.NO_NEWS
        val address = Topics.feed(topic)
        if (auto == 0L) Interests.allow(context, topic)
        list().firstOrNull { Topics.of(it.feed).equals(topic, ignoreCase = true) }?.let {
            // The person wants it themselves now, so it stays
            if (auto == 0L) own(it.id)
            return Added.ALREADY
        }
        if (list().size >= MAX_SITES) return Added.TOO_MANY
        val answer = runCatching { Net.get(address) }.getOrNull()
        val feed = answer?.takeIf { it.code == 200 }?.let { FeedParser.parse(it.body, it.type, address) }
        note("topic answer=${answer?.code ?: "none"} stories=${feed?.stories?.size ?: 0}")
        if (answer == null || answer.code != 200 || feed == null) return Added.NO_ANSWER
        // One that nobody asked for has to be worth its place
        if (feed.stories.size < if (auto > 0) 3 else 1) return Added.NO_NEWS
        synchronized(LOCK) {
            if (list().any { it.feed == address }) return Added.ALREADY
            put(Site(newId(), address, topic, since = auto), answer, feed)
        }
        return Added.OK
    }

    /** From a file. They are only written down here, and read like any other site later. Returns how many were new. */
    fun merge(more: List<Feed>, why: String = "from a backup"): Int = synchronized(LOCK) {
        val now = list()
        val known = now.mapTo(HashSet()) { it.feed }
        val groups = more.filter { it.group.isNotEmpty() }.associate { it.feed to it.group }
        val new = more.filter { it.feed.length < 2_000 && Net.allowed(it.feed) && known.add(it.feed) }.take(maxOf(0, MAX_SITES - now.size))
            .map { Site(newId(), it.feed, it.title.ifEmpty { URL(it.feed).host.removePrefix("www.") }, groupName(it.group), if (it.auto) Interests.today() else 0L) }
        // Those already here stay where the person put them, and only get a group if they had none
        val old = now.map { s -> if (s.group.isEmpty() && s.feed in groups) Site(s.id, s.feed, s.title, groupName(groups.getValue(s.feed)), s.since) else s }
        if (new.isNotEmpty() || old.indices.any { old[it] !== now[it] }) save(old + new, why)
        new.size
    }

    /** Puts a site in a group, or in none. Groups are the same when only capitals differ. */
    fun group(id: String, name: String) = synchronized(LOCK) {
        val now = list()
        val asked = groupName(name)
        val group = now.firstOrNull { it.group.equals(asked, ignoreCase = true) }?.group ?: asked
        if (now.any { it.id == id && it.group != group }) save(now.map { if (it.id == id) Site(it.id, it.feed, it.title, group) else it }, "grouped")
    }

    /** Kept by the person: from now on it's theirs, and never leaves by itself. */
    fun own(id: String) = synchronized(LOCK) {
        val now = list()
        if (now.any { it.id == id && it.auto }) save(now.map { if (it.id == id) Site(it.id, it.feed, it.title, it.group) else it }, "kept")
    }

    private fun newId() = java.util.UUID.randomUUID().toString().replace("-", "")
    private fun note(what: String) = OverlayDiagnostics.recordLastAdd(context, what)
    private fun put(site: Site, answer: Net.Answer, feed: ParsedFeed) {
        keep(site, answer, feed)
        save(list() + site, "added")
    }

    /**
     * The channel's page says which channel it is and shows its newest videos, so a channel can be
     * added even while YouTube's feed service is down. Then the page stands in until that is back.
     */
    private fun addChannel(address: String): Added {
        if (list().size >= MAX_SITES) return Added.TOO_MANY
        if (address.contains("/feeds/videos.xml")) {
            val answer = runCatching { Net.get(address) }.getOrNull()
            val feed = answer?.takeIf { it.code == 200 }?.let { FeedParser.parse(it.body, it.type, it.url) }
            note("youtube list feed=${answer?.code ?: "none"} stories=${feed?.stories?.size ?: 0}")
            if (answer == null) return Added.NO_ANSWER
            if (feed == null) return Added.CHANNEL_UNREADABLE
            return keepChannel(address, feed.title, answer, feed)
        }
        val answer = runCatching { Net.get(address) }.getOrNull()
        var page = answer?.takeIf { it.code == 200 }?.let { YouTube.read(String(it.body, Charsets.UTF_8)) }
        var way = "plain"
        if (page?.id == null && answer?.code != 404) {
            openPage(address)?.let { page = YouTube.read(it); way = "opened" }
        }
        val id = page?.id ?: YouTube.channelIn(address.replace(Regex(".*/channel/(UC[\\w-]{22}).*"), "?channel_id=$1"))?.takeIf { answer?.code != 404 }
        val size = (answer?.body?.size ?: 0) / 1024
        val sent = if (answer != null && !answer.url.startsWith("https://www.youtube.com/")) " moved=yes" else ""
        if (id == null) {
            note("youtube page=${answer?.code ?: "none"} kb=$size$sent channel=not found")
            return when {
                answer == null -> Added.NO_ANSWER
                answer.code == 404 -> Added.NO_CHANNEL
                else -> Added.CHANNEL_UNREADABLE
            }
        }
        val feedAt = YouTube.CHANNEL_FEED + id
        val got = runCatching { Net.get(feedAt) }.getOrNull()
        val feed = got?.takeIf { it.code == 200 }?.let { FeedParser.parse(it.body, it.type, it.url) }?.takeIf { it.stories.isNotEmpty() }
        val videos = page?.videos.orEmpty()
        note("youtube page=${answer?.code ?: "none"} kb=$size$sent channel=$way videos=${videos.size} feed=${got?.code ?: "none"} in feed=${feed?.stories?.size ?: 0}")
        val name = page?.title.orEmpty().ifEmpty { feed?.title.orEmpty() }.ifEmpty { "YouTube channel" }
        return keepChannel(feedAt, name, got ?: Net.Answer(0, feedAt, ByteArray(0), "", null, null), feed ?: ParsedFeed(name, videos))
    }

    private fun keepChannel(address: String, title: String, answer: Net.Answer, feed: ParsedFeed): Added = synchronized(LOCK) {
        if (list().any { it.feed == address }) return Added.ALREADY
        put(Site(newId(), address, title.ifEmpty { "YouTube" }), answer, feed)
        Added.OK
    }

    private fun fromPage(page: Net.Answer): Pair<Net.Answer, ParsedFeed>? {
        FeedParser.parse(page.body, page.type, page.url)?.let { return page to it }
        val html = String(page.body, Charsets.UTF_8)
        val links = LINK.findAll(html).map { it.value }.filter { FEED_TYPE.containsMatchIn(it) && ALTERNATE.containsMatchIn(it) }
            .mapNotNull { HREF.find(it)?.groupValues?.get(1) }.map { it.replace("&amp;", "&") }.toMutableList()
        // A site's main feed comes first, and feeds of comments last
        return links.distinct().sortedBy { it.contains("comment", ignoreCase = true) }.take(4).firstNotNullOfOrNull { read(page.url, it) }
    }

    private fun usualPlaces(typed: String, page: Net.Answer?): Pair<Net.Answer, ParsedFeed>? {
        if (page == null) return null
        return listOf("/feed", "/rss", "/rss.xml", "/feed.xml", "/atom.xml", "/index.xml").firstNotNullOfOrNull { read(page.url, it) }
    }

    private fun read(base: String, link: String): Pair<Net.Answer, ParsedFeed>? = runCatching {
        val address = URL(URL(base), link).toString().replaceFirst(Regex("^http://", RegexOption.IGNORE_CASE), "https://")
        val answer = Net.get(address)
        if (answer.code != 200) return null
        FeedParser.parse(answer.body, answer.type, answer.url)?.takeIf { it.stories.isNotEmpty() }?.let { answer to it }
    }.getOrNull()

    // ---- reading ---------------------------------------------------------------------------

    /** Reads a site again if its stories are old. False when it gave no answer. */
    fun refresh(site: Site, force: Boolean): Boolean {
        val old = kept(site.id)
        val since = System.currentTimeMillis() - (old?.optLong("read") ?: 0)
        if (since in 0 until (if (force) 0 else freshMs(site))) return true
        return runCatching {
            val answer = ask(site, old?.optString("etag")?.ifEmpty { null }, old?.optString("modified")?.ifEmpty { null })
            if (answer.code == 304 && old != null) {
                write(site.id, old.put("read", System.currentTimeMillis()))
                return true
            }
            val feed = (if (answer.code == 200) FeedParser.parse(answer.body, answer.type, answer.url) else null)?.takeIf { it.stories.isNotEmpty() }
                ?: runCatching { fromChannelPage(site) }.getOrNull()
            if (feed == null) {
                if (answer.code != 200) return false
                // An answer without stories never takes away the ones already here
                write(site.id, (old ?: JSONObject()).put("read", System.currentTimeMillis()))
                return true
            }
            // Not if it was removed in the meantime
            synchronized(LOCK) { if (list().any { it.id == site.id }) keep(site, answer, feed) }
            true
        }.getOrDefault(false)
    }

    private fun ask(site: Site, etag: String?, modified: String?): Net.Answer =
        runCatching { Net.get(site.feed, etag, modified) }.getOrElse {
            if (YouTube.channelIn(site.feed) == null) throw it
            Net.Answer(0, site.feed, ByteArray(0), "", null, null)
        }

    /** While YouTube's feed service is down, the channel's own page has the newest videos too. */
    private fun fromChannelPage(site: Site): ParsedFeed? {
        val id = YouTube.channelIn(site.feed) ?: return null
        val page = Net.get(YouTube.videosPage(id)).takeIf { it.code == 200 } ?: return null
        val read = YouTube.read(String(page.body, Charsets.UTF_8))
        return if (read.id == id && read.videos.isNotEmpty()) ParsedFeed(site.title, read.videos) else null
    }

    /** A search for a topic is more work for the other side than a feed that lies ready. */
    private fun freshMs(site: Site) = if (Topics.of(site.feed) != null) TOPIC_FRESH_MS else FRESH_MS

    fun isOld(): Boolean = list().any { System.currentTimeMillis() - (kept(it.id)?.optLong("read") ?: 0) > freshMs(it) }

    private fun keep(site: Site, answer: Net.Answer, feed: ParsedFeed) {
        val now = System.currentTimeMillis()
        val seen = kept(site.id)?.optJSONArray("stories")
        val before = HashMap<String, Long>()
        for (i in 0 until (seen?.length() ?: 0)) seen?.optJSONObject(i)?.let { before[it.optString("u")] = it.optLong("d") }
        val stories = JSONArray()
        if (!everHeard() && feed.stories.any { it.sound.isNotEmpty() }) prefs().edit().putBoolean(HAS_SOUND, true).apply()
        val topic = Topics.of(site.feed) != null
        val kind = People.kind(site.feed)
        val now0 = if (topic) feed.stories.mapNotNull(Topics::story) else if (kind.isNotEmpty()) feed.stories.map { People.story(site.feed, it) } else feed.stories
        now0.distinctBy { it.link }.take(PER_SITE).forEachIndexed { i, s ->
            // Without a date of its own, a story counts from when it was first read here
            val at = if (s.rough && s.link in before) before.getValue(s.link) else if (s.time > 0) minOf(s.time, now) else before[s.link] ?: (now - i * 60_000L)
            stories.put(JSONObject().put("t", s.title).put("u", s.link).put("d", at).put("dated", s.time > 0).put("i", s.image ?: "").apply { if (s.sound.isNotEmpty()) put("a", s.sound).put("len", s.seconds); if (s.whole) put("w", true).put("cap", s.caption) }.apply { if (topic && s.source.isNotEmpty()) put("by", s.source); if (kind.isNotEmpty()) put("p", kind); if (kind == People.RELEASE) put("cap", s.caption) })
        }
        // A topic only gives its few best stories each time, so the ones from before stay a while
        if (topic) {
            val here = (0 until stories.length()).mapTo(HashSet()) { stories.getJSONObject(it).optString("u") }
            for (i in 0 until (seen?.length() ?: 0)) {
                val s = seen?.optJSONObject(i) ?: continue
                if (stories.length() < PER_SITE && s.optLong("d") > now - TOPIC_KEEP_MS && here.add(s.optString("u"))) stories.put(s)
            }
        }
        write(site.id, JSONObject().put("read", now).put("etag", answer.etag ?: "").put("modified", answer.modified ?: "").put("lang", feed.language).put("stories", stories))
    }

    private fun write(id: String, what: JSONObject) {
        val part = File(folder, "$id.part")
        part.writeText(what.toString())
        part.renameTo(file(id))
    }

    private fun kept(id: String): JSONObject? = runCatching { JSONObject(file(id).readText()) }.getOrNull()

    /**
     * All stories for the page. By date alone, a busy site buries a channel that posts once a week under everything
     * it wrote since. So [mixed] starts with the newest story of each site, and after a few in a row from one
     * site comes one from another. Each site's own stories stay newest first.
     */
    @JvmOverloads
    fun stories(mixed: Boolean = FeedOptions.isOn(context, FeedOptions.ORDER)): JSONArray {
        val all = all()
        return JSONArray((if (mixed) mix(all) else all).take(MAX_SHOWN))
    }

    /** Every story here, newest first, each link once. */
    fun all(): List<JSONObject> {
        val all = ArrayList<JSONObject>()
        val links = HashSet<String>()
        list().forEach { site ->
            val stories = kept(site.id)?.optJSONArray("stories") ?: return@forEach
            for (i in 0 until stories.length()) {
                val s = stories.optJSONObject(i) ?: continue
                if (links.add(s.optString("u"))) all.add(s.apply { if (optString("p") == People.POST) put("on", People.service(site.feed)) }.put("s", s.optString("by").ifEmpty { site.title }).put("id", site.id).apply { if (has("by")) put("about", site.title) })
            }
        }
        all.sortByDescending { it.optLong("d") }
        com.custom.glassdiscover.read.Headlines.dress(context, all)
        return all
    }

    private fun mix(all: List<JSONObject>): List<JSONObject> {
        val waiting = all.groupBy { it.optString("id") }.values.map { ArrayDeque(it) }
        if (waiting.size < 2) return all
        fun next(from: List<ArrayDeque<JSONObject>>) = from.filter { it.isNotEmpty() }.maxByOrNull { it.first().optLong("d") }
        val recent = System.currentTimeMillis() - RECENT_MS
        val out = ArrayList<JSONObject>()
        waiting.filter { it.first().optLong("d") > recent }.map { it.removeFirst() }.let(out::addAll)
        var last = ""
        var row = 0
        while (out.size < MAX_SHOWN) {
            val best = next(waiting) ?: break
            val pick = if (row < IN_A_ROW) best else next(waiting.filter { it.firstOrNull()?.optString("id") != last }) ?: best
            val story = pick.removeFirst()
            if (story.optString("id") == last) row++ else { last = story.optString("id"); row = 1 }
            out.add(story)
        }
        return out
    }

    /** How many stories a site has here, and the time of its newest one, or 0. */
    fun holds(id: String): Pair<Int, Long> {
        val stories = kept(id)?.optJSONArray("stories") ?: return 0 to 0L
        return stories.length() to ((0 until stories.length()).maxOfOrNull { stories.optJSONObject(it)?.optLong("d") ?: 0L } ?: 0L)
    }

    /** The language that each site says it writes in, by its id. */
    fun languages(): Map<String, String> = list().associate { it.id to kept(it.id)?.optString("lang").orEmpty() }

    /** The stories kept for one site, newest first. */
    fun of(id: String): List<JSONObject> {
        val stories = kept(id)?.optJSONArray("stories") ?: return emptyList()
        return (0 until stories.length()).mapNotNull { stories.optJSONObject(it) }.sortedByDescending { it.optLong("d") }
    }

    /** Whether any show was ever read here. Without one, nobody needs to look for episodes. */
    fun everHeard(): Boolean = prefs().getBoolean(HAS_SOUND, false)

    /** What plays for a link on the page, or null for a story to read. */
    fun episode(link: String): com.custom.glassdiscover.listen.Podcast.Episode? = all().firstOrNull { it.optString("u") == link && it.has("a") }?.let { episode(it, it.optString("s")) }

    private fun hasSound(id: String) = kept(id)?.optJSONArray("stories")?.optJSONObject(0)?.has("a") == true

    /** Without Android's permission no alert can come, so then none shows as on, and a tap asks for it. */
    fun forPage(): JSONArray = alertsOn(if (Alerts.allowed(context)) Alerts.on(context) else emptySet())

    private fun alertsOn(alerts: Set<String>): JSONArray = JSONArray(list().map { val (count, newest) = holds(it.id); val sound = hasSound(it.id); JSONObject().put("sound", sound).put("alert", it.id in alerts).put("canAlert", true).put("topic", Topics.of(it.feed) != null).put("kind", People.kind(it.feed)).put("auto", it.auto).put("group", it.group).put("count", count).put("newest", newest).put("id", it.id).put("title", it.title).put("host", runCatching { URL(it.feed).host.removePrefix("www.") }.getOrDefault("")) })

    companion object {
        fun episode(story: JSONObject, show: String) = com.custom.glassdiscover.listen.Podcast.Episode(story.optString("a"), story.optString("t"), show, story.optString("i"), story.optString("u"))
            .takeIf { Net.allowed(it.url) }

        fun read(text: String?): List<Site> {
            val saved = runCatching { JSONArray(text ?: "[]") }.getOrDefault(JSONArray())
            return (0 until saved.length()).mapNotNull { i ->
                saved.optJSONObject(i)?.let { Site(it.optString("id"), it.optString("feed"), it.optString("title"), groupName(it.optString("group")), it.optLong("auto").coerceAtLeast(0)) }
            }.filter { Net.allowed(it.feed) }
        }

        fun json(it: Site): JSONObject = JSONObject().put("id", it.id).put("feed", it.feed).put("title", it.title).apply { if (it.group.isNotEmpty()) put("group", it.group); if (it.auto) put("auto", it.since) }
        fun text(sites: List<Site>) = JSONArray(sites.map(::json)).toString()

        fun groupName(text: String): String = text.replace(Regex("[\\s\\p{Cntrl}]+"), " ").trim().take(24).trim()

        private val LOCK = Any()
        const val KEY = "my_sites"
        private const val HAS_SOUND = "has_podcasts"
        const val MAX_SITES = 100
        private const val PER_SITE = 40
        private const val MAX_SHOWN = 1000
        private const val IN_A_ROW = 4
        private const val RECENT_MS = 60 * 86_400_000L
        private const val FRESH_MS = 15 * 60_000L
        private const val TOPIC_FRESH_MS = 60 * 60_000L
        private const val TOPIC_KEEP_MS = 14 * 86_400_000L
        private val LINK = Regex("<link\\b[^>]*>", RegexOption.IGNORE_CASE)
        private val FEED_TYPE = Regex("type\\s*=\\s*[\"']?application/(rss|atom)\\+xml", RegexOption.IGNORE_CASE)
        private val ALTERNATE = Regex("rel\\s*=\\s*[\"']?[^\"'>]*alternate", RegexOption.IGNORE_CASE)
        private val HREF = Regex("href\\s*=\\s*[\"']([^\"']+)", RegexOption.IGNORE_CASE)
    }
}
