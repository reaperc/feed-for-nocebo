package com.custom.glassdiscover.listen

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.widget.Toast
import com.custom.glassdiscover.R
import com.custom.glassdiscover.bridge.Launcher
import com.custom.glassdiscover.diagnostics.OverlayDiagnostics
import com.custom.glassdiscover.mine.Hidden
import com.custom.glassdiscover.mine.MySites
import com.custom.glassdiscover.mine.Net
import com.custom.glassdiscover.mine.Offline
import com.custom.glassdiscover.mine.ReadLater
import com.custom.glassdiscover.mine.YouTube
import com.custom.glassdiscover.read.Reader
import com.custom.glassdiscover.read.Speaker
import com.custom.glassdiscover.theme.FeedOptions
import com.custom.glassdiscover.theme.ThemePreferences
import com.custom.glassdiscover.web.ArticleFinder
import org.json.JSONObject

/**
 * My radio: the saved articles, read aloud, and the new episodes, one after the other. [Podcast] plays the episodes
 * and a [Speaker] of its own the articles, and [PodcastService] keeps both alive while the feed is closed. What can't
 * be played is passed over. Main thread only, apart from [collect].
 */
object Radio {
    /** An article to read aloud, unless it has an [episode]. */
    class Item(val title: String, val source: String, val link: String, val picture: String, val episode: Podcast.Episode?, /** See [Briefing]. */ val isBriefing: Boolean = false,
        /** The person put it in line themselves: see [UpNext]. */ val own: Boolean = false) {
        val key: String get() = episode?.url ?: UpNext.keyOf(link)
        fun chosen() = Item(title, source, link, picture, episode, isBriefing, own = true)
    }
    /** [left] of them wait for Wi-Fi, by the person's own choice. */
    class Found(val items: List<Item>, val left: Int)

    var isOn = false
        private set
    var queue: List<Item> = emptyList()
        private set
    var at = -1
        private set
    val item: Item? get() = if (isOn) queue.getOrNull(at) else null
    /** For a moment after something was passed over: what, and why. */
    var note = ""
        private set

    private val main = Handler(Looper.getMainLooper())
    private var app: Context? = null
    private var starting = false
    private var speaker: Speaker? = null
    private var reader: Reader? = null
    private var finder: ArticleFinder? = null
    private var awake: PowerManager.WakeLock? = null
    /** Goes up with every item, so that a late answer for an earlier one is known. */
    private var turn = 0
    /** Paused before it made a sound. */
    private var held = false
    /** An article that came while [held]. */
    private var waiting: JSONObject? = null
    private var inARow = 0
    private var played = 0
    private var passed = 0

    val state: Podcast.State get() {
        val now = item ?: return Podcast.State.OFF
        if (held) return Podcast.State.PAUSED
        if (now.episode != null) return Podcast.state.takeIf { it == Podcast.State.PLAYING || it == Podcast.State.PAUSED } ?: Podcast.State.LOADING
        return when (speaker?.state) {
            Speaker.State.PLAYING -> Podcast.State.PLAYING
            Speaker.State.PAUSED -> Podcast.State.PAUSED
            else -> Podcast.State.LOADING
        }
    }

    /** Of the article: the part being read, and how many there are. */
    val part get() = speaker?.at ?: 0
    val parts get() = if (speaker?.state == Speaker.State.PLAYING || speaker?.state == Speaker.State.PAUSED) speaker?.pieces?.size ?: 0 else 0
    fun speed() = speaker?.speed() ?: 100
    /** The voice that reads this very article right now, for the page that shows it. */
    fun voice(link: String): Speaker? = speaker?.takeIf { v -> item?.let { it.episode == null && it.link == link } == true && (v.state == Speaker.State.PLAYING || v.state == Speaker.State.PAUSED) }
    fun nextSpeed() { speaker?.nextSpeed() }

    // ---- what there is to play ---------------------------------------------------------------

