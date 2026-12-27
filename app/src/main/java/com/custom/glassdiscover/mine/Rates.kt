package com.custom.glassdiscover.mine

import android.content.Context
import com.custom.glassdiscover.theme.ThemePreferences
import org.json.JSONArray
import org.json.JSONObject

/**
 * Exchange rates for the pairs that the person picked, from Frankfurter, which collects the daily rates of central
 * banks. The service only gets the currencies.
 */
class Rates(private val context: Context) {
    private val kept = Kept(context, KEPT)

    fun pairs(): List<Pair<String, String>> = runCatching { JSONArray(ThemePreferences.prefs(context).getString(KEY, "[]")) }.getOrDefault(JSONArray()).let(::tidy)

    /** As they are written into the backup: "USD/JPY". */
    fun save(): JSONArray = JSONArray(pairs().map { "${it.first}/${it.second}" })
    fun merge(others: JSONArray?) { others?.let { write((pairs() + tidy(it)).distinct().take(MOST)) } }

    fun add(from: String, to: String): Boolean {
        val new = tidy(JSONArray().put("$from/$to")).firstOrNull() ?: return false
        val all = pairs()
        if (new in all || all.size >= MOST) return false
        write(all + new)
        return true
    }

    fun remove(from: String, to: String) = write(pairs().filter { it != from to to })
    /** The same pair the other way round, in the same place. */
    fun turn(from: String, to: String) = write(pairs().map { if (it == from to to) to to from else it }.distinct())

    private fun write(all: List<Pair<String, String>>) = ThemePreferences.prefs(context).edit().putString(KEY, JSONArray(all.map { "${it.first}/${it.second}" }).toString()).apply()

    /** A rate that is there in either direction, with its day. */
    private fun rate(all: JSONObject?, from: String, to: String): Pair<Double, String>? =
        all?.optJSONObject("$from/$to")?.takeIf { it.has("r") }?.let { it.getDouble("r") to it.optString("d") }
            ?: all?.optJSONObject("$to/$from")?.takeIf { it.has("r") }?.let { 1 / it.getDouble("r") to it.optString("d") }

    private fun known(all: JSONObject?, from: String, to: String) = all != null && (all.has("$from/$to") || all.has("$to/$from"))

    fun refresh(force: Boolean): Boolean {
        val all = pairs()
        if (all.isEmpty()) return false
        val old = kept.data()
        val missing = all.any { !known(old, it.first, it.second) }
        // The rates change once a day. A new pair is asked about at once
        if (!kept.due(if (missing) 0 else FRESH, if (missing) SOON else AGAIN, force)) return false
        val now = JSONObject()
        var answered = 0
        all.groupBy({ it.first }, { it.second }).forEach { (base, quotes) ->
            val got = runCatching {
                val answer = Net.get("https://api.frankfurter.dev/v2/rates?base=$base&quotes=${quotes.joinToString(",")}")
                if (answer.code == 200) read(String(answer.body, Charsets.UTF_8), base, quotes) else null
            }.getOrNull()
            if (got != null) answered++
            // A currency that the service has no rate for is noted, so it isn't asked about again and again
            quotes.forEach { q -> (got?.get(q) ?: old?.optJSONObject("$base/$q")?.takeIf { it.has("r") } ?: if (got != null) JSONObject() else null)?.let { now.put("$base/$q", it) } }
        }
        return if (answered == 0) kept.bad() else kept.good(now)
    }

    fun forPage(): JSONObject {
        val data = kept.data()
        return JSONObject().put("at", kept.at()).put("failed", kept.failed()).put("pairs", JSONArray(pairs().map { (from, to) ->
            val now = rate(data, from, to)
            JSONObject().put("a", from).put("b", to).put("r", now?.first ?: JSONObject.NULL).put("d", now?.second.orEmpty())
        }))
    }

    companion object {
        const val MOST = 10
        private const val KEY = "widget_pairs"
        const val KEPT = "widget_rates"
        private const val FRESH = 8 * Kept.HOUR
        private const val AGAIN = Kept.HOUR
        private const val SOON = 60_000L
        private val CODE = Regex("[A-Z]{3}")

        fun tidy(from: JSONArray): List<Pair<String, String>> = (0 until minOf(from.length(), 50)).map { from.optString(it).split('/') }
            .filter { it.size == 2 && it[0] != it[1] && it.all(CODE::matches) }.map { it[0] to it[1] }.distinct().take(MOST)

        /** [{"date":"2026-12-28","base":"USD","quote":"JPY","rate":161.97}] */
        fun read(answer: String, base: String, quotes: List<String>): Map<String, JSONObject> {
            val all = JSONArray(answer)
            return (0 until all.length()).mapNotNull { all.optJSONObject(it) }.filter { it.optString("base") == base && it.optString("quote") in quotes && it.optDouble("rate").let { r -> !r.isNaN() && r > 0 && r < 1e12 } }
                .associate { it.getString("quote") to JSONObject().put("r", it.getDouble("rate")).put("d", it.optString("date").takeIf { d -> d.matches(Regex("\\d{4}-\\d{2}-\\d{2}")) }.orEmpty()) }
        }
    }
}
