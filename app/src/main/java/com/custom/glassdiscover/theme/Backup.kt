package com.custom.glassdiscover.theme

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import com.custom.glassdiscover.BuildConfig
import com.custom.glassdiscover.listen.UpNext
import com.custom.glassdiscover.mine.Alerts
import com.custom.glassdiscover.mine.Breaks
import com.custom.glassdiscover.mine.Clocks
import com.custom.glassdiscover.mine.Interests
import com.custom.glassdiscover.mine.MySites
import com.custom.glassdiscover.mine.Net
import com.custom.glassdiscover.mine.Notes
import com.custom.glassdiscover.mine.Rates
import com.custom.glassdiscover.mine.ReadLater
import com.custom.glassdiscover.mine.Topics
import com.custom.glassdiscover.mine.Weather
import com.custom.glassdiscover.mine.Widgets
import com.custom.glassdiscover.play.PlayView
import com.custom.glassdiscover.read.ReaderPanel
import com.custom.glassdiscover.watch.WatchNext
import org.json.JSONArray
import org.json.JSONObject
import java.io.InputStream
import java.util.concurrent.Executors

/**
 * What the person set up, as one file that they keep where they like. It has no sign-in and no cookies. A file that
 * comes back may be anything, so each value is checked by itself, and what doesn't fit is left out.
 */
object Backup {
    const val FILE_NAME = "${com.custom.glassdiscover.bridge.Launcher.FILES}-backup.json"
    /** The same for every launcher, so that a file from one version also fits the other. */
    private const val FORMAT = "feed-for-nocebo-backup"
    private const val MOST_BYTES = 6_000_000
    private const val URI = "backup_uri"
    private const val NAME = "backup_name"
    private const val AT = "backup_at"
    private const val WHAT = "backup_what"
    private const val STAYS = "backup_stays"
    private const val LOST = "backup_lost"
    private const val SITES = "backup_sites"
    private const val HELD = "backup_held"
    private val writer = Executors.newSingleThreadExecutor()

    // ---- making ------------------------------------------------------------------------------

    fun make(context: Context): JSONObject {
        val prefs = ThemePreferences.prefs(context)
        val options = JSONObject()
        FeedOptions.ALL.forEach { options.put(it.key, FeedOptions.chosen(context, it)) }
        val sites = JSONArray(MySites(context).list().map { JSONObject().put("feed", it.feed).put("title", it.title).apply { if (it.group.isNotEmpty()) put("group", it.group); if (it.auto) put("auto", true) } })
        val later = JSONArray(ReadLater(context).list().map { it.json() })
        // Set only once the person changed them, so that a fresh app doesn't bring its usual ones to another
        val sizes = JSONObject().apply { NUMBERS.forEach { (key, _) -> if (prefs.contains(key)) put(key, prefs.getInt(key, 0)) } }
        return JSONObject().put("format", FORMAT).put("version", 1).put("app", BuildConfig.VERSION_NAME)
            .put("options", options).put("tabs", JSONArray(FeedOptions.tabOrder(context).map { it.key })).put("hidden", JSONArray(FeedOptions.hidden(context)))
            .put("theme", ThemePreferences.getThemeMode(context).key).put("source", ThemePreferences.getFeedSource(context).key)
            .put("dark", Looks.usual(context, true).id).put("light", Looks.usual(context, false).id).put("modes", Modes.save(context))
            .put("own_dark", Tones.hex(Looks.ownColor(context, true))).put("own_light", Tones.hex(Looks.ownColor(context, false)))
            .put("accent", Looks.accent(context)).put("sites", sites)
            .put("town", Weather(context).town() ?: JSONObject.NULL).put("fahrenheit", prefs.getBoolean(Weather.FAHRENHEIT, false))
            .put("later", later).put("folders", JSONArray(ReadLater(context).folders())).put("countdowns", com.custom.glassdiscover.mine.Countdowns(context).list())
            .put("widgets", JSONArray(Widgets.order(context).map { it.key })).put("notes", Notes(context).list()).put("clocks", Clocks(context).list()).put("pairs", Rates(context).save()).put("leagues", JSONArray(com.custom.glassdiscover.mine.Scores(context).chosen())).put("teams", com.custom.glassdiscover.mine.Scores(context).saveTeams()).put("shows", com.custom.glassdiscover.mine.Shows(context).save()).put("google_scores", JSONArray(com.custom.glassdiscover.mine.Scores(context).google()))
            .put("highlights", JSONArray(com.custom.glassdiscover.read.Highlights(context).list().map { it.json() }))
            .put("next", UpNext(context).save()).put("watch", WatchNext(context).save())
            .put("alerts", Alerts.save(context)).put("breaks", Breaks.save(context)).put("not_interested", JSONArray(Interests.removed(context))).put("ways", com.custom.glassdiscover.web.Ways.save(context)).put("translate", com.custom.glassdiscover.read.Languages.chosen(context)).put("numbers", sizes).put("profiles", Profiles.save(context))
    }

