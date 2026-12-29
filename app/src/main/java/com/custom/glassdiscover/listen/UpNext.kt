package com.custom.glassdiscover.listen

import android.content.Context
import com.custom.glassdiscover.read.Highlights
import com.custom.glassdiscover.theme.ThemePreferences
import org.json.JSONArray
import org.json.JSONObject

/** What the person put in line for [Radio], in their order. It stays until it was heard, passed over, or taken out. */
class UpNext(private val context: Context) {
    fun list(): List<Radio.Item> = runCatching { JSONArray(ThemePreferences.prefs(context).getString(KEY, "[]")) }.getOrDefault(JSONArray()).let { a ->
        (0 until minOf(a.length(), MOST)).mapNotNull { a.optJSONObject(it)?.let(::item) }.distinctBy { it.key }
    }

    fun has(key: String) = list().any { it.key == key }
    fun add(item: Radio.Item) = write(list().filter { it.key != item.key } + item)

    /** By its [Radio.Item.key], or by the address of its story. */
    fun remove(what: String) = list().let { all -> all.filterNot { it.key == what || it.link == what }.let { if (it.size != all.size) write(it) } }

    fun write(all: List<Radio.Item>) {
        val out = JSONArray(all.takeLast(MOST).map { JSONObject().put("t", it.title).put("s", it.source).put("u", it.link).put("i", it.picture).apply { it.episode?.let { e -> put("e", e.json()) } } })
        ThemePreferences.prefs(context).edit().putString(KEY, out.toString()).apply()
        listeners.toList().forEach { it() }
    }

    /** The addresses that the button on a story knows it by. */
    fun forPage(): JSONArray = JSONArray(list().map { it.link.ifEmpty { it.key } })

    private fun item(from: JSONObject): Radio.Item? {
        val episode = if (from.has("e")) Podcast.Episode.from(from.optString("e")) ?: return null else null
        val link = from.optString("u")
        if (episode == null && link.isEmpty()) return null
        return Radio.Item(from.optString("t"), from.optString("s"), link, from.optString("i"), episode, own = true)
    }

    companion object {
        private const val KEY = "radio_own"
        const val MOST = 50
        private val listeners = ArrayList<() -> Unit>()
        fun listen(listener: () -> Unit) { listeners.add(listener) }
        fun forget(listener: () -> Unit) { listeners.remove(listener) }
        fun keyOf(link: String) = Highlights.key(link)
    }
}