    /** Reads files, so it belongs away from the main thread. */
    fun collect(context: Context): Found {
        val plays = FeedOptions.get(context, FeedOptions.RADIO_PLAYS)
        val later = ReadLater(context).list()
        val sites = MySites(context)
        val heard = Heard(context).all()
        val now = System.currentTimeMillis()
        val hidden = Hidden(context)
        val shows = if (sites.everHeard()) sites.list().map { site -> sites.of(site.id).filter { it.has("a") && !hidden.has(JSONObject().put("t", it.optString("t")).put("u", it.optString("u")).put("s", site.title)) }.mapNotNull { s -> MySites.episode(s, s.optString("s").ifEmpty { site.title })?.let { it to s.optLong("d") } } } else emptyList()
        val known = HashMap<String, Podcast.Episode>()
        Offline(context).known().forEach { known[it.link] = it }
        shows.flatten().forEach { known[it.first.link] = it.first }

        val begun = known.values.filter { e -> heard[e.url]?.let { !it.done && it.at > BEGUN_MS } == true }.sortedByDescending { e -> heard[e.url]?.at ?: 0 }
        val saved = later.mapNotNull { known[it.url] }
        val fresh = shows.flatMap { it.filter { (_, d) -> now - d < NEW_MS }.take(EACH) }.sortedByDescending { it.second }.map { it.first }
        val episodes = (saved + begun + fresh).distinctBy { it.url }.filter { heard[it.url]?.done != true }
            .map { Item(it.title, it.show, if (it.link == it.url) "" else it.link, it.picture, it) }
        val articles = later.filter { !it.opened && it.url !in known && YouTube.video(Uri.parse(it.url)) == null && Net.allowed(it.url.replaceFirst("http://", "https://")) }
            .map { Item(it.title, it.source, it.url, it.image, null) }

        val all = when (plays) {
            1 -> articles + episodes
            2 -> episodes + articles
            3 -> articles
            4 -> episodes
            else -> (0 until maxOf(articles.size, episodes.size)).flatMap { listOfNotNull(articles.getOrNull(it), episodes.getOrNull(it)) }
        }
        // The article that was stopped in the middle goes on first, but what the person put in line goes before everything
        val last = place(context)?.optString("u")
        val own = UpNext(context).list()
        val mine = own.mapTo(HashSet()) { it.key }
        val items = own + all.filter { it.key !in mine }.sortedBy { if (it.episode == null && it.link == last) 0 else 1 }
        val (can, not) = items.partition { may(context, it) }
        return Found(can.take(MOST), not.size)
    }

    private fun isHere(context: Context, item: Item) = if (item.episode != null) Offline(context).sound(item.episode.url) != null else textOf(context, item.link) != null
    private fun textOf(context: Context, link: String): JSONObject? = ReadLater(context).text(link) ?: Offline(context).text(link)

    /** Without Wi-Fi only what the person allows, and without any connection only what is on the phone. */
    private fun may(context: Context, item: Item): Boolean {
        if (item.isBriefing) return true
        if (!FeedOptions.isConnected(context)) return isHere(context, item)
        if (!FeedOptions.isMetered(context)) return true
        val data = FeedOptions.get(context, FeedOptions.RADIO_DATA)
        return data == 2 || item.episode == null && (data == 1 || item.own) || isHere(context, item)
    }

    // ---- in line -----------------------------------------------------------------------------

    private val plays get() = isOn && item?.isBriefing != true

    /** What comes after this one, or what the radio would begin with. */
    fun upNext(context: Context): List<Item> = if (plays) queue.drop(at + 1) else UpNext(context).list()

    /** Plays it after those that were put in line before. False when it's the one that plays right now. */
    fun add(context: Context, what: Item): Boolean {
        if (plays && item?.key == what.key) return false
        val new = what.chosen()
        UpNext(context).add(new)
        if (plays) {
            val rest = queue.drop(at + 1).filter { it.key != new.key }
            val before = rest.takeWhile { it.own }.size
            queue = queue.take(at + 1) + rest.take(before) + new + rest.drop(before)
            changed()
        }
        return true
    }

