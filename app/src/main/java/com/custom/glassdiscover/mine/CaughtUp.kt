package com.custom.glassdiscover.mine

import android.content.Context
import com.custom.glassdiscover.home.StoryActivity
import com.custom.glassdiscover.theme.FeedOptions
import com.custom.glassdiscover.web.Now
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Where the person stopped last time on My feed. What has come since stands above the line, and what was there before
 * below it. Only numbers made from the addresses are kept, on the phone. A look at another app for a moment is still
 * the same visit, so the line doesn't move while somebody is reading.
 */
class CaughtUp(context: Context) {
    private val app = context.applicationContext ?: context
    private val file = File(app.filesDir, "caught_up.json")

    private class State(val at: Long, val base: LinkedHashSet<Int>, val had: LinkedHashSet<Int>)

    private fun numbers(a: JSONArray?) = LinkedHashSet<Int>().apply { for (i in 0 until (a?.length() ?: 0)) add(a!!.optInt(i)) }
    private fun read(): State = runCatching { JSONObject(file.readText()) }.getOrDefault(JSONObject()).let { State(it.optLong("at"), numbers(it.optJSONArray("base")), numbers(it.optJSONArray("had"))) }

    private fun write(s: State) {
        val part = File(file.path + ".new")
        fun last(all: Set<Int>) = JSONArray(all.toList().takeLast(MOST) as List<*>)
        part.writeText(JSONObject().put("at", s.at).put("base", last(s.base)).put("had", last(s.had)).toString())
        part.renameTo(file)
    }

    /** What was there at the end of the visit before this one. */
    private fun baseAt(s: State, now: Long) = if (now - s.at !in 0..PAUSE_MS) s.had else s.base

    /** Puts what is new above the rest, and marks it with "n". Null, and no change, on the first visit of all. */
    fun arrange(stories: List<JSONObject>): List<JSONObject> = synchronized(LOCK) {
        if (!FeedOptions.isOn(app, FeedOptions.CAUGHT_UP)) return stories
        val before = baseAt(read(), Now.ms())
        if (before.isEmpty()) return stories
        val (old, new) = stories.partition { number(it) in before }
        // After a very long time, or with a whole new list, there is nothing to go on from
        if (old.isEmpty()) return stories
        new.forEach { it.put("n", 1) }
        old.forEach { it.put("n", 0) }
        new + old
    }

    /** These are on the screen now. */
    fun seen(stories: List<JSONObject>) = synchronized(LOCK) {
        if (!FeedOptions.isOn(app, FeedOptions.CAUGHT_UP) || stories.isEmpty()) return@synchronized
        val s = read()
        val now = Now.ms()
        val had = LinkedHashSet(s.had)
        stories.forEach { val n = number(it); had.remove(n); had.add(n) }
        write(State(now, baseAt(s, now), had))
    }

    /** The feed closes or another tab opens. The time away counts from here. */
    fun left() = synchronized(LOCK) { if (file.exists() && FeedOptions.isOn(app, FeedOptions.CAUGHT_UP)) read().let { write(State(maxOf(it.at, Now.ms()), it.base, it.had)) } }

    fun clear() = synchronized(LOCK) { file.delete() }

    private fun number(s: JSONObject) = StoryActivity.number(s.optString("u"))

    private companion object {
        val LOCK = Any()
        const val PAUSE_MS = 30 * 60_000L
        const val MOST = 3000
    }
}
