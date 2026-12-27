package com.custom.glassdiscover.web

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.os.Handler
import android.os.Looper
import com.custom.glassdiscover.R
import com.custom.glassdiscover.mine.Net
import com.custom.glassdiscover.theme.ThemePreferences
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.Executors

/**
 * Fetches a newer version of this app from its own release on GitHub, looks whether it really is one, and hands it to
 * Android's installer, which asks the person before it changes anything. It only ever starts with a tap.
 */
object Updater {
    enum class Step { NONE, LOADING, LOOKING, ASKING }

    const val LOG = "update_log"
    private const val WANTED = "update_wanted"
    private const val WANTED_MS = 10 * 60_000L
    private const val DONE = "com.custom.glassdiscover.UPDATE_DONE"
    private const val ROOM = 30_000_000L

    var step = Step.NONE
        private set
    /** From 0 to 100, while it loads. */
    var percent = 0
        private set
    /** Why the last try ended, as a text to show, or 0. */
    var said = 0
        private set
    /** Android's own question, for the screen to show. */
    private var question: Intent? = null
    private var session = -1
    @Volatile private var stopped = false
    private val worker = Executors.newSingleThreadExecutor()
    private fun onMain(what: () -> Unit) { Handler(Looper.getMainLooper()).post(what) }

    /** Replaced in tests. */
    @JvmField
    var loader: (url: String, to: File, most: Long, stop: (Long) -> Boolean) -> Net.Saved = Net::saveApp

    private val listeners = LinkedHashSet<() -> Unit>()
    fun listen(listener: () -> Unit) { listeners.add(listener) }
    fun forget(listener: () -> Unit) { listeners.remove(listener) }
    private fun told() = listeners.toList().forEach { it() }

    fun file(context: Context) = File(File(context.cacheDir, "update"), "new.apk")

    fun allowed(context: Context): Boolean = context.packageManager.canRequestPackageInstalls()

    /** Remembers a tap over the way to another screen, since Android may end the app when its answer there changes. */
    fun want(context: Context, how: String) = ThemePreferences.prefs(context).edit().putString(WANTED, "$how ${Now.ms()}").apply()

    /** That tap, once, while it is fresh. */
    fun wanted(context: Context): String? {
        val prefs = ThemePreferences.prefs(context)
        val (how, at) = prefs.getString(WANTED, null)?.split(" ")?.takeIf { it.size == 2 } ?: return null
        prefs.edit().remove(WANTED).apply()
        return how.takeIf { Now.ms() - (at.toLongOrNull() ?: 0) in 0..WANTED_MS }
    }

    fun say(text: Int) { said = text; told() }

    /** Android's question, once. */
    fun takeQuestion(): Intent? = question.also { question = null }

    fun stop() { stopped = true }

    fun start(context: Context, new: Updates.Newer) {
        val app = context.applicationContext ?: context
        val link = new.file ?: return
        if (step == Step.LOADING || step == Step.LOOKING) return
        said = 0
        percent = 0
        question = null
        stopped = false
        step = Step.LOADING
        told()
        worker.execute {
            val file = file(app)
            val why = runCatching { load(app, link, new, file) }.getOrElse { R.string.update_broke }
            if (why == 0) runCatching { hand(app, file) }.onFailure { end(app, R.string.update_no_install, "session ${it.javaClass.simpleName}") }
            else end(app, why, app.resources.getResourceEntryName(why))
            file.delete()
        }
    }

    private fun load(app: Context, link: String, new: Updates.Newer, file: File): Int {
        if (app.getSystemService(ConnectivityManager::class.java)?.activeNetwork == null) return R.string.update_no_connection
        file.parentFile!!.mkdirs()
        // The file itself, Android's copy of it, and what it makes of that
        if (file.parentFile!!.usableSpace < 3 * new.size + ROOM) return R.string.update_no_room
        var shown = 0
        val how = loader(link, file, new.size) { got ->
            val now = (100 * got / new.size.coerceAtLeast(1)).toInt().coerceIn(0, 100)
            if (now != shown) { shown = now; onMain { if (step == Step.LOADING) { percent = now; told() } } }
            stopped
        }
        if (stopped || how == Net.Saved.STOPPED) return R.string.update_stopped
        if (how != Net.Saved.OK) return R.string.update_broke
        onMain { step = Step.LOOKING; told() }
        return wrong(app, file, new)
    }

