package com.custom.glassdiscover.mine

import android.content.Context
import com.custom.glassdiscover.theme.ThemePreferences
import com.custom.glassdiscover.web.Now
import org.json.JSONArray
import org.json.JSONObject

/**
 * Soccer results and the next matches of the leagues that the person picked. They come from OpenLigaDB, a free database
 * that volunteers keep up, so a result can take a few hours. It only hears which leagues are asked for. It has no free
 * counterpart for baseball, basketball, football or hockey in America, which is why those aren't here.
 */
class Scores(private val context: Context) {
    private val kept = Kept(context, KEPT)

    fun chosen(): List<String> = ThemePreferences.prefs(context).getString(CHOSEN, "").orEmpty().split(',').filter { it in LEAGUES }.distinct().take(MOST)

    /** Adds a league, or takes it off. */
    fun turn(key: String) {
        if (key !in LEAGUES) return
        val now = chosen()
        set(if (key in now) now - key else if (now.size < MOST) now + key else now)
    }

    fun set(keys: List<String>) = ThemePreferences.prefs(context).edit().putString(CHOSEN, keys.filter { it in LEAGUES }.distinct().take(MOST).joinToString(",")).apply()

    /** From a backup. What the person picked here stays in front. */
    fun merge(more: JSONArray?) { if (more != null) set(chosen() + (0 until minOf(more.length(), 40)).map { more.optString(it) }) }

    fun refresh(force: Boolean): Boolean {
        val chosen = chosen()
        if (chosen.isEmpty()) return false
        val had = kept.data() ?: JSONObject()
        val missing = chosen.any { !had.has(it) } && !kept.failed()
        val now = Now.ms()
        val playing = chosen.any { k -> matches(had.optJSONObject(k)).any { !it.optBoolean("f") && now - it.optLong("d") in 0..PLAYS } }
        if (!missing && !kept.due(if (playing) 10 * 60_000L else FRESH, 5 * 60_000L, force)) return false
        val new = JSONObject()
        var failed = false
        chosen.forEach { k ->
            val answer = runCatching { league(k, now) }.getOrNull()
            if (answer == null) failed = true
            (answer ?: had.optJSONObject(k))?.let { new.put(k, it) }
        }
        if (!failed) return kept.good(new)
        // What did come is worth showing, and the rest is asked for again soon
        if (new.length() > 0 && new.toString() != had.toString()) kept.good(new)
        return kept.bad() || new.length() > 0
    }

    private fun league(key: String, now: Long): JSONObject? {
        val current = get("$BASE$key") ?: return null
        if (current.isEmpty()) return JSONObject().put("list", JSONArray())
        var all = current
        // Before a matchday begins, the results of the one before are what people want to see
        val order = current.first().optInt("o")
        if (order > 1 && current.all { it.optLong("d") > now }) all = get("$BASE$key/${current.first().optInt("y0")}/${order - 1}").orEmpty() + current
        return JSONObject().put("list", JSONArray(all.sortedBy { it.optLong("d") }.take(MOST_MATCHES)))
    }

    private fun get(url: String): List<JSONObject>? = Net.get(url).takeIf { it.code == 200 }?.let { read(String(it.body, Charsets.UTF_8)) }

    private fun matches(league: JSONObject?): List<JSONObject> = league?.optJSONArray("list").let { a -> (0 until (a?.length() ?: 0)).mapNotNull { a!!.optJSONObject(it) } }

    fun forPage(): JSONObject {
        val now = Now.ms()
        val data = kept.data()
        val out = JSONObject().put("at", kept.at()).put("failed", kept.failed()).put("chosen", JSONArray(chosen())).put("all", JSONArray(LEAGUES.map { (k, n) -> JSONObject().put("k", k).put("n", n) }))
        return out.put("leagues", JSONArray(chosen().map { k ->
            val one = JSONObject().put("k", k).put("n", LEAGUES.getValue(k))
            if (data?.has(k) != true) return@map one.put("waits", true)
            val all = matches(data.optJSONObject(k))
            // Started and not over yet goes with the results, and a match that was called off leaves both after a while
            val begun = all.filter { it.optLong("d") <= now && now - it.optLong("d") < OLD }.sortedByDescending { it.optLong("d") }
            val next = all.filter { it.optLong("d") > now && it.optLong("d") - now < AHEAD }
            one.put("done", JSONArray(begun)).put("next", JSONArray(next))
        }))
    }

