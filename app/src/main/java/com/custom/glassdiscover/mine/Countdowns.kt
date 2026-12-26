package com.custom.glassdiscover.mine

import android.content.Context
import com.custom.glassdiscover.theme.ThemePreferences
import org.json.JSONArray
import org.json.JSONObject

/** The days until things that the person waits for: a name and a date, kept only on the phone. */
class Countdowns(private val context: Context) {
    private fun prefs() = ThemePreferences.prefs(context)

    fun list(): JSONArray = tidy(runCatching { JSONArray(prefs().getString(KEY, "[]")) }.getOrDefault(JSONArray()))

    /** Adds one, or changes the one with the same id. False when it isn't one, or the list is full. */
    fun put(what: JSONObject): Boolean {
        val new = tidy(JSONArray().put(what)).optJSONObject(0) ?: return false
        val all = list().let { a -> (0 until a.length()).map { a.getJSONObject(it) } }
        val known = all.any { it.getString("id") == new.getString("id") }
        if (!known && all.size >= MOST) return false
        write(if (known) all.map { if (it.getString("id") == new.getString("id")) new else it } else all + new)
        return true
    }

    fun remove(id: String) = write(list().let { a -> (0 until a.length()).map { a.getJSONObject(it) } }.filter { it.getString("id") != id })

    /** From a backup: what isn't here yet. */
    fun merge(others: JSONArray?) {
        val here = list().let { a -> (0 until a.length()).map { a.getJSONObject(it) } }.map { it.getString("name") to it.getString("date") }.toSet()
        tidy(others ?: return).let { a -> (0 until a.length()).map { a.getJSONObject(it) } }
            .filter { it.getString("name") to it.getString("date") !in here }
            .forEach { put(it.put("id", java.util.UUID.randomUUID().toString().take(8))) }
    }

    private fun write(all: List<JSONObject>) = prefs().edit().putString(KEY, JSONArray(all).toString()).apply()

    companion object {
        const val MOST = 20
        private const val KEY = "countdowns"
        private val DATE = Regex("(\\d{4})-(\\d{2})-(\\d{2})")

        /** Only whole entries, with nothing in them but what belongs there. */
        fun tidy(from: JSONArray): JSONArray {
            val out = JSONArray()
            for (i in 0 until minOf(from.length(), MOST)) {
                val one = from.optJSONObject(i) ?: continue
                val name = one.optString("name").replace(Regex("[\\s\\p{Cntrl}]+"), " ").trim().take(60)
                val date = one.optString("date")
                if (name.isEmpty() || !real(date)) continue
                val id = one.optString("id").filter { it.isLetterOrDigit() || it == '-' }.take(40).ifEmpty { java.util.UUID.randomUUID().toString().take(8) }
                out.put(JSONObject().put("id", id).put("name", name).put("date", date).put("yearly", one.optBoolean("yearly")))
            }
            return out
        }

        private fun real(date: String): Boolean {
            val (y, m, d) = DATE.matchEntire(date)?.destructured ?: return false
            return runCatching { java.time.LocalDate.of(y.toInt(), m.toInt(), d.toInt()) }.isSuccess && y.toInt() in 1900..2200
        }
    }
}
