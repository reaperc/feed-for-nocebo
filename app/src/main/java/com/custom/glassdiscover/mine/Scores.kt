package com.custom.glassdiscover.mine

import android.content.Context
import com.custom.glassdiscover.theme.ThemePreferences
import com.custom.glassdiscover.web.Now
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.util.concurrent.Callable
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

/**
 * Results and the next games of the leagues and teams that the person picked. No free service has every sport, so they
 * come from a few. Each only hears which leagues, days and teams are asked for:
 *
 *  - SportScore, live: basketball, tennis, cricket, and much of soccer. It asks for a link wherever its scores show.
 *  - OpenLigaDB, kept up by volunteers: the other soccer leagues, and a few of the same when SportScore gives no answer.
 *  - One small file that a job on this project's GitHub page makes every hour, from nflverse, Wikipedia and Jolpica:
 *    American football, hockey, baseball and Formula 1. See shared-scores in the source.
 *
 * What has none of these gets a button that opens Google's scores.
 */
class Scores(private val context: Context) {
    enum class Group(val title: String) { SOCCER("Soccer"), BASKETBALL("Basketball"), FOOTBALL("American football"), HOCKEY("Hockey"), BASEBALL("Baseball"), TENNIS("Tennis"), CRICKET("Cricket"), RACING("Racing") }

    /**
     * [sport] and [slug] are what SportScore calls it. Without a slug the whole day of that sport is asked for, and
     * [fits] picks what belongs. [liga] is its name at OpenLigaDB. With neither it is in the shared file.
     * [back] and [ahead] are days.
     */
    class League(val name: String, val group: Group, val sport: String = "", val slug: String = "", val liga: String = "", val back: Int = 4, val ahead: Int = 4, val fits: ((JSONObject) -> Boolean)? = null) {
        val live get() = sport.isNotEmpty()
        val shared get() = sport.isEmpty() && liga.isEmpty()
    }

    /** A team that the person follows, or a tennis player. [at] is a sport of SportScore's, or a league of the shared file, and [slug] is what SportScore calls it. */
    class Team(val name: String, val at: String, val slug: String, val alert: Boolean = false) {
        val id get() = "$at/${slug.ifEmpty { name }}"
        fun json(): JSONObject = JSONObject().put("n", name).put("at", at).put("s", slug).put("alert", alert)
    }

    private val kept = Kept(context, KEPT)

    // ---- what the person picked --------------------------------------------------------------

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

    private fun list(key: String): JSONArray = runCatching { JSONArray(ThemePreferences.prefs(context).getString(key, "[]")) }.getOrDefault(JSONArray())

    fun teams(): List<Team> = list(TEAMS).let { a -> (0 until minOf(a.length(), MOST_TEAMS)).mapNotNull { team(a.optJSONObject(it)) } }.distinctBy { it.id }

    private fun team(one: JSONObject?): Team? {
        val at = one?.optString("at").orEmpty()
        val name = words(one?.optString("n").orEmpty())
        val slug = one?.optString("s").orEmpty()
        if (name.isEmpty() || at !in SPORTS && LEAGUES[at]?.shared != true || at == "f1") return null
        if (at in SPORTS && !slug.matches(SLUG)) return null
        return Team(name, at, if (at in SPORTS) slug else "", one!!.optBoolean("alert"))
    }

    private fun write(teams: List<Team>) = ThemePreferences.prefs(context).edit().putString(TEAMS, JSONArray(teams.distinctBy { it.id }.take(MOST_TEAMS).map { it.json() }).toString()).apply()

    /** False when there is no room for another one. */
    fun follow(one: JSONObject): Boolean {
        val new = team(one) ?: return false
        val now = teams()
        if (now.size >= MOST_TEAMS && now.none { it.id == new.id }) return false
        if (now.none { it.id == new.id }) write(now + new)
        return true
    }

    fun leave(id: String) { write(teams().filter { it.id != id }); ScoreAlerts.plan(context) }
    fun alert(id: String, on: Boolean) = write(teams().map { if (it.id == id) Team(it.name, it.at, it.slug, on) else it })

    fun saveTeams(): JSONArray = JSONArray(teams().map { it.json() })
    fun mergeTeams(more: JSONArray?) {
        if (more == null) return
        val here = teams()
        write(here + (0 until minOf(more.length(), 40)).mapNotNull { team(more.optJSONObject(it)) }.filter { new -> here.none { it.id == new.id } })
    }