    /** 0 when the file may go to Android's installer: it is whole, it is this app, it is newer, and the same key signed it. */
    fun wrong(context: Context, file: File, new: Updates.Newer): Int {
        if (file.length() != new.size) return R.string.update_broke
        if (new.sum != null && new.sum != sum(file)) return R.string.update_broke
        val pm = context.packageManager
        val it = pm.getPackageArchiveInfo(file.path, PackageManager.GET_SIGNING_CERTIFICATES) ?: return R.string.update_unreadable
        val mine = pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
        if (it.packageName != context.packageName) return R.string.update_other_app
        if (it.longVersionCode <= mine.longVersionCode) return R.string.update_not_newer
        val keys = keys(mine)
        if (keys.isEmpty() || keys != keys(it)) return R.string.update_other_key
        return 0
    }

    private fun keys(info: PackageInfo): Set<String> = info.signingInfo?.apkContentsSigners.orEmpty().map { it.toCharsString() }.toSet()

    private fun sum(file: File): String {
        val all = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(65_536)
            while (true) {
                val n = input.read(buffer)
                if (n < 0) break
                all.update(buffer, 0, n)
            }
        }
        return all.digest().joinToString("") { "%02x".format(it) }
    }

    private fun hand(app: Context, file: File) {
        val installer = app.packageManager.packageInstaller
        installer.mySessions.forEach { runCatching { installer.abandonSession(it.sessionId) } }
        val id = installer.createSession(PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(app.packageName)
            setSize(file.length())
            setInstallReason(PackageManager.INSTALL_REASON_USER)
            // Always, even where Android would let an app renew itself in silence
            setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_REQUIRED)
        })
        val open = installer.openSession(id)
        try {
            open.openWrite("app", 0, file.length()).use { out ->
                file.inputStream().use { it.copyTo(out) }
                open.fsync(out)
            }
            onMain { session = id; step = Step.ASKING; told() }
            // Android writes its answer into this, so it has to be open to changes. It names this app's own receiver.
            open.commit(PendingIntent.getBroadcast(app, id, Intent(DONE).setClass(app, Done::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE).intentSender)
        } catch (e: Exception) {
            open.abandon()
            throw e
        } finally {
            open.close()
        }
    }

    private fun end(app: Context, why: Int, log: String) {
        ThemePreferences.prefs(app).edit().putString(LOG, log).apply()
        onMain { step = Step.NONE; said = why; question = null; session = -1; told() }
    }

    /** What Android's installer says: first that it needs to ask, then how it went. Only the system can send to it. */
    class Done : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action != DONE) return
            val app = context.applicationContext ?: context
            val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
            // An older try that was given up answers too, and after an update the answer reaches the new version
            if (session == -1 || intent.getIntExtra(PackageInstaller.EXTRA_SESSION_ID, -1) != session) {
                if (session == -1 && status == PackageInstaller.STATUS_SUCCESS) ThemePreferences.prefs(app).edit().putString(LOG, "installed").apply()
                return
            }
            when (status) {
                PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                    @Suppress("DEPRECATION")
                    question = intent.getParcelableExtra(Intent.EXTRA_INTENT)
                    told()
                }
                PackageInstaller.STATUS_SUCCESS -> end(app, 0, "installed")
                PackageInstaller.STATUS_FAILURE_ABORTED -> end(app, R.string.update_declined, "not installed, by choice")
                PackageInstaller.STATUS_FAILURE_STORAGE -> end(app, R.string.update_no_room, "no room")
                else -> end(app, R.string.update_no_install, "Android said $status")
            }
        }
    }
}
