package com.custom.glassdiscover.mine

import android.content.Context
import com.custom.glassdiscover.theme.FeedOptions
import com.custom.glassdiscover.web.Now
import org.json.JSONArray
import org.json.JSONObject
import java.net.URL
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Earthquakes near the weather's town, from the lists that the US Geological Survey publishes for the whole world. The
 * phone picks the near ones itself, so the service never learns the town.
 */
class Quakes(private val context: Context) {
    private val kept = Kept(context, KEPT)

    fun refresh(force: Boolean): Boolean {
        if (!kept.due(FRESH, if (force) 60_000L else 5 * 60_000L, force)) return false
        val answers = LISTS.map { url -> runCatching { Net.get(url).takeIf { it.code == 200 }?.let { read(String(it.body, Charsets.UTF_8)) } }.getOrNull() }
        if (answers.any { it == null }) return kept.bad()
        val all = answers.flatMap { it!! }.distinctBy { it.getString("id") }.sortedByDescending { it.getLong("d") }.take(MOST_KEPT)
        return kept.good(JSONObject().put("all", JSONArray(all)))
    }

    fun forPage(): JSONObject {
        val town = Weather(context).town()
        val near = FeedOptions.get(context, FeedOptions.QUAKES_NEAR)
        val most = NEAR[near]
        val out = JSONObject().put("at", kept.at()).put("failed", kept.failed()).put("town", town?.optString("name").orEmpty()).put("near", most).put("miles", miles())
        if (town == null && most > 0) return out.put("list", JSONArray())
        val all = kept.data()?.optJSONArray("all") ?: return out.put("list", JSONObject.NULL)
        val now = Now.ms()
        val found = (0 until all.length()).map { all.getJSONObject(it) }.filter { now - it.getLong("d") < WEEK }.mapNotNull { q ->
            val far = town?.let { distance(it.getDouble("lat"), it.getDouble("lon"), q.getDouble("lat"), q.getDouble("lon")) }
            if (most > 0 && far!! > most || most == 0 && q.getDouble("m") < 5) null
            else JSONObject().put("m", q.getDouble("m")).put("p", q.getString("p")).put("d", q.getLong("d")).put("u", q.getString("u")).put("deep", q.optDouble("deep").let { if (it.isNaN()) JSONObject.NULL else Math.round(it) }).put("far", far?.let { Math.round(it) } ?: JSONObject.NULL)
        }
        return out.put("list", JSONArray(found.take(20)))
    }

    private fun miles() = com.custom.glassdiscover.theme.ThemePreferences.prefs(context).getBoolean(Weather.FAHRENHEIT, false)

    companion object {
        const val KEPT = "widget_quakes"
        private const val BASE = "https://earthquake.usgs.gov/earthquakes/feed/v1.0/summary/"
        /** The larger ones of a week, and those of a day that people may still have felt. */
        val LISTS = listOf(BASE + "4.5_week.geojson", BASE + "2.5_day.geojson")
        /** In kilometers. 0 is the whole world, from magnitude 5 on. */
        private val NEAR = intArrayOf(100, 300, 1000, 0)
        private const val FRESH = 30 * 60_000L
        private const val WEEK = 7 * 24 * Kept.HOUR
        private const val MOST_KEPT = 400

        fun read(answer: String): List<JSONObject> {
            val all = JSONObject(answer).getJSONArray("features")
            return (0 until minOf(all.length(), 2_000)).mapNotNull { i ->
                val one = all.optJSONObject(i) ?: return@mapNotNull null
                val what = one.optJSONObject("properties") ?: return@mapNotNull null
                val where = one.optJSONObject("geometry")?.optJSONArray("coordinates") ?: return@mapNotNull null
                val link = what.optString("url")
                val size = what.optDouble("mag")
                val lon = where.optDouble(0)
                val lat = where.optDouble(1)
                if (what.optString("type", "earthquake") != "earthquake" || size.isNaN() || lon.isNaN() || lat.isNaN() || what.optLong("time") <= 0) return@mapNotNull null
                if (!Net.allowed(link) || URL(link).host != "earthquake.usgs.gov") return@mapNotNull null
                JSONObject().put("id", one.optString("id").take(40)).put("m", Math.round(size * 10) / 10.0).put("p", FeedParser.plain(what.optString("place").take(400)).take(120)).put("d", what.getLong("time"))
                    .put("u", link).put("lat", lat).put("lon", lon).put("deep", where.optDouble(2).let { if (it.isNaN()) JSONObject.NULL else it })
            }
        }

        /** In kilometers, over the ground. */
        fun distance(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
            val a = Math.toRadians(lat1)
            val b = Math.toRadians(lat2)
            val h = sin((b - a) / 2).pow(2) + cos(a) * cos(b) * sin(Math.toRadians(lon2 - lon1) / 2).pow(2)
            return 2 * 6371 * asin(sqrt(h.coerceIn(0.0, 1.0)))
        }
    }
}
