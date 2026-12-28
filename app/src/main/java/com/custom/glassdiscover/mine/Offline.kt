package com.custom.glassdiscover.mine

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import com.custom.glassdiscover.diagnostics.OverlayDiagnostics
import com.custom.glassdiscover.listen.Heard
import com.custom.glassdiscover.listen.Podcast
import com.custom.glassdiscover.read.Reader
import com.custom.glassdiscover.theme.FeedOptions
import com.custom.glassdiscover.theme.ThemePreferences
import com.custom.glassdiscover.web.ArticleFinder
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Stories and podcast episodes for the way without a connection. They are saved on Wi-Fi only, into the app's own
 * folder, and what is no longer wanted makes room by itself. A site that asks not to be kept, isn't.
 */
class Offline(context: Context) {
    private val app = context.applicationContext ?: context
    private val folder = File(app.filesDir, "offline")

    private fun file(url: String, kind: String): File =
        File(folder, MessageDigest.getInstance("SHA-256").digest(written(url).toByteArray()).take(16).joinToString("") { "%02x".format(it) } + kind)

    /** The way a web page writes it: an address from a page and the same one from a feed can differ in this. */
    private fun written(url: String): String = runCatching { java.net.URI(url).let { if (it.rawPath.isNullOrEmpty()) "$url/" else it.toASCIIString() } }.getOrDefault(url)

    // ---- what is here ------------------------------------------------------------------------

    /** The article behind a link on My feed. */
    fun text(link: String): JSONObject? = file(link, TEXT).takeIf { it.exists() }?.let { runCatching { JSONObject(it.readText()) }.getOrNull() }

    /** The bytes of a picture and their type, for the feed's own pages. */
    fun picture(url: String): Pair<ByteArray, String>? = runCatching {
        val bytes = file(url, PICTURE).takeIf { it.exists() }?.readBytes() ?: return null
        typeOf(bytes)?.let { bytes to it }
    }.getOrNull()

    fun sound(url: String): File? = file(url, SOUND).takeIf { it.length() > 0 }
    fun noSound(url: String) { file(url, SOUND).delete() }

    private fun abouts(): List<Podcast.Episode> = folder.listFiles { f -> f.name.endsWith(ABOUT) }.orEmpty().mapNotNull { Podcast.Episode.from(runCatching { it.readText() }.getOrNull()) }

    /** Every episode that is saved or waits to be. */
    fun known(): List<Podcast.Episode> = abouts()

    /** An episode that is saved or waits to be, by its page on the web. My feed may have forgotten it by now. */
    fun episode(link: String): Podcast.Episode? = abouts().firstOrNull { it.link == link }

    /** Whether the sound is here already, for each episode that is saved or waits to be. */
    fun episodes(): Map<String, Boolean> = abouts().associate { it.link to (sound(it.url) != null) }

    /** Those of the [links] that can be read or heard without a connection. */
    fun here(links: List<String>): List<String> {
        val names = folder.list()?.toHashSet().orEmpty()
        if (names.isEmpty()) return emptyList()
        val heard = episodes().filterValues { it }.keys
        return links.filter { it in heard || file(it, TEXT).name in names }
    }

    class Holds(val stories: Int, val episodes: Int, val bytes: Long)

    fun holds(): Holds {
        val all = folder.listFiles().orEmpty()
        return Holds(all.count { it.name.endsWith(TEXT) }, all.count { it.name.endsWith(SOUND) }, all.sumOf { it.length() })
    }

    /** An episode that the person saved with the bookmark. */
    fun want(episode: Podcast.Episode) = note(episode)

    private fun note(episode: Podcast.Episode) {
        folder.mkdirs()
        val about = file(episode.url, ABOUT)
        if (!about.exists()) runCatching { about.writeText(episode.json()) }
    }

    fun clear() = synchronized(LOCK) {
        folder.listFiles()?.forEach { it.delete() }
        // The person's own choices stay
        ThemePreferences.prefs(app).edit().remove(LAST).apply()
    }

    // ---- saving ------------------------------------------------------------------------------

