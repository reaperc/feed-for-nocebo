package com.custom.glassdiscover

import android.app.Activity
import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.view.WindowInsets
import android.webkit.WebView
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import com.custom.glassdiscover.compat.PullToRefreshLayout
import com.custom.glassdiscover.bridge.Launcher
import com.custom.glassdiscover.diagnostics.OverlayDiagnostics
import com.custom.glassdiscover.mine.Alerts
import com.custom.glassdiscover.mine.Widgets
import com.custom.glassdiscover.mine.FeedList
import com.custom.glassdiscover.mine.MySites
import com.custom.glassdiscover.mine.Offline
import com.custom.glassdiscover.settings.DragLines
import com.custom.glassdiscover.settings.Page
import com.custom.glassdiscover.settings.Plan
import com.custom.glassdiscover.settings.SettingsScreen
import com.custom.glassdiscover.settings.Special
import com.custom.glassdiscover.start.QuickStart
import com.custom.glassdiscover.start.Tips
import com.custom.glassdiscover.theme.Backup
import com.custom.glassdiscover.theme.FeedOptions
import com.custom.glassdiscover.theme.FeedSource
import com.custom.glassdiscover.theme.LookChooser
import com.custom.glassdiscover.theme.Modes
import com.custom.glassdiscover.theme.Looks
import com.custom.glassdiscover.theme.SetupColors
import com.custom.glassdiscover.theme.StyleCode
import com.custom.glassdiscover.theme.StylePreview
import com.custom.glassdiscover.theme.ThemeMode
import com.custom.glassdiscover.theme.ThemePreferences
import com.custom.glassdiscover.web.DiscoverWebViewController
import com.custom.glassdiscover.web.Updater
import com.custom.glassdiscover.web.SignIn
import com.custom.glassdiscover.web.Updates
import com.custom.glassdiscover.web.FeedOpener

class MainActivity : Activity() {

    private lateinit var webViewController: DiscoverWebViewController
    private lateinit var setupContainer: View
    private lateinit var webPanel: View
    private lateinit var webToolbarTitle: TextView
    private lateinit var btnToggleClean: TextView

    private lateinit var dotOverlay: View
    private lateinit var textOverlayStatus: TextView
    private lateinit var btnAllowOverlay: TextView
    private lateinit var badgeOverlayOk: View

    private lateinit var dotGoogle: View
    private lateinit var textGoogleStatus: TextView
    private lateinit var btnSignIn: TextView
    private lateinit var badgeGoogleOk: View

    private lateinit var dotLauncher: View
    private lateinit var textLauncherStatus: TextView
    private lateinit var badgeLauncherOk: View
    private lateinit var btnOpenLauncher: TextView
    private lateinit var cardBatteryTip: View

    private lateinit var textThemeStatus: TextView
    private lateinit var btnThemeSystem: TextView
    private lateinit var btnThemeLight: TextView
    private lateinit var btnThemeDark: TextView
    private lateinit var lookPreview: StylePreview
    private lateinit var lookChooser: LookChooser

    private lateinit var textFeedSourceStatus: TextView
    private lateinit var btnSourceMine: TextView
    private lateinit var btnSourceDiscover: TextView
    private lateinit var btnSourceNews: TextView
    private lateinit var btnSourceGoogleApp: TextView
    private lateinit var btnSourceBrowser: TextView

    private lateinit var textBackup: TextView
    private lateinit var btnBackupSave: TextView
    private lateinit var btnDiscoverSwitch: TextView
    private lateinit var textDiscoverNote: TextView
    private lateinit var settings: SettingsScreen

    private enum class WebPage { SIGN_IN, GOOGLE_SETTINGS, FEED }

    private var webPage = WebPage.FEED
    private var webConfigured = false
    private var madeDark = false

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(newBase)
        ThemePreferences.nightOverride(newBase)?.let { applyOverrideConfiguration(it) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setDecorFitsSystemWindows(false)
        madeDark = ThemePreferences.isDarkResolved(this)
        setContentView(R.layout.activity_main)

        setupContainer = requireViewById(R.id.setup_container)
        webPanel = requireViewById(R.id.web_panel)
        webToolbarTitle = requireViewById(R.id.web_toolbar_title)
        btnToggleClean = requireViewById(R.id.btn_toggle_clean)

        dotOverlay = requireViewById(R.id.dot_overlay)
        textOverlayStatus = requireViewById(R.id.text_overlay_status)
        btnAllowOverlay = requireViewById(R.id.btn_allow_overlay)
        badgeOverlayOk = requireViewById(R.id.badge_overlay_ok)

        dotGoogle = requireViewById(R.id.dot_google)
        textGoogleStatus = requireViewById(R.id.text_google_status)
        btnSignIn = requireViewById(R.id.btn_sign_in)
        badgeGoogleOk = requireViewById(R.id.badge_google_ok)

        dotLauncher = requireViewById(R.id.dot_launcher)
        textLauncherStatus = requireViewById(R.id.text_launcher_status)
        badgeLauncherOk = requireViewById(R.id.badge_launcher_ok)
        btnOpenLauncher = requireViewById(R.id.btn_open_launcher)
        cardBatteryTip = requireViewById(R.id.card_battery_tip)

        btnOpenLauncher.setOnClickListener {
            val launchIntent = packageManager.getLaunchIntentForPackage(OverlayDiagnostics.LAUNCHER_PACKAGE)
            if (launchIntent != null) {
                runCatching { startActivity(launchIntent) }
            }
        }

        requireViewById<View>(R.id.btn_battery_settings).setOnClickListener {
            val intent = Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:$packageName")
            )
            runCatching { startActivity(intent) }
        }

        textThemeStatus = requireViewById(R.id.text_theme_status)
        btnThemeSystem = requireViewById(R.id.btn_theme_system)
        btnThemeLight = requireViewById(R.id.btn_theme_light)
        btnThemeDark = requireViewById(R.id.btn_theme_dark)

        lookPreview = requireViewById(R.id.look_preview)
        lookChooser = LookChooser(this, requireViewById(R.id.look_choices), ::dialogTheme, ::lookChanged)

        btnThemeSystem.setOnClickListener { selectThemeMode(ThemeMode.SYSTEM) }
        btnThemeLight.setOnClickListener { selectThemeMode(ThemeMode.LIGHT) }
        btnThemeDark.setOnClickListener { selectThemeMode(ThemeMode.DARK) }

        textFeedSourceStatus = requireViewById(R.id.text_feed_source_status)
        btnSourceDiscover = requireViewById(R.id.btn_source_discover)
        btnSourceNews = requireViewById(R.id.btn_source_news)

