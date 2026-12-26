package com.custom.glassdiscover.mine

import android.content.Context
import com.custom.glassdiscover.theme.ThemePreferences
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.Locale

/**
 * Weather for a town that the person typed, from Open-Meteo. The app never asks for the phone's
 * location: the service only gets that town's name once, and then its place on the map.
 */
class Weather(private val context: Context) {
    private fun prefs() = ThemePreferences.prefs(context)

    /** Up to five towns with that name, for the person to pick from. Null when there was no answer. */
    fun find(name: String): JSONArray? = runCatching {
        val asked = URLEncoder.encode(name.trim().take(80), "UTF-8")
        val answer = Net.get("https://geocoding-api.open-meteo.com/v1/search?name=$asked&count=5&language=${Locale.getDefault().language}&format=json")
        if (answer.code != 200) return null
        val found = JSONObject(String(answer.body, Charsets.UTF_8)).optJSONArray("results") ?: JSONArray()
        JSONArray((0 until found.length()).map { found.getJSONObject(it) }.map {
            JSONObject().put("name", it.optString("name")).put("area", listOf(it.optString("admin1"), it.optString("country")).filter(String::isNotEmpty).distinct().joinToString(", "))
                .put("lat", it.optDouble("latitude")).put("lon", it.optDouble("longitude")).put("country", it.optString("country_code"))
        })
    }.getOrNull()

    fun choose(place: JSONObject) {
        val lat = place.optDouble("lat")
        val lon = place.optDouble("lon")
        if (lat.isNaN() || lon.isNaN() || lat !in -90.0..90.0 || lon !in -180.0..180.0) return
        val fahrenheit = place.optString("country").uppercase() in setOf("US", "BS", "BZ", "KY", "PW", "FM", "MH", "LR")
        val town = JSONObject().put("name", place.optString("name").take(60)).put("lat", lat).put("lon", lon)
        prefs().edit().putString(TOWN, town.toString()).putBoolean(FAHRENHEIT, fahrenheit).remove(LAST).apply()
    }

    fun forget() = prefs().edit().remove(TOWN).remove(LAST).apply()

    fun switchUnit() = prefs().edit().putBoolean(FAHRENHEIT, !prefs().getBoolean(FAHRENHEIT, false)).apply()

    fun town(): JSONObject? = prefs().getString(TOWN, null)?.let { runCatching { JSONObject(it) }.getOrNull() }

    fun refresh(force: Boolean): Boolean {
        val town = town() ?: return true
        val last = last()
        if (!force && last != null && System.currentTimeMillis() - last.optLong("read") < FRESH_MS) return true
        return runCatching {
            val place = String.format(Locale.US, "latitude=%.3f&longitude=%.3f", town.getDouble("lat"), town.getDouble("lon"))
            val answer = Net.get(
                "https://api.open-meteo.com/v1/forecast?$place&current=temperature_2m,apparent_temperature,weather_code,is_day" +
                    "&hourly=temperature_2m,precipitation_probability,weather_code,is_day" +
                    "&daily=weather_code,temperature_2m_max,temperature_2m_min,precipitation_probability_max&timezone=auto&forecast_days=7"
            )
            if (answer.code != 200) return false
            val now = JSONObject(String(answer.body, Charsets.UTF_8))
            now.getJSONObject("current").getDouble("temperature_2m") // or it isn't a forecast
            if (town().toString() == town.toString()) prefs().edit().putString(LAST, now.put("read", System.currentTimeMillis()).toString()).apply()
            true
        }.getOrDefault(false)
    }

    private fun last(): JSONObject? = prefs().getString(LAST, null)?.let { runCatching { JSONObject(it) }.getOrNull() }

    fun forPage(): JSONObject? = town()?.let {
        val last = last()?.takeIf { l -> System.currentTimeMillis() - l.optLong("read") < TOO_OLD_MS }
        JSONObject().put("town", it.optString("name")).put("f", prefs().getBoolean(FAHRENHEIT, false)).put("data", last ?: JSONObject.NULL)
    }

    /** For the top bar: a small picture and the temperature, like "\u26C5 8\u00B0". Null without a town or a recent answer. */
    fun glance(): String? {
        val shown = forPage() ?: return null
        val now = shown.optJSONObject("data")?.optJSONObject("current") ?: return null
        val celsius = now.optDouble("temperature_2m")
        if (celsius.isNaN()) return null
        val degrees = Math.round(if (shown.getBoolean("f")) celsius * 9 / 5 + 32 else celsius)
        val code = now.optInt("weather_code", -1)
        val sky = when {
            code in 0..2 && now.optInt("is_day", 1) == 0 -> "\uD83C\uDF19"
            code == 0 -> "\u2600\uFE0F"
            code == 1 -> "\uD83C\uDF24\uFE0F"
            code == 2 -> "\u26C5"
            code == 3 -> "\u2601\uFE0F"
            code == 45 || code == 48 -> "\uD83C\uDF2B\uFE0F"
            code in 51..55 -> "\uD83C\uDF26\uFE0F"
            code in 56..67 || code in 80..82 -> "\uD83C\uDF27\uFE0F"
            code in 71..77 || code in 85..86 -> "\uD83C\uDF28\uFE0F"
            code >= 95 -> "\u26C8\uFE0F"
            else -> ""
        }
        return "$sky $degrees\u00B0".trim()
    }

    /** What falls in the town now, as true for snow or false for rain, and how much of it, from 0 to 2. Null when nothing does. */
    fun falling(): Pair<Boolean, Int>? {
        val last = last()?.takeIf { town() != null && System.currentTimeMillis() - it.optLong("read") < NOW_MS } ?: return null
        return fallingFor(last.optJSONObject("current")?.optInt("weather_code", -1) ?: -1)
    }

    fun townName(): String = town()?.optString("name").orEmpty()

    companion object {
        /** The weather codes that Open-Meteo uses, which are the world's usual ones. */
        fun fallingFor(code: Int): Pair<Boolean, Int>? = when (code) {
            71, 77, 85 -> true to 0
            73 -> true to 1
            75, 86 -> true to 2
            51, 53, 55, 56, 61, 66, 80 -> false to 0
            57, 63, 81, 95, 96 -> false to 1
            65, 67, 82, 97, 99 -> false to 2
            else -> null
        }

        private const val NOW_MS = 3 * 3_600_000L
        private const val TOWN = "weather_town"
        private const val LAST = "weather_last"
        const val FAHRENHEIT = "weather_f"
        private const val FRESH_MS = 30 * 60_000L
        private const val TOO_OLD_MS = 12 * 3_600_000L
    }
}
