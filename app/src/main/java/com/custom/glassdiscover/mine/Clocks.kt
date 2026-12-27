package com.custom.glassdiscover.mine

import android.content.Context
import com.custom.glassdiscover.theme.ThemePreferences
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.time.ZoneId
import java.util.Locale

/** Cities and their time zones. The time itself comes from the phone, so the clocks need no connection. */
class Clocks(private val context: Context) {
    fun list(): JSONArray = tidy(runCatching { JSONArray(ThemePreferences.prefs(context).getString(KEY, "[]")) }.getOrDefault(JSONArray()))
    private fun all() = list().let { a -> (0 until a.length()).map { a.getJSONObject(it) } }

    fun add(what: JSONObject): Boolean {
        val new = tidy(JSONArray().put(what)).optJSONObject(0) ?: return false
        val all = all()
        if (all.size >= MOST || all.any { same(it, new) }) return false
        write(all + new)
        return true
    }

    fun remove(what: JSONObject) = write(all().filter { !same(it, what) })

    fun merge(others: JSONArray?) { others?.let(::tidy)?.let { a -> for (i in 0 until a.length()) add(a.getJSONObject(i)) } }

    private fun same(a: JSONObject, b: JSONObject) = a.optString("name") == b.optString("name") && a.optString("zone") == b.optString("zone")
    private fun write(all: List<JSONObject>) = ThemePreferences.prefs(context).edit().putString(KEY, JSONArray(all).toString()).apply()

    companion object {
        const val MOST = 12
        private const val KEY = "widget_clocks"
        private val PLACES = setOf("Africa", "America", "Antarctica", "Arctic", "Asia", "Atlantic", "Australia", "Europe", "Indian", "Pacific")

        fun tidy(from: JSONArray): JSONArray {
            val out = JSONArray()
            for (i in 0 until minOf(from.length(), MOST)) {
                val one = from.optJSONObject(i) ?: continue
                val name = one.optString("name").replace(Regex("[\\s\\p{Cntrl}]+"), " ").trim().take(60)
                val zone = one.optString("zone")
                if (name.isNotEmpty() && real(zone)) out.put(JSONObject().put("name", name).put("zone", zone))
            }
            return out
        }

        private fun real(zone: String) = zone.length < 60 && runCatching { ZoneId.of(zone) }.isSuccess && zone in java.util.TimeZone.getAvailableIDs()

        /**
         * First the phone's own list, which has a city for each time zone. Only a city that isn't there is looked up at
         * Open-Meteo, which gets nothing but the name that was typed. Null when that had no answer.
         */
        fun find(typed: String): JSONArray? {
            val words = typed.trim().take(80)
            val asked = words.lowercase()
            if (asked.isEmpty()) return JSONArray()
            val known = java.util.TimeZone.getAvailableIDs().filter { it.substringBefore('/') in PLACES }.map { it.substringAfterLast('/').replace('_', ' ') to it }
                .filter { it.first.lowercase().startsWith(asked) }.sortedBy { it.first.length }.distinctBy { it.first }.take(6)
            if (known.any { it.first.lowercase() == asked } || known.isNotEmpty() && asked.length < 4) return json(known.map { Triple(it.first, it.second.substringBefore('/'), it.second) })
            val more = runCatching {
                val answer = Net.get("https://geocoding-api.open-meteo.com/v1/search?name=${URLEncoder.encode(words, "UTF-8")}&count=6&language=${Locale.getDefault().language}&format=json")
                if (answer.code != 200) return@runCatching null
                val found = JSONObject(String(answer.body, Charsets.UTF_8)).optJSONArray("results") ?: JSONArray()
                (0 until found.length()).map { found.getJSONObject(it) }.filter { real(it.optString("timezone")) }
                    .map { Triple(it.optString("name").take(60), listOf(it.optString("admin1"), it.optString("country")).filter(String::isNotEmpty).distinct().joinToString(", ").take(100), it.optString("timezone")) }
            }.getOrNull()
            if (more == null && known.isEmpty()) return null
            return json(known.map { Triple(it.first, it.second.substringBefore('/'), it.second) } + more.orEmpty().filter { m -> known.none { it.first == m.first } })
        }

        private fun json(all: List<Triple<String, String, String>>) = JSONArray(all.take(8).map { JSONObject().put("name", it.first).put("area", it.second).put("zone", it.third) })
    }
}