    fun remove(context: Context, what: String) {
        UpNext(context).remove(what)
        if (plays) { queue = queue.filterIndexed { i, it -> i <= at || it.key != what && it.link != what }; changed() }
    }

    /** The whole line in another order, or with something taken out. */
    fun arrange(context: Context, now: List<Item>) {
        if (plays) queue = queue.take(at + 1) + now
        // The one that plays now is still to be finished
        UpNext(context).write(listOfNotNull(item?.takeIf { plays && it.own }) + now.filter { it.own })
        if (plays) changed()
    }

    private fun done(what: Item?) { if (what?.own == true) app?.let { UpNext(it).remove(what.key) } }

    // ---- the buttons -------------------------------------------------------------------------

    /** The briefing's one button. It takes the place of whatever plays. */
    fun brief(context: Context) {
        if (item?.isBriefing == true) { if (state == Podcast.State.PAUSED) toggle(); return }
        stop()
        val to = context.applicationContext ?: context
        app = to
        queue = listOf(Item(Briefing.title(to), "", "", "", null, isBriefing = true))
        at = -1
        isOn = true
        played = 0
        passed = 0
        inARow = 0
        note = ""
        Sleep.cancel()
        go(0)
    }

    /** The one button. While the radio is on, it only makes it go on. */
    fun start(context: Context) {
        if (isOn) { if (state == Podcast.State.PAUSED) toggle(); return }
        if (starting) return
        starting = true
        val to = context.applicationContext ?: context
        app = to
        Thread {
            val found = runCatching { collect(to) }.getOrDefault(Found(emptyList(), 0))
            main.post {
                starting = false
                if (isOn) return@post
                if (found.items.isEmpty()) return@post say(if (found.left == 0) to.getString(R.string.radio_empty) else to.getString(R.string.radio_only_wifi))
                queue = found.items
                at = -1
                isOn = true
                played = 0
                passed = 0
                inARow = 0
                note = ""
                Sleep.set(SLEEP[FeedOptions.get(to, FeedOptions.RADIO_SLEEP)])
                go(0)
            }
        }.start()
    }

    fun toggle() {
        val now = item ?: return
        if (held) {
            held = false
            waiting?.let { waiting = null; return speak(it) }
            if (now.episode != null && Podcast.state == Podcast.State.TROUBLE) return Podcast.toggle()
            return go(at)
        }
        if (now.episode != null) return Podcast.toggle()
        val voice = speaker
        if (voice?.state == Speaker.State.PLAYING || voice?.state == Speaker.State.PAUSED) voice.toggle()
        else { held = true; changed() }
    }

    fun pause() {
        val now = item ?: return
        if (now.episode != null) return Podcast.pause()
        if (speaker?.state == Speaker.State.PLAYING) speaker?.pause()
        else if (state == Podcast.State.LOADING) { held = true; changed() }
    }

    /** Leaves this one for another time. */
    fun next() {
        if (!isOn) return
        inARow = 0
        note = ""
        if (item?.isBriefing != true) forgetPlace()
        done(item)
        go(at + 1)
    }

    /** A little back, or to the one before from the very beginning. */
    fun back() {
        val now = item ?: return
        val atStart = if (now.episode != null) Podcast.position() < 3_000 else part == 0
        if (atStart && at > 0) { note = ""; return go(at - 1) }
        if (now.episode != null) Podcast.skip(Podcast.BACK_MS) else goTo(part - 1)
    }

    fun on() { if (part + 1 < parts) goTo(part + 1) else if (parts > 0) next() }
    fun goTo(part: Int) { speaker?.goTo(part) }

    /** The person is done with it. An article goes on from here the next time. */
    fun stop() {
        if (!isOn) return
        app?.let { OverlayDiagnostics.recordRadio(it, "items=${queue.size} at=${at + 1} played=$played passed over=$passed" + (if (lastWhy.isEmpty()) "" else ", last: $lastWhy")) }
        turn++
        keepPlace()
        silence()
        isOn = false
        held = false
        waiting = null
        note = ""
        queue = emptyList()
        at = -1
        main.removeCallbacks(hush)
        Sleep.cancel()
        speaker?.destroy()
        speaker = null
        reader?.stop()
        reader = null
        finder?.stop()
        finder = null
        changed()
    }

