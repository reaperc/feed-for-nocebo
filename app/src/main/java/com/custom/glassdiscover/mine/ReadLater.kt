package com.custom.glassdiscover.mine

import android.content.Context
import com.custom.glassdiscover.theme.FeedOptions
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest

/** The stories that the person saved, newest first, and the text of those that a site lets be kept. Only on the phone. */
class ReadLater(context: Context) {
    private val folder = File((context.applicationContext ?: context).filesDir, "read_later").apply { mkdirs() }
    private val listFile = File(folder, "list.json")

    class Item(val title: String, val url: String, val source: String, val image: String, val at: Long, val opened: Boolean, val from: String, val folder: String = "", val openedAt: Long = 0) {
        fun json(): JSONObject = JSONObject().put("t", title).put("u", url).put("s", source).put("i", image).put("at", at).put("opened", opened).put("g", from).apply { if (folder.isNotEmpty()) put("f", folder); if (opened && openedAt > 0) put("oa", openedAt) }
        fun with(title: String = this.title, url: String = this.url, image: String = this.image, opened: Boolean = this.opened, from: String = this.from, folder: String = this.folder, openedAt: Long = this.openedAt) = Item(title, url, source, image, at, opened, from, folder, openedAt)
    }

    fun list(): List<Item> = synchronized(LOCK) {
        val saved = runCatching { JSONArray(listFile.readText()) }.getOrNull() ?: return emptyList()
        (0 until saved.length()).mapNotNull { saved.optJSONObject(it)?.let(::item) }
    }

    fun has(url: String) = list().any { it.url == url || it.from == url }

    /** False when it isn't a story on the web. One that is saved again comes to the front. */
    fun add(title: String, url: String, source: String, image: String, at: Long = System.currentTimeMillis()): Boolean = synchronized(LOCK) {
        val new = item(JSONObject().put("t", title).put("u", url).put("s", source).put("i", image).put("at", at)) ?: return false
        val now = list()
        // Saved again, it stays in its folder
        val folder = now.firstOrNull { it.url == new.url || it.from == new.url }?.folder.orEmpty()
        write(listOf(new.with(folder = folder)) + now.filter { it.url != new.url && it.from != new.url })
        true
    }

    /** What a backup brings, below or between what is here already. Returns how many were new. */
    fun merge(more: JSONArray): Int = synchronized(LOCK) {
        val now = list()
        val known = now.mapTo(HashSet()) { it.url }
        val new = (0 until minOf(more.length(), MOST)).mapNotNull { more.optJSONObject(it)?.let(::item) }.filter { known.add(it.url) }
        if (new.isNotEmpty()) write((now + new).sortedByDescending { it.at })
        new.size
    }

    /** Google News only gives its own address first. This is the article behind it. */
    fun found(from: String, article: String) = change(from) { it.with(url = article, from = from) }

    /** For a story that came without a picture. */
    fun picture(url: String, image: String) = change(url) { if (it.image.isEmpty() && image.startsWith("https:")) it.with(image = image) else it }

    fun opened(url: String) = change(url) { it.with(opened = true, openedAt = System.currentTimeMillis()) }

    private fun change(url: String, to: (Item) -> Item?) = synchronized(LOCK) {
        val now = list()
        if (now.any { it.url == url || it.from == url }) write(now.mapNotNull { if (it.url == url || it.from == url) to(it) else it }.distinctBy { it.url })
    }

    fun remove(url: String) = change(url) { null }
    /** All that were read, or only those in one [folder]. */
    @JvmOverloads fun removeOpened(folder: String? = null) = synchronized(LOCK) { write(list().filter { !it.opened || folder != null && it.folder != folder }) }

    /**
     * The stories that were read a week or a month ago leave by themselves, if the person wants that. One that was read
     * only in part stays, and so does one that [stays], like an episode that was heard in part. True when some left.
     */
    fun cleanUp(app: Context, stays: (Item) -> Boolean = { false }): Boolean {
        val days = FeedOptions.get(app, FeedOptions.LATER_CLEAN).let { intArrayOf(0, 7, 30).getOrElse(it) { 0 } }
        if (days == 0) return false
        val places = com.custom.glassdiscover.read.Places(app)
        return synchronized(LOCK) {
            val now = System.currentTimeMillis()
            // One that was opened before the app wrote down when, counts from today
            var new = false
            val all = list().map { if (it.opened && it.openedAt == 0L) it.with(openedAt = now).also { new = true } else it }
            val left = all.filterNot { it.opened && now - it.openedAt > days * 86_400_000L && places.of(it.url) == 0.0 && !stays(it) }
            if (new || left.size < all.size) write(left)
            left.size < all.size
        }
    }