    /** Plain numbers that are set where they are used and not in the settings, with what each may be: the speeds of voices and episodes, the text of the reading view, the best score of the little game, and the quiet hours in minutes. */
    private val NUMBERS = mapOf("podcast_speed" to 50..300, "listen_speed" to 50..300, ReaderPanel.ZOOM to 60..220, PlayView.BEST to 0..100_000_000,
        com.custom.glassdiscover.mine.Quiet.FROM to 0..1439, com.custom.glassdiscover.mine.Quiet.TO to 0..1439)

    /** Writes to the file that the person picked, and remembers it. Call it away from the screen's own thread. */
    fun save(context: Context, to: Uri): Boolean {
        val now = make(context)
        val stays = runCatching {
            context.contentResolver.takePersistableUriPermission(to, Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        }.isSuccess
        if (!write(context, to, now)) return false
        val old = ThemePreferences.prefs(context).getString(URI, null)
        if (old != null && old != to.toString()) letGo(context, old)
        ThemePreferences.prefs(context).edit().putString(URI, to.toString()).putString(NAME, nameOf(context, to)).putBoolean(STAYS, stays)
            .putLong(AT, System.currentTimeMillis()).putInt(WHAT, now.toString().hashCode()).putBoolean(LOST, false).putInt(SITES, now.getJSONArray("sites").length()).putBoolean(HELD, false).apply()
        return true
    }

    private fun letGo(context: Context, uri: String) {
        runCatching { context.contentResolver.releasePersistableUriPermission(Uri.parse(uri), Intent.FLAG_GRANT_WRITE_URI_PERMISSION) }
    }

    private fun write(context: Context, to: Uri, what: JSONObject): Boolean = runCatching {
        val text = JSONObject(what.toString()).put("made", System.currentTimeMillis()).toString(1)
        context.contentResolver.openOutputStream(to, "wt")!!.use { it.write(text.toByteArray()) }
    }.isSuccess

    private fun nameOf(context: Context, uri: Uri): String = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null }
    }.getOrNull()?.take(80) ?: FILE_NAME

    /** Writes the same file again if anything changed since. Costs next to nothing if not. */
    fun keepUp(context: Context) {
        val app = context.applicationContext ?: context
        val prefs = ThemePreferences.prefs(app)
        if (prefs.getString(URI, null) == null || !prefs.getBoolean(STAYS, false)) return
        writer.execute {
            runCatching {
                val to = Uri.parse(prefs.getString(URI, null) ?: return@runCatching)
                val now = make(app)
                if (now.toString().hashCode() == prefs.getInt(WHAT, 0)) return@runCatching
                val sites = now.getJSONArray("sites").length()
                // A file with sites is never replaced by one without. Only the person can do that, with the button
                if (sites == 0 && prefs.getInt(SITES, if (MySites(app).everHad()) 1 else 0) > 0) return@runCatching prefs.edit().putBoolean(HELD, true).apply()
                if (write(app, to, now)) prefs.edit().putLong(AT, System.currentTimeMillis()).putInt(WHAT, now.toString().hashCode()).putBoolean(LOST, false).putInt(SITES, sites).putBoolean(HELD, false).apply()
                else prefs.edit().putBoolean(LOST, true).apply()
            }
        }
    }

    /** The file's name, when it was last written, whether it is kept up to date, and whether it went missing. */
    class State(val name: String, val at: Long, val stays: Boolean, val lost: Boolean, val held: Boolean)

    fun state(context: Context): State? = ThemePreferences.prefs(context).let { p ->
        if (p.getString(URI, null) == null) null else State(p.getString(NAME, null).orEmpty(), p.getLong(AT, 0), p.getBoolean(STAYS, false), p.getBoolean(LOST, false), p.getBoolean(HELD, false))
    }

    // ---- bringing back -----------------------------------------------------------------------

    /** A file that was read and looks like one of ours. Nothing has changed yet. */
    class Found(private val from: JSONObject) {
        val made = from.optLong("made")
        val sites: List<MySites.Feed> = objects("sites", 200).map { MySites.Feed(it.optString("feed"), words(it.optString("title"), 80), MySites.groupName(it.optString("group")), it.optBoolean("auto") && Topics.of(it.optString("feed")) != null) }.filter { it.feed.length < 2_000 && Net.allowed(it.feed) }
        private val later = JSONArray(objects("later", 500))
        val stories = later.length()

        private fun objects(name: String, most: Int): List<JSONObject> = from.optJSONArray(name).let { a -> (0 until minOf(a?.length() ?: 0, most)).mapNotNull { a!!.optJSONObject(it) } }
        private fun words(text: String, most: Int) = text.replace(Regex("[\\s\\p{Cntrl}]+"), " ").trim().take(most)

        fun restore(context: Context) {
            val options = from.optJSONObject("options") ?: JSONObject()
            val prefs = ThemePreferences.prefs(context).edit()
            FeedOptions.ALL.forEach { o -> (options.opt(o.key) as? Int)?.takeIf { it in o.labels.indices }?.let { prefs.putInt(o.key, it) } }
            // From version 25 or older
            if (!options.has(FeedOptions.SHAPE.key) && options.has(FeedOptions.OLD_BOX)) prefs.putInt(FeedOptions.SHAPE.key, FeedOptions.shapeOf(options.optInt(FeedOptions.OLD_BOX)))
            prefs.apply()
            Modes.restore(context, from.optJSONObject("modes"))
            from.optJSONArray("tabs")?.let { a -> FeedOptions.setTabOrder(context, FeedOptions.orderFrom((0 until minOf(a.length(), 20)).map { a.optString(it) })) }
            ThemeMode.entries.firstOrNull { it.key == from.optString("theme") }?.let { ThemePreferences.setThemeMode(context, it) }
            FeedSource.entries.firstOrNull { it.key == from.optString("source") }?.let { ThemePreferences.setFeedSource(context, it) }
            FeedOptions.settle(context)
            for (dark in listOf(true, false)) {
                Looks.of(dark).firstOrNull { it.id == from.optString(if (dark) "dark" else "light") }?.let { Looks.choose(context, it) }
                Tones.parse(from.optString(if (dark) "own_dark" else "own_light"))?.let { Looks.setOwnColor(context, dark, it) }
            }
            if (from.has("accent")) from.optString("accent").let { a ->
                if (a == Looks.ACCENT_STYLE || a == Looks.ACCENT_PHONE) Looks.setAccent(context, a) else Tones.parse(a)?.let { Looks.setAccent(context, Tones.hex(it)) }
            }
            val hidden = from.optJSONArray("hidden").let { a -> (0 until minOf(a?.length() ?: 0, FeedOptions.MAX_HIDDEN)).map { words(a!!.optString(it), 80) } }
            FeedOptions.setHidden(context, (FeedOptions.hidden(context) + hidden).joinToString("\n"))
            Interests.merge(context, from.optJSONArray("not_interested"))
            MySites(context).merge(sites)
            from.optJSONObject("town")?.let { town ->
                Weather(context).choose(JSONObject().put("name", words(town.optString("name"), 60)).put("lat", town.optDouble("lat", 999.0)).put("lon", town.optDouble("lon", 999.0)))
                if (Weather(context).town() != null) ThemePreferences.prefs(context).edit().putBoolean(Weather.FAHRENHEIT, from.optBoolean("fahrenheit")).apply()
            }
            ReadLater(context).merge(later)
            ReadLater(context).mergeFolders(from.optJSONArray("folders"))
            com.custom.glassdiscover.read.Highlights(context).merge(from.optJSONArray("highlights"))
            com.custom.glassdiscover.mine.Countdowns(context).merge(from.optJSONArray("countdowns"))
            from.optJSONArray("widgets")?.let { a -> Widgets.setOrder(context, Widgets.orderFrom((0 until minOf(a.length(), 40)).map { a.optString(it) })) }
            Notes(context).merge(from.optJSONArray("notes"))
            Clocks(context).merge(from.optJSONArray("clocks"))
            Rates(context).merge(from.optJSONArray("pairs"))
            com.custom.glassdiscover.mine.Scores(context).run { merge(from.optJSONArray("leagues")); mergeTeams(from.optJSONArray("teams")); mergeGoogle(from.optJSONArray("google_scores")) }
            com.custom.glassdiscover.mine.Shows(context).merge(from.optJSONArray("shows"))
            UpNext(context).merge(from.optJSONArray("next"))
            WatchNext(context).merge(from.optJSONArray("watch"))
            Breaks.merge(context, from.optJSONArray("breaks"))
            com.custom.glassdiscover.web.Ways.merge(context, from.optJSONArray("ways"))
            if (from.has("translate")) com.custom.glassdiscover.read.Languages.choose(context, from.optString("translate"))
            Profiles.merge(context, from.optJSONObject("profiles"))
            // After the sites, which they belong to
            Alerts.merge(context, from.optJSONArray("alerts"))
            from.optJSONObject("numbers")?.let { n ->
                val now = ThemePreferences.prefs(context)
                now.edit().apply { NUMBERS.forEach { (key, may) -> (n.opt(key) as? Int)?.takeIf { it in may }?.let { putInt(key, if (key == PlayView.BEST) maxOf(it, now.getInt(key, 0)) else it) } } }.apply()
            }
            ThemePreferences.noteWebChange(context)
        }
    }

    /** Null when it isn't one of our backups, or can't be read. */
    fun read(input: InputStream): Found? {
        val body = java.io.ByteArrayOutputStream()
        val part = ByteArray(16_384)
        while (true) {
            val n = input.read(part)
            if (n < 0) break
            body.write(part, 0, n)
            if (body.size() > MOST_BYTES) return null
        }
        return try {
            JSONObject(body.toString("UTF-8").trimStart('\uFEFF')).takeIf { it.optString("format") == FORMAT }?.let(::Found)
        } catch (_: Exception) {
            null
        } catch (_: StackOverflowError) { // thousands of boxes in boxes
            null
        }
    }

    fun read(context: Context, from: Uri): Found? = runCatching { context.contentResolver.openInputStream(from)?.use(::read) }.getOrNull()
}
