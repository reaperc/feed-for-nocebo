package com.custom.glassdiscover.mine

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobScheduler
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.custom.glassdiscover.R
import com.custom.glassdiscover.theme.ThemePreferences
import com.custom.glassdiscover.web.Now
import org.json.JSONArray
import org.json.JSONObject

/**
 * The final score of a team's game as a notice, only for the teams that the person turned it on for. The phone looks
 * when a game should be over and then every quarter of an hour, so nothing runs while no game does. In quiet hours it
 * waits until they end.
 */
object ScoreAlerts {
    const val JOB = 24
    /** In front of a team's id, where a website's would be: see [Alerts.waitFor]. */
    const val WAITS = "score:"
    private const val CHANNEL = "final_scores"
    private const val TOLD = "scores_told"
    private const val MOST_TOLD = 150
    private const val MINUTE = 60_000L
    private const val RECENT = 3 * 24 * Kept.HOUR
    private val LOCK = Any()

    private fun told(context: Context): List<String>? = ThemePreferences.prefs(context).getString(TOLD, null)?.let { s -> runCatching { JSONArray(s) }.getOrNull()?.let { a -> (0 until a.length()).map { a.optString(it) } } }
    private fun write(context: Context, keys: List<String>) = ThemePreferences.prefs(context).edit().putString(TOLD, JSONArray(keys.distinct().takeLast(MOST_TOLD)).toString()).commit()

    /** Two followed teams can play each other, and that is one game. A start can move by a few minutes. */
    private fun key(game: JSONObject) = "${game.optString("a")}|${game.optString("b")}|${(game.optLong("d") + 6 * Kept.HOUR) / (12 * Kept.HOUR)}"

    private fun finals(scores: Scores, teams: List<Scores.Team>): List<JSONObject> = teams.flatMap { scores.of(it).orEmpty() }.filter { it.optBoolean("f") && it.has("x") }

    /** What is over now counts as known, so that the first notice is about the next game. */
    fun set(context: Context, id: String, on: Boolean) {
        val scores = Scores(context)
        scores.alert(id, on)
        if (on) seen(context)
        plan(context)
    }

    /** My feed was on the screen with these results, so none of them is news any more. */
    fun seen(context: Context) = synchronized(LOCK) {
        val scores = Scores(context)
        val on = scores.teams().filter { it.alert }
        if (on.isNotEmpty()) { val had = told(context); val new = finals(scores, on).map { key(it) }; if (had == null || !had.containsAll(new)) write(context, had.orEmpty() + new) }
    }

    /** How long after its start a game is over at the earliest. Where only the day is known, it stands for noon in New York. */
    private fun lasts(team: Scores.Team, game: JSONObject): Long = MINUTE * when {
        game.has("day") -> 12 * 60
        team.at == "football" -> 105
        team.at == "basketball" -> 125
        team.at == "tennis" -> 75
        else -> 180
    }

    /** Asks Android for the next look, or for none. */
    fun plan(context: Context) {
        val app = context.applicationContext ?: context
        val jobs = app.getSystemService(JobScheduler::class.java) ?: return
        val scores = Scores(app)
        val on = scores.teams().filter { it.alert }
        if (on.isEmpty() || !Alerts.allowed(app)) return jobs.cancel(JOB)
        val now = Now.ms()
        var at = on.minOf { team ->
            val live = team.at in Scores.SPORTS
            val open = scores.of(team).orEmpty().filter { !it.optBoolean("f") && !it.has("off") && now - it.optLong("d") < if (team.at == "cricket") 6 * 24 * Kept.HOUR else if (live) 12 * Kept.HOUR else 2 * 24 * Kept.HOUR }
            // With no game in sight, look now and then whether there is a new one
            open.minOfOrNull { maxOf(it.optLong("d") + lasts(team, it), now + if (live && now - it.optLong("d") < 5 * Kept.HOUR) 15 * MINUTE else Kept.HOUR) } ?: (now + 12 * Kept.HOUR)
        }
        at = minOf(at, now + 24 * Kept.HOUR)
        val wait = if (Quiet.now(app)) maxOf(at - now, Quiet.untilEnd(app)) else at - now
        jobs.schedule(JobInfo.Builder(JOB, ComponentName(app, Alerts.Look::class.java)).setMinimumLatency(wait).setOverrideDeadline(wait + 15 * MINUTE).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).build())
    }

    /** Away from the screen's own thread. */
    fun look(context: Context) {
        val scores = Scores(context)
        val on = scores.teams().filter { it.alert }
        if (on.isEmpty()) return
        if (!Quiet.now(context)) {
            scores.refresh(false, on)
            synchronized(LOCK) {
                val had = told(context)
                val all = finals(scores, on)
                val new = all.filter { had != null && key(it) !in had && Now.ms() - it.optLong("d") < RECENT }.distinctBy { key(it) }
                write(context, had.orEmpty() + all.map { key(it) })
                new.forEach { tell(context, it) }
            }
        }
        plan(context)
    }

    private fun tell(context: Context, game: JSONObject) {
        if (!Alerts.allowed(context)) return
        val manager = context.getSystemService(NotificationManager::class.java)!!
        manager.createNotificationChannel(NotificationChannel(CHANNEL, context.getString(R.string.scores_channel), NotificationManager.IMPORTANCE_DEFAULT))
        val title = "${game.optString("a")} ${game.opt("x")}, ${game.optString("b")} ${game.opt("y")}"
        val words = listOf(context.getString(R.string.scores_final), game.optString("e"), game.optString("c").ifEmpty { game.optString("r") }).filter { it.isNotEmpty() }.joinToString(" \u00b7 ")
        val open = Intent(Intent.ACTION_VIEW, Uri.parse(google("${game.optString("a")} ${game.optString("b")}"))).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        manager.notify(key(game), 1, Notification.Builder(context, CHANNEL).setSmallIcon(R.drawable.ic_set_stories).setContentTitle(title).setContentText(words).setAutoCancel(true)
            .setContentIntent(PendingIntent.getActivity(context, key(game).hashCode(), open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)).build())
    }

    fun google(what: String): String = "https://www.google.com/search?q=" + java.net.URLEncoder.encode("$what score", "UTF-8")
}
