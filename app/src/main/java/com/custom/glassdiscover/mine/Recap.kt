package com.custom.glassdiscover.mine

import android.content.Context
import com.custom.glassdiscover.theme.FeedOptions
import com.custom.glassdiscover.theme.ThemePreferences
import com.custom.glassdiscover.web.Now
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar
import java.util.Locale

/**
 * How much the person read in a month. Only numbers are kept, on the phone: how many stories, videos and episodes, on
 * which days and at which time of day, how long the feed was open, and how often each site's name came up. No
 * addresses and no titles. Months older than the last twelve are dropped.
 */
class Recap(private val context: Context) {
    private fun prefs() = ThemePreferences.prefs(context)
    private fun counts() = FeedOptions.isOn(context, FeedOptions.RECAP)
    private fun all(): JSONObject = runCatching { JSONObject(prefs().getString(KEY, "{}")!!) }.getOrDefault(JSONObject())

    private fun change(how: (JSONObject, Calendar) -> Unit) {
        if (!counts()) return
        val now = Calendar.getInstance().apply { timeInMillis = Now.ms() }
        val all = all()
        val month = name(now)
        val one = all.optJSONObject(month) ?: JSONObject().also { all.put(month, it) }
        how(one, now)
        all.keys().asSequence().toList().sorted().dropLast(12).forEach { all.remove(it) }
        prefs().edit().putString(KEY, all.toString()).apply()
    }

    /** [what] is story, video, episode or saved. */
    fun count(what: String, source: String = "") {
        if (what !in KINDS) return
        change { one, now ->
            one.put(what, one.optInt(what) + 1)
            if (what == "saved") return@change
            one.put("days", one.optInt("days") or (1 shl now.get(Calendar.DAY_OF_MONTH) - 1))
            val part = PARTS[now.get(Calendar.HOUR_OF_DAY)]
            one.put(part, one.optInt(part) + 1)
            val site = source.replace(Regex("[\\s\\p{Cntrl}]+"), " ").trim().take(60)
            if (site.isEmpty()) return@change
            val sites = one.optJSONObject("sites") ?: JSONObject().also { one.put("sites", it) }
            if (sites.has(site) || sites.length() < 80) sites.put(site, sites.optInt(site) + 1)
        }
    }

    /** How long the feed was open. A feed that was forgotten counts for an hour at most. */
    fun open(ms: Long) {
        if (ms >= 2_000) change { one, _ -> one.put("open", one.optLong("open") + minOf(ms, 3_600_000L) / 1000) }
    }

    fun clear() = prefs().edit().remove(KEY).remove(AWAY).apply()

    /** This month so far and the one before, and whether the last one is new enough to show by itself. */
    fun forPage(): JSONObject? {
        if (!counts()) return null
        val now = Calendar.getInstance().apply { timeInMillis = Now.ms() }
        val all = all()
        val last = (now.clone() as Calendar).apply { set(Calendar.DAY_OF_MONTH, 1); add(Calendar.MONTH, -1) }
        val before = shown(all.optJSONObject(name(last)), last)
        return JSONObject().put("now", shown(all.optJSONObject(name(now)), now) ?: JSONObject.NULL).put("last", before ?: JSONObject.NULL)
            .put("fresh", before != null && now.get(Calendar.DAY_OF_MONTH) <= 7 && prefs().getString(AWAY, "") != name(last))
    }

    fun putAway() {
        val last = Calendar.getInstance().apply { timeInMillis = Now.ms(); set(Calendar.DAY_OF_MONTH, 1); add(Calendar.MONTH, -1) }
        prefs().edit().putString(AWAY, name(last)).apply()
    }

    private fun shown(one: JSONObject?, month: Calendar): JSONObject? {
        if (one == null || KINDS.all { one.optInt(it) == 0 }) return null
        val sites = one.optJSONObject("sites") ?: JSONObject()
        val top = sites.keys().asSequence().toList().sortedByDescending { sites.optInt(it) }.take(5)
        val part = DAY_PARTS.maxByOrNull { one.optInt(it) }?.takeIf { one.optInt(it) > 0 }
        return JSONObject().put("month", month.getDisplayName(Calendar.MONTH, Calendar.LONG, Locale.US))
            .put("story", one.optInt("story")).put("video", one.optInt("video")).put("episode", one.optInt("episode")).put("saved", one.optInt("saved"))
            .put("days", Integer.bitCount(one.optInt("days"))).put("open", one.optLong("open")).put("part", part.orEmpty())
            .put("sites", JSONArray(top.map { JSONArray().put(it).put(sites.optInt(it)) }))
    }

    private fun name(at: Calendar) = String.format(Locale.US, "%04d-%02d", at.get(Calendar.YEAR), at.get(Calendar.MONTH) + 1)

    private companion object {
        const val KEY = "recap"
        const val AWAY = "recap_away"
        val KINDS = listOf("story", "video", "episode", "saved")
        val DAY_PARTS = listOf("night", "morning", "afternoon", "evening")
        val PARTS = List(24) { DAY_PARTS[if (it < 5) 0 else if (it < 12) 1 else if (it < 18) 2 else if (it < 23) 3 else 0] }
    }
}
