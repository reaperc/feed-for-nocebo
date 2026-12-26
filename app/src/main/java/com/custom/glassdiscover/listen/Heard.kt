package com.custom.glassdiscover.listen

import android.content.Context
import org.json.JSONObject
import java.io.File

/** How far the person got in each episode. Kept only on the phone, for the episodes heard last. */
class Heard(context: Context) {
    /** [at] and [of] in milliseconds. */
    class Place(val at: Int, val of: Int, val done: Boolean)

    private val file = File((context.applicationContext ?: context).filesDir, "episodes_heard.json")

    fun of(url: String): Place? = synchronized(LOCK) { read().optJSONObject(url)?.let(::place) }

    fun all(): Map<String, Place> = synchronized(LOCK) {
        val all = read()
        all.keys().asSequence().mapNotNull { key -> all.optJSONObject(key)?.let { key to place(it) } }.toMap()
    }

    fun keep(url: String, at: Int, of: Int, done: Boolean) = synchronized(LOCK) {
        val all = read()
        all.put(url, JSONObject().put("at", at).put("of", of).put("done", done).put("when", System.currentTimeMillis()))
        if (all.length() > MOST) all.keys().asSequence().toList().sortedBy { all.optJSONObject(it)?.optLong("when") ?: 0L }.take(all.length() - MOST).forEach { all.remove(it) }
        val part = File(file.path + ".new")
        part.writeText(all.toString())
        part.renameTo(file)
    }

    private fun place(o: JSONObject) = Place(o.optInt("at"), o.optInt("of"), o.optBoolean("done"))
    private fun read(): JSONObject = runCatching { JSONObject(file.readText()) }.getOrDefault(JSONObject())

    private companion object {
        val LOCK = Any()
        const val MOST = 300
    }
}