    private fun item(from: JSONObject): Item? {
        val url = web(from.optString("u")) ?: return null
        val title = FeedParser.plain(from.optString("t").take(1000).replace("&", "&amp;").replace("<", "&lt;")).take(300)
        val at = from.optLong("at").takeIf { it in 1..System.currentTimeMillis() + 86_400_000L } ?: System.currentTimeMillis()
        return Item(title.ifEmpty { url }, url, from.optString("s").replace(Regex("\\s+"), " ").trim().take(80), web(from.optString("i"))?.takeIf { it.startsWith("https:") }.orEmpty(), at, from.optBoolean("opened"), web(from.optString("g")).orEmpty(), folderName(from.optString("f")).orEmpty(), from.optLong("oa").takeIf { it in 1..System.currentTimeMillis() + 86_400_000L } ?: 0)
    }

    private fun web(url: String): String? = url.trim().takeIf { it.length in 10..3000 && it.matches(Regex("https?://[^\\s/\"<>\\\\]+(/\\S*)?")) }

    private fun write(items: List<Item>) {
        val keep = items.take(MOST)
        val part = File(folder, "list.new")
        part.writeText(JSONArray(keep.map { it.json() }).toString())
        part.renameTo(listFile)
        val names = keep.mapTo(HashSet()) { textFile(it.url).name }
        folder.listFiles()?.filter { it.name.endsWith(".text") && it.name !in names }?.forEach { it.delete() }
    }

    // ---- folders ------------------------------------------------------------------------------

    /** The names that the person gave, in their order. A story is in one of them or in none. */
    fun folders(): List<String> = synchronized(LOCK) {
        val kept = runCatching { JSONArray(foldersFile.readText()) }.getOrNull()
        val named = (0 until (kept?.length() ?: 0)).mapNotNull { folderName(kept!!.optString(it)) }
        // One that only a story knows, as after a crash between two files, is still there
        (named + list().map { it.folder }.filter { it.isNotEmpty() }).distinctBy { it.lowercase() }.take(MOST_FOLDERS)
    }

    private val foldersFile = File(folder, "folders.json")

    private fun writeFolders(all: List<String>) {
        val part = File(folder, "folders.new")
        part.writeText(JSONArray(all.take(MOST_FOLDERS)).toString())
        part.renameTo(foldersFile)
    }

    /** The name as it's kept, also when it was there before. Null when it can't be one, or when there are too many. */
    fun addFolder(name: String): String? = synchronized(LOCK) {
        val new = folderName(name) ?: return null
        val now = folders()
        now.firstOrNull { it.equals(new, ignoreCase = true) }?.let { return it }
        if (now.size >= MOST_FOLDERS) return null
        writeFolders(now + new)
        new
    }

    /** Puts a story in a folder, which is made if it isn't there, or in none with an empty name. */
    fun move(url: String, folder: String) = synchronized(LOCK) {
        val to = if (folder.isBlank()) "" else addFolder(folder) ?: return@synchronized
        change(url) { it.with(folder = to) }
    }

    /** False when there is another one with that name. */
    fun renameFolder(from: String, name: String): Boolean = synchronized(LOCK) {
        val new = folderName(name) ?: return false
        val now = folders()
        if (from !in now || now.any { it != from && it.equals(new, ignoreCase = true) }) return false
        writeFolders(now.map { if (it == from) new else it })
        write(list().map { if (it.folder == from) it.with(folder = new) else it })
        true
    }

    /** The stories in it stay saved. */
    fun removeFolder(name: String) = synchronized(LOCK) {
        val rest = folders().filter { it != name }
        write(list().map { if (it.folder == name) it.with(folder = "") else it })
        writeFolders(rest)
    }

    /** From a backup. Those of its stories came with them. */
    fun mergeFolders(more: JSONArray?) = synchronized(LOCK) {
        (0 until minOf(more?.length() ?: 0, MOST_FOLDERS)).forEach { addFolder(more!!.optString(it)) }
    }

    private fun folderName(name: String): String? = name.replace(Regex("[\\s\\p{Cntrl}]+"), " ").trim().take(40).trim().takeIf { it.isNotEmpty() }

    // ---- the text, for reading without a connection ------------------------------------------

    private fun textFile(url: String): File {
        val name = MessageDigest.getInstance("SHA-256").digest(url.toByteArray()).take(16).joinToString("") { "%02x".format(it) }
        return File(folder, "$name.text")
    }

    fun keepText(url: String, article: JSONObject) = synchronized(LOCK) {
        if (list().any { it.url == url }) runCatching { textFile(url).writeText(article.toString()) }
    }

    fun text(url: String): JSONObject? = runCatching { JSONObject(textFile(url).readText()) }.getOrNull()

    /** [sounds]: for each episode, whether its sound is on the phone. */
    @JvmOverloads
    fun forPage(sounds: Map<String, Boolean> = emptyMap()): JSONArray = JSONArray(list().map {
        it.json().put("kept", sounds[it.url] ?: textFile(it.url).exists()).apply { if (it.url in sounds) put("a", true) }
    })

    private companion object {
        val LOCK = Any()
        const val MOST = 500
        const val MOST_FOLDERS = 30
    }
}