    /** The person picked an episode. True when the radio is at that one already, and goes on with it. */
    fun makeWay(what: Podcast.Episode): Boolean {
        if (!isOn) return false
        if (item?.episode?.url == what.url) { if (state == Podcast.State.PAUSED) toggle(); return true }
        stop()
        return false
    }

    // ---- from one to the next ----------------------------------------------------------------

    private fun go(to: Int, hold: Boolean = false) {
        val context = app ?: return
        turn++
        silence()
        waiting = null
        held = hold
        // The Wi-Fi can have gone since the beginning
        var next = to
        while (next < queue.size && !may(context, queue[next])) next++
        val now = queue.getOrNull(next)
        if (now == null) {
            val nothing = played == 0 && passed > 0
            val waits = next > to
            val brief = queue.any { it.isBriefing }
            stop()
            return if (brief) Unit else say(context.getString(if (waits) R.string.radio_rest_waits else if (nothing) R.string.radio_none_played else R.string.radio_over))
        }
        at = next
        if (!hold) if (now.episode != null) Podcast.play(context, now.episode, forRadio = true) else read(context, now)
        changed()
    }

    private fun silence() {
        speaker?.stop()
        if (Podcast.state != Podcast.State.OFF) Podcast.close()
    }

    private fun read(context: Context, now: Item) {
        if (now.isBriefing) return write(context)
        textOf(context, now.link)?.let { return speak(it) }
        val mine = turn
        val link = Uri.parse(now.link)
        if (!ArticleFinder.isGoogleNews(link)) return fetch(context, now.link, mine)
        // Google News only says after a while where the article is
        (finder ?: ArticleFinder(context).also { finder = it }).find(link, ArticleFinder.TO_READ_MS) { found ->
            if (mine != turn) return@find
            if (found == link) return@find broke("no answer")
            ReadLater(context).found(now.link, found.toString())
            fetch(context, found.toString(), mine)
        }
    }

    private fun write(context: Context) {
        val mine = turn
        Thread {
            val text = runCatching { Briefing.make(context) }.onFailure { OverlayDiagnostics.recordTrouble(context, it) }.getOrNull()
            main.post {
                if (mine != turn) return@post
                if (text == null) { stop(); return@post say(context.getString(R.string.brief_empty)) }
                if (held) waiting = text else speak(text)
            }
        }.start()
    }

    private fun fetch(context: Context, link: String, mine: Int) {
        texts(context, link) { result ->
            if (mine != turn) return@texts
            val article = result.article ?: return@texts broke(result.why)
            if (article.optBoolean("keep")) ReadLater(context).keepText(link, article)
            if (held) waiting = article else speak(article)
        }
    }

    private fun speak(article: JSONObject) {
        val context = app ?: return
        val now = item ?: return
        if (article.optString("title").isBlank()) article.put("title", now.title)
        if (Speaker.piecesOf(article).size < 2) return broke("short")
        val voice = speaker ?: Speaker(context) { heardFromSpeaker() }.also { it.onEnd = { over() }; speaker = it }
        voice.play(article, place(context)?.takeIf { it.optString("u") == now.link }?.optInt("p")?.takeIf { !now.isBriefing } ?: 0)
    }

    private fun heardFromSpeaker() {
        val voice = speaker ?: return
        if (item?.episode != null) return
        if (voice.state == Speaker.State.PLAYING) sounds()
        if (voice.state == Speaker.State.PAUSED) keepPlace()
        changed()
        if (voice.state == Speaker.State.TROUBLE) {
            val why = voice.why
            // Without any voice app, no article can be read at all
            if (why == "engine") queue = queue.filterIndexed { i, it -> i <= at || it.episode != null }
            broke(why)
        }
    }

    /** This one can be heard, so whatever was wrong is over. */
    fun sounds() { inARow = 0 }

