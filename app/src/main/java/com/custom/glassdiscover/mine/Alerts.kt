package com.custom.glassdiscover.mine

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import com.custom.glassdiscover.R
import com.custom.glassdiscover.diagnostics.OverlayDiagnostics
import com.custom.glassdiscover.home.StoryActivity
import com.custom.glassdiscover.listen.Podcast
import com.custom.glassdiscover.listen.PodcastService
import com.custom.glassdiscover.theme.FeedOptions
import com.custom.glassdiscover.theme.ThemePreferences
import org.json.JSONArray
import org.json.JSONObject

/**
 * Notices about new stories, videos and episodes, only for the sites that the person turned them on for. The phone
 * looks every few hours, when Android finds it a good moment. With none turned on, nothing ever runs.
 */
object Alerts {
    private const val KEY = "alerts"
    private const val WAITING = "alert_waiting"
    private const val CHANNEL = "new_videos"
    /** Apart from the other one, so that Android's settings can make each of them silent. */
    private const val STORIES = "new_stories"
    /** Came from a backup, and nothing was read yet. The first look only learns what there is. */
    const val UNREAD = "*"
    private const val JOB = 22
    private const val MOST_KNOWN = 80
    private const val RECENT_MS = 4 * 86_400_000L
    private val LOCK = Any()

    fun allowed(context: Context): Boolean =
        (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) &&
            context.getSystemService(NotificationManager::class.java)!!.areNotificationsEnabled()

    private fun read(context: Context): JSONObject =
        runCatching { JSONObject(ThemePreferences.prefs(context).getString(KEY, null).orEmpty()) }.getOrDefault(JSONObject())

    private fun write(context: Context, all: JSONObject) = ThemePreferences.prefs(context).edit().putString(KEY, all.toString()).commit()

    fun on(context: Context): Set<String> = synchronized(LOCK) { read(context).keys().asSequence().toSet() }

    /** The site whose alerts wait for the person's answer about notifications. */
    fun waitFor(context: Context, id: String) = ThemePreferences.prefs(context).edit().putString(WAITING, id).apply()
    fun waiting(context: Context): String? = ThemePreferences.prefs(context).getString(WAITING, null)
    fun doneWaiting(context: Context) = ThemePreferences.prefs(context).edit().remove(WAITING).apply()

    /** Everything that is here now counts as known, so the first notice is about something new. */
    fun set(context: Context, id: String, on: Boolean) {
        synchronized(LOCK) {
            val all = read(context)
            if (on) all.put(id, JSONArray(links(MySites(context), id))) else all.remove(id)
            write(context, all)
        }
        schedule(context)
    }

    /** For the backup. A site has another id on every phone, but its address stays. */
    fun save(context: Context): JSONArray = on(context).let { on -> JSONArray(MySites(context).list().filter { it.id in on }.map { it.feed }) }

    /** From a backup. What the person turned on here stays on. */
    fun merge(context: Context, more: JSONArray?) {
        val feeds = (0 until minOf(more?.length() ?: 0, MySites.MAX_SITES)).mapTo(HashSet()) { more!!.optString(it) }
        if (feeds.isEmpty()) return
        val sites = MySites(context)
        synchronized(LOCK) {
            val all = read(context)
            sites.list().filter { it.feed in feeds && !all.has(it.id) }.forEach { all.put(it.id, JSONArray(links(sites, it.id).ifEmpty { listOf(UNREAD) })) }
            write(context, all)
        }
        schedule(context)
    }

    private fun links(sites: MySites, id: String): List<String> = sites.of(id).map { it.optString("u") }.take(MOST_KNOWN)

    /** My feed was on the screen with all of this, so none of it is news any more. */
    fun seen(context: Context, sites: MySites) = synchronized(LOCK) {
        Quiet.seen(context, sites.list().flatMapTo(HashSet()) { links(sites, it.id) })
        val all = read(context)
        if (all.length() == 0) return@synchronized
        val here = sites.list().mapTo(HashSet()) { it.id }
        val now = JSONObject()
        all.keys().forEach { id -> if (id in here) now.put(id, JSONArray((links(sites, id) + strings(all.optJSONArray(id))).distinct().take(MOST_KNOWN * 2))) }
        write(context, now)
        if (now.length() == 0) schedule(context)
    }

    private fun strings(a: JSONArray?): List<String> = (0 until (a?.length() ?: 0)).map { a!!.optString(it) }

    // ---- looking -----------------------------------------------------------------------------

    private val HOURS = longArrayOf(1, 3, 6, 12)