    /** Everything for one look. [stop] says that Android wants it to end, or that the Wi-Fi is gone. False when something is left. */
    fun save(stop: () -> Boolean): Boolean {
        folder.mkdirs()
        val stories = FeedOptions.get(app, FeedOptions.OFF_STORIES)
        val episodes = FeedOptions.get(app, FeedOptions.OFF_EPISODES)
        val sites = MySites(app)
        val later = ReadLater(app)
        if (stories < 2 || episodes < 2) sites.list().forEach { if (!stop()) runCatching { sites.refresh(it, force = false) } }
        val keep = HashSet<String>()
        var all = true
        if (stories != STORIES_OFF) all = saveStories(sites, later, if (stories < 2) MANY[stories] else 0, keep, stop)
        if (episodes != EPISODES_OFF) all = saveEpisodes(sites, later, if (episodes < 2) EACH[episodes] else 0, keep, stop) && all
        // Not in the middle of someone's reading or listening: Android keeps an open file until it is closed
        synchronized(LOCK) { folder.listFiles()?.forEach { if (it.name !in keep) it.delete() } }
        val holds = holds()
        ThemePreferences.prefs(app).edit().putLong(LAST, System.currentTimeMillis()).apply()
        OverlayDiagnostics.recordOffline(app, "stories=${holds.stories} episodes=${holds.episodes} ${holds.bytes / 1_000_000} MB ${if (all) "all done" else "not finished"} no room for $noRoom, ${java.time.Instant.ofEpochMilli(System.currentTimeMillis())}")
        return all
    }

    private fun canRead(link: String) = Net.allowed(link.replaceFirst("http://", "https://")) && !ArticleFinder.isGoogleNews(Uri.parse(link)) && YouTube.video(Uri.parse(link)) == null

    private fun saveStories(sites: MySites, later: ReadLater, many: Int, keep: MutableSet<String>, stop: () -> Boolean): Boolean {
        val tried = tried()
        val now = JSONObject()
        val hidden = FeedOptions.hidden(app).map { it.lowercase() }
        val sounds = episodes().keys
        val pictures = LinkedHashSet<String>()
        var all = true

        /** The article when it is here, or could be got now. */
        fun article(link: String, had: JSONObject?, put: (JSONObject) -> Unit): JSONObject? {
            if (had != null) return had
            val times = tried.optInt(link)
            if (times > 0) now.put(link, times)
            if (times >= ENOUGH) return null
            if (stop()) { all = false; return null }
            val result = articles(app, link)
            val found = result.article?.takeIf { it.optBoolean("keep") }
            if (found == null) now.put(link, if (Reader.again(result.why)) times + 1 else ENOUGH) else { put(found); now.remove(link) }
            return found
        }
        fun picturesOf(article: JSONObject?) {
            val blocks = article?.optJSONArray("blocks") ?: return
            (0 until blocks.length()).mapNotNull { blocks.optJSONObject(it)?.takeIf { b -> b.optString("k") == "img" }?.optString("u") }.take(MOST_PICTURES).forEach { pictures.add(it) }
        }

        later.list().filter { it.url !in sounds && canRead(it.url) }.forEach { item ->
            if (item.image.isNotEmpty()) pictures.add(item.image)
            picturesOf(article(item.url, later.text(item.url)) { later.keepText(item.url, it) })
        }
        val fresh = if (many == 0) emptyList() else sites.stories().let { s -> (0 until s.length()).map { s.getJSONObject(it) } }
            .filter { s -> !s.has("a") && (s.optBoolean("w") || canRead(s.optString("u"))) && hidden.none { h -> h in s.optString("t").lowercase() || h in s.optString("s").lowercase() || h in s.optString("u").lowercase() } }.take(many)
        fresh.forEach { s ->
            val link = s.optString("u")
            if (s.optString("i").isNotEmpty()) pictures.add(s.optString("i"))
            if (s.optBoolean("w")) return@forEach // a comic is all picture
            picturesOf(article(link, text(link)) { found -> runCatching { file(link, TEXT).writeText(found.toString()) } })
            keep.add(file(link, TEXT).name)
        }
        pictures.filter { it.startsWith("https:") }.forEach { url ->
            val at = file(url, PICTURE)
            keep.add(at.name)
            if (at.exists() || tried.optInt(url) >= ENOUGH) { if (!at.exists()) now.put(url, ENOUGH); return@forEach }
            if (stop()) { all = false; return@forEach }
            val answer = runCatching { Net.get(url) }.getOrNull()
            if (answer?.code == 200 && answer.body.size < MOST_PICTURE && typeOf(answer.body) != null) put(at, answer.body)
            else now.put(url, if (answer == null) tried.optInt(url) + 1 else ENOUGH)
        }
        runCatching { File(folder, TRIED).writeText(now.toString()) }
        keep.add(TRIED)
        return all
    }