    /** What the person looks up on Google, by a tap. */
    fun google(): List<String> = list(GOOGLE).let { a -> (0 until minOf(a.length(), MOST_GOOGLE)).map { words(a.optString(it)) } }.filter { it.isNotEmpty() }.distinctBy { it.lowercase() }

    private fun setGoogle(names: List<String>) = ThemePreferences.prefs(context).edit().putString(GOOGLE, JSONArray(names.map { words(it) }.filter { it.isNotEmpty() }.distinctBy { it.lowercase() }.take(MOST_GOOGLE)).toString()).apply()

    /** Adds a name, or takes it off. */
    fun turnGoogle(name: String) = google().let { now -> setGoogle(if (now.any { it.equals(words(name), ignoreCase = true) }) now.filter { !it.equals(words(name), ignoreCase = true) } else now + name) }
    fun mergeGoogle(more: JSONArray?) { if (more != null) setGoogle(google() + (0 until minOf(more.length(), 40)).map { more.optString(it) }) }

    // ---- looking for a team ------------------------------------------------------------------

    /** Teams and tennis players by a part of their name: those of the shared file, and what SportScore finds. Null when nobody answered. */
    fun find(asked: String): JSONArray? {
        val name = asked.trim().take(40)
        if (name.length < 2) return JSONArray()
        var answered = false
        val out = ArrayList<JSONObject>()
        val shared = runCatching { kept.data()?.optJSONObject(SHARED)?.optJSONObject("names") ?: names(JSONObject(String(Net.get(FILE).takeIf { it.code == 200 }!!.body, Charsets.UTF_8))) }.getOrNull()
        shared?.keys()?.forEach { key ->
            answered = true
            val all = shared.optJSONArray(key)
            (0 until (all?.length() ?: 0)).map { all!!.optString(it) }.filter { it.contains(name, ignoreCase = true) }.take(6).forEach { out.add(JSONObject().put("n", it).put("at", key).put("s", "").put("of", LEAGUES.getValue(key).name)) }
        }
        at(SPORTS.keys.toList()) { sport ->
            val a = JSONObject(text("${LIVE}search/?q=${URLEncoder.encode(name, "UTF-8")}&sport=$sport"))
            val found = listOf("teams", "players").flatMap { k -> a.optJSONArray(k).objects() }
            found.filter { it.optString("slug").matches(SLUG) && !it.optString("name").contains('/') && !it.optString("name").contains("(Srl)", ignoreCase = true) }.take(6)
                .map { JSONObject().put("n", words(it.optString("name"))).put("at", sport).put("s", it.optString("slug")).put("of", SPORTS.getValue(sport)) }.filter { it.optString("n").isNotEmpty() }
        }.forEach { (_, found) -> if (found != null) { answered = true; out.addAll(found) } }
        if (!answered) return null
        // The one that is called just that, and those that begin with it, before the others
        return JSONArray(out.sortedBy { it.optString("n").let { n -> if (n.equals(name, ignoreCase = true)) 0 else if (n.startsWith(name, ignoreCase = true) || n.endsWith(name, ignoreCase = true)) 1 else 2 } }.take(20))
    }

    private fun names(file: JSONObject): JSONObject = JSONObject().also { out ->
        val leagues = file.optJSONObject("leagues") ?: return@also
        leagues.keys().forEach { k -> if (LEAGUES[k]?.shared == true) leagues.optJSONObject(k)?.optJSONArray("teams")?.let { a -> out.put(k, JSONArray((0 until minOf(a.length(), 250)).map { words(a.optString(it)) })) } }
    }

    // ---- asking ------------------------------------------------------------------------------

    /** A few at the same time. What gives no answer comes back as null. */
    private fun <T, R> at(all: List<T>, ask: (T) -> R): List<Pair<T, R?>> {
        if (all.size < 2) return all.map { it to runCatching { ask(it) }.getOrNull() }
        val some = Executors.newFixedThreadPool(minOf(4, all.size))
        return try { all.map { it to some.submit(Callable { ask(it) }) }.map { (one, answer) -> one to runCatching { answer.get() }.getOrNull() } } finally { some.shutdown() }
    }

    private fun text(url: String): String = Net.get(url).let { check(it.code == 200); String(it.body, Charsets.UTF_8) }

