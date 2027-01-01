package com.custom.glassdiscover.home

import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.view.View
import android.widget.RemoteViews
import com.custom.glassdiscover.MainActivity
import com.custom.glassdiscover.R
import com.custom.glassdiscover.diagnostics.OverlayDiagnostics
import com.custom.glassdiscover.listen.PodcastService
import com.custom.glassdiscover.mine.Hidden
import com.custom.glassdiscover.mine.MySites
import com.custom.glassdiscover.mine.Net
import com.custom.glassdiscover.mine.Offline
import com.custom.glassdiscover.mine.SameStory
import com.custom.glassdiscover.mine.YouTube
import com.custom.glassdiscover.theme.FeedOptions
import com.custom.glassdiscover.theme.Looks
import com.custom.glassdiscover.theme.Modes
import com.custom.glassdiscover.theme.Palette
import com.custom.glassdiscover.theme.ThemeMode
import com.custom.glassdiscover.theme.ThemePreferences
import com.custom.glassdiscover.theme.Tones
import com.custom.glassdiscover.web.Now
import org.json.JSONObject
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.Executors

/**
 * The newest stories of My feed on the home screen. Android draws a widget for the app, so it only gets finished rows:
 * they are made anew when My feed has new stories, when the style changes, and every few hours. Without a widget on the
 * home screen nothing here ever runs.
 */
class HomeWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        schedule(context)
        later(context) { goAsync() }
        soon(context)
    }

    override fun onDisabled(context: Context) {
        val jobs = context.getSystemService(JobScheduler::class.java) ?: return
        jobs.cancel(JOB)
        jobs.cancel(JOB_NOW)
        File(context.cacheDir, PICTURES).deleteRecursively()
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action != REFRESH || ids(context).isEmpty()) return
        busy(context)
        soon(context, byHand = true)
    }

    /** Reads the sites that are due, and draws the widget again. */
    class Look : JobService() {
        @Volatile private var stopped = false

        override fun onStartJob(params: JobParameters): Boolean {
            stopped = false
            worker.execute {
                look(applicationContext, params.extras.getInt(BY_HAND) == 1) { stopped }
                if (!stopped) jobFinished(params, false)
            }
            return true
        }

        override fun onStopJob(params: JobParameters): Boolean {
            stopped = true
            return params.jobId == JOB_NOW
        }
    }

    companion object {
        private const val JOB = 41
        private const val JOB_NOW = 42
        const val REFRESH = "com.custom.glassdiscover.WIDGET_REFRESH"
        private const val BY_HAND = "by_hand"
        private const val PICTURES = "widget"
        private const val LOOKED = "widget_looked"
        private const val ON_DATA_MS = 170 * 60_000L
        private const val MOST = 20
        private const val MOST_PICTURE = 4_000_000
        private const val PICTURE_DP = 64
        /** In minutes. The last one is only with the feed. */
        private val EVERY = longArrayOf(60, 30, 180, 0)
        private val worker = Executors.newSingleThreadExecutor()

        fun ids(context: Context): IntArray = runCatching { AppWidgetManager.getInstance(context)?.getAppWidgetIds(ComponentName(context, HomeWidget::class.java)) }.getOrNull() ?: IntArray(0)

        /** Android loses this at a restart, and asks the widget to renew itself then. */
        fun schedule(context: Context) {
            val app = context.applicationContext ?: context
            val jobs = app.getSystemService(JobScheduler::class.java) ?: return
            val every = EVERY[FeedOptions.get(app, FeedOptions.HOME_EVERY)] * 60_000L
            if (every == 0L || ids(app).isEmpty()) return jobs.cancel(JOB)
            if (jobs.getPendingJob(JOB)?.intervalMillis == every) return
            jobs.schedule(JobInfo.Builder(JOB, ComponentName(app, Look::class.java)).setPeriodic(every).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).build())
        }

        private fun soon(context: Context, byHand: Boolean = false) {
            val app = context.applicationContext ?: context
            // Without a connection there is nothing to wait for, so the widget only draws what is here
            if (!FeedOptions.isConnected(app)) return later(app)
            runCatching {
                val jobs = app.getSystemService(JobScheduler::class.java)
                fun job(quick: Boolean) = JobInfo.Builder(JOB_NOW, ComponentName(app, Look::class.java)).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                    .setExtras(android.os.PersistableBundle().apply { putInt(BY_HAND, if (byHand) 1 else 0) }).setExpedited(quick).build()
                // Android allows only so many quick ones
                if (!byHand || jobs?.schedule(job(true)) != JobScheduler.RESULT_SUCCESS) jobs?.schedule(job(false))
            }.onFailure { later(app) }
        }

        /** What the job does. Not for the main thread. */
        fun look(app: Context, byHand: Boolean, stop: () -> Boolean) {
            runCatching {
                if (ids(app).isEmpty()) return
                val sites = MySites(app)
                val prefs = ThemePreferences.prefs(app)
                // Mobile data is only for a look now and then, unless a finger asked
                val may = byHand || !FeedOptions.isMetered(app) || Now.ms() - prefs.getLong(LOOKED, 0) !in 0 until ON_DATA_MS
                if (may) prefs.edit().putLong(LOOKED, Now.ms()).apply()
                val failed = if (may) sites.list().count { !stop() && !sites.refresh(it, force = byHand) } else 0
                draw(app, load = true, stop)
                OverlayDiagnostics.recordHomeWidget(app, "${if (may) "looked" else "waits for Wi-Fi"}, no answer=$failed, ${Instant.ofEpochMilli(Now.ms())}")
            }.onFailure { OverlayDiagnostics.recordHomeWidget(app, "error ${it.javaClass.simpleName}") }
        }

        private var waiting = false

        /** My feed or the look has changed. Several changes at once come to one drawing. */
        fun changed(context: Context) {
            val app = context.applicationContext ?: context
            if (ids(app).isEmpty()) return
            synchronized(worker) { if (waiting) return; waiting = true }
            worker.execute {
                Thread.sleep(400)
                synchronized(worker) { waiting = false }
                schedule(app)
                runCatching { draw(app, load = !FeedOptions.isMetered(app)) }
            }
        }

        /** What is on the phone already, at once. */
        private fun later(context: Context, hold: () -> android.content.BroadcastReceiver.PendingResult? = { null }) {
            val app = context.applicationContext ?: context
            val held = runCatching(hold).getOrNull()
            worker.execute {
                runCatching { draw(app, load = false) }.onFailure { OverlayDiagnostics.recordHomeWidget(app, "error ${it.javaClass.simpleName}") }
                held?.finish()
            }
        }

        // ---- drawing -------------------------------------------------------------------------

        private fun busy(context: Context) {
            val manager = AppWidgetManager.getInstance(context) ?: return
            val part = RemoteViews(context.packageName, R.layout.widget_home).apply { setTextViewText(R.id.widget_when, context.getString(R.string.widget_updating)) }
            runCatching { manager.partiallyUpdateAppWidget(ids(context), part) }
        }

        private fun draw(context: Context, load: Boolean, stop: () -> Boolean = { false }) {
            val manager = AppWidgetManager.getInstance(context) ?: return
            val ids = ids(context)
            if (ids.isEmpty()) return
            val stories = stories(context)
            // Android refuses a widget that is too large. The words alone never are
            fun put(load: Boolean) {
                runCatching { manager.updateAppWidget(ids, views(context, stories, load, stop)) }.onFailure { manager.updateAppWidget(ids, views(context, stories, false, stop, bare = true)) }
            }
            // The words first, since pictures can take a while
            if (load) put(false)
            put(load)
            if (load) tidy(context, stories)
        }

        /** In the order of My feed, each piece of news once, and without what the person hides. */
        fun stories(context: Context): List<JSONObject> {
            val all = MySites(context).stories().let { s -> (0 until s.length()).map { s.getJSONObject(it) } }
            val hidden = Hidden(context)
            val some = all.filter { !hidden.has(it) }.take(MOST * 3)
            if (FeedOptions.isOn(context, FeedOptions.ONE_CARD)) SameStory.mark(some)
            val told = HashSet<Int>()
            return some.filter { !it.has("k") || told.add(it.optInt("k")) }.take(MOST)
        }

        /** The whole widget. Public for the tests. */
        fun views(context: Context, stories: List<JSONObject>, load: Boolean, stop: () -> Boolean = { false }, bare: Boolean = false): RemoteViews {
            // Both sets go along when the style follows the phone, which then changes them by itself
            val follows = ThemePreferences.getThemeMode(context) == ThemeMode.SYSTEM && Modes.style(context) == null
            val now = Looks.current(context)
            val light = if (follows) Looks.palette(context, Looks.chosen(context, false)) else now
            val dark = if (follows) Looks.palette(context, Looks.chosen(context, true)) else now
            val back = FeedOptions.get(context, FeedOptions.HOME_BACK)
            // Nobody knows what picture is behind a see-through one, so that one is white with a shadow in every style
            val clear = back == CLEAR
            val out = RemoteViews(context.packageName, if (clear) R.layout.widget_home_clear else R.layout.widget_home)
            fun ink(p: Palette) = if (clear) WHITE else p.ink
            fun soft(p: Palette) = if (clear) WHITE_SOFT else if (back == 0) p.soft else Tones.mix(p.soft, p.ink, 0.5)
            fun accent(p: Palette) = if (clear) WHITE else p.accent
            fun paint(on: RemoteViews, id: Int, how: String, color: (Palette) -> Int) = on.setColorStateList(id, how, ColorStateList.valueOf(color(light)), ColorStateList.valueOf(color(dark)))
            fun color(on: RemoteViews, id: Int, color: (Palette) -> Int) = on.setColorInt(id, "setTextColor", color(light) or OPAQUE, color(dark) or OPAQUE)
            paint(out, android.R.id.background, "setBackgroundTintList") { (it.page and 0xFFFFFF) or (ALPHA[back] shl 24) }
            color(out, R.id.widget_title, ::ink)
            color(out, R.id.widget_when, ::soft)
            out.setTextViewText(R.id.widget_when, clock(context, Now.ms()))
            for (id in intArrayOf(R.id.widget_brief, R.id.widget_refresh)) paint(out, id, "setImageTintList") { accent(it) or OPAQUE }
            out.setViewVisibility(R.id.widget_brief, if (FeedOptions.isOn(context, FeedOptions.BRIEF)) View.VISIBLE else View.GONE)
            out.setOnClickPendingIntent(R.id.widget_brief, PodcastService.press(context, PodcastService.BRIEF))
            out.setOnClickPendingIntent(R.id.widget_refresh, PendingIntent.getBroadcast(context, 0, Intent(context, HomeWidget::class.java).setAction(REFRESH), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
            out.setOnClickPendingIntent(R.id.widget_title, PendingIntent.getActivity(context, 2, Intent(context, MainActivity::class.java).putExtra("go", "home_widget").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
            color(out, R.id.widget_empty, ::soft)
            out.setTextViewText(R.id.widget_empty, context.getString(if (MySites(context).list().isEmpty()) R.string.widget_no_sites else R.string.widget_no_stories))
            out.setEmptyView(R.id.widget_list, R.id.widget_empty)
            // Every row adds its story to this one, so it has to be open to that. It names this app's own screen
            out.setPendingIntentTemplate(R.id.widget_list, PendingIntent.getActivity(context, 1, Intent(context, StoryActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
            val pictures = !bare && FeedOptions.isOn(context, FeedOptions.HOME_PICTURES)
            val rows = RemoteViews.RemoteCollectionItems.Builder().setHasStableIds(true).setViewTypeCount(1)
            stories.forEach { s ->
                val row = RemoteViews(context.packageName, if (clear) R.layout.widget_story_clear else R.layout.widget_story)
                row.setTextViewText(R.id.widget_story_title, s.optString("t").replace('\n', ' '))
                color(row, R.id.widget_story_title, ::ink)
                val kind = if (s.has("a")) context.getString(R.string.widget_episode) else if (YouTube.isVideo(s.optString("u"))) context.getString(R.string.widget_video) else ""
                row.setTextViewText(R.id.widget_story_by, listOf(s.optString("s"), kind, if (s.optBoolean("dated", true)) clock(context, s.optLong("d")) else "").filter { it.isNotEmpty() }.joinToString(" \u00B7 "))
                color(row, R.id.widget_story_by, ::soft)
                val picture = if (pictures) picture(context, s.optString("i"), load && !stop()) else null
                row.setViewVisibility(R.id.widget_story_picture, if (picture == null) View.GONE else View.VISIBLE)
                if (picture != null) row.setImageViewBitmap(R.id.widget_story_picture, picture)
                row.setOnClickFillInIntent(R.id.widget_story, StoryActivity.fill(s))
                rows.addItem(s.optString("u").hashCode().toLong(), row)
            }
            out.setRemoteAdapter(R.id.widget_list, rows.build())
            return out
        }

        private const val OPAQUE = 0xFF shl 24
        private val ALPHA = intArrayOf(255, 150, 0)
        private const val CLEAR = 2
        private const val WHITE = 0xFFFFFF
        private const val WHITE_SOFT = 0xE8E8E8

        /** A time today, or the day. An age would be wrong as soon as it stands there. */
        fun clock(context: Context, at: Long): String {
            val then = Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault())
            val today = Instant.ofEpochMilli(Now.ms()).atZone(ZoneId.systemDefault()).toLocalDate()
            return if (then.toLocalDate() == today) android.text.format.DateFormat.getTimeFormat(context).format(java.util.Date(at))
            else if (then.toLocalDate() == today.minusDays(1)) context.getString(R.string.widget_yesterday)
            else then.format(DateTimeFormatter.ofPattern("MMM d", Locale.US))
        }

        // ---- small pictures ------------------------------------------------------------------

        private fun file(context: Context, url: String) = File(File(context.cacheDir, PICTURES).apply { mkdirs() }, "%08x%08x".format(url.hashCode(), url.reversed().hashCode()))

        /** Square, and as small as it shows. From the internet only with [load], and then only on Wi-Fi. */
        private fun picture(context: Context, url: String, load: Boolean): Bitmap? {
            if (!url.startsWith("https://")) return null
            val at = file(context, url)
            if (at.length() > 0) return BitmapFactory.decodeFile(at.path)
            val bytes = Offline(context).picture(url)?.first
                ?: (if (load && !FeedOptions.isMetered(context) && Net.allowed(url)) runCatching { Net.get(url).takeIf { it.code == 200 && it.body.size < MOST_PICTURE }?.body }.getOrNull() else null) ?: return null
            val small = square(bytes, (PICTURE_DP * context.resources.displayMetrics.density).toInt().coerceIn(96, 192)) ?: return null
            runCatching { File(at.path + ".part").let { part -> part.outputStream().use { small.compress(Bitmap.CompressFormat.JPEG, 85, it) }; part.renameTo(at) } }
            return small
        }

        fun square(bytes: ByteArray, side: Int): Bitmap? = runCatching {
            val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, size)
            if (size.outWidth <= 0 || size.outHeight <= 0) return null
            var by = 1
            while (minOf(size.outWidth, size.outHeight) / (by * 2) >= side) by *= 2
            val whole = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = by }) ?: return null
            val edge = minOf(whole.width, whole.height)
            val from = Rect((whole.width - edge) / 2, (whole.height - edge) / 3, (whole.width + edge) / 2, (whole.height - edge) / 3 + edge)
            Bitmap.createBitmap(side, side, Bitmap.Config.RGB_565).also { Canvas(it).drawBitmap(whole, from, Rect(0, 0, side, side), Paint(Paint.FILTER_BITMAP_FLAG)) }
        }.getOrNull()

        private fun tidy(context: Context, stories: List<JSONObject>) {
            val keep = stories.mapTo(HashSet()) { file(context, it.optString("i")).name }
            File(context.cacheDir, PICTURES).listFiles().orEmpty().forEach { if (it.name !in keep) it.delete() }
        }
    }
}