    private fun tried(): JSONObject = runCatching { JSONObject(File(folder, TRIED).readText()) }.getOrDefault(JSONObject())

    private fun put(at: File, bytes: ByteArray) {
        val part = File(at.path + ".part")
        part.writeBytes(bytes)
        part.renameTo(at)
    }

    private var noRoom = 0

    private fun saveEpisodes(sites: MySites, later: ReadLater, each: Int, keep: MutableSet<String>, stop: () -> Boolean): Boolean {
        val heard = Heard(app).all()
        val known = abouts().associateBy { it.link }
        // First what the person saved, then what they started, then the newest of every show
        val wanted = LinkedHashMap<String, Podcast.Episode>()
        later.list().forEach { item -> (known[item.url] ?: sites.episode(item.url))?.let { wanted[it.url] = it } }
        known.values.filter { e -> sound(e.url) != null && (Podcast.episode?.url == e.url || heard[e.url]?.let { !it.done && it.at > 0 } == true) }.forEach { wanted.putIfAbsent(it.url, it) }
        if (each > 0) {
            val news = sites.list().flatMap { site -> sites.of(site.id).filter { it.has("a") }.take(each).map { it to site.title } }.sortedByDescending { it.first.optLong("d") }
            news.forEach { (story, show) -> MySites.episode(story, show)?.let { wanted.putIfAbsent(it.url, it) } }
        }
        val room = SPACE[FeedOptions.get(app, FeedOptions.OFF_SPACE)] * 1_000_000L
        var used = 0L
        var all = true
        noRoom = 0
        wanted.values.filter { heard[it.url]?.done != true || Podcast.episode?.url == it.url }.forEach { e ->
            val at = file(e.url, SOUND)
            note(e)
            keep.add(file(e.url, ABOUT).name)
            if (at.length() > 0) {
                if (used + at.length() > room) { noRoom++; return@forEach }
            } else {
                if (stop()) { all = false; return@forEach }
                val most = minOf(room - used, folder.usableSpace - LEAVE_FREE)
                val part = File(at.path + ".part")
                val how = if (most <= 0) Net.Saved.TOO_BIG else runCatching { Net.save(e.url, part, most, stop) }.getOrDefault(Net.Saved.FAILED)
                if (how == Net.Saved.OK) part.renameTo(at) else part.delete()
                if (how == Net.Saved.TOO_BIG) noRoom++
                if (how == Net.Saved.STOPPED) all = false
                if (how != Net.Saved.OK) return@forEach
            }
            used += at.length()
            keep.add(at.name)
            told()
        }
        return all
    }

