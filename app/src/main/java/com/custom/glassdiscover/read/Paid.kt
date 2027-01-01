package com.custom.glassdiscover.read

import android.content.Context
import android.net.Uri
import com.custom.glassdiscover.theme.ThemePreferences
import org.json.JSONArray
import org.json.JSONObject

/**
 * Which stories are for subscribers. The app learns it when it asks a site for an article and the site says so. Like
 * for opened stories, only a number made from the address is kept, for a few weeks. Until the app has asked, the
 * sites in [SITES] count as such, because nearly everything there needs a subscription.
 */
object Paid {
    private const val KEY = "paid_stories"
    private const val MOST = 400
    private const val KEEP_DAYS = 45
    val SITES = listOf(
        "wsj.com", "ft.com", "economist.com", "bloomberg.com", "nytimes.com", "washingtonpost.com", "theathletic.com", "newyorker.com", "theatlantic.com", "thetimes.com",
        "thetimes.co.uk", "telegraph.co.uk", "barrons.com", "theinformation.com", "bostonglobe.com", "foreignaffairs.com", "foreignpolicy.com", "hbr.org", "nikkei.com"
    )

    private class One(val number: Int, val day: Long, val paid: Boolean)

    /** The same number as in feed_tools.js. */
    fun number(url: String): Int = Uri.parse(url).let { it.host.orEmpty().lowercase().replace(Regex("^(www|m|amp)\\."), "") + it.encodedPath.orEmpty().trimEnd('/') }.hashCode()

    private fun day() = System.currentTimeMillis() / 86_400_000

    private fun read(context: Context): List<One> = ThemePreferences.prefs(context).getString(KEY, "").orEmpty().split(' ').mapNotNull { one ->
        val p = one.split(':')
        if (p.size != 3) return@mapNotNull null
        One(p[0].toIntOrNull() ?: return@mapNotNull null, p[1].toLongOrNull()?.takeIf { day() - it in -1..KEEP_DAYS } ?: return@mapNotNull null, p[2] == "1")
    }

    private fun onList(url: String) = Uri.parse(url).host.orEmpty().lowercase().let { h -> SITES.any { h == it || h.endsWith(".$it") } }

    /** What a site said. A free one is only worth a note where the app thought otherwise. */
    @Synchronized
    fun note(context: Context, url: String, paid: Boolean) {
        val n = number(url)
        val all = read(context)
        if (!paid && !onList(url) && all.none { it.number == n }) return
        val new = all.filter { it.number != n } + One(n, day(), paid)
        ThemePreferences.prefs(context).edit().putString(KEY, new.takeLast(MOST).joinToString(" ") { "${it.number}:${it.day}:${if (it.paid) 1 else 0}" }).apply()
    }

    /** True only when the site itself said it about this story. */
    fun isKnown(context: Context, url: String): Boolean = number(url).let { n -> read(context).any { it.number == n && it.paid } }

    fun forPage(context: Context): JSONObject = read(context).let { all ->
        JSONObject().put("n", JSONArray(all.filter { it.paid }.map { it.number })).put("f", JSONArray(all.filter { !it.paid }.map { it.number })).put("h", JSONArray(SITES))
    }

    fun count(context: Context) = read(context).count { it.paid }
}