    /** Whether a game of these should be going on. Ten minutes before the start count too, so that it isn't missed. */
    private fun playing(matches: List<JSONObject>, now: Long, hours: Long = PLAYS) = matches.any { !it.optBoolean("f") && !it.has("off") && (it.optBoolean("l") || now - it.optLong("d") in -600_000L..hours) }

    /** True when there is something new to show. [only]: these teams and nothing else, for the alerts. */
    fun refresh(force: Boolean, only: List<Team>? = null): Boolean {
        val now = Now.ms()
        val had = kept.data()?.takeIf { it.optInt("v") == FORM } ?: JSONObject()
        val leagues = if (only != null) emptyList() else chosen()
        val teams = only ?: teams()
        val jobs = ArrayList<Pair<String, () -> JSONObject>>()

        fun due(part: JSONObject?, fresh: Long): Boolean {
            val tried = part?.optLong("tried") ?: return true
            if (tried > now + Kept.HOUR) return true // the clock was wrong
            return now - tried >= when { part.optBoolean("bad") -> AGAIN; force -> minOf(fresh, HURRY); else -> fresh }
        }

        // The same day of a whole sport serves two leagues of tennis, and whoever comes second waits for it
        val days = ConcurrentHashMap<String, List<JSONObject>>()
        leagues.forEach { k ->
            val l = LEAGUES.getValue(k)
            val part = had.optJSONObject(k)
            if (l.live && due(part, if (playing(matches(part), now)) LIVE_FRESH else FRESH)) jobs.add(k to { live(k, l, part, now, days) })
            else if (l.liga.isNotEmpty() && !l.live && due(part, if (playing(matches(part), now, 3 * Kept.HOUR)) 10 * 60_000L else Kept.HOUR)) jobs.add(k to { JSONObject().put("from", LIGA).put("list", liga(l.liga, now)) })
        }
        teams.filter { it.at in SPORTS }.forEach { t ->
            val part = had.optJSONObject("t:${t.id}")
            if (due(part, if (playing(matches(part), now)) LIVE_FRESH else TEAM_FRESH)) jobs.add("t:${t.id}" to { games(t) })
        }
        val sharedKeys = (leagues.filter { LEAGUES.getValue(it).shared } + teams.filter { it.at !in SPORTS }.map { it.at }).distinct()
        val shared = had.optJSONObject(SHARED)
        if (sharedKeys.isNotEmpty() && (due(shared, SHARED_FRESH) || shared?.optBoolean("bad") != true && sharedKeys.any { shared?.optJSONObject("leagues")?.has(it) != true } && now - (shared?.optLong("tried") ?: 0L) > AGAIN)) jobs.add(SHARED to { file(sharedKeys) })
        if (jobs.isEmpty()) return false

        val new = JSONObject().put("v", FORM)
        // Only what is still picked is kept
        val here = (chosen() + teams().filter { it.at in SPORTS }.map { "t:${it.id}" } + SHARED).toSet()
        had.keys().forEach { if (it in here) new.put(it, had.opt(it)) }
        var news = false
        at(jobs) { it.second() }.forEach { (job, answer) ->
            val old = had.optJSONObject(job.first)
            if (answer != null) { new.put(job.first, answer.put("at", now).put("tried", now)); news = true }
            else { if (old?.optBoolean("bad") != true) news = true; new.put(job.first, JSONObject((old ?: JSONObject()).toString()).put("tried", now).put("bad", true)) }
        }
        kept.good(new)
        return news
    }

