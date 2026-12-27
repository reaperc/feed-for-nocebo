package com.custom.glassdiscover.mine

import android.content.Context
import com.custom.glassdiscover.web.Now
import org.json.JSONObject
import java.time.Instant
import java.time.ZoneOffset
import java.util.Locale
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/** Sunrise, sunset, UV and the air in the weather's town, from Open-Meteo, and the moon, which the phone works out itself. */
class SunAir(private val context: Context) {
    private val kept = Kept(context, KEPT)

    private fun place(): JSONObject? = Weather(context).town()
    private fun of(town: JSONObject) = String.format(Locale.US, "latitude=%.3f&longitude=%.3f", town.getDouble("lat"), town.getDouble("lon"))

    fun refresh(force: Boolean): Boolean {
        val town = place() ?: return false
        val at = of(town)
        val old = kept.data()?.takeIf { it.optString("place") == at }
        if (old == null && kept.data() != null) kept.forget() // another town now
        if (!kept.due(Kept.HOUR, if (force) 60_000L else 10 * 60_000L, force)) return false
        fun ask(url: String, part: String): JSONObject? = runCatching { Net.get(url).takeIf { it.code == 200 }?.let { JSONObject(String(it.body, Charsets.UTF_8)) }?.takeIf { it.optJSONObject(part) != null } }.getOrNull()
        val sun = ask("https://api.open-meteo.com/v1/forecast?$at&daily=sunrise,sunset,uv_index_max&hourly=uv_index&timezone=auto&forecast_days=2", "daily")
        val air = ask("https://air-quality-api.open-meteo.com/v1/air-quality?$at&current=us_aqi,pm2_5&timezone=auto", "current")
        if (sun == null && air == null) return kept.bad()
        // One that didn't answer leaves the other's news alone
        val now = Now.ms()
        return kept.good(JSONObject().put("place", at)
            .put("sun", sun?.let { JSONObject().put("daily", it.getJSONObject("daily")).put("hourly", it.optJSONObject("hourly") ?: JSONObject()).put("off", it.optInt("utc_offset_seconds")) } ?: old?.optJSONObject("sun") ?: JSONObject.NULL)
            .put("sun_at", if (sun != null) now else old?.optLong("sun_at") ?: 0L)
            .put("air", air?.getJSONObject("current") ?: old?.optJSONObject("air") ?: JSONObject.NULL)
            .put("air_at", if (air != null) now else old?.optLong("air_at") ?: 0L))
    }

    fun forPage(): JSONObject {
        val town = place() ?: return JSONObject().put("town", "")
        val out = JSONObject().put("town", town.optString("name")).put("failed", kept.failed()).put("moon", Moon.at(Now.ms(), town.optDouble("lat") < 0))
        val data = kept.data()?.takeIf { it.optString("place") == of(town) } ?: return out
        val now = Now.ms()
        data.optJSONObject("sun")?.let { sun ->
            val here = Instant.ofEpochMilli(now + sun.optLong("off") * 1000).atOffset(ZoneOffset.UTC).toLocalDateTime().toString()
            val daily = sun.getJSONObject("daily")
            val days = daily.optJSONArray("time")
            val day = (0 until (days?.length() ?: 0)).firstOrNull { days!!.optString(it) == here.take(10) } ?: return@let
            out.put("rise", daily.optJSONArray("sunrise")?.optString(day).orEmpty()).put("set", daily.optJSONArray("sunset")?.optString(day).orEmpty())
            daily.optJSONArray("uv_index_max")?.optDouble(day)?.takeIf { !it.isNaN() }?.let { out.put("uv_max", it) }
            val hours = sun.optJSONObject("hourly")
            val times = hours?.optJSONArray("time")
            (0 until (times?.length() ?: 0)).firstOrNull { times!!.optString(it) == here.take(13) + ":00" }?.let { h -> hours!!.optJSONArray("uv_index")?.optDouble(h)?.takeIf { !it.isNaN() }?.let { out.put("uv", it) } }
        }
        data.optJSONObject("air")?.takeIf { now - data.optLong("air_at") < TOO_OLD }?.let { air ->
            air.optDouble("us_aqi").takeIf { !it.isNaN() }?.let { out.put("aqi", Math.round(it)).put("air_at", data.optLong("air_at")) }
            air.optDouble("pm2_5").takeIf { !it.isNaN() }?.let { out.put("pm", it) }
        }
        return out
    }

    companion object {
        const val KEPT = "widget_sun"
        private const val TOO_OLD = 24 * Kept.HOUR
    }
}

/** How much of the moon is lit, from the few largest parts of its motion. Good to about an hour or two. */
object Moon {
    private const val DAY = 86_400_000.0

    /** How far the moon is ahead of the sun, from 0 at new moon over 180 at full moon to 360. */
    fun ahead(ms: Long): Double {
        val t = (ms / DAY + 2440587.5 - 2451545.0) / 36525
        fun rad(x: Double) = Math.toRadians(x % 360)
        val d = rad(297.8501921 + 445267.1114034 * t)
        val m = rad(357.5291092 + 35999.0502909 * t)
        val p = rad(134.9633964 + 477198.8675055 * t)
        val f = rad(93.2720950 + 483202.0175233 * t)
        val moon = 6.288774 * sin(p) + 1.274027 * sin(2 * d - p) + 0.658314 * sin(2 * d) + 0.213618 * sin(2 * p) - 0.185116 * sin(m) - 0.114332 * sin(2 * f) +
            0.058793 * sin(2 * d - 2 * p) + 0.057066 * sin(2 * d - m - p) + 0.053322 * sin(2 * d + p) + 0.045758 * sin(2 * d - m)
        val sun = 1.914602 * sin(m) + 0.019993 * sin(2 * m)
        return ((Math.toDegrees(d) + moon - sun) % 360 + 360) % 360
    }

    /** The next time the moon is that far ahead. */
    fun next(from: Long, angle: Double): Long {
        var low = from
        fun left(at: Long) = ((angle - ahead(at)) % 360 + 360) % 360
        while (left(low) > 20) low += (6 * 3_600_000L).coerceAtMost(((left(low) - 15) / 13 * DAY).toLong().coerceAtLeast(3_600_000L))
        var high = low + (2.2 * DAY).toLong()
        while (high - low > 60_000) { val mid = (low + high) / 2; if (left(mid) < 180) low = mid else high = mid }
        return high
    }

    private val NAMES = listOf("New moon", "Waxing crescent", "First quarter", "Waxing gibbous", "Full moon", "Waning gibbous", "Last quarter", "Waning crescent")
    private val NORTH = listOf("\uD83C\uDF11", "\uD83C\uDF12", "\uD83C\uDF13", "\uD83C\uDF14", "\uD83C\uDF15", "\uD83C\uDF16", "\uD83C\uDF17", "\uD83C\uDF18")

    fun at(ms: Long, south: Boolean): JSONObject {
        val a = ahead(ms)
        // The four that are a moment and not a time last for the day around them
        val main = (0..4).firstOrNull { abs(a - it * 90) < 6.1 }
        val i = if (main != null) main * 2 % 8 else (a / 90).toInt() * 2 + 1
        return JSONObject().put("name", NAMES[i]).put("icon", if (south) NORTH[(8 - i) % 8] else NORTH[i]).put("lit", Math.round((1 - cos(Math.toRadians(a))) / 2 * 100)).put("full", next(ms, 180.0)).put("new", next(ms, 0.0))
    }
}