    companion object {
        private val LOCK = Any()
        private const val TEXT = ".text"
        private const val PICTURE = ".pic"
        private const val SOUND = ".sound"
        private const val ABOUT = ".about"
        private const val TRIED = "tried-39.json" // up to version 38 every article counted as one that a site doesn't give
        private const val LAST = "offline_at"
        private const val JOB = 27
        private const val JOB_NOW = 28
        private const val EVERY_MS = 6 * 3_600_000L
        private const val SOON_MS = 3_600_000L
        private const val ENOUGH = 3
        private const val MOST_PICTURES = 8
        private const val MOST_PICTURE = 3_500_000
        private const val LEAVE_FREE = 500_000_000L
        private const val STORIES_OFF = 3
        private const val EPISODES_OFF = 3
        private val MANY = intArrayOf(30, 100)
        private val EACH = intArrayOf(1, 3)
        private val SPACE = longArrayOf(250, 500, 1_000, 3_000)

        /** Gets one article, away from the main thread. Replaced in tests. */
        @JvmField
        var articles: (Context, String) -> Reader.Result = ::read

        private var reader: Reader? = null

        private fun read(context: Context, link: String): Reader.Result {
            var out = Reader.Result(null, "no answer")
            val done = CountDownLatch(1)
            Handler(Looper.getMainLooper()).post {
                runCatching { (reader ?: Reader(context).also { reader = it }).get(link) { out = it; done.countDown() } }.onFailure { done.countDown() }
            }
            done.await(25, TimeUnit.SECONDS)
            return out
        }

        private fun readerAway() = Handler(Looper.getMainLooper()).post { reader?.stop(); reader = null }

        /** By its first bytes, whatever the site calls it. Drawings that could hold a script are never one of these. */
        fun typeOf(b: ByteArray): String? {
            fun at(i: Int, s: String) = b.size > i + s.length && s.indices.all { b[i + it] == s[it].code.toByte() }
            return when {
                b.size > 3 && b[0] == 0xFF.toByte() && b[1] == 0xD8.toByte() -> "image/jpeg"
                at(1, "PNG\r\n") -> "image/png"
                at(0, "GIF8") -> "image/gif"
                at(0, "RIFF") && at(8, "WEBP") -> "image/webp"
                at(4, "ftypavif") -> "image/avif"
                else -> null
            }
        }

        fun lastLook(context: Context): Long = ThemePreferences.prefs(context).getLong(LAST, 0L)
        fun isOn(context: Context) = FeedOptions.get(context, FeedOptions.OFF_STORIES) != STORIES_OFF || FeedOptions.get(context, FeedOptions.OFF_EPISODES) != EPISODES_OFF

        // ---- when ----------------------------------------------------------------------------

        private val listeners = LinkedHashSet<() -> Unit>()
        fun listen(listener: () -> Unit) { listeners.add(listener) }
        fun forget(listener: () -> Unit) { listeners.remove(listener) }
        fun told() = Handler(Looper.getMainLooper()).post { listeners.toList().forEach { it() } }

        private fun job(context: Context, id: Int) = JobInfo.Builder(id, ComponentName(context, Save::class.java)).setRequiredNetworkType(JobInfo.NETWORK_TYPE_UNMETERED)

        /** Every few hours on Wi-Fi, when Android finds it a good moment. Android loses this at a restart, and the feed asks again. */
        fun schedule(context: Context) {
            val app = context.applicationContext ?: context
            val jobs = app.getSystemService(JobScheduler::class.java) ?: return
            if (!isOn(app)) {
                jobs.cancel(JOB)
                return jobs.cancel(JOB_NOW)
            }
            if (jobs.getPendingJob(JOB) == null) jobs.schedule(job(app, JOB).setPeriodic(EVERY_MS).setRequiresBatteryNotLow(true).build())
            if (System.currentTimeMillis() - lastLook(app) !in 0 until SOON_MS) soon(app)
        }

        /** As soon as there is Wi-Fi. */
        fun soon(context: Context) {
            val app = context.applicationContext ?: context
            if (isOn(app)) runCatching { app.getSystemService(JobScheduler::class.java)?.schedule(job(app, JOB_NOW).build()) }
        }

        /** Another choice in the settings: what is no longer wanted goes at once, and the rest comes on Wi-Fi. */
        fun chosen(context: Context) {
            val app = context.applicationContext ?: context
            turn++
            Thread {
                // One that is under way ends on its own now
                for (i in 0 until 300) if (busy.get()) Thread.sleep(100) else break
                runCatching { look(app) { true } }
                schedule(app)
                soon(app)
            }.start()
        }

        private val busy = AtomicBoolean()
        @Volatile private var turn = 0

        /** True when nothing is left to do. */
        fun look(context: Context, stop: () -> Boolean): Boolean {
            if (!busy.compareAndSet(false, true)) return true
            val mine = turn
            return try {
                Offline(context).save { stop() || turn != mine }
            } finally {
                busy.set(false)
                readerAway()
                told()
            }
        }
    }

    class Save : JobService() {
        @Volatile private var stopped = false

        override fun onStartJob(params: JobParameters): Boolean {
            stopped = false
            Thread {
                val done = runCatching { look(applicationContext) { stopped || FeedOptions.isMetered(applicationContext) } }
                    .onFailure { OverlayDiagnostics.recordOffline(applicationContext, "error ${it.javaClass.simpleName}") }.getOrDefault(true)
                if (!stopped) jobFinished(params, !done && params.jobId == JOB_NOW)
            }.start()
            return true
        }

        override fun onStopJob(params: JobParameters): Boolean {
            stopped = true
            return params.jobId == JOB_NOW
        }
    }
}
