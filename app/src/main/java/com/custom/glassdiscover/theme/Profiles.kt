package com.custom.glassdiscover.theme

import android.content.Context
import android.content.SharedPreferences
import com.custom.glassdiscover.R
import com.custom.glassdiscover.mine.Interests
import com.custom.glassdiscover.mine.MySites
import com.custom.glassdiscover.mine.Net
import com.custom.glassdiscover.mine.Topics
import org.json.JSONArray
import org.json.JSONObject

/**
 * Feeds for different days, such as Work and Weekend. Each has its own sites on My feed, its own tabs, and its own
 * colors and style. The one in use lives where these things always were, so nothing else has to know about profiles. The
 * others wait as a copy of the same values, and a change of profile trades the two.
 */
object Profiles {
    class Profile(val id: String, val name: String, val inUse: Boolean, val sites: Int)

    private const val KEY = "profiles"
    private const val NOW = "profile_now"
    private const val FIRST = "first"
    const val MOST = 8
    private const val LONGEST = 24
    private val LOCK = Any()

    private val OPTIONS get() = FeedOptions.STYLE + listOf(FeedOptions.TABS, FeedOptions.FIRST_TAB, FeedOptions.MY_TAB, FeedOptions.LATER_TAB)
    private const val ALERTS = "alerts"
    private const val TAB_ORDER = "tab_order"
    private val WORDS = listOf("theme_mode", "look_dark", "look_light", "look_accent", "look_own_dark", "look_own_light", TAB_ORDER, Modes.VIEW, ALERTS)

    private fun prefs(context: Context) = ThemePreferences.prefs(context)

    /** Each with "id", "name", and for one that waits "data". */
    private fun read(context: Context): List<JSONObject> {
        val a = runCatching { JSONArray(prefs(context).getString(KEY, "[]")) }.getOrDefault(JSONArray())
        return (0 until a.length()).mapNotNull { a.optJSONObject(it) }.filter { it.optString("id").isNotEmpty() && it.optString("name").isNotEmpty() }
    }

    private fun nowId(context: Context) = prefs(context).getString(NOW, FIRST) ?: FIRST

    private fun all(context: Context): List<JSONObject> = read(context).ifEmpty { listOf(JSONObject().put("id", FIRST).put("name", context.getString(R.string.profile_first))) }

    /** The person's profiles, or only the one that everybody starts with. */
    fun list(context: Context): List<Profile> = synchronized(LOCK) {
        val now = nowId(context)
        val all = all(context)
        all.map { p ->
            val here = p.optString("id") == now
            Profile(p.optString("id"), p.optString("name"), here, if (here) MySites(context).list().size else sitesIn(p).size)
        }
    }

    private fun sitesIn(p: JSONObject): List<MySites.Site> = MySites.read(p.optJSONObject("data")?.optString(MySites.KEY))

    /** Whether there is anything to choose from. */
    fun hasMore(context: Context) = synchronized(LOCK) { read(context).size > 1 }
    fun name(context: Context): String = list(context).firstOrNull { it.inUse }?.name.orEmpty()

    fun clean(name: String): String = name.replace(Regex("[\\s\\p{Cntrl}]+"), " ").trim().take(LONGEST).trim()

    // ---- the values --------------------------------------------------------------------------

    /** Only what the person ever changed, so that a later version's better usual values still reach every profile. */
    private fun take(context: Context): JSONObject {
        val p = prefs(context)
        val out = JSONObject()
        OPTIONS.forEach { if (p.contains(it.key)) out.put(it.key, p.getInt(it.key, it.usual)) }
        WORDS.forEach { k -> p.getString(k, null)?.let { out.put(k, it) } }
        return out.put(MySites.KEY, MySites.text(MySites(context).list()))
    }

    private fun give(edit: SharedPreferences.Editor, data: JSONObject) {
        OPTIONS.forEach { o -> (data.opt(o.key) as? Int)?.takeIf { it in o.labels.indices }?.let { edit.putInt(o.key, it) } ?: edit.remove(o.key) }
        WORDS.forEach { k -> (data.opt(k) as? String)?.let { edit.putString(k, it) } ?: edit.remove(k) }
        edit.putString(MySites.KEY, data.optString(MySites.KEY, "[]"))
    }