    /** One league from SportScore, day by day. A day that is over stays as it is, and the coming ones are asked for now and then. */
    private fun live(key: String, l: League, had: JSONObject?, now: Long, days: ConcurrentHashMap<String, List<JSONObject>>): JSONObject {
        val today = Instant.ofEpochMilli(now).atZone(ZoneOffset.UTC).toLocalDate()
        val before = had?.optJSONObject("days")
        val all = JSONObject()
        val ask = ArrayList<LocalDate>()
        (-l.back..l.ahead).map { today.plusDays(it.toLong()) }.forEach { day ->
            val old = before?.optJSONObject(day.toString())
            val age = now - (old?.optLong("at") ?: 0L)
            val open = matches(old).any { !it.optBoolean("f") && !it.has("off") }
            val fresh = old != null && when {
                day > today -> age < DAYS_FRESH
                day == today -> if (open) false else age < Kept.HOUR
                // A game can go on past midnight, and a cricket match for five days. After that nobody wrote down how it ended
                open -> day < today.minusDays(6)
                else -> old.optLong("at") >= day.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
            }
            if (fresh) all.put(day.toString(), old) else ask.add(day)
        }
        val answers = ask.map { day ->
            val url = "${LIVE}fixtures/?sport=${l.sport}&date=$day&limit=200" + if (l.slug.isEmpty()) "" else "&competition=${l.slug}"
            day to runCatching { days.computeIfAbsent(url) { JSONObject(text(url)).getJSONArray("matches").objects() } }.getOrNull()
        }
        if (answers.all { it.second == null }) {
            if (l.liga.isNotEmpty()) return JSONObject().put("from", LIGA).put("list", liga(l.liga, now))
            error("no answer")
        }
        answers.forEach { (day, found) ->
            if (found != null) all.put(day.toString(), JSONObject().put("at", now).put("list", JSONArray(found.filter { l.fits?.invoke(it) != false }.mapNotNull { match(it, l.group, l.slug.isEmpty()) }.take(MOST_MATCHES))))
            else before?.optJSONObject(day.toString())?.let { all.put(day.toString(), it) }
        }
        return JSONObject().put("from", SPORTSCORE).put("days", all)
    }

    /** The last games of a team and its next ones. */
    private fun games(t: Team): JSONObject {
        val group = when (t.at) { "football" -> Group.SOCCER; "basketball" -> Group.BASKETBALL; "tennis" -> Group.TENNIS; else -> Group.CRICKET }
        val a = JSONObject(text("${SITE}api/widget/team/?sport=${t.at}&slug=${t.slug}&limit=10")).getJSONArray("matches").objects().mapNotNull { match(it, group, true) }.sortedBy { it.optLong("d") }
        val over = a.filter { it.optBoolean("f") || it.has("off") }.takeLast(3)
        return JSONObject().put("from", SPORTSCORE).put("list", JSONArray(over + a.filter { !it.optBoolean("f") && !it.has("off") }.take(4)))
    }

    /** The shared file, and of it only what the person picked. */
    private fun file(keys: List<String>): JSONObject {
        val all = JSONObject(text(FILE))
        val out = JSONObject()
        keys.forEach { k ->
            val one = all.getJSONObject("leagues").optJSONObject(k) ?: run { out.put(k, JSONObject()); return@forEach }
            val now = JSONObject().put("from", words(one.optString("from"))).put("at", one.optLong("at"))
            one.optJSONArray("m")?.let { a -> now.put("list", JSONArray(a.objects().take(700).mapNotNull { shared(it) })) }
            one.optJSONArray("races")?.let { a -> now.put("races", JSONArray(a.objects().take(6).map { race(it) })) }
            out.put(k, now)
        }
        return JSONObject().put("leagues", out).put("names", names(all))
    }

    private fun shared(one: JSONObject): JSONObject? {
        val a = words(one.optString("a"))
        val b = words(one.optString("b"))
        if (a.isEmpty() || b.isEmpty() || one.optLong("d") <= 0) return null
        val out = JSONObject().put("a", a).put("b", b).put("d", one.optLong("d")).put("f", one.optBoolean("f"))
        one.optString("day").takeIf { it.matches(Regex("\\d{4}-\\d\\d-\\d\\d")) }?.let { out.put("day", it) }
        if (one.optInt("x", -1) in 0..999 && one.optInt("y", -1) in 0..999) out.put("x", one.optInt("x")).put("y", one.optInt("y")).won()
        listOf("e", "r").forEach { k -> words(one.optString(k)).takeIf { it.isNotEmpty() }?.let { out.put(k, it) } }
        return out
    }

    private fun race(one: JSONObject) = JSONObject().put("n", words(one.optString("n"))).put("d", one.optLong("d")).put("f", one.optBoolean("f")).put("top", JSONArray((one.optJSONArray("top") ?: JSONArray()).let { a ->
        (0 until minOf(a.length(), 10)).mapNotNull { a.optJSONArray(it) }.map { r -> JSONArray((0 until 3).map { words(r.optString(it)) }) }
    }))

