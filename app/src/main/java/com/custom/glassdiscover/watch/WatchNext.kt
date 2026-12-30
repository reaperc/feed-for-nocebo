package com.custom.glassdiscover.watch

import android.content.Context
import android.net.Uri
import com.custom.glassdiscover.listen.UpNext
import com.custom.glassdiscover.mine.YouTube
import com.custom.glassdiscover.theme.FeedOptions
import com.custom.glassdiscover.theme.ThemePreferences
import org.json.JSONArray
import org.json.JSONObject

/**
 * The videos that the person put in line. They play one after the other in the feed's own player: see [VideoPanel].
 * [com.custom.glassdiscover.listen.Radio] has a line of its own, because a video can't go on with the feed closed.
 */
class WatchNext(private val context: Context) {
    class Item(val title: String, val source: String, val link: String, val video: YouTube.Video)

    fun list(): List<Item> = read(ThemePreferences.prefs(context).getString(KEY, null))

    private fun read(text: String?): List<Item> {
        val a = runCatching { JSONArray(text ?: "[]") }.getOrDefault(JSONArray())
        return (0 until minOf(a.length(), UpNext.MOST)).mapNotNull { a.optJSONObject(it)?.let { o -> item(o.optString("t"), o.optString("s"), o.optString("u")) } }.distinctBy { it.video.id }
    }

    /** What comes after the one with this [id]. Nothing while the person has this switched off. */
    fun after(id: String?): Item? = if (FeedOptions.queuesVideos(context)) list().firstOrNull { it.video.id != id } else null

    fun add(item: Item) = write(list().filter { it.video.id != item.video.id } + item)

    fun remove(id: String?) = list().let { all -> all.filter { it.video.id != id }.let { if (it.size != all.size) write(it) } }

    fun write(all: List<Item>) {
        ThemePreferences.prefs(context).edit().putString(KEY, text(all).toString()).apply()
        UpNext.changed()
    }

    private fun text(all: List<Item>) = JSONArray(all.takeLast(UpNext.MOST).map { JSONObject().put("t", it.title).put("s", it.source).put("u", it.link) })

    /** The addresses that the button on a story knows it by. */
    fun forPage(): List<String> = list().map { it.link }

    fun save(): JSONArray = text(list())

    /** From a backup. What is in line here already stays in front. */
    fun merge(more: JSONArray?) {
        val now = list()
        val new = read(more?.toString()).filter { m -> now.none { it.video.id == m.video.id } }
        if (new.isNotEmpty()) write((now + new).take(UpNext.MOST))
    }

    companion object {
        private const val KEY = "video_own"

        /** Null when the link isn't one video. */
        fun item(title: String, source: String, link: String): Item? {
            if (link.length > 3_000) return null
            val video = YouTube.video(Uri.parse(link)) ?: return null
            return Item(title.replace(Regex("[\\s\\p{Cntrl}]+"), " ").trim().take(300), source.replace(Regex("[\\s\\p{Cntrl}]+"), " ").trim().take(80), link, video)
        }
    }
}