    // ---- changing ----------------------------------------------------------------------------

    /** Trades the values in one step, so that a phone that stops in the middle has one whole profile and not halves of two. */
    fun switchTo(context: Context, id: String): Boolean = synchronized(LOCK) {
        val all = all(context)
        val now = nowId(context)
        val to = all.firstOrNull { it.optString("id") == id } ?: return false
        if (id == now) return false
        val data = to.optJSONObject("data") ?: JSONObject()
        val kept = all.map { p ->
            JSONObject().put("id", p.optString("id")).put("name", p.optString("name")).apply {
                if (p.optString("id") == now) put("data", take(context)) else if (p !== to) p.optJSONObject("data")?.let { put("data", it) }
            }
        }
        MySites(context).trade(MySites.read(data.optString(MySites.KEY))) {
            prefs(context).edit().putString(KEY, JSONArray(kept).toString()).putString(NOW, id).also { give(it, data) }.commit()
        }
        // Not on a tab that this profile doesn't have
        val tab = ThemePreferences.getFeedSource(context)
        if (tab == FeedSource.MINE && !FeedOptions.isOn(context, FeedOptions.MY_TAB) || tab == FeedSource.LATER && !FeedOptions.isOn(context, FeedOptions.LATER_TAB)) ThemePreferences.setFeedSource(context, FeedSource.DISCOVER)
        ThemePreferences.noteWebChange(context)
        com.custom.glassdiscover.mine.Alerts.schedule(context)
        true
    }

    /** A new one with the look and tabs of now, and with the sites of now or with none. It isn't in use yet. Null when it can't be. */
    fun add(context: Context, name: String, withSites: Boolean): String? = synchronized(LOCK) {
        val named = clean(name)
        val all = all(context)
        if (named.isEmpty() || all.size >= MOST || all.any { it.optString("name").equals(named, ignoreCase = true) }) return null
        val id = java.util.UUID.randomUUID().toString().take(8)
        val data = take(context)
        if (!withSites) data.put(MySites.KEY, "[]").apply { remove(ALERTS); remove(Modes.VIEW) }
        write(context, all + JSONObject().put("id", id).put("name", named).put("data", data))
        id
    }

    fun rename(context: Context, id: String, name: String): Boolean = synchronized(LOCK) {
        val named = clean(name)
        val all = all(context)
        if (named.isEmpty() || all.any { it.optString("id") != id && it.optString("name").equals(named, ignoreCase = true) }) return false
        write(context, all.map { if (it.optString("id") == id) it.put("name", named) else it })
        true
    }

    /** Not the one in use. Its sites go with it, unless another one has them too. */
    fun remove(context: Context, id: String): Boolean = synchronized(LOCK) {
        val all = all(context)
        if (id == nowId(context) || all.none { it.optString("id") == id }) return false
        val rest = all.filter { it.optString("id") != id }
        write(context, rest)
        val left = (rest.flatMap { sitesIn(it) } + MySites(context).list()).mapTo(HashSet()) { it.id }
        MySites(context).forget(sitesIn(all.first { it.optString("id") == id }).map { it.id }.filter { it !in left })
        true
    }

    private fun write(context: Context, all: List<JSONObject>) { prefs(context).edit().putString(KEY, JSONArray(all).toString()).commit() }

    /** Sites that only a waiting profile has. Their stories stay on the phone. */
    fun waitingSites(context: Context): Set<String> = synchronized(LOCK) { read(context).flatMap { sitesIn(it) }.mapTo(HashSet()) { it.id } }

    // ---- backup ------------------------------------------------------------------------------