    companion object {
        const val KEPT = "widget_scores"
        const val CHOSEN = "scores_leagues"
        private const val BASE = "https://api.openligadb.de/getmatchdata/"
        /** Only those with a name that stays from season to season. */
        val LEAGUES = linkedMapOf(
            "pl" to "Premier League", "ucl" to "Champions League", "bl1" to "Bundesliga", "bl2" to "2. Bundesliga", "bl3" to "3. Liga",
            "dfb" to "DFB Cup", "ere" to "Eredivisie", "ffb1" to "Women's Bundesliga"
        )
        const val MOST = 5
        private const val MOST_MATCHES = 120
        private const val FRESH = Kept.HOUR
        private const val PLAYS = 3 * Kept.HOUR
        private const val OLD = 12 * 24 * Kept.HOUR
        private const val AHEAD = 40 * 24 * Kept.HOUR

        private fun words(text: String) = FeedParser.plain(text.take(200)).take(40)

        /** Each match: the two teams, when it starts, the goals if there are any, and whether it's over. */
        fun read(answer: String): List<JSONObject> {
            val all = JSONArray(answer)
            return (0 until minOf(all.length(), 400)).mapNotNull { i ->
                val one = all.optJSONObject(i) ?: return@mapNotNull null
                val at = runCatching { java.time.Instant.parse(one.optString("matchDateTimeUTC")).toEpochMilli() }.getOrNull() ?: return@mapNotNull null
                val a = words(one.optJSONObject("team1")?.optString("teamName").orEmpty())
                val b = words(one.optJSONObject("team2")?.optString("teamName").orEmpty())
                if (a.isEmpty() || b.isEmpty()) return@mapNotNull null
                val group = one.optJSONObject("group")
                val over = one.optBoolean("matchIsFinished")
                val out = JSONObject().put("a", a).put("b", b).put("d", at).put("f", over).put("r", round(words(group?.optString("groupName").orEmpty()))).put("o", group?.optInt("groupOrderID") ?: 0).put("y0", one.optInt("leagueSeason"))
                val goals = if (over) end(one.optJSONArray("matchResults")) else soFar(one.optJSONArray("goals"))
                goals?.let { (x, y) -> if (x in 0..99 && y in 0..99) out.put("x", x).put("y", y) }
                out
            }
        }

        /** The final result has the number 2. Half-time has 1. */
        private fun end(results: JSONArray?): Pair<Int, Int>? {
            val all = (0 until (results?.length() ?: 0)).mapNotNull { results!!.optJSONObject(it) }.filter { it.has("pointsTeam1") && it.has("pointsTeam2") }
            return (all.firstOrNull { it.optInt("resultTypeID") == 2 } ?: all.filter { it.optInt("resultTypeID") != 1 }.maxByOrNull { it.optInt("resultOrderID") })?.let { it.optInt("pointsTeam1", -1) to it.optInt("pointsTeam2", -1) }
        }

        private fun soFar(goals: JSONArray?): Pair<Int, Int>? = (0 until (goals?.length() ?: 0)).mapNotNull { goals!!.optJSONObject(it) }
            .maxByOrNull { it.optInt("scoreTeam1") + it.optInt("scoreTeam2") }?.let { it.optInt("scoreTeam1", -1) to it.optInt("scoreTeam2", -1) }

        /** The database is a German one. */
        private fun round(name: String): String = Regex("(\\d{1,2})").find(name)?.value.let { n ->
            when {
                n != null && Regex("Spieltag|Matchday|Gameweek|Speelronde", RegexOption.IGNORE_CASE).containsMatchIn(name) -> "Matchday $n"
                n != null && name.contains("Runde") -> "Round $n"
                name.startsWith("Achtelfinale") -> "Round of 16"
                name.startsWith("Viertelfinale") -> "Quarterfinals"
                name.startsWith("Halbfinale") -> "Semifinals"
                name == "Finale" -> "Final"
                else -> name
            }
        }
    }
}