    private fun liga(key: String, now: Long): JSONArray {
        val current = read(text("$BASE$key"))
        if (current.isEmpty()) return JSONArray()
        var all = current
        // Before a matchday begins, the results of the one before are what people want to see
        val order = current.first().optInt("o")
        if (order > 1 && current.all { it.optLong("d") > now }) all = runCatching { read(text("$BASE$key/${current.first().optInt("y0")}/${order - 1}")) }.getOrDefault(emptyList()) + current
        return JSONArray(all.sortedBy { it.optLong("d") }.take(MOST_MATCHES))
    }

    // ---- showing -----------------------------------------------------------------------------

    private fun matches(part: JSONObject?): List<JSONObject> {
        if (part == null) return emptyList()
        part.optJSONObject("days")?.let { days -> return days.keys().asSequence().toList().sorted().flatMap { days.optJSONObject(it)?.optJSONArray("list").objects() }.distinctBy { listOf(it.optString("a"), it.optString("b"), it.optLong("d")) } }
        return part.optJSONArray("list").objects()
    }

    /** The games of a team that are known now, in their order. Null while nobody gave an answer. */
    fun of(team: Team): List<JSONObject>? = of(team, kept.data())
    private fun of(team: Team, data: JSONObject?): List<JSONObject>? {
        if (team.at in SPORTS) return data?.optJSONObject("t:${team.id}")?.takeIf { it.has("list") }?.let { matches(it) }
        val league = data?.optJSONObject(SHARED)?.optJSONObject("leagues")?.optJSONObject(team.at) ?: return null
        return matches(league).filter { it.optString("a") == team.name || it.optString("b") == team.name }
    }

    fun forPage(): JSONObject {
        val now = Now.ms()
        val data = kept.data()?.takeIf { it.optInt("v") == FORM }
        val shared = data?.optJSONObject(SHARED)
        val mine = teams()
        val out = JSONObject().put("at", kept.at()).put("chosen", JSONArray(chosen())).put("most", MOST)
            .put("all", JSONArray(LEAGUES.map { (k, l) -> JSONObject().put("k", k).put("n", l.name).put("g", l.group.title) }))
            .put("google", JSONArray(google())).put("offers", JSONArray(ON_GOOGLE))
        out.put("teams", JSONArray(mine.map { t ->
            val part = if (t.at in SPORTS) data?.optJSONObject("t:${t.id}") else shared
            val one = JSONObject().put("id", t.id).put("n", t.name).put("of", SPORTS[t.at] ?: LEAGUES.getValue(t.at).name).put("alert", t.alert).put("bad", part?.optBoolean("bad") == true)
            val all = of(t, data) ?: return@map one.put("waits", true)
            one.put("from", if (t.at in SPORTS) SPORTSCORE else shared?.optJSONObject("leagues")?.optJSONObject(t.at)?.optString("from").orEmpty())
            val begun = all.filter { it.optLong("d") <= now || it.optBoolean("f") }
            // The one that is on, or else the last one. And the next
            val open = begun.lastOrNull { !it.optBoolean("f") && !it.has("off") && (it.optBoolean("l") || now - it.optLong("d") < PLAYS) }
            (open ?: begun.lastOrNull { it.optBoolean("f") || now - it.optLong("d") < 4 * PLAYS })?.let { one.put("last", it) }
            all.firstOrNull { it.optLong("d") > now && !it.has("off") }?.let { one.put("next", it) }
            one
        }))
        var failed = false
        out.put("leagues", JSONArray(chosen().map { k ->
            val l = LEAGUES.getValue(k)
            val one = JSONObject().put("k", k).put("n", l.name)
            val part = if (l.shared) shared else data?.optJSONObject(k)
            if (part?.optBoolean("bad") == true) { failed = true; one.put("bad", true) }
            val held = if (l.shared) part?.optJSONObject("leagues")?.optJSONObject(k) else part
            if (held == null || !held.has("list") && !held.has("days") && !held.has("races") && !(l.shared && held.length() == 0)) return@map one.put("waits", true)
            one.put("from", held.optString("from")).put("at", held.optLong("at", part?.optLong("at") ?: 0L))
            held.optJSONArray("races")?.let { return@map one.put("races", it) }
            val all = matches(held)
            fun own(m: JSONObject) = mine.any { t -> (t.at == l.sport || t.at == k) && (t.name == m.optString("a") || t.name == m.optString("b")) }
            // Started and not over yet goes with the results, and a match that was called off leaves both after a while
            val begun = all.filter { (it.optLong("d") <= now || it.optBoolean("f")) && now - it.optLong("d") < OLD }
                .sortedWith(compareByDescending<JSONObject> { own(it) }.thenByDescending { it.optBoolean("l") }.thenByDescending { it.optLong("d") })
            val next = all.filter { it.optLong("d") > now && !it.optBoolean("f") && it.optLong("d") - now < AHEAD }.sortedWith(compareByDescending<JSONObject> { own(it) }.thenBy { it.optLong("d") })
            one.put("done", JSONArray(begun.take(SHOWN))).put("next", JSONArray(next.take(SHOWN)))
        }))
        return out.put("failed", failed)
    }

