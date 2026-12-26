package com.custom.glassdiscover.mine

import android.content.Context
import com.custom.glassdiscover.theme.FeedOptions
import com.custom.glassdiscover.theme.ThemePreferences
import com.custom.glassdiscover.web.Now
import org.json.JSONArray
import org.json.JSONObject
import java.net.URL
import java.util.Calendar
import java.util.Locale

/**
 * The card at the top of My feed: NASA's picture of the day, and what happened on this day. The picture comes from
 * NASA's own feed and the events from Wikipedia's list for the day. Neither needs a key, and both are asked about once
 * a day. Neither hears anything but the date.
 */
class Daily(private val context: Context) {
    private fun prefs() = ThemePreferences.prefs(context)
    private fun kept(): JSONObject = runCatching { JSONObject(prefs().getString(KEPT, "{}")!!) }.getOrDefault(JSONObject())
    private fun wants(what: Int) = FeedOptions.get(context, FeedOptions.DAILY).let { it == 0 || it == what }

    fun refresh() {
        val now = Now.ms()
        val today = dayOf(now)
        var data = kept()
        // NASA's day begins at midnight in Washington, so its new picture comes at any hour here
        val old = now - data.optLong("shot_at") > DAY_MS || data.optJSONObject("shot") == null
        if (wants(1) && old && due(data, "shot_try", now)) {
            data.put("shot_try", now)
            runCatching { Net.get(NASA) }.getOrNull()?.takeIf { it.code == 200 }?.let { picture(String(it.body, Charsets.UTF_8)) }?.let { (shot, at) ->
                data.put("shot", shot).put("shot_at", at)
            }
        }
        if (wants(2) && data.optString("day") != today.first && due(data, "facts_try", now)) {
            data.put("facts_try", now)
            runCatching { Net.get(WIKIPEDIA + today.first) }.getOrNull()?.takeIf { it.code == 200 }?.let { events(String(it.body, Charsets.UTF_8)) }?.takeIf { it.length() > 0 }?.let {
                data.put("facts", it).put("day", today.first).put("date", today.second)
            }
        }
        prefs().edit().putString(KEPT, data.toString()).apply()
    }

    /** Never again within the hour, whatever came back. A clock that was wrong doesn't block for ever. */
    private fun due(data: JSONObject, key: String, now: Long) = data.optLong(key).let { now - it >= HOUR_MS || it > now + HOUR_MS }

    /** Null when it is off, put away for today, or empty. */
    fun forPage(): JSONObject? {
        if (FeedOptions.get(context, FeedOptions.DAILY) == 3 || prefs().getString(AWAY, "") == dayOf(Now.ms()).first) return null
        val data = kept()
        val shot = data.optJSONObject("shot").takeIf { wants(1) && Now.ms() - data.optLong("shot_at") < 4 * DAY_MS }
        val facts = data.optJSONArray("facts").takeIf { wants(2) && (data.optString("day") == dayOf(Now.ms()).first || Now.ms() - data.optLong("facts_try") < DAY_MS) }
        if (shot == null && facts == null) return null
        return JSONObject().put("shot", shot ?: JSONObject.NULL).put("facts", facts ?: JSONArray()).put("date", data.optString("date"))
    }

    fun putAway() = prefs().edit().putString(AWAY, dayOf(Now.ms()).first).apply()

    /** "12/26", and "December 26" to show. */
    private fun dayOf(at: Long): Pair<String, String> = Calendar.getInstance().apply { timeInMillis = at }.let {
        String.format(Locale.US, "%02d/%02d", it.get(Calendar.MONTH) + 1, it.get(Calendar.DAY_OF_MONTH)) to
            java.text.SimpleDateFormat("MMMM d", Locale.US).format(it.time)
    }

    companion object {
        const val NASA = "https://science.nasa.gov/feed/apod-basic/"
        const val WIKIPEDIA = "https://en.wikipedia.org/api/rest_v1/feed/onthisday/selected/"
        private const val KEPT = "daily"
        private const val AWAY = "daily_away"
        private const val HOUR_MS = 3_600_000L
        private const val DAY_MS = 24 * HOUR_MS
        private const val DYNAMIC = "/dynamicimage/"

        /** Days of the year are often sad ones. The list keeps those, but the card starts with another. */
        private val GRIM = Regex("kill|murder|massacre|dead|death|die[ds]?\\b|assassin|execut|bomb|genocide|shoot|shot\\b|strangl|rape|suicide|terror|crash|war\\b|battle|troops|invade|invasion|earthquake|tsunami|disaster|hostage|abduct|poison|victim|casualt|injur|attack|tornado|sank|famine|slave", RegexOption.IGNORE_CASE)

        /** The newest day in NASA's feed that has a picture, with the time it came out. */
        fun picture(feed: String): Pair<JSONObject, Long>? {
            for (item in feed.split("<item>").drop(1).take(3)) {
                val part = item.substringBefore("</item>")
                fun tag(name: String) = part.substringAfter("<$name", "").substringAfter('>', "").substringBefore("</$name>", "").trim().removePrefix("<![CDATA[").removeSuffix("]]>").trim()
                val title = FeedParser.plain(tag("title").take(400)).take(200)
                val page = tag("link")
                if (title.isEmpty() || !nasa(page)) continue
                val content = tag("content:encoded").ifEmpty { tag("description") }
                val image = Regex("<img\\b[^>]*?\\bsrc\\s*=\\s*[\"']([^\"']+)", RegexOption.IGNORE_CASE).findAll(content).map { it.groupValues[1].replace("&amp;", "&").replace("&#038;", "&") }
                    .firstOrNull { nasa(it) && it.contains("/apod/", ignoreCase = true) } ?: continue // a day with a video
                val owner = FeedParser.plain(tag("apod:copyright").take(1_000)).take(120)
                val by = owner.ifEmpty { FeedParser.plain(tag("apod:credit").take(1_000)).take(120) }.removePrefix("Image Credit").trim(' ', ':', ';')
                val at = FeedParser.date(tag("pubDate"))
                // Whole pictures can be many megabytes, and NASA's server makes one that fits a phone
                val small = if (image.contains(DYNAMIC) && !image.contains('?')) "$image?w=1080&fit=clip" else image
                return JSONObject().put("t", title).put("u", page).put("i", small).put("by", by).put("own", owner.isNotEmpty()) to at
            }
            return null
        }

        private fun nasa(link: String) = Net.allowed(link) && link.length < 1_000 && URL(link).host.lowercase().let { it == "nasa.gov" || it.endsWith(".nasa.gov") }

        /** Up to six events, the lighter ones first. */
        fun events(answer: String): JSONArray? = runCatching {
            val all = JSONObject(answer).getJSONArray("selected")
            val found = (0 until minOf(all.length(), 60)).mapNotNull { all.optJSONObject(it) }.mapNotNull { one ->
                val text = FeedParser.plain(one.optString("text").take(2_000)).take(400)
                val page = one.optJSONArray("pages")?.optJSONObject(0)?.optJSONObject("content_urls")?.optJSONObject("mobile")?.optString("page").orEmpty()
                if (text.isEmpty() || !Net.allowed(page) || !URL(page).host.endsWith(".wikipedia.org")) null
                else JSONObject().put("y", one.optInt("year")).put("t", text).put("u", page)
            }
            JSONArray(found.sortedBy { GRIM.containsMatchIn(it.getString("t")) }.take(6))
        }.getOrNull()
    }
}