        btnDiscoverSwitch = requireViewById(R.id.btn_discover_switch)
        textDiscoverNote = requireViewById(R.id.text_discover_note)
        settings = SettingsScreen(this, ::changeOption, ::openSpecial, ::lookChanged)
        textBackup = requireViewById(R.id.text_backup)
        btnBackupSave = requireViewById(R.id.btn_backup_save)
        btnBackupSave.setOnClickListener {
            pick(Intent(Intent.ACTION_CREATE_DOCUMENT).setType("application/json").putExtra(Intent.EXTRA_TITLE, Backup.FILE_NAME), PICK_SAVE)
        }
        requireViewById<View>(R.id.btn_list_save).setOnClickListener {
            if (MySites(this).list().isEmpty()) Toast.makeText(this, R.string.list_empty, Toast.LENGTH_SHORT).show()
            else pick(Intent(Intent.ACTION_CREATE_DOCUMENT).setType("text/x-opml").putExtra(Intent.EXTRA_TITLE, FeedList.FILE_NAME), PICK_LIST_SAVE)
        }
        requireViewById<View>(R.id.btn_list_open).setOnClickListener { pick(Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*"), PICK_LIST) }
        requireViewById<View>(R.id.btn_backup_restore).setOnClickListener {
            // Some places on the phone don't know what kind of file it is
            pick(Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*"), PICK_RESTORE)
        }
        requireViewById<View>(R.id.btn_offline_now).setOnClickListener {
            Offline.soon(this)
            Toast.makeText(this, if (Offline.isOn(this)) R.string.offline_started else R.string.offline_off, Toast.LENGTH_LONG).show()
        }
        requireViewById<View>(R.id.btn_offline_clear).setOnClickListener {
            AlertDialog.Builder(this, dialogTheme()).setMessage(R.string.offline_question)
                .setPositiveButton(R.string.offline_remove) { _, _ -> Offline(this).clear(); settings.refresh() }
                .setNegativeButton(android.R.string.cancel, null).show()
        }
        Offline.listen(onSaved)
        Updater.listen(onUpdater)
        requireViewById<View>(R.id.btn_update).setOnClickListener { pressUpdate() }
        requireViewById<View>(R.id.btn_update_check).setOnClickListener { checkByHand() }
        btnDiscoverSwitch.setOnClickListener { openWebPanel(WebPage.GOOGLE_SETTINGS) }
        btnSourceDiscover.setOnClickListener { selectFeedSource(FeedSource.DISCOVER) }
        btnSourceNews.setOnClickListener { selectFeedSource(FeedSource.NEWS) }
        btnSourceMine = requireViewById(R.id.btn_source_mine)
        btnSourceMine.setOnClickListener { selectFeedSource(FeedSource.MINE) }
        btnSourceGoogleApp = requireViewById(R.id.btn_source_google_app)
        btnSourceBrowser = requireViewById(R.id.btn_source_browser)
        btnSourceGoogleApp.setOnClickListener { selectFeedSource(FeedSource.GOOGLE_APP) }
        btnSourceBrowser.setOnClickListener { selectFeedSource(FeedSource.BROWSER) }

        val webToolbar = requireViewById<View>(R.id.web_toolbar)
        val swipeRefresh = requireViewById<PullToRefreshLayout>(R.id.main_swipe_refresh)
        val webView = requireViewById<WebView>(R.id.main_webview)

        setupContainer.setOnApplyWindowInsetsListener { v, insets ->
            // The keyboard too, so that the last results of a search can be reached
            val bars = insets.getInsets(
                WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout() or WindowInsets.Type.ime()
            )
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }

        webPanel.setOnApplyWindowInsetsListener { _, insets ->
            val bars = insets.getInsets(
                WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout()
            )
            val hPad = (14 * resources.displayMetrics.density).toInt()
            val vPad = (10 * resources.displayMetrics.density).toInt()
            webToolbar.setPadding(bars.left + hPad, bars.top + vPad, bars.right + hPad, vPad)
            swipeRefresh.setPadding(bars.left, 0, bars.right, bars.bottom)
            WindowInsets.CONSUMED
        }

        webViewController = DiscoverWebViewController(
            context = this,
            webView = webView,
            swipeRefreshLayout = swipeRefresh,
            glassThemeEnabled = true,
            onPageStateChanged = { _, isLoading ->
                if (!isLoading) {
                    updateSetupStatus()
                }
            },
            onGone = { recreate() },
            onSignIn = { closeWebPanel(); askToSignIn() }
        )

        btnAllowOverlay.setOnClickListener {
            val intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:$packageName")
            )
            runCatching { startActivity(intent) }
        }

        btnSignIn.setOnClickListener {
            askToSignIn()
        }

        requireViewById<View>(R.id.btn_web_done).setOnClickListener {
            closeWebPanel()
        }

        btnToggleClean.setOnClickListener {
            val enableClean = !webViewController.glassThemeEnabled
            webViewController.glassThemeEnabled = enableClean
            btnToggleClean.text = getString(
                if (enableClean) R.string.mode_clean_on else R.string.mode_clean_off
            )
            if (enableClean) {
                webViewController.injectGlassTheme()
            } else {
                webView.reload()
            }
        }

        savedInstanceState?.getBundle("settings")?.let { settings.restore(it) }
        updateSetupStatus()
        // Somebody who came for one thing from the feed gets that first
        val sent = intent?.hasExtra("go") == true
        goTo(intent)
        if (!sent && QuickStart.isDue(this)) startQuick()
    }

    private var quickStart: QuickStart? = null

    private fun startQuick() {
        quickStart?.hide(over = false)
        // The page below is out of reach for a screen reader, too
        setupContainer.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        quickStart = QuickStart(
            this, ::dialogTheme, onLook = { lookChanged() },
            onRestore = { quickStartGone(); pick(Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*"), PICK_RESTORE) },
            onDone = { quickStartGone() }
        ).also { it.show() }
    }

    private fun quickStartGone() {
        quickStart = null
        setupContainer.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_AUTO
        ThemePreferences.noteWebChange(this)
        while (settings.back()) Unit
        updateSetupStatus()
    }

    override fun onSaveInstanceState(out: Bundle) {
        super.onSaveInstanceState(out)
        out.putBundle("settings", Bundle().also { settings.save(it) })
    }

    @Deprecated("Framework back handling is enough here")
    override fun onBackPressed() {
        if (quickStart?.back() == true) return
        when {
            webPanel.visibility != View.VISIBLE -> if (!settings.back()) {
                @Suppress("DEPRECATION")
                super.onBackPressed()
            }
            webPage == WebPage.GOOGLE_SETTINGS -> closeWebPanel()
            webViewController.webView.canGoBack() -> webViewController.webView.goBack()
            else -> closeWebPanel()
        }
    }

    /** Where a computer can look into this app, the person reads that before Google's page opens. */
    private fun askToSignIn() {
        if (!Launcher.OPEN_TO_DEBUGGING) return openWebPanel(WebPage.SIGN_IN)
        AlertDialog.Builder(this, dialogTheme()).setTitle(R.string.sign_in_warning_title).setMessage(R.string.sign_in_warning)
            .setPositiveButton(R.string.sign_in_anyway) { _, _ -> SignIn.accept(this); openWebPanel(WebPage.SIGN_IN) }
            .setNegativeButton(R.string.sign_in_not, null).show()
    }

    private fun openWebPanel(page: WebPage) {
        val source = ThemePreferences.getFeedSource(this)
        if (page == WebPage.FEED && source.opensOtherApp) {
            if (!FeedOpener.open(this, source)) {
                Toast.makeText(this, R.string.other_app_missing, Toast.LENGTH_LONG).show()
            }
            return
        }
        webPage = page
        if (!webConfigured) {
            webViewController.configure()
            webConfigured = true
        }
        setupContainer.visibility = View.GONE
        webPanel.visibility = View.VISIBLE
        if (page == WebPage.GOOGLE_SETTINGS) {
            webToolbarTitle.text = getString(R.string.preview_title_google_settings)
            btnToggleClean.visibility = View.GONE
            webViewController.loadDiscoverPreferences()
        } else if (page == WebPage.SIGN_IN) {
            webToolbarTitle.text = getString(R.string.preview_title_sign_in)
            btnToggleClean.visibility = View.GONE
            webViewController.loadSignIn()
        } else {
            val isNews = ThemePreferences.getFeedSource(this) == FeedSource.NEWS
            webToolbarTitle.text = getString(
                if (isNews) R.string.preview_title_news else R.string.preview_title_feed
            )
            btnToggleClean.visibility = if (source == FeedSource.DISCOVER) View.VISIBLE else View.GONE
            webViewController.glassThemeEnabled = !isNews
            btnToggleClean.text = getString(R.string.mode_clean_on)
            webViewController.loadFeed()
        }
    }

    private fun closeWebPanel() {
        webViewController.flushCookies()
        // Tell the feed that its page, loaded before this visit, is out of date
        if (webPage != WebPage.FEED) {
            ThemePreferences.noteWebChange(this)
            // A sign-in or a switch at Google can change what it sends, so it may be asked again
            com.custom.glassdiscover.web.MoreStories.pace(this).worked()
        }
        webViewController.webView.stopLoading()
        webPanel.visibility = View.GONE
        setupContainer.visibility = View.VISIBLE
        updateSetupStatus()
    }

    override fun onResume() {
        super.onResume()
        if (webConfigured) {
            webViewController.webView.onResume()
            webViewController.shown(true)
        }
        updateSetupStatus()
        Updates.check(this) { runOnUiThread { if (!isDestroyed) updateNews() } }
        inFront = true
        goOnUpdating()
    }

    // ---- backup ------------------------------------------------------------------------------

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        goTo(intent)
    }

    /** From the feed, straight to a page of the settings. It only opens there. */
    private fun goTo(intent: Intent?) {
        val go = intent?.getStringExtra("go") ?: return
        intent.removeExtra("go")
        if (go == "alerts") return askForAlerts()
        if (go == "calendar") { fromFeed = true; return askForCalendar() }
        if (webPanel.visibility == View.VISIBLE) return
        quickStart?.let { it.hide(over = false); quickStartGone() }
        when (go) {
            "backup" -> settings.open(Page.BACKUP, textBackup)
            "list" -> settings.open(Page.BACKUP, requireViewById(R.id.text_list))
            "look" -> settings.open(Page.LOOK)
            "modes" -> settings.open(Page.MODES)
            "widgets" -> settings.open(Page.WIDGETS)
            "profiles" -> settings.open(Page.PROFILES)
            "interests" -> settings.open(Page.INTERESTS)
            "home_widget" -> settings.open(Page.WIDGETS, requireViewById(R.id.row_home_add))
            "videos" -> settings.open(Page.MEDIA)
            "about" -> settings.open(Page.ABOUT)
            "signin" -> { settings.open(Page.SETUP); askToSignIn() }
            // Where the person left it may be deep in a page, and "All settings" means the list
            "all" -> while (settings.back()) Unit
        }
    }

    /** Android's own question, which only comes after the person turned on an alert. */
    private fun askForAlerts() {
        if (Alerts.waiting(this) == null) return
        if (!Alerts.allowed(this) && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), ASK_ALERTS)
        else answered()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, results: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, results)
        if (requestCode == ASK_ALERTS) answered()
        if (requestCode == ASK_CALENDAR) calendarAnswered()
        if (requestCode == ASK_RESTORED) restoredAlerts()
    }