    /** The name of the one in use, and the others with what they hold. Sites by their address, since their numbers mean nothing elsewhere. */
    fun save(context: Context): JSONObject = synchronized(LOCK) {
        val now = nowId(context)
        val all = all(context)
        val rest = all.filter { it.optString("id") != now }.map { p ->
            val data = p.optJSONObject("data") ?: JSONObject()
            val sites = sitesIn(p)
            val bells = runCatching { JSONObject(data.optString(ALERTS)) }.getOrDefault(JSONObject())
            val values = JSONObject()
            OPTIONS.forEach { o -> (data.opt(o.key) as? Int)?.let { values.put(o.key, it) } }
            WORDS.filter { it != ALERTS && it != Modes.VIEW }.forEach { k -> (data.opt(k) as? String)?.let { values.put(k, it) } }
            JSONObject().put("name", p.optString("name")).put("values", values).put("sites", JSONArray(sites.map { MySites.json(it).apply { remove("id"); remove("auto"); if (it.auto) put("auto", true); if (bells.has(it.id)) put("bell", true) } }))
        }
        JSONObject().put("now", all.firstOrNull { it.optString("id") == now }?.optString("name").orEmpty()).put("others", JSONArray(rest))
    }

    /** From a file, which may hold anything. A profile with a name that is here already isn't touched. */
    fun merge(context: Context, from: JSONObject?) = synchronized(LOCK) {
        if (from == null) return@synchronized
        val others = from.optJSONArray("others") ?: JSONArray()
        var all = all(context)
        if (others.length() > 0 && read(context).isEmpty()) clean(from.optString("now")).takeIf { it.isNotEmpty() }?.let { n -> all = all.map { it.put("name", n) } }
        for (i in 0 until minOf(others.length(), MOST)) {
            val one = others.optJSONObject(i) ?: continue
            val name = clean(one.optString("name"))
            if (name.isEmpty() || all.size >= MOST || all.any { it.optString("name").equals(name, ignoreCase = true) }) continue
            val values = one.optJSONObject("values") ?: JSONObject()
            val data = JSONObject()
            OPTIONS.forEach { o -> (values.opt(o.key) as? Int)?.takeIf { it in o.labels.indices }?.let { data.put(o.key, it) } }
            WORDS.forEach { k -> (values.opt(k) as? String)?.let { word(k, it) }?.let { data.put(k, it) } }
            val bells = JSONObject()
            val sites = ArrayList<MySites.Site>()
            val list = one.optJSONArray("sites") ?: JSONArray()
            for (n in 0 until minOf(list.length(), MySites.MAX_SITES)) {
                val s = list.optJSONObject(n) ?: continue
                val feed = s.optString("feed")
                if (feed.length > 2_000 || !Net.allowed(feed) || sites.any { it.feed == feed }) continue
                // The same site in two profiles is read once
                val id = MySites(context).list().firstOrNull { it.feed == feed }?.id ?: java.util.UUID.randomUUID().toString().replace("-", "")
                sites += MySites.Site(id, feed, s.optString("title").replace(Regex("[\\s\\p{Cntrl}]+"), " ").trim().take(80).ifEmpty { feed }, MySites.groupName(s.optString("group")), if (s.optBoolean("auto") && Topics.of(feed) != null) Interests.today() else 0L)
                if (s.optBoolean("bell")) bells.put(id, JSONArray().put(com.custom.glassdiscover.mine.Alerts.UNREAD))
            }
            data.put(MySites.KEY, MySites.text(sites))
            if (bells.length() > 0) data.put(ALERTS, bells.toString())
            all = all + JSONObject().put("id", java.util.UUID.randomUUID().toString().take(8)).put("name", name).put("data", data)
        }
        if (all.size > 1) write(context, all)
    }

    private fun word(key: String, value: String): String? = when (key) {
        "theme_mode" -> value.takeIf { v -> ThemeMode.entries.any { it.key == v } }
        "look_dark", "look_light" -> value.takeIf { v -> Looks.of(key == "look_dark").any { it.id == v } }
        "look_accent" -> if (value == Looks.ACCENT_STYLE || value == Looks.ACCENT_PHONE) value else Tones.parse(value)?.let(Tones::hex)
        "look_own_dark", "look_own_light" -> Tones.parse(value)?.let(Tones::hex)
        TAB_ORDER -> FeedOptions.orderFrom(value.take(200).split(',')).joinToString(",") { it.key }
        else -> null
    }
}
