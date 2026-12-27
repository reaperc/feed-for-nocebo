package com.custom.glassdiscover.mine

import android.content.Context
import com.custom.glassdiscover.theme.ThemePreferences
import org.json.JSONArray
import org.json.JSONObject

/** A short list of things to do, kept on the phone and in the backup file. */
class Notes(private val context: Context) {
    fun list(): JSONArray = tidy(runCatching { JSONArray(ThemePreferences.prefs(context).getString(KEY, "[]")) }.getOrDefault(JSONArray()))
    private fun all() = list().let { a -> (0 until a.length()).map { a.getJSONObject(it) } }

    /** Adds one, or changes the one with the same id. False when it isn't one, or the list is full. */
    fun put(what: JSONObject): Boolean {
        val new = tidy(JSONArray().put(what)).optJSONObject(0) ?: return false
        val all = all()
        val known = all.any { it.getString("id") == new.getString("id") }
        if (!known && all.size >= MOST) return false
        write(if (known) all.map { if (it.getString("id") == new.getString("id")) new else it } else all + new)
        return true
    }

    fun remove(id: String) = write(all().filter { it.getString("id") != id })
    fun removeDone() = write(all().filter { !it.getBoolean("done") })

    /** From a backup: what isn't here yet. */
    fun merge(others: JSONArray?) {
        val here = all().map { it.getString("text") }.toSet()
        tidy(others ?: return).let { a -> (0 until a.length()).map { a.getJSONObject(it) } }.filter { it.getString("text") !in here }
            .forEach { put(it.put("id", newId())) }
    }

    private fun write(all: List<JSONObject>) = ThemePreferences.prefs(context).edit().putString(KEY, JSONArray(all).toString()).apply()

    companion object {
        const val MOST = 50
        private const val KEY = "widget_notes"
        fun newId() = java.util.UUID.randomUUID().toString().take(8)

        /** Only whole entries, with nothing in them but what belongs there. */
        fun tidy(from: JSONArray): JSONArray {
            val out = JSONArray()
            for (i in 0 until minOf(from.length(), MOST)) {
                val one = from.optJSONObject(i) ?: continue
                val text = one.optString("text").replace(Regex("[\\s\\p{Cntrl}]+"), " ").trim().take(200)
                if (text.isEmpty()) continue
                val id = one.optString("id").filter { it.isLetterOrDigit() || it == '-' }.take(40).ifEmpty { newId() }
                out.put(JSONObject().put("id", id).put("text", text).put("done", one.optBoolean("done")))
            }
            return out
        }
    }
}