    /** Asks Android for a look every few hours, or for none at all. Android loses this at a restart, and the feed asks again. */
    fun schedule(context: Context) {
        val app = context.applicationContext ?: context
        val jobs = app.getSystemService(JobScheduler::class.java) ?: return
        Quiet.plan(app)
        ScoreAlerts.plan(app)
        Shows.plan(app)
        if (on(app).isEmpty() || !allowed(app)) return jobs.cancel(JOB)
        val every = HOURS[FeedOptions.get(app, FeedOptions.ALERTS)] * 3_600_000L
        if (jobs.getPendingJob(JOB)?.intervalMillis == every) return
        jobs.schedule(JobInfo.Builder(JOB, ComponentName(app, Look::class.java)).setPeriodic(every).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).build())
    }

    class Look : JobService() {
        @Volatile private var stopped = false

        override fun onStartJob(params: JobParameters): Boolean {
            Thread {
                runCatching { when (params.jobId) { Quiet.JOB -> Quiet.tell(applicationContext); ScoreAlerts.JOB -> ScoreAlerts.look(applicationContext); Shows.JOB -> Shows.look(applicationContext); else -> look(applicationContext) { stopped } } }.onFailure { OverlayDiagnostics.recordAlerts(applicationContext, "error ${it.javaClass.simpleName}") }
                jobFinished(params, false)
            }.start()
            return true
        }

        override fun onStopJob(params: JobParameters): Boolean {
            stopped = true
            return false
        }
    }

    /** One request for each site, one after the other. */
    fun look(context: Context, stop: () -> Boolean = { false }) {
        val sites = MySites(context)
        val on = on(context)
        val now = System.currentTimeMillis()
        val hidden = Hidden(context)
        var failed = 0
        var told = 0
        // What waited goes first, so that the night and the morning don't get mixed up
        val quiet = Quiet.now(context)
        if (!quiet) Quiet.tell(context)
        sites.list().filter { it.id in on }.forEach { site ->
            if (stop()) return@forEach
            if (!sites.refresh(site, force = false)) { failed++; return@forEach }
            val new = synchronized(LOCK) {
                val all = read(context)
                val known = strings(all.optJSONArray(site.id) ?: return@forEach)
                val stories = sites.of(site.id)
                val fresh = stories.filter { it.optString("u") !in known }
                if (fresh.isNotEmpty()) write(context, all.put(site.id, JSONArray((stories.map { it.optString("u") } + known).distinct().take(MOST_KNOWN * 2))))
                // Nothing about what the person hid, or what takes a break
                if (known == listOf(UNREAD)) emptyList() else fresh.filter { it.optLong("d") > now - RECENT_MS && !hidden.has(named(it, site)) }
            }
            if (new.isNotEmpty()) { if (quiet) Quiet.hold(context, site, new) else tell(context, site, new); told += new.size }
        }
        OverlayDiagnostics.recordAlerts(context, "looked at ${on.size}, new=$told, no answer=$failed${if (quiet) ", quiet" else ""}, ${java.time.Instant.ofEpochMilli(now)}")
    }

    /** With the name of who wrote it, which the page has under the story. A topic has another one for each. */
    internal fun named(story: JSONObject, site: MySites.Site) = JSONObject(story.toString()).put("s", story.optString("by").ifEmpty { site.title })

    /** [group]: the bundle that it belongs to, which makes the sound for all of them. */
    internal fun tell(context: Context, site: MySites.Site, new: List<JSONObject>, group: String? = null) {
        if (!allowed(context)) return
        val manager = context.getSystemService(NotificationManager::class.java)!!
        val first = named(new.first(), site)
        val video = YouTube.isVideo(first.optString("u")) || YouTube.channelIn(site.feed) != null
        val story = !video && !first.has("a")
        val channel = if (story) STORIES else CHANNEL
        manager.createNotificationChannel(NotificationChannel(channel, context.getString(if (story) R.string.alerts_channel_stories else R.string.alerts_channel), NotificationManager.IMPORTANCE_DEFAULT))
        val sound = MySites.episode(first, site.title)
        val press = if (sound != null) PodcastService.press(context, PodcastService.PLAY, sound.json())
        else {
            val link = Uri.parse(first.optString("u"))
            if (link.scheme != "https" && link.scheme != "http") return
            // A story opens the way stories open in the feed. For a video Android picks the app, like for any other link
            val open = if (story) StoryActivity.open(context, first) else Intent(Intent.ACTION_VIEW, link)
            PendingIntent.getActivity(context, site.id.hashCode(), open.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        }
        val more = if (new.size > 1) context.resources.getQuantityString(R.plurals.alerts_more, new.size - 1, new.size - 1) else ""
        val words = first.optString("t").replace('\n', ' ') + (if (first.has("by")) " \u00b7 " + first.optString("by") else "") + more
        manager.notify(site.id, 1, Notification.Builder(context, channel).setSmallIcon(if (sound != null) R.drawable.ic_podcast else if (story) R.drawable.ic_set_stories else R.drawable.ic_play)
            .setContentTitle(site.title).setContentText(words).setStyle(Notification.BigTextStyle().bigText(words))
            .setWhen(first.optLong("d")).setShowWhen(true).setAutoCancel(true).setContentIntent(press)
            .apply { if (group != null) setGroup(group).setGroupAlertBehavior(Notification.GROUP_ALERT_SUMMARY) }.build())
    }
}
