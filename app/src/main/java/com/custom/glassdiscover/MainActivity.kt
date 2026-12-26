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
import com.custom.glassdiscover.diagnostics.OverlayDiagnostics
import com.custom.glassdiscover.mine.Alerts
import com.custom.glassdiscover.mine.FeedList
import com.custom.glassdiscover.mine.MySites
import com.custom.glassdiscover.settings.Page
import com.custom.glassdiscover.settings.SettingsScreen
import com.custom.glassdiscover.settings.Special
import com.custom.glassdiscover.theme.Backup
import com.custom.glassdiscover.theme.FeedOptions
import com.custom.glassdiscover.theme.FeedSource
import com.custom.glassdiscover.theme.LookChooser
import com.custom.glassdiscover.theme.Looks
import com.custom.glassdiscover.theme.SetupColors
import com.custom.glassdiscover.theme.StylePreview
import com.custom.glassdiscover.theme.ThemeMode
import com.custom.glassdiscover.theme.ThemePreferences
import com.custom.glassdiscover.web.DiscoverWebViewController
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
        settings = SettingsScreen(this, ::changeOption, ::openSpecial)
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
            onGone = { recreate() }
        )

        btnAllowOverlay.setOnClickListener {
            val intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:$packageName")
            )
            runCatching { startActivity(intent) }
        }

        btnSignIn.setOnClickListener {
            openWebPanel(WebPage.SIGN_IN)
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
        goTo(intent)
    }

    override fun onSaveInstanceState(out: Bundle) {
        super.onSaveInstanceState(out)
        out.putBundle("settings", Bundle().also { settings.save(it) })
    }

    @Deprecated("Framework back handling is enough here")
    override fun onBackPressed() {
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
        if (webPanel.visibility == View.VISIBLE) return
        when (go) {
            "backup" -> settings.open(Page.BACKUP, textBackup)
            "list" -> settings.open(Page.BACKUP, requireViewById(R.id.text_list))
            "look" -> settings.open(Page.LOOK)
            "videos" -> settings.open(Page.MEDIA)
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
    }

    private fun answered() {
        val id = Alerts.waiting(this) ?: return
        Alerts.doneWaiting(this)
        val name = MySites(this).list().firstOrNull { it.id == id }?.title ?: return
        if (!Alerts.allowed(this)) return Toast.makeText(this, R.string.alerts_not_allowed, Toast.LENGTH_LONG).show()
        Alerts.set(this, id, true)
        Toast.makeText(this, getString(R.string.alerts_on, name), Toast.LENGTH_LONG).show()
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
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun whenWas(at: Long): String = android.text.format.DateUtils.formatDateTime(
        this, at, android.text.format.DateUtils.FORMAT_SHOW_DATE or android.text.format.DateUtils.FORMAT_SHOW_TIME or android.text.format.DateUtils.FORMAT_ABBREV_MONTH
    )

    /** At the top while GitHub has a newer version. A tap opens that version's page, and nothing more. */
    private fun updateNews() {
        val line = requireViewById<TextView>(R.id.text_update)
        val new = Updates.newer(this)
        settings.news(new != null)
        if (new == null) return
        line.text = getString(R.string.update_out, new.version, BuildConfig.VERSION_CODE) + " " + getString(R.string.update_see)
        line.setOnClickListener { runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(new.page))) } }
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
        Backup.keepUp(this)
        if (webConfigured) {
            webViewController.flushCookies()
            webViewController.shown(false)
            webViewController.webView.onPause()
        }
        super.onPause()
    }

    override fun onDestroy() {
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
        val signedIn = webViewController.hasGoogleSessionCookie()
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
            if (signedIn) R.string.step_google_ok else R.string.step_google_needed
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
            Special.TAB_ORDER -> arrangeTabs()
            Special.PREVIEW -> openWebPanel(WebPage.FEED)
            Special.DIAGNOSTICS -> {
                (getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager)
                    .setPrimaryClip(ClipData.newPlainText("Feed for Nocebo diagnostics", OverlayDiagnostics.buildSummary(this)))
                Toast.makeText(this, R.string.diagnostics_copied, Toast.LENGTH_SHORT).show()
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
            FeedOptions.set(this, option, 1 - now)
            optionChanged(option)
            return
        }
        AlertDialog.Builder(this, dialogTheme())
            .setTitle(option.title)
            .setSingleChoiceItems(option.labels.map { getString(it) }.toTypedArray(), now) { dialog, which ->
                FeedOptions.set(this, option, which)
                optionChanged(option)
                dialog.dismiss()
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    /** Each tab on a line of its own, with an arrow up and one down. */
    private fun arrangeTabs() {
        val density = resources.displayMetrics.density
        val themed = android.view.ContextThemeWrapper(this, dialogTheme())
        val look = Looks.current(this)
        val lines = LinearLayout(themed).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((24 * density).toInt(), (8 * density).toInt(), (12 * density).toInt(), 0)
        }
        val order = FeedOptions.tabOrder(this).toMutableList()
        fun draw() {
            lines.removeAllViews()
            order.toList().forEachIndexed { i, tab ->
                val name = getString(FeedOptions.tabName(tab))
                val line = LinearLayout(themed).apply { gravity = android.view.Gravity.CENTER_VERTICAL }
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
                            FeedOptions.setTabOrder(this@MainActivity, order)
                            draw()
                        }
                    }, LinearLayout.LayoutParams((48 * density).toInt(), (48 * density).toInt()))
                }
                lines.addView(line)
            }
        }
        draw()
        AlertDialog.Builder(this, dialogTheme())
            .setTitle(R.string.option_tab_order)
            .setView(lines)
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
        if (ThemePreferences.getThemeMode(this) == mode) return
        ThemePreferences.setThemeMode(this, mode)
        lookChanged()
    }

    private fun optionChanged(option: FeedOptions.Option) {
        if (option === FeedOptions.ALERTS) Alerts.schedule(this)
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
        textThemeStatus.text = if (mode == ThemeMode.SYSTEM) getString(R.string.status_follow, names[0], names[1]) else getString(R.string.status_always, names[if (isDarkNow) 1 else 0])
        lookPreview.show(Looks.current(this))
        lookPreview.contentDescription = getString(R.string.look_preview, names[if (isDarkNow) 1 else 0])
        lookChooser.draw(
            listOf(optionRow(getString(R.string.option_accent), lookChooser.accentName()) { lookChooser.chooseAccent() }.apply { id = R.id.row_accent })
        )
        applyPillSelectedState(btnThemeSystem, mode == ThemeMode.SYSTEM)
        applyPillSelectedState(btnThemeLight, mode == ThemeMode.LIGHT)
        applyPillSelectedState(btnThemeDark, mode == ThemeMode.DARK)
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
        private const val ACTION_LAUNCHER3_OVERLAY = "com.android.launcher3.WINDOW_OVERLAY"
    }
}
