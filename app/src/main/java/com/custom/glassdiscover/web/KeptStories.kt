package com.custom.glassdiscover.web

import android.content.Context
import com.custom.glassdiscover.theme.Looks
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.Executors

/**
 * The Discover stories that the app loaded last. Those not reached yet come first the next time, without
 * asking Google, and all of them stand in when Google sends none, so that a feed is never replaced by an
 * empty page. Kept only on the phone, for two days at most, and gone when another account signs in.
 */
class KeptStories {
    class Kept(val key: String, val url: String, val html: String, val styles: List<Int>, val at: Long, var seen: Boolean)

    private val stories = LinkedHashMap<String, Kept>()
    private val given = HashSet<String>()
    private val seen = LinkedHashSet<String>()
    private val styles = LinkedHashMap<Int, String>()
    private var frame = JSONObject()
    private var dark: Boolean? = null
    private var file: File? = null
    private val writer = Executors.newSingleThreadExecutor { Thread(it, "kept-stories").apply { isDaemon = true } }

    /** Reads what the last run kept, once. Google's stories for the dark theme don't fit the light one. */
    fun open(context: Context) {
        if (file == null) {
            file = File((context.applicationContext ?: context).filesDir, "discover_kept.json")
            runCatching { read(JSONObject(file!!.readText())) }.onFailure { empty() }
        }
        val now = Looks.current(context).dark
        if (dark != null && dark != now) clear()
        dark = now
        val old = Now.ms() - KEEP_MS
        stories.values.removeAll { it.at < old || it.at > Now.ms() + KEEP_MS }
    }

    /** A page that just opened has none of them yet. */
    fun newPage() = given.clear()

    /** Stories that the reader hasn't reached, and not older than half a day. */
    fun take(): List<Kept>? {
        val old = Now.ms() - FRESH_MS
        val some = stories.values.filter { !it.seen && it.at > old && it.key !in given }.take(12)
        given.addAll(some.map { it.key })
        return some.ifEmpty { null }
    }

    /** Enough to stand in for a page without stories. */
    fun enough() = stories.size >= ENOUGH
    fun count() = stories.size
    fun newestAt() = stories.values.maxOfOrNull { it.at } ?: 0L

    /** All that is kept, for a page that shows only these: unread ones first, the newest on top. */
    fun all(): List<Kept> {
        val some = stories.values.sortedWith(compareBy<Kept> { it.seen }.thenByDescending { it.at }).take(40)
        given.clear()
        given.addAll(some.map { it.key })
        return some
    }

    fun add(batch: JSONObject): List<Kept> {
        batch.optJSONObject("styles")?.let { new -> new.keys().forEach { id -> id.toIntOrNull()?.let { styles[it] = new.optString(id) } } }
        batch.optJSONObject("frame")?.let { frame = it }
        val ids = batch.optJSONArray("ids")?.let { a -> (0 until a.length()).map { a.optInt(it) } }.orEmpty()
        val list = batch.optJSONArray("stories") ?: JSONArray()
        val now = Now.ms()
        val all = (0 until list.length()).mapNotNull { list.optJSONObject(it) }.map {
            val key = it.optString("k").ifEmpty { it.optString("url") }
            Kept(key, it.optString("url"), it.optString("html"), ids, now, key in seen)
        }
        all.forEach { s ->
            given.add(s.key)
            stories.remove(s.key)
            stories[s.key] = s
        }
        // Those already read go first when there are too many
        while (stories.size > MOST) stories.remove((stories.values.firstOrNull { it.seen } ?: stories.values.first()).key)
        dropUnusedStyles()
        save()
        return all
    }

    fun styleIds(): Set<Int> = styles.keys

    /** What a page gets: the stories, which styles each needs, and the text of those it doesn't have. */
    fun answer(some: List<Kept>, known: Set<Int>): JSONObject {
        val texts = JSONObject()
        some.flatMap { it.styles }.distinct().filter { it !in known }.forEach { id -> styles[id]?.let { texts.put(id.toString(), it) } }
        return JSONObject()
            .put("stories", JSONArray(some.map { JSONObject().put("html", it.html).put("url", it.url).put("s", JSONArray(it.styles)) }))
            .put("styles", texts)
    }

    /** The boxes around Google's stories, by their class names only, so that the styles fit there too. */
    fun frame() = frame

    fun seen(key: String) {
        seen.add(key)
        if (seen.size > 1000) seen.remove(seen.first())
        stories[key]?.let { if (!it.seen) { it.seen = true; save() } }
    }

    fun clear() {
        empty()
        seen.clear()
        given.clear()
        save()
    }

    private fun empty() {
        stories.clear()
        styles.clear()
        frame = JSONObject()
    }

    private fun dropUnusedStyles() {
        val used = stories.values.flatMapTo(HashSet()) { it.styles }
        styles.keys.retainAll(used)
    }

    // ---- on the phone ----------------------------------------------------------------------

    private fun read(from: JSONObject) {
        dark = from.getBoolean("dark")
        frame = from.optJSONObject("frame") ?: JSONObject()
        from.getJSONObject("styles").let { s -> s.keys().forEach { styles[it.toInt()] = s.getString(it) } }
        val list = from.getJSONArray("stories")
        for (i in 0 until list.length()) {
            val s = list.getJSONObject(i)
            val ids = s.getJSONArray("s")
            stories[s.getString("k")] = Kept(s.getString("k"), s.getString("url"), s.getString("html"), (0 until ids.length()).map { ids.getInt(it) }, s.getLong("at"), s.getBoolean("seen"))
        }
        seen.addAll(stories.values.filter { it.seen }.map { it.key })
    }

    @Volatile
    private var turn = 0

    /** Written away from the screen's own thread, and only the last state of a quick series. */
    private fun save() {
        val to = file ?: return
        val now = ++turn
        val some = stories.values.map { Kept(it.key, it.url, it.html, it.styles, it.at, it.seen) }
        val texts = HashMap(styles)
        val around = frame.toString()
        val theme = dark ?: true
        writer.execute {
            runCatching {
                if (some.isEmpty()) { to.delete(); return@runCatching }
                Thread.sleep(if (now == turn) 150 else 0)
                if (now != turn) return@runCatching
                val out = JSONObject().put("dark", theme).put("frame", JSONObject(around))
                    .put("styles", JSONObject().apply { texts.forEach { (id, t) -> put(id.toString(), t) } })
                    .put("stories", JSONArray(some.map {
                        JSONObject().put("k", it.key).put("url", it.url).put("html", it.html).put("s", JSONArray(it.styles)).put("at", it.at).put("seen", it.seen)
                    }))
                val text = out.toString()
                if (text.length > MOST_CHARS) return@runCatching
                val part = File(to.path + ".new")
                part.writeText(text)
                part.renameTo(to)
            }
        }
    }

    /** For tests: waits until the phone has it. */
    fun written() { writer.submit {}.get() }

    /** For tests: as after a restart of the app. */
    fun forgetInMemory() { written(); empty(); seen.clear(); given.clear(); file = null; dark = null }

    companion object {
        const val ENOUGH = 3
        private const val MOST = 60
        private const val MOST_CHARS = 6_000_000
        private const val KEEP_MS = 48 * 3_600_000L
        private const val FRESH_MS = 12 * 3_600_000L
    }
}
