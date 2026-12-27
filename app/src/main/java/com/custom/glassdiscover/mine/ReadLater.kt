package com.custom.glassdiscover.mine

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest

/** The stories that the person saved, newest first, and the text of those that a site lets be kept. Only on the phone. */
class ReadLater(context: Context) {
    private val folder = File((context.applicationContext ?: context).filesDir, "read_later").apply { mkdirs() }
    private val listFile = File(folder, "list.json")

    class Item(val title: String, val url: String, val source: String, val image: String, val at: Long, val opened: Boolean, val from: String) {
        fun json(): JSONObject = JSONObject().put("t", title).put("u", url).put("s", source).put("i", image).put("at", at).put("opened", opened).put("g", from)
    }

    fun list(): List<Item> = synchronized(LOCK) {
        val saved = runCatching { JSONArray(listFile.readText()) }.getOrNull() ?: return emptyList()
        (0 until saved.length()).mapNotNull { saved.optJSONObject(it)?.let(::item) }
    }

    fun has(url: String) = list().any { it.url == url || it.from == url }

    /** False when it isn't a story on the web. One that is saved again comes to the front. */
    fun add(title: String, url: String, source: String, image: String, at: Long = System.currentTimeMillis()): Boolean = synchronized(LOCK) {
        val new = item(JSONObject().put("t", title).put("u", url).put("s", source).put("i", image).put("at", at)) ?: return false
        write(listOf(new) + list().filter { it.url != new.url && it.from != new.url })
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
    fun found(from: String, article: String) = change(from) { Item(it.title, article, it.source, it.image, it.at, it.opened, from) }

    /** For a story that came without a picture. */
    fun picture(url: String, image: String) = change(url) { if (it.image.isEmpty() && image.startsWith("https:")) Item(it.title, it.url, it.source, image, it.at, it.opened, it.from) else it }

    fun opened(url: String) = change(url) { Item(it.title, it.url, it.source, it.image, it.at, true, it.from) }

    private fun change(url: String, to: (Item) -> Item?) = synchronized(LOCK) {
        val now = list()
        if (now.any { it.url == url || it.from == url }) write(now.mapNotNull { if (it.url == url || it.from == url) to(it) else it }.distinctBy { it.url })
    }

    fun remove(url: String) = change(url) { null }
    fun removeOpened() = synchronized(LOCK) { write(list().filter { !it.opened }) }

    private fun item(from: JSONObject): Item? {
        val url = web(from.optString("u")) ?: return null
        val title = FeedParser.plain(from.optString("t").take(1000).replace("&", "&amp;").replace("<", "&lt;")).take(300)
        val at = from.optLong("at").takeIf { it in 1..System.currentTimeMillis() + 86_400_000L } ?: System.currentTimeMillis()
        return Item(title.ifEmpty { url }, url, from.optString("s").replace(Regex("\\s+"), " ").trim().take(80), web(from.optString("i"))?.takeIf { it.startsWith("https:") }.orEmpty(), at, from.optBoolean("opened"), web(from.optString("g")).orEmpty())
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
    }
}