    private fun restoredAlerts() {
        if (Alerts.allowed(this)) Alerts.schedule(this) else Toast.makeText(this, R.string.alerts_wait, Toast.LENGTH_LONG).show()
    }

    /** Set when the button on My feed asked, so that the feed is there again after the answer. */
    private var fromFeed = false

    /** Android's own question, which only comes for the calendar widget. Once it was refused for good, only Android's settings can change it. */
    private fun askForCalendar() {
        if (com.custom.glassdiscover.mine.Agenda.allowed(this)) return calendarAnswered()
        val prefs = ThemePreferences.prefs(this)
        val before = prefs.getBoolean(ASKED_CALENDAR, false)
        prefs.edit().putBoolean(ASKED_CALENDAR, true).apply()
        if (!before || shouldShowRequestPermissionRationale(android.Manifest.permission.READ_CALENDAR)) return requestPermissions(arrayOf(android.Manifest.permission.READ_CALENDAR), ASK_CALENDAR)
        AlertDialog.Builder(this, dialogTheme()).setMessage(R.string.calendar_in_settings)
            .setPositiveButton(R.string.action_open_app_settings) { _, _ -> runCatching { startActivity(Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null))) } }
            .setNegativeButton(android.R.string.cancel, null).show()
    }

    private fun calendarAnswered() {
        val yes = com.custom.glassdiscover.mine.Agenda.allowed(this)
        if (!yes) Toast.makeText(this, R.string.calendar_not_allowed, Toast.LENGTH_LONG).show()
        ThemePreferences.noteWebChange(this)
        if (fromFeed && yes) finish() else updateOptions()
        fromFeed = false
    }

    private fun answered() {
        val id = Alerts.waiting(this) ?: return
        Alerts.doneWaiting(this)
        val score = id.startsWith(com.custom.glassdiscover.mine.ScoreAlerts.WAITS)
        val show = if (id.startsWith(com.custom.glassdiscover.mine.Shows.WAITS)) id.removePrefix(com.custom.glassdiscover.mine.Shows.WAITS).toIntOrNull() else null
        val shows = com.custom.glassdiscover.mine.Shows(this)
        val name = (if (show != null) shows.list().firstOrNull { it.id == show }?.name else if (score) com.custom.glassdiscover.mine.Scores(this).teams().firstOrNull { com.custom.glassdiscover.mine.ScoreAlerts.WAITS + it.id == id }?.name else MySites(this).list().firstOrNull { it.id == id }?.title) ?: return
        if (!Alerts.allowed(this)) return Toast.makeText(this, R.string.alerts_not_allowed, Toast.LENGTH_LONG).show()
        if (show != null) shows.alert(show, true) else if (score) com.custom.glassdiscover.mine.ScoreAlerts.set(this, id.removePrefix(com.custom.glassdiscover.mine.ScoreAlerts.WAITS), true) else Alerts.set(this, id, true)
        Toast.makeText(this, getString(if (show != null) R.string.shows_on else if (score) R.string.scores_on else R.string.alerts_on, name), Toast.LENGTH_LONG).show()
        ThemePreferences.noteWebChange(this)
        // Back to the feed, which waits behind this screen
        finish()
    }

    private fun pick(what: Intent, code: Int) {
        @Suppress("DEPRECATION")
        runCatching { startActivityForResult(what.addCategory(Intent.CATEGORY_OPENABLE), code) }
            .onFailure { Toast.makeText(this, R.string.other_app_missing, Toast.LENGTH_LONG).show() }
    }

    @Deprecated("Enough for a file picker, without another library")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION")
        super.onActivityResult(requestCode, resultCode, data)
        val uri = data?.data ?: return
        if (resultCode != RESULT_OK) return
        val app = applicationContext
        when (requestCode) {
            PICK_SAVE -> Thread {
                val ok = Backup.save(app, uri)
                runOnUiThread {
                    Toast.makeText(app, if (ok) R.string.backup_saved else R.string.backup_failed, Toast.LENGTH_LONG).show()
                    if (!isDestroyed) updateBackup()
                }
            }.start()
            PICK_LIST_SAVE -> Thread {
                val ok = runCatching { contentResolver.openOutputStream(uri, "wt")!!.use { it.write(FeedList.write(MySites(app).list()).toByteArray()) } }.isSuccess
                runOnUiThread { Toast.makeText(app, if (ok) R.string.list_saved else R.string.list_failed, Toast.LENGTH_LONG).show() }
            }.start()
            PICK_LIST -> Thread {
                val found = runCatching { contentResolver.openInputStream(uri)?.let(FeedList::read) }.getOrNull()
                runOnUiThread { if (!isDestroyed) askToAdd(found) }
            }.start()
            PICK_RESTORE -> Thread {
                val found = Backup.read(app, uri)
                runOnUiThread { if (!isDestroyed) askToRestore(found) }
            }.start()
        }
    }

    private fun askToAdd(found: FeedList.Found?) {
        if (found == null || found.feeds.isEmpty()) {
            Toast.makeText(this, if (found == null) R.string.list_not_one else R.string.list_none, Toast.LENGTH_LONG).show()
            return
        }
        fun feeds(n: Int) = resources.getQuantityString(R.plurals.list_feeds, n, n)
        val sites = MySites(this)
        val known = sites.list().mapTo(HashSet()) { it.feed }
        val more = (if (found.reddit > 0) getString(R.string.list_reddit, found.reddit) else "") +
            if (known.size + found.feeds.count { it.feed !in known } > MySites.MAX_SITES) getString(R.string.list_too_many, MySites.MAX_SITES) else ""
        AlertDialog.Builder(this, dialogTheme())
            .setMessage(getString(R.string.list_question, feeds(found.feeds.size), more))
            .setPositiveButton(R.string.list_add) { _, _ ->
                val new = sites.merge(found.feeds, "from a list")
                Toast.makeText(this, if (new == 0) getString(R.string.list_all_there) else getString(R.string.list_added, feeds(new)), Toast.LENGTH_SHORT).show()
                ThemePreferences.noteWebChange(this)
                updateSetupStatus()
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun askToRestore(found: Backup.Found?) {
        if (found == null) {
            Toast.makeText(this, R.string.backup_not_ours, Toast.LENGTH_LONG).show()
            return
        }
        val holds = resources.getQuantityString(R.plurals.backup_sites, found.sites.size, found.sites.size) + ", " +
            resources.getQuantityString(R.plurals.backup_stories, found.stories, found.stories)
        AlertDialog.Builder(this, dialogTheme())
            .setMessage(getString(R.string.backup_question, if (found.made > 0) whenWas(found.made) else getString(R.string.backup_undated), holds))
            .setPositiveButton(R.string.backup_do_restore) { _, _ ->
                found.restore(this)
                Toast.makeText(this, R.string.backup_done, Toast.LENGTH_SHORT).show()
                lookChanged()
                // Alerts came back with it, and on a fresh app Android hasn't allowed them yet
                if (Alerts.on(this).isNotEmpty() && !Alerts.allowed(this)) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), ASK_RESTORED) else restoredAlerts()
                }
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun whenWas(at: Long): String = android.text.format.DateUtils.formatDateTime(
        this, at, android.text.format.DateUtils.FORMAT_SHOW_DATE or android.text.format.DateUtils.FORMAT_SHOW_TIME or android.text.format.DateUtils.FORMAT_ABBREV_MONTH
    )

    // ---- new versions ------------------------------------------------------------------------

    private var inFront = false
    private var checking = false
    /** What the last check by hand came to, or 0. */
    private var checked = 0
    private val onUpdater: () -> Unit = { showUpdate(); askAndroid() }

    private fun checkByHand() {
        if (checking) return
        checking = true
        checked = 0
        Updater.say(0)
        Updates.checkNow(this) { answer ->
            runOnUiThread {
                checking = false
                checked = when (answer) {
                    Updates.Answer.NEWER, Updates.Answer.CURRENT -> 0
                    Updates.Answer.NO_CONNECTION -> R.string.update_no_connection
                    Updates.Answer.NO_ANSWER -> R.string.update_no_answer
                    Updates.Answer.ODD -> R.string.update_odd
                }
                if (!isDestroyed) updateOptions()
            }
        }
    }

    private fun pressUpdate() {
        checked = 0
        when (Updater.step) {
            Updater.Step.LOADING -> Updater.stop()
            Updater.Step.LOOKING -> Unit
            else -> Updates.known(this)?.let { new ->
                if (new.file == null) visit(new.page) else if (Updater.allowed(this)) Updater.start(this, new) else askToAllow()
            }
        }
    }

    /** Android wants the person to allow each app that installs others, in its own settings. */
    private fun askToAllow() {
        AlertDialog.Builder(this, dialogTheme()).setTitle(R.string.update_allow_title).setMessage(R.string.update_allow)
            .setPositiveButton(R.string.update_allow_go) { _, _ ->
                Updater.want(this, "allowed")
                if (runCatching { startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:$packageName"))) }.isFailure) {
                    Updater.wanted(this)
                    Updater.say(R.string.update_not_allowed)
                }
            }
            .setNeutralButton(R.string.update_see) { _, _ -> Updates.known(this)?.let { visit(it.page) } }
            .setNegativeButton(android.R.string.cancel, null).show()
    }

    /** After Update in the feed's notice, or back from Android's settings. */
    private fun goOnUpdating() {
        askAndroid()
        val how = Updater.wanted(this) ?: return
        settings.open(Page.ABOUT)
        if (how == "feed" || Updater.allowed(this)) pressUpdate() else Updater.say(R.string.update_not_allowed)
    }

    /** Android's question only comes up over this screen, never over another app. */
    private fun askAndroid() {
        if (inFront) Updater.takeQuestion()?.let { runCatching { startActivity(it) }.onFailure { Updater.say(R.string.update_no_install) } }
    }

    private fun visit(page: String) {
        if (runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(page))) }.isFailure) Toast.makeText(this, R.string.other_app_missing, Toast.LENGTH_LONG).show()
    }

    /** The card on the About page: one line that says how things stand, and what can be done now. */
    private fun showUpdate() {
        val look = Looks.current(this)
        val new = Updates.known(this)
        val step = Updater.step
        val busy = step == Updater.Step.LOADING || step == Updater.Step.LOOKING
        val at = Updates.askedAt(this)
        requireViewById<TextView>(R.id.text_about_version).text = getString(R.string.about, Updates.name())
        requireViewById<TextView>(R.id.text_update_state).text = when {
            checking -> getString(R.string.update_checking)
            step == Updater.Step.LOADING -> getString(R.string.update_loading, Updater.percent)
            step == Updater.Step.LOOKING -> getString(R.string.update_looking)
            step == Updater.Step.ASKING -> getString(R.string.update_asking)
            Updater.said != 0 -> getString(Updater.said)
            checked != 0 -> getString(checked)
            new != null && new.file == null -> getString(R.string.update_no_file, Updates.name(new.version))
            new != null -> getString(R.string.update_ready, Updates.name(new.version), android.text.format.Formatter.formatShortFileSize(this, new.size))
            at == 0L -> getString(R.string.update_never)
            else -> getString(R.string.update_current, com.custom.glassdiscover.settings.ago(this, at))
        }
        requireViewById<android.widget.ProgressBar>(R.id.update_line).apply {
            visibility = if (busy) View.VISIBLE else View.GONE
            isIndeterminate = step == Updater.Step.LOOKING
            progress = Updater.percent
            progressTintList = android.content.res.ColorStateList.valueOf(look.accent)
            indeterminateTintList = progressTintList
            progressBackgroundTintList = android.content.res.ColorStateList.valueOf(look.soft)
        }
        requireViewById<TextView>(R.id.btn_update).apply {
            // A file from somebody else is no second try, before GitHub is asked again
            val strange = Updater.said == R.string.update_other_key || Updater.said == R.string.update_other_app
            visibility = if (new != null && step != Updater.Step.LOOKING && !checking && !strange) View.VISIBLE else View.GONE
            text = if (step == Updater.Step.LOADING) getString(android.R.string.cancel) else if (new?.file == null) getString(R.string.update_see) else getString(R.string.update_to, Updates.name(new.version))
            val main = step != Updater.Step.LOADING
            SetupColors.pill(this, look, selected = main)
            setTextColor(if (main) look.onAccent else look.ink)
        }
        requireViewById<View>(R.id.btn_update_check).visibility = if (busy || checking) View.GONE else View.VISIBLE
    }

    private fun reportProblem() {
        AlertDialog.Builder(this, dialogTheme()).setTitle(R.string.about_problem).setMessage(R.string.problem_words)
            .setPositiveButton(R.string.problem_copy) { _, _ -> openSpecial(Special.DIAGNOSTICS); visit(Updates.home(this) + "/issues") }
            .setNeutralButton(R.string.problem_open) { _, _ -> visit(Updates.home(this) + "/issues") }
            .setNegativeButton(android.R.string.cancel, null).show()
    }

    private fun showLicenses() {
        fun text(name: String) = runCatching { assets.open(name).bufferedReader().use { it.readText() } }.getOrDefault("").trim()
        AlertDialog.Builder(this, dialogTheme()).setTitle(R.string.about_licenses)
            .setMessage(getString(R.string.licenses_words) + "\n\n" + getString(R.string.licenses_data) + "\n\n" + text("LICENSE.txt") + "\n\n" + getString(R.string.licenses_kotlin) + "\n\n" + text("APACHE-2.0.txt") + "\n\n" + getString(R.string.licenses_translator) + "\n\n" + text("MPL-2.0.txt"))
            .setPositiveButton(android.R.string.ok, null).show()
    }

    /** At the top while GitHub has a newer version. A tap opens the About page, where the update is. */
    private fun updateNews() {
        val line = requireViewById<TextView>(R.id.text_update)
        val new = Updates.newer(this)
        settings.news(new != null)
        showUpdate()
        if (new == null) return
        line.text = getString(R.string.update_out, Updates.name(new.version), Updates.name())
        line.setOnClickListener { settings.open(Page.ABOUT) }
    }

    private fun updateBackup() {
        val state = Backup.state(this)
        textBackup.text = when {
            state == null -> getString(R.string.backup_none)
            state.lost -> getString(R.string.backup_lost)
            state.held -> getString(R.string.backup_held, state.name, whenWas(state.at))
            else -> getString(if (state.stays) R.string.backup_kept else R.string.backup_once, state.name, whenWas(state.at))
        }
        btnBackupSave.setText(if (state == null) R.string.backup_save else R.string.backup_save_again)
    }

    override fun onPause() {
        inFront = false
        Backup.keepUp(this)
        if (webConfigured) {
            webViewController.flushCookies()
            webViewController.shown(false)
            webViewController.webView.onPause()
        }
        super.onPause()
    }

    private val onSaved: () -> Unit = { settings.refresh() }

    override fun onDestroy() {
        Offline.forget(onSaved)
        Updater.forget(onUpdater)
        if (webConfigured) {
            webViewController.destroy()
        }
        super.onDestroy()
    }

    private fun updateSetupStatus() {
        Looks.current(this).let {
            SetupColors.paint(requireViewById(R.id.main_root), it)
            window.statusBarColor = it.page
            window.navigationBarColor = it.page
        }
        val canDrawOverlays = Settings.canDrawOverlays(this)
        val batteryOk = OverlayDiagnostics.isBatteryUnrestricted(this)
        val signedIn = com.custom.glassdiscover.web.GoogleAccount.isIn(this)
        val serviceReady = isServiceDiscoverable(ACTION_LAUNCHER3_OVERLAY)
        val snap = OverlayDiagnostics.snapshot(this)
        var steps = if (canDrawOverlays) 0 else 1
        if (!signedIn && opensNow() == FeedSource.DISCOVER) steps++
        val hasLauncher = packageManager.getLaunchIntentForPackage(OverlayDiagnostics.LAUNCHER_PACKAGE) != null

        dotOverlay.setBackgroundResource(
            if (canDrawOverlays) R.drawable.status_dot_ok else R.drawable.status_dot_warn
        )
        textOverlayStatus.text = getString(
            if (canDrawOverlays) R.string.step_overlay_ok else R.string.step_overlay_needed
        )
        btnAllowOverlay.visibility = if (canDrawOverlays) View.GONE else View.VISIBLE
        badgeOverlayOk.visibility = if (canDrawOverlays) View.VISIBLE else View.GONE

        dotGoogle.setBackgroundResource(
            if (signedIn) R.drawable.status_dot_ok else R.drawable.status_dot_warn
        )
        textGoogleStatus.text = getString(
            if (signedIn) R.string.step_google_ok else if (com.custom.glassdiscover.web.GoogleAccount.state(this) == com.custom.glassdiscover.web.GoogleAccount.State.ENDED) R.string.step_google_ended else R.string.step_google_needed
        )
        btnSignIn.visibility = if (signedIn) View.GONE else View.VISIBLE
        badgeGoogleOk.visibility = if (signedIn) View.VISIBLE else View.GONE

        cardBatteryTip.visibility = if (batteryOk) View.GONE else View.VISIBLE

        when {
            !serviceReady -> {
                dotLauncher.setBackgroundResource(R.drawable.status_dot_warn)
                textLauncherStatus.text = getString(R.string.step_launcher_missing)
                badgeLauncherOk.visibility = View.GONE
                btnOpenLauncher.visibility = View.GONE
            }
            OverlayDiagnostics.getLauncherVersion(this) == null -> {
                dotLauncher.setBackgroundResource(R.drawable.status_dot_warn)
                textLauncherStatus.text = getString(R.string.step_launcher_not_installed)
                badgeLauncherOk.visibility = View.GONE
                btnOpenLauncher.visibility = View.GONE
            }
            !canDrawOverlays -> {
                dotLauncher.setBackgroundResource(R.drawable.status_dot_warn)
                textLauncherStatus.text = getString(R.string.step_launcher_need_overlay)
                badgeLauncherOk.visibility = View.GONE
                btnOpenLauncher.visibility = View.GONE
            }
            snap.lastError.isNotBlank() && !snap.lastAttachOk -> {
                dotLauncher.setBackgroundResource(R.drawable.status_dot_warn)
                textLauncherStatus.text = getString(R.string.step_launcher_attach_error, snap.lastError)
                badgeLauncherOk.visibility = View.GONE
                btnOpenLauncher.visibility = if (hasLauncher) View.VISIBLE else View.GONE
            }
            snap.lastBindTs == 0L -> {
                dotLauncher.setBackgroundResource(R.drawable.status_dot_warn)
                textLauncherStatus.text = getString(R.string.step_launcher_waiting)
                badgeLauncherOk.visibility = View.GONE
                btnOpenLauncher.visibility = if (hasLauncher) View.VISIBLE else View.GONE
            }
            snap.lastAttachTs > 0L && snap.lastAttachOk && snap.lastScrollTs > 0L -> {
                dotLauncher.setBackgroundResource(R.drawable.status_dot_ok)
                textLauncherStatus.text = getString(R.string.step_launcher_ok)
                badgeLauncherOk.visibility = View.VISIBLE
                btnOpenLauncher.visibility = View.GONE
            }
            else -> {
                dotLauncher.setBackgroundResource(R.drawable.status_dot_ok)
                textLauncherStatus.text = getString(R.string.step_launcher_connected_hint)
                badgeLauncherOk.visibility = View.VISIBLE
                btnOpenLauncher.visibility = View.GONE
            }
        }

        if (badgeLauncherOk.visibility != View.VISIBLE) steps++

        updateThemeSelector()
        updateFeedSourceSelector()
        settings.steps(steps, tip = !batteryOk)
        updateOptions()
    }

    private fun dialogTheme(): Int = if (ThemePreferences.isDarkResolved(this)) {
        android.R.style.Theme_DeviceDefault_Dialog_Alert
    } else {
        android.R.style.Theme_DeviceDefault_Light_Dialog_Alert
    }

    private fun updateOptions() {
        updateNews()
        updateBackup()
        settings.refresh()
    }

    private fun openSpecial(what: Special) {
        when (what) {
            Special.HIDDEN_WORDS -> editHidden()
            Special.WAYS -> settings.open(Page.WAYS)
            Special.BLOCKED -> settings.open(Page.BLOCKED)
            Special.INTERESTS -> settings.open(Page.INTERESTS)
            Special.TAB_ORDER -> arrangeTabs()
            Special.WIDGET_ORDER -> arrangeWidgets()
            Special.HOME_ADD -> addHomeWidget()
            Special.VOICE_BETTER -> visit(com.custom.glassdiscover.listen.Voices.BETTER_PAGE)
            Special.VOICE_CHOOSE -> if (runCatching { startActivity(com.custom.glassdiscover.listen.Voices.settings) }.isFailure) Toast.makeText(this, R.string.voice_choose_not, Toast.LENGTH_LONG).show()
            Special.PREVIEW -> openWebPanel(WebPage.FEED)
            Special.TIPS -> {
                Tips.start(this)
                Toast.makeText(this, R.string.help_tips_ready, Toast.LENGTH_LONG).show()
            }
            Special.QUICK_START -> {
                QuickStart.again(this)
                startQuick()
            }
            Special.DIAGNOSTICS -> {
                (getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager)
                    .setPrimaryClip(ClipData.newPlainText("${Launcher.APP} diagnostics", OverlayDiagnostics.buildSummary(this)))
                Toast.makeText(this, R.string.diagnostics_copied, Toast.LENGTH_SHORT).show()
            }
            Special.MORNING_FROM -> pickTime(Modes.Mode.MORNING, true)
            Special.MORNING_TO -> pickTime(Modes.Mode.MORNING, false)
            Special.MORNING_LOOK -> lookChooser.chooseFor(Modes.Mode.MORNING)
            Special.NIGHT_FROM -> pickTime(Modes.Mode.NIGHT, true)
            Special.NIGHT_TO -> pickTime(Modes.Mode.NIGHT, false)
            Special.NIGHT_LOOK -> lookChooser.chooseFor(Modes.Mode.NIGHT)
            Special.QUIET_FROM -> pickQuiet(true)
            Special.QUIET_TO -> pickQuiet(false)
            Special.TRANSLATE_TO -> pickLanguage()
            Special.TRANSLATE_KEPT -> keptLanguages()
            Special.NOTES -> visit(Updates.known(this)?.page ?: (Updates.home(this) + "/releases"))
            Special.GITHUB -> visit(Updates.home(this))
            Special.PROBLEM -> reportProblem()
            Special.LICENSES -> showLicenses()
            Special.STYLE_SHARE -> shareStyle()
            Special.STYLE_USE -> pasteStyle()
            Special.STYLE_BACK -> {
                StyleCode.back(this)
                Toast.makeText(this, R.string.style_back_done, Toast.LENGTH_SHORT).show()
                lookChanged()
            }
            Special.RESET -> AlertDialog.Builder(this, dialogTheme())
                .setMessage(R.string.reset_question)
                .setPositiveButton(R.string.action_reset) { _, _ ->
                    FeedOptions.reset(this)
                    lookChanged()
                }
                .setNegativeButton(android.R.string.cancel, null)
                .show()
        }
    }

    // ---- the style as a code -------------------------------------------------------------------

    private fun shareStyle() {
        val look = StyleCode.now(this)
        val code = StyleCode.write(look)
        val colors = Looks.current(this)
        val density = resources.displayMetrics.density
        val field = TextView(android.view.ContextThemeWrapper(this, dialogTheme())).apply {
            id = R.id.style_code
            text = code
            textSize = 20f
            typeface = android.graphics.Typeface.MONOSPACE
            setTextColor(colors.accent)
            setTextIsSelectable(true)
            setPadding((24 * density).toInt(), (12 * density).toInt(), (24 * density).toInt(), 0)
        }
        AlertDialog.Builder(this, dialogTheme()).setTitle(R.string.style_share)
            .setMessage(getString(R.string.style_share_words) + if (look.followsPhone) "\n\n" + getString(R.string.style_follows) else "")
            .setView(field)
            .setPositiveButton(R.string.style_send) { _, _ ->
                val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, getString(R.string.style_message, code))
                runCatching { startActivity(Intent.createChooser(send, null)) }
            }
            .setNeutralButton(R.string.style_copy) { _, _ ->
                (getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText(getString(R.string.style_share), code))
                Toast.makeText(this, R.string.style_copied, Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton(android.R.string.cancel, null).show()
    }

    private fun pasteStyle() {
        val density = resources.displayMetrics.density
        val themed = android.view.ContextThemeWrapper(this, dialogTheme())
        val field = EditText(themed).apply {
            id = R.id.edit_style_code
            hint = "FFN-\u2026"
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE or android.text.InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS or android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            maxLines = 4
        }
        val trouble = TextView(themed).apply { id = R.id.style_trouble; textSize = 14f; setTextColor(Looks.current(this@MainActivity).ink); visibility = View.GONE; accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE; setPadding((4 * density).toInt(), 0, 0, 0) }
        val side = (20 * density).toInt()
        val holder = LinearLayout(themed).apply { orientation = LinearLayout.VERTICAL; setPadding(side, (8 * density).toInt(), side, 0); addView(field); addView(trouble) }
        val dialog = AlertDialog.Builder(this, dialogTheme()).setTitle(R.string.style_use).setMessage(R.string.style_use_words).setView(holder)
            .setPositiveButton(R.string.style_show, null).setNegativeButton(android.R.string.cancel, null).show()
        // It stays open when the code can't be read
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            val read = StyleCode.read(field.text.toString())
            val look = read.look
            if (look != null) { dialog.dismiss(); return@setOnClickListener tryStyle(look) }
            trouble.setText(when (read.trouble) {
                StyleCode.Trouble.TOO_NEW -> R.string.style_too_new
                StyleCode.Trouble.TYPO -> R.string.style_typo
                else -> R.string.style_no_code
            })
            trouble.visibility = View.VISIBLE
        }
    }

    /** What the feed would look like. Nothing changes before the person says so. */
    private fun tryStyle(look: StyleCode.Look) {
        val density = resources.displayMetrics.density
        val themed = android.view.ContextThemeWrapper(this, dialogTheme())
        val ink = Looks.current(this).ink
        fun trial(mode: ThemeMode) = StyleCode.Trial(this, StyleCode.Look(mode, look.dark, look.light, look.ownDark, look.ownLight, look.accent, look.options))
        val shown = trial(look.mode)
        val dark = ThemePreferences.isDarkResolved(shown)
        val colors = Looks.chosen(shown, dark)
        val side = (20 * density).toInt()
        val lines = arrayListOf(
            getString(R.string.style_line, getString(R.string.style_colors), getString(colors.name)),
            getString(R.string.style_line, getString(R.string.option_shape), getString(FeedOptions.SHAPE.labels[look.options[0]])),
            getString(R.string.style_line, getString(R.string.option_font), getString(FeedOptions.FONT.labels[look.options[StyleCode.OPTIONS.indexOf(FeedOptions.FONT)]]))
        )
        if (look.mode == ThemeMode.SYSTEM) lines += getString(R.string.style_both, getString(Looks.chosen(shown, !dark).name))
        val notes = listOfNotNull(
            if (look.newer) getString(R.string.style_newer) else null,
            if (look.followsPhone) getString(R.string.style_follows_yours) else null,
            if (Modes.style(this) != null || Modes.shape(this) != null) getString(R.string.style_mode_first) else null
        )
        val holder = LinearLayout(themed).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(side, (12 * density).toInt(), side, 0)
            addView(StylePreview(shown).apply { id = R.id.style_trial }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, (236 * density).toInt()))
            addView(TextView(themed).apply {
                id = R.id.style_words
                text = (listOf(lines.joinToString("\n")) + notes).joinToString("\n\n")
                textSize = 14f
                setTextColor(ink)
                setPadding(0, (12 * density).toInt(), 0, 0)
            })
        }
        AlertDialog.Builder(this, dialogTheme()).setTitle(R.string.style_try)
            .setView(android.widget.ScrollView(themed).apply { addView(holder) })
            .setPositiveButton(R.string.style_take) { _, _ ->
                StyleCode.change(this, look)
                Toast.makeText(this, R.string.style_taken, Toast.LENGTH_LONG).show()
                lookChanged()
            }
            .setNegativeButton(android.R.string.cancel, null).show()
    }

    private fun pickTime(mode: Modes.Mode, start: Boolean) {
        val now = if (start) Modes.from(this, mode) else Modes.to(this, mode)
        android.app.TimePickerDialog(this, dialogTheme(), { _, hour, minute ->
            Modes.setTime(this, mode, start, hour * 60 + minute)
            Modes.again(this)
            lookChanged()
        }, now / 60, now % 60, android.text.format.DateFormat.is24HourFormat(this)).show()
    }

    private fun pickQuiet(start: Boolean) {
        val quiet = com.custom.glassdiscover.mine.Quiet
        val now = if (start) quiet.from(this) else quiet.to(this)
        android.app.TimePickerDialog(this, dialogTheme(), { _, hour, minute ->
            quiet.setTime(this, start, hour * 60 + minute)
            updateOptions()
        }, now / 60, now % 60, android.text.format.DateFormat.is24HourFormat(this)).show()
    }

    private fun pickLanguage() {
        val languages = com.custom.glassdiscover.read.Languages
        val all = listOf("") + languages.targets(this)
        AlertDialog.Builder(this, dialogTheme()).setTitle(R.string.option_translate_to)
            .setSingleChoiceItems(all.map { if (it.isEmpty()) getString(R.string.tr_phone, languages.name(languages.phone(this))) else languages.name(it) }.toTypedArray(), all.indexOf(languages.chosen(this))) { box, which ->
                languages.choose(this, all[which])
                box.dismiss()
                updateOptions()
            }.setNegativeButton(android.R.string.cancel, null).show()
    }

    /** What was downloaded for the translator, and the way to be rid of it. */
    private fun keptLanguages() {
        val languages = com.custom.glassdiscover.read.Languages
        val kept = languages.kept(this)
        val box = AlertDialog.Builder(this, dialogTheme()).setTitle(R.string.option_translate_kept).setNegativeButton(R.string.tr_close, null)
        if (kept.isEmpty()) box.setMessage(R.string.tr_none_says)
        else box.setItems(kept.map { (pair, size) -> getString(R.string.tr_kept, languages.title(pair), Math.ceil(size / 1_000_000.0).toInt()) }.toTypedArray()) { _, which ->
            AlertDialog.Builder(this, dialogTheme()).setMessage(getString(R.string.tr_delete_says, languages.title(kept[which].first)))
                .setPositiveButton(R.string.tr_delete) { _, _ -> languages.delete(this, kept[which].first); updateOptions() }
                .setNegativeButton(android.R.string.cancel, null).show()
        }
        box.show()
    }

    /** The accent, which shows its color. All other lines are made by [SettingsScreen]. */
    private fun optionRow(name: String, value: String, onPress: () -> Unit): View {
        val density = resources.displayMetrics.density
        val look = Looks.current(this)
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = android.view.Gravity.CENTER_VERTICAL
            minimumHeight = (60 * density).toInt()
            isClickable = true
            isFocusable = true
            contentDescription = "$name: $value"
            setBackgroundResource(android.util.TypedValue().also {
                theme.resolveAttribute(android.R.attr.selectableItemBackground, it, true)
            }.resourceId)
            setOnClickListener { onPress() }
        }
        val label = TextView(this).apply {
            text = name
            textSize = 16f
            setTextColor(look.ink)
        }
        val current = TextView(this).apply {
            text = value
            textSize = 14f
            setTextColor(look.accent)
        }
        row.addView(label)
        row.addView(current)
        return row
    }

    /** What is on or off switches with one press. Anything else opens its choices. */
    private fun changeOption(option: FeedOptions.Option) {
        val now = FeedOptions.get(this, option)
        if (SettingsScreen.isSwitch(option)) {
            if (!FeedOptions.set(this, option, 1 - now)) return Toast.makeText(this, R.string.tabs_one_stays, Toast.LENGTH_LONG).show()
            optionChanged(option)
            return
        }
        AlertDialog.Builder(this, dialogTheme())
            .setTitle(option.title)
            .setSingleChoiceItems(option.order.map { getString(option.labels[it]) }.toTypedArray(), option.order.indexOf(now)) { dialog, which ->
                FeedOptions.set(this, option, option.order[which])
                optionChanged(option)
                dialog.dismiss()
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun arrangeTabs() = arrange(R.string.option_tab_order, FeedOptions.tabOrder(this), { getString(FeedOptions.tabName(it)) }) { FeedOptions.setTabOrder(this, it) }

    /** Also the ones that are off, so that each has its place once it's turned on. */
    private fun arrangeWidgets() = arrange(R.string.option_widget_order, Widgets.order(this), { getString(it.title) + if (Widgets.isOn(this, it)) "" else " (" + getString(R.string.option_off).lowercase() + ")" }) {
        Widgets.setOrder(this, it)
        ThemePreferences.noteWebChange(this)
    }

    /** Each thing on a line of its own: hold it to drag it, or use its arrow up or down. */
    private fun <T> arrange(title: Int, start: List<T>, nameOf: (T) -> String, set: (List<T>) -> Unit) {
        val density = resources.displayMetrics.density
        val themed = android.view.ContextThemeWrapper(this, dialogTheme())
        val look = Looks.current(this)
        val side = (12 * density).toInt()
        val order = start.toMutableList()
        val lines = DragLines(themed).apply {
            id = R.id.arrange_lines
            smooth = { FeedOptions.animate(this@MainActivity) }
            raised = android.graphics.drawable.GradientDrawable().apply { cornerRadius = 12 * density; setColor(look.card); setStroke((2 * density).toInt(), look.accent) }
        }
        fun draw() {
            lines.removeAllViews()
            order.toList().forEachIndexed { i, one ->
                val name = nameOf(one)
                val line = LinearLayout(themed).apply { gravity = android.view.Gravity.CENTER_VERTICAL; setPadding(side, 0, 0, 0) }
                line.addView(TextView(themed).apply { text = name; textSize = 16f; setTextColor(look.ink) }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                listOf(-1 to R.string.tab_earlier, 1 to R.string.tab_later_on).forEach { (by, says) ->
                    line.addView(TextView(themed).apply {
                        text = if (by < 0) "\u2191" else "\u2193"
                        textSize = 20f
                        gravity = android.view.Gravity.CENTER
                        contentDescription = getString(says, name)
                        setTextColor(look.accent)
                        isEnabled = i + by in order.indices
                        alpha = if (isEnabled) 1f else 0.25f
                        setOnClickListener {
                            order.add(i + by, order.removeAt(i))
                            set(order)
                            draw()
                        }
                    }, LinearLayout.LayoutParams((48 * density).toInt(), (48 * density).toInt()))
                }
                lines.addView(line)
            }
        }
        lines.onMoved = { from, to ->
            order.add(to, order.removeAt(from))
            set(order)
            draw()
        }
        draw()
        val all = LinearLayout(themed).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(side, (8 * density).toInt(), side, 0)
            addView(TextView(themed).apply { setText(R.string.arrange_hint); textSize = 14f; setTextColor(look.soft); setPadding(side, 0, side, (4 * density).toInt()) })
            addView(lines)
        }
        AlertDialog.Builder(this, dialogTheme())
            .setTitle(title)
            .setView(android.widget.ScrollView(themed).apply { addView(all) })
            .setPositiveButton(R.string.quick_done, null)
            .setOnDismissListener { if (!isDestroyed) updateOptions() }
            .show()
    }

    private fun editHidden() {
        val density = resources.displayMetrics.density
        val themed = android.view.ContextThemeWrapper(this, dialogTheme())
        val field = EditText(themed).apply {
            id = R.id.edit_hidden_words
            setText(FeedOptions.hidden(this@MainActivity).joinToString("\n"))
            setSelection(text.length)
            hint = getString(R.string.hidden_hint)
            inputType = android.text.InputType.TYPE_CLASS_TEXT or
                android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE or
                android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            minLines = 4
            maxLines = 10
            gravity = android.view.Gravity.TOP or android.view.Gravity.START
        }
        val side = (20 * density).toInt()
        val holder = android.widget.FrameLayout(themed).apply {
            setPadding(side, (8 * density).toInt(), side, 0)
            addView(field)
        }
        AlertDialog.Builder(this, dialogTheme())
            .setTitle(R.string.option_hidden_words)
            .setMessage(R.string.hidden_help)
            .setView(holder)
            .setPositiveButton(R.string.action_save) { _, _ ->
                FeedOptions.setHidden(this, field.text.toString())
                updateOptions()
            }
            .apply {
                val away = com.custom.glassdiscover.mine.ReadStories.hidden(this@MainActivity)
                val count = away.count()
                if (count > 0) setNeutralButton(getString(R.string.hidden_bring_back, count)) { _, _ ->
                    away.clear()
                    ThemePreferences.noteWebChange(this@MainActivity)
                }
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    /** What a swipe really opens: another app, the tab that always comes first, or the one used last. */
    private fun opensNow(): FeedSource = ThemePreferences.getFeedSource(this).let { if (it.opensOtherApp) it else FeedOptions.firstTab(this) ?: it }

    private fun selectFeedSource(source: FeedSource) {
        if (opensNow() == source) return
        // A tab that always opens first would win over this choice, so it goes along
        FeedOptions.firstTab(this)?.let { if (!source.opensOtherApp) FeedOptions.setFirstTab(this, source) }
        FeedOptions.showTab(this, source)
        ThemePreferences.setFeedSource(this, source)
        updateSetupStatus()
    }

    private fun updateFeedSourceSelector() {
        val source = opensNow()
        val appName = if (source.opensOtherApp) FeedOpener.label(this, source) else null
        textFeedSourceStatus.text = when {
            source == FeedSource.NEWS -> getString(R.string.step_feed_source_news_status)
            source == FeedSource.MINE -> getString(R.string.step_feed_source_mine_status)
            source == FeedSource.LATER -> getString(R.string.step_feed_source_later_status)
            source == FeedSource.DISCOVER -> getString(R.string.step_feed_source_discover_status)
            appName == null -> getString(R.string.other_app_missing)
            source == FeedSource.GOOGLE_APP -> getString(R.string.step_feed_source_google_app_status)
            else -> getString(R.string.step_feed_source_browser_status, appName)
        }
        applyPillSelectedState(btnSourceGoogleApp, source == FeedSource.GOOGLE_APP)
        applyPillSelectedState(btnSourceBrowser, source == FeedSource.BROWSER)
        textDiscoverNote.visibility = if (source == FeedSource.DISCOVER) View.VISIBLE else View.GONE
        applyPillSelectedState(btnSourceDiscover, source == FeedSource.DISCOVER)
        btnDiscoverSwitch.visibility = if (source == FeedSource.DISCOVER) View.VISIBLE else View.GONE
        applyPillSelectedState(btnSourceNews, source == FeedSource.NEWS)
        applyPillSelectedState(btnSourceMine, source == FeedSource.MINE)
    }

    private fun selectThemeMode(mode: ThemeMode) {
        val timed = Modes.style(this) != null
        if (ThemePreferences.getThemeMode(this) == mode && !timed) return
        // Dark or light is about the usual colors, so the morning or the night goes back to those
        if (timed) Modes.setLook(this, Modes.now(this)!!, Modes.USUAL)
        ThemePreferences.setThemeMode(this, mode)
        lookChanged()
    }

    /** Android asks where it should go. Some launchers leave that to the person. */
    private fun addHomeWidget() {
        val widgets = android.appwidget.AppWidgetManager.getInstance(this)
        if (widgets?.isRequestPinAppWidgetSupported == true && runCatching { widgets.requestPinAppWidget(android.content.ComponentName(this, com.custom.glassdiscover.home.HomeWidget::class.java), null, null) }.getOrDefault(false)) return
        AlertDialog.Builder(this, dialogTheme()).setTitle(R.string.home_add).setMessage(getString(R.string.home_add_how, getString(R.string.app_name))).setPositiveButton(android.R.string.ok, null).show()
    }

    private fun optionChanged(option: FeedOptions.Option) {
        if (option === FeedOptions.ALERTS || option === FeedOptions.QUIET) Alerts.schedule(this)
        if ((option === FeedOptions.W_CALENDAR && FeedOptions.isOn(this, option) || option === FeedOptions.BRIEF_CALENDAR) && !com.custom.glassdiscover.mine.Agenda.allowed(this)) askForCalendar()
        if (option in Plan.MODES) {
            Modes.again(this)
            return lookChanged()
        }
        if (option === FeedOptions.FIRST_TAB || option in FeedOptions.STYLE || option === FeedOptions.TEXT_SIZE || option === FeedOptions.PICTURES) lookChanged() else updateOptions()
    }

    /** This screen wears the look too. Changing between dark and light needs a new start of it, for its dialogs and icons. */
    private fun lookChanged() {
        if (webConfigured) {
            webViewController.applyWebViewTheme()
            webViewController.applySwipeRefreshColors()
        }
        if (madeDark != ThemePreferences.isDarkResolved(this)) recreate() else updateSetupStatus()
    }

    private fun updateThemeSelector() {
        val mode = ThemePreferences.getThemeMode(this)
        val isDarkNow = ThemePreferences.isDarkResolved(this)
        val names = listOf(false, true).map { getString(Looks.chosen(this, it).name) }
        val timed = if (Modes.style(this) == null) null else Modes.now(this)
        textThemeStatus.text = if (timed != null) getString(if (timed == Modes.Mode.MORNING) R.string.status_morning else R.string.status_night, settings.clock(Modes.to(this, timed)), names[if (isDarkNow) 1 else 0]) else if (mode == ThemeMode.SYSTEM) getString(R.string.status_follow, names[0], names[1]) else getString(R.string.status_always, names[if (isDarkNow) 1 else 0])
        lookPreview.show(Looks.current(this))
        lookPreview.contentDescription = getString(R.string.look_preview, names[if (isDarkNow) 1 else 0])
        lookChooser.draw(
            listOf(optionRow(getString(R.string.option_accent), lookChooser.accentName()) { lookChooser.chooseAccent() }.apply { id = R.id.row_accent })
        )
        applyPillSelectedState(btnThemeSystem, timed == null && mode == ThemeMode.SYSTEM)
        applyPillSelectedState(btnThemeLight, timed == null && mode == ThemeMode.LIGHT)
        applyPillSelectedState(btnThemeDark, timed == null && mode == ThemeMode.DARK)
    }

    private fun applyPillSelectedState(view: TextView, selected: Boolean) {
        val look = Looks.current(this)
        SetupColors.pill(view, look, selected)
        view.setTextColor(if (selected) look.onAccent else look.ink)
    }

    private fun isServiceDiscoverable(action: String): Boolean {
        val intent = Intent(action).apply {
            setPackage(packageName)
            data = Uri.parse("app://$packageName")
        }
        val matches = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            packageManager.queryIntentServices(
                intent,
                PackageManager.ResolveInfoFlags.of(0)
            )
        } else {
            @Suppress("DEPRECATION")
            packageManager.queryIntentServices(intent, 0)
        }
        return matches.isNotEmpty()
    }

    companion object {
        private const val PICK_SAVE = 1
        private const val PICK_RESTORE = 2
        private const val PICK_LIST = 3
        private const val PICK_LIST_SAVE = 4
        private const val ASK_ALERTS = 5
        private const val ASK_CALENDAR = 6
        private const val ASK_RESTORED = 7
        private const val ASKED_CALENDAR = "asked_calendar"
        private const val ACTION_LAUNCHER3_OVERLAY = "com.android.launcher3.WINDOW_OVERLAY"
    }
}