    /** This one was heard to its end. */
    fun over() {
        val context = app ?: return
        val now = item ?: return
        played++
        done(now)
        if (now.episode == null && !now.isBriefing) {
            forgetPlace()
            ReadLater(context).opened(now.link)
            Offline.told()
        }
        val rest = Sleep.atEnd
        if (rest) Sleep.cancel()
        go(at + 1, hold = rest)
    }

    private var lastWhy = ""

    /** This one can't be played. On with the next, unless another app holds the sound or nothing works at all. */
    fun broke(why: String) {
        val context = app ?: return
        val now = item ?: return
        if (why == "busy") { held = true; return changed() }
        lastWhy = why
        if (now.isBriefing) {
            val words = speaker?.trouble.orEmpty()
            stop()
            return say(words.ifEmpty { context.getString(R.string.listen_broke) })
        }
        passed++
        // One that didn't load may work another time. The others never will
        if (why in setOf("subscribers", "refused", "gone", "short", Reader.NOT_HTML)) done(now)
        val mine = ++turn
        if (now.episode == null) forgetPlace()
        if (++inARow >= ENOUGH) { stop(); return say(context.getString(R.string.radio_many)) }
        note = context.getString(R.string.radio_passed, now.title, context.getString(when (why) {
            "subscribers" -> R.string.radio_why_subscribers
            "refused" -> R.string.radio_why_refused
            "gone" -> R.string.radio_why_gone
            "short", Reader.NOT_HTML -> R.string.radio_why_short
            "engine" -> R.string.radio_why_engine
            "voice" -> R.string.radio_why_voice
            else -> R.string.radio_why_no_answer
        }))
        main.removeCallbacks(hush)
        main.postDelayed(hush, NOTE_MS)
        // Not right here: this is the middle of the player's own call
        main.post { if (mine == turn && isOn) go(at + 1, hold = held) }
    }

    private val hush = Runnable { note = ""; changed() }

    private fun changed() {
        val context = app ?: return
        stayAwake(context, isOn && (state == Podcast.State.PLAYING || state == Podcast.State.LOADING))
        Podcast.tell(context)
    }

    /** While it reads aloud or gets the next one. The lock ends by itself, and every part of an article renews it. */
    private fun stayAwake(context: Context, on: Boolean) {
        if (!on) { awake?.let { if (it.isHeld) runCatching { it.release() } }; return }
        val lock = awake ?: context.getSystemService(PowerManager::class.java)?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "${Launcher.AGENT}:radio")?.apply { setReferenceCounted(false) }?.also { awake = it }
        runCatching { lock?.acquire(AWAKE_MS) }
    }

    /** Short words over whatever is on the screen. */
    private fun say(words: String) { app?.let { runCatching { Toast.makeText(it, words, Toast.LENGTH_LONG).show() } } }

    // ---- where an article was stopped --------------------------------------------------------

    private fun place(context: Context): JSONObject? = ThemePreferences.prefs(context).getString(PLACE, null)?.let { runCatching { JSONObject(it) }.getOrNull() }

    private fun keepPlace() {
        val context = app ?: return
        val now = item ?: return
        if (now.episode == null && !now.isBriefing && parts > 0 && part > 0) ThemePreferences.prefs(context).edit().putString(PLACE, JSONObject().put("u", now.link).put("p", part).toString()).apply()
    }

    private fun forgetPlace() { app?.let { ThemePreferences.prefs(it).edit().remove(PLACE).apply() } }

    /** Gets one article. Replaced in tests. */
    @JvmField
    var texts: (Context, String, (Reader.Result) -> Unit) -> Unit = { context, link, then -> (reader ?: Reader(context).also { reader = it }).get(link, then) }

    private const val PLACE = "radio_place"
    private const val MOST = 100
    private const val EACH = 3
    private const val NEW_MS = 30 * 86_400_000L
    private const val BEGUN_MS = 30_000
    private const val ENOUGH = 6
    private const val NOTE_MS = 7_000L
    private const val AWAKE_MS = 15 * 60_000L
    private val SLEEP = intArrayOf(0, 15, 30, 45, 60)
}
