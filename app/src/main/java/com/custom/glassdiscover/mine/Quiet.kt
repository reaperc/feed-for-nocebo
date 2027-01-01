package com.custom.glassdiscover.mine

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.job.JobInfo
import android.app.job.JobScheduler
import android.content.ComponentName
import android.content.Context
import com.custom.glassdiscover.R
import com.custom.glassdiscover.theme.FeedOptions
import com.custom.glassdiscover.theme.Modes
import com.custom.glassdiscover.theme.ThemePreferences
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar

/**
 * Quiet hours for [Alerts]. What comes in the meantime is written down, and when they are over there is one notice with
 * all of it inside: it makes one sound, and each website in it can be opened by itself.
 */
object Quiet {
    const val FROM = "quiet_from"
    const val TO = "quiet_to"
    private const val HELD = "alert_held"
    private const val CHANNEL = "quiet_summary"
    private const val GROUP = "quiet"
    private const val TAG = "quiet_summary"
    const val JOB = 23
    private const val DAY = 24 * 60
    private const val USUAL_FROM = 22 * 60
    private const val USUAL_TO = 7 * 60
    /** Of each website, and of websites. */
    private const val MOST = 20
    private const val SITES = 60
    /** Android leaves out what is more than this in one bundle. */
    private const val INSIDE = 20
    private const val LINES = 6
    private const val OLD_MS = 3 * 86_400_000L
    private val LOCK = Any()

    fun isOn(context: Context) = FeedOptions.isOn(context, FeedOptions.QUIET)
    fun from(context: Context) = ThemePreferences.prefs(context).getInt(FROM, USUAL_FROM).coerceIn(0, DAY - 1)
    fun to(context: Context) = ThemePreferences.prefs(context).getInt(TO, USUAL_TO).coerceIn(0, DAY - 1)

    fun setTime(context: Context, start: Boolean, minute: Int) {
        ThemePreferences.prefs(context).edit().putInt(if (start) FROM else TO, minute.coerceIn(0, DAY - 1)).apply()
        plan(context)
    }

    private fun minute(): Int = Calendar.getInstance().run { timeInMillis = Modes.clock(); get(Calendar.HOUR_OF_DAY) * 60 + get(Calendar.MINUTE) }

    /** With the same time twice, they never begin. */
    fun now(context: Context): Boolean {
        if (!isOn(context)) return false
        val from = from(context)
        val to = to(context)
        return minute().let { if (from <= to) it in from until to else it >= from || it < to }
    }

    // ---- what waits --------------------------------------------------------------------------

    private fun read(context: Context): JSONObject =
        runCatching { JSONObject(ThemePreferences.prefs(context).getString(HELD, null).orEmpty()) }.getOrDefault(JSONObject())

    private fun write(context: Context, all: JSONObject) = ThemePreferences.prefs(context).edit().apply { if (all.length() == 0) remove(HELD) else putString(HELD, all.toString()) }.commit()

    private fun stories(a: JSONArray?): List<JSONObject> = (0 until (a?.length() ?: 0)).mapNotNull { a!!.optJSONObject(it) }

    /** How many stories wait, for tests and for Copy Diagnostics. */
    fun waiting(context: Context): Int = synchronized(LOCK) { read(context).let { all -> all.keys().asSequence().sumOf { all.optJSONArray(it)?.length() ?: 0 } } }

    fun hold(context: Context, site: MySites.Site, new: List<JSONObject>) = synchronized(LOCK) {
        val all = read(context)
        if (all.length() < SITES || all.has(site.id)) write(context, all.put(site.id, JSONArray((new + stories(all.optJSONArray(site.id))).distinctBy { it.optString("u") }.take(MOST))))
        plan(context)
    }

    /** My feed was on the screen with these, so none of them is news any more. */
    fun seen(context: Context, links: Set<String>) = synchronized(LOCK) {
        val all = read(context)
        if (all.length() == 0) return@synchronized
        val left = JSONObject()
        all.keys().forEach { id -> stories(all.optJSONArray(id)).filter { it.optString("u") !in links }.takeIf { it.isNotEmpty() }?.let { left.put(id, JSONArray(it)) } }
        if (left.toString() != all.toString()) write(context, left)
        plan(context)
    }

    // ---- when it's over ------------------------------------------------------------------------

    internal fun untilEnd(context: Context): Long {
        val now = Calendar.getInstance().apply { timeInMillis = Modes.clock() }
        val passed = (now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE)) * 60_000L + now.get(Calendar.SECOND) * 1000L
        return (to(context) * 60_000L - passed).let { if (it <= 0) it + DAY * 60_000L else it }
    }

    /** Asks Android to wake the app for the summary, if anything waits for it. It needs no connection for that. */
    fun plan(context: Context) {
        val app = context.applicationContext ?: context
        val jobs = app.getSystemService(JobScheduler::class.java) ?: return
        if (waiting(app) == 0) return jobs.cancel(JOB)
        val wait = if (now(app)) untilEnd(app) else 0L
        jobs.schedule(JobInfo.Builder(JOB, ComponentName(app, Alerts.Look::class.java)).setMinimumLatency(wait).setOverrideDeadline(wait + 10 * 60_000L).build())
    }

    /** The one notice, once the quiet hours are over. False when nothing waited, or when they still go on. */
    fun tell(context: Context): Boolean {
        if (now(context)) return false
        val all = synchronized(LOCK) { read(context).also { if (it.length() > 0) write(context, JSONObject()) } }
        if (all.length() == 0 || !Alerts.allowed(context)) return false
        val hidden = Hidden(context)
        val on = Alerts.on(context)
        // The person may have hidden a source or turned an alert off since
        val sites = MySites(context).list().filter { it.id in on }.mapNotNull { site ->
            stories(all.optJSONArray(site.id)).filter { it.optLong("d") > System.currentTimeMillis() - OLD_MS && !hidden.has(Alerts.named(it, site)) }.takeIf { it.isNotEmpty() }?.let { site to it }
        }
        if (sites.isEmpty()) return false
        val manager = context.getSystemService(NotificationManager::class.java)!!
        // One website needs no bundle around it
        if (sites.size == 1) { Alerts.tell(context, sites[0].first, sites[0].second); return true }
        manager.createNotificationChannel(NotificationChannel(CHANNEL, context.getString(R.string.quiet_channel), NotificationManager.IMPORTANCE_DEFAULT))
        sites.take(INSIDE).forEach { (site, new) -> Alerts.tell(context, site, new, GROUP) }
        val count = sites.sumOf { it.second.size }
        val title = context.resources.getQuantityString(R.plurals.quiet_title, count, count)
        val names = sites.joinToString(", ") { it.first.title }
        val lines = Notification.InboxStyle().setBigContentTitle(title)
        sites.take(LINES).forEach { (site, new) -> lines.addLine("${site.title}: ${new.first().optString("t")}") }
        manager.notify(TAG, 1, Notification.Builder(context, CHANNEL).setSmallIcon(R.drawable.ic_set_stories).setContentTitle(title).setContentText(names).setStyle(lines)
            .setGroup(GROUP).setGroupSummary(true).setGroupAlertBehavior(Notification.GROUP_ALERT_SUMMARY).setAutoCancel(true).build())
        return true
    }
}