    fun report(): String {
        val data = kept.data()
        val bad = data?.keys()?.asSequence()?.count { data.optJSONObject(it)?.optBoolean("bad") == true } ?: 0
        return "${chosen().size} teams:${teams().size} google:${google().size} ${kept.report()}" + if (bad > 0) ", no answer=$bad" else ""
    }

    companion object {
        const val KEPT = "widget_scores"
        const val CHOSEN = "scores_leagues"
        const val TEAMS = "scores_teams"
        const val GOOGLE = "scores_google"
        private const val SHARED = "shared"
        /** Of what is kept. Another one is thrown away, and asked for again. */
        private const val FORM = 2
        private const val BASE = "https://api.openligadb.de/getmatchdata/"
        private const val SITE = "https://sportscore.com/"
        private const val LIVE = "${SITE}api/v1/"
        /** Made by .github/workflows/scores.yml in that project. Both apps read the same one. */
        const val FILE = "https://raw.githubusercontent.com/reaperc/feed-for-nocebo/scores/scores.json"
        private const val LIGA = "OpenLigaDB"
        private const val SPORTSCORE = "SportScore"
        private val SLUG = Regex("[a-z0-9][a-z0-9_-]{0,80}")

        /** Where SportScore knows teams. */
        val SPORTS = linkedMapOf("football" to "Soccer", "basketball" to "Basketball", "tennis" to "Tennis", "cricket" to "Cricket")

        private val SLAMS = Regex("^(us-open|australian-open|french-open|roland-garros|wimbledon)-")
        private val CUPS = setOf("united-cup", "laver-cup")
        /** The tour itself: not the small tournaments, the juniors, or doubles. */
        private fun tennis(slug: String, tour: String, end: String, small: String, cup: String) =
            slug in CUPS || slug.startsWith(cup) || slug.endsWith(end) && (SLAMS.containsMatchIn(slug) || slug.startsWith(tour) && !slug.startsWith(small))

        /** The keys are kept and in backups, so they stay. The first eight are older than the others. */
        val LEAGUES = linkedMapOf(
            "pl" to League("Premier League", Group.SOCCER, "football", "english-premier-league", "pl"),
            "ucl" to League("Champions League", Group.SOCCER, "football", "uefa-champions-league", "ucl", back = 5, ahead = 7),
            "bl1" to League("Bundesliga", Group.SOCCER, "football", "bundesliga", "bl1"),
            "bl2" to League("2. Bundesliga", Group.SOCCER, liga = "bl2"),
            "bl3" to League("3. Liga", Group.SOCCER, liga = "bl3"),
            "dfb" to League("DFB Cup", Group.SOCCER, liga = "dfb"),
            "ere" to League("Eredivisie", Group.SOCCER, "football", "netherlands-eredivisie", "ere"),
            "ffb1" to League("Women's Bundesliga", Group.SOCCER, liga = "ffb1"),
            "liga" to League("La Liga", Group.SOCCER, "football", "spanish-la-liga"),
            "sa" to League("Serie A", Group.SOCCER, "football", "italian-serie-a"),
            "fl1" to League("Ligue 1", Group.SOCCER, "football", "french-ligue-1"),
            "uel" to League("Europa League", Group.SOCCER, "football", "uefa-europa-league", back = 5, ahead = 7),
            "fac" to League("FA Cup", Group.SOCCER, "football", "fa-cup"),
            "champ" to League("Championship", Group.SOCCER, "football", "english-football-league-championship"),
            "mls" to League("MLS", Group.SOCCER, "football", "united-states-major-league-soccer"),
            "mx" to League("Liga MX", Group.SOCCER, "football", "mexico-liga-mx"),
            "bra" to League("Brasileirão", Group.SOCCER, "football", "brazilian-serie-a"),
            "j1" to League("J1 League", Group.SOCCER, "football", "japanese-j1-league"),
            "spl" to League("Saudi Pro League", Group.SOCCER, "football", "saudi-professional-league"),
            "nba" to League("NBA", Group.BASKETBALL, "basketball", "national-basketball-association", back = 2, ahead = 2),
            "wnba" to League("WNBA", Group.BASKETBALL, "basketball", "womens-national-basketball-association", back = 2, ahead = 3),
            "ncaam" to League("Men's college basketball", Group.BASKETBALL, "basketball", "national-collegiate-athletic-association", back = 1, ahead = 1),
            "ncaaw" to League("Women's college basketball", Group.BASKETBALL, "basketball", "womens-national-collegiate-athletic-association", back = 1, ahead = 1),
            "euro" to League("EuroLeague", Group.BASKETBALL, "basketball", "euroleague"),
            "bleague" to League("B.League", Group.BASKETBALL, "basketball", "bleague-premier"),
            "nfl" to League("NFL", Group.FOOTBALL),
            "cfb" to League("College football", Group.FOOTBALL),
            "nhl" to League("NHL", Group.HOCKEY),
            "pwhl" to League("PWHL", Group.HOCKEY),
            "mlb" to League("MLB", Group.BASEBALL),
            "atp" to League("Men's tennis", Group.TENNIS, "tennis", back = 1, ahead = 1, fits = { tennis(it.optString("competition_slug"), "atp-", "-men-singles", "atp-challenger", "davis-cup") }),
            "wta" to League("Women's tennis", Group.TENNIS, "tennis", back = 1, ahead = 1, fits = { tennis(it.optString("competition_slug"), "wta-", "-women-singles", "wta-125k", "billie-jean-king-cup") }),
            "cric" to League("Cricket", Group.CRICKET, "cricket", back = 5, ahead = 2, fits = { it.optBoolean("competition_popular") }),
            "f1" to League("Formula 1", Group.RACING)
        )
        /** What people ask for and no free source has. */
        val ON_GOOGLE = listOf("Golf", "UFC", "Boxing", "NASCAR", "MotoGP", "Cycling", "Japanese baseball", "Rugby", "AFL", "Volleyball", "Sumo", "Esports", "Olympics")

        const val MOST = 10
        const val MOST_TEAMS = 12
        const val MOST_GOOGLE = 12
        private const val MOST_MATCHES = 120
        private const val SHOWN = 40
        private const val AGAIN = 5 * 60_000L
        private const val HURRY = 60_000L
        /** SportScore itself has a new answer every minute. */
        private const val LIVE_FRESH = 2 * 60_000L
        private const val FRESH = 30 * 60_000L
        private const val TEAM_FRESH = 2 * Kept.HOUR
        private const val SHARED_FRESH = 40 * 60_000L
        private const val DAYS_FRESH = 8 * Kept.HOUR
        private const val PLAYS = 4 * Kept.HOUR
        private const val OLD = 12 * 24 * Kept.HOUR
        private const val AHEAD = 40 * 24 * Kept.HOUR

        private fun words(text: String) = text.take(200).let { if (it.contains('<') || it.contains('&')) FeedParser.plain(it) else it.trim() }.take(60).trim()

        private fun JSONArray?.objects(): List<JSONObject> = (0 until (this?.length() ?: 0)).mapNotNull { this!!.optJSONObject(it) }

        /** Who won, when it is plain: 1 for the first and 2 for the second. */
        private fun JSONObject.won(): JSONObject = also { if (optBoolean("f") && !has("w")) { val x = optInt("x"); val y = optInt("y"); if (x != y) put("w", if (x > y) 1 else 2) } }

        /** The points: mostly a number, and in cricket words like 163/9 or 247 & 428. */
        private fun points(one: JSONObject, side: String): Any? {
            val said = listOf("${side}_score_text", "${side}_score").firstNotNullOfOrNull { k -> if (one.isNull(k)) null else one.optString(k).trim().takeIf { it.isNotEmpty() } } ?: return null
            return if (said.matches(Regex("\\d{1,3}"))) said.toInt() else said.takeIf { it.matches(Regex("[0-9/&. ()d+*]{1,24}")) }
        }

        /** One match as SportScore tells it. In basketball the guests stand first, as people there are used to. */
        internal fun match(one: JSONObject, group: Group, named: Boolean): JSONObject? {
            val at = runCatching { OffsetDateTime.parse(one.optString("time")).toInstant().toEpochMilli() }.getOrNull() ?: return null
            val turned = group == Group.BASKETBALL
            val (first, second) = if (turned) "away" to "home" else "home" to "away"
            val a = words(one.optString(first))
            val b = words(one.optString(second))
            if (a.isEmpty() || b.isEmpty()) return null
            val status = one.optString("status")
            val said = words(one.optString("status_text")).take(20)
            val out = JSONObject().put("a", a).put("b", b).put("d", at).put("f", status == "finished")
            when (status) {
                "live" -> out.put("l", true).put("s", words(one.optString("live_minute")).takeIf { group == Group.SOCCER && it.matches(Regex("\\d{1,3}(\\+\\d{1,2})?")) }?.let { "$it\u2032" } ?: said)
                "postponed" -> out.put("off", "Postponed")
                "cancelled" -> out.put("off", "Cancelled")
                "abandoned" -> out.put("off", "Abandoned")
                "interrupted" -> out.put("l", true).put("s", "Interrupted")
                "finished" -> if (said.contains("walkover", ignoreCase = true) || said.contains("retired", ignoreCase = true)) out.put("e", said)
            }
            if (status == "finished" || out.has("l")) {
                val x = points(one, first)
                val y = points(one, second)
                if (x != null && y != null) out.put("x", x).put("y", y) else if (x != null || y != null) out.put("x", x ?: "").put("y", y ?: "")
            }
            val p = one.optString("${first}_shootout_score").toIntOrNull()
            val q = one.optString("${second}_shootout_score").toIntOrNull()
            if (p != null && q != null && p + q > 0) { out.put("e", "$p\u2013$q on penalties"); if (p != q) out.put("w", if (p > q) 1 else 2) }
            when (one.optString("winner")) { first -> out.put("w", 1); second -> out.put("w", 2) }
            if (out.opt("x") is Int && out.opt("y") is Int) out.won()
            if (named) words(one.optString("competition")).replace(Regex(" (Men|Women) Singles$"), "").takeIf { it.isNotEmpty() }?.let { out.put("c", it) }
            return out
        }

        /** Each match of OpenLigaDB: the two teams, when it starts, the goals if there are any, and whether it's over. */
        fun read(answer: String): List<JSONObject> {
            val all = JSONArray(answer)
            return (0 until minOf(all.length(), 400)).mapNotNull { i ->
                val one = all.optJSONObject(i) ?: return@mapNotNull null
                val at = runCatching { Instant.parse(one.optString("matchDateTimeUTC")).toEpochMilli() }.getOrNull() ?: return@mapNotNull null
                val a = words(one.optJSONObject("team1")?.optString("teamName").orEmpty())
                val b = words(one.optJSONObject("team2")?.optString("teamName").orEmpty())
                if (a.isEmpty() || b.isEmpty()) return@mapNotNull null
                val group = one.optJSONObject("group")
                val over = one.optBoolean("matchIsFinished")
                val out = JSONObject().put("a", a).put("b", b).put("d", at).put("f", over).put("r", round(words(group?.optString("groupName").orEmpty()))).put("o", group?.optInt("groupOrderID") ?: 0).put("y0", one.optInt("leagueSeason"))
                val goals = if (over) end(one.optJSONArray("matchResults")) else soFar(one.optJSONArray("goals"))
                goals?.let { (x, y) -> if (x in 0..99 && y in 0..99) out.put("x", x).put("y", y).won() }
                out
            }
        }

        /** The final result has the number 2. Half-time has 1. */
        private fun end(results: JSONArray?): Pair<Int, Int>? {
            val all = results.objects().filter { it.has("pointsTeam1") && it.has("pointsTeam2") }
            return (all.firstOrNull { it.optInt("resultTypeID") == 2 } ?: all.filter { it.optInt("resultTypeID") != 1 }.maxByOrNull { it.optInt("resultOrderID") })?.let { it.optInt("pointsTeam1", -1) to it.optInt("pointsTeam2", -1) }
        }

        private fun soFar(goals: JSONArray?): Pair<Int, Int>? = goals.objects()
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
