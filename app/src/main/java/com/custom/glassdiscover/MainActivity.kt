package com.custom.glassdiscover

import android.app.Activity
import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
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
import com.custom.glassdiscover.theme.FeedOptions
import com.custom.glassdiscover.theme.FeedSource
import com.custom.glassdiscover.theme.ThemeMode
import com.custom.glassdiscover.theme.ThemePreferences
import com.custom.glassdiscover.web.DiscoverWebViewController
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

    private lateinit var textFeedSourceStatus: TextView
    private lateinit var btnSourceDiscover: TextView
    private lateinit var btnSourceNews: TextView
    private lateinit var btnSourceGoogleApp: TextView
    private lateinit var btnSourceBrowser: TextView

    private lateinit var btnDiscoverSwitch: TextView
    private lateinit var textDiscoverNote: TextView
    private lateinit var optionsLooks: LinearLayout
    private lateinit var optionsStories: LinearLayout
    private lateinit var optionsMoving: LinearLayout

    private enum class WebPage { SIGN_IN, GOOGLE_SETTINGS, FEED }

    private var webPage = WebPage.FEED
    private var webConfigured = false

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(newBase)
        ThemePreferences.nightOverride(newBase)?.let { applyOverrideConfiguration(it) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setDecorFitsSystemWindows(false)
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

        requireViewById<View>(R.id.btn_copy_diagnostics).setOnClickListener {
            val summary = OverlayDiagnostics.buildSummary(this)
            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("Feed for Nocebo diagnostics", summary))
            Toast.makeText(this, R.string.diagnostics_copied, Toast.LENGTH_SHORT).show()
        }

        textThemeStatus = requireViewById(R.id.text_theme_status)
        btnThemeSystem = requireViewById(R.id.btn_theme_system)
        btnThemeLight = requireViewById(R.id.btn_theme_light)
        btnThemeDark = requireViewById(R.id.btn_theme_dark)

        btnThemeSystem.setOnClickListener { selectThemeMode(ThemeMode.SYSTEM) }
        btnThemeLight.setOnClickListener { selectThemeMode(ThemeMode.LIGHT) }
        btnThemeDark.setOnClickListener { selectThemeMode(ThemeMode.DARK) }

        textFeedSourceStatus = requireViewById(R.id.text_feed_source_status)
        btnSourceDiscover = requireViewById(R.id.btn_source_discover)
        btnSourceNews = requireViewById(R.id.btn_source_news)

        btnDiscoverSwitch = requireViewById(R.id.btn_discover_switch)
        textDiscoverNote = requireViewById(R.id.text_discover_note)
        optionsLooks = requireViewById(R.id.options_looks)
        optionsStories = requireViewById(R.id.options_stories)
        optionsMoving = requireViewById(R.id.options_moving)
        requireViewById<View>(R.id.btn_reset_options).setOnClickListener {
            AlertDialog.Builder(this, dialogTheme())
                .setMessage(R.string.reset_question)
                .setPositiveButton(R.string.action_reset) { _, _ ->
                    FeedOptions.reset(this)
                    updateOptions()
                }
                .setNegativeButton(android.R.string.cancel, null)
                .show()
        }
        btnDiscoverSwitch.setOnClickListener { openWebPanel(WebPage.GOOGLE_SETTINGS) }
        btnSourceDiscover.setOnClickListener { selectFeedSource(FeedSource.DISCOVER) }
        btnSourceNews.setOnClickListener { selectFeedSource(FeedSource.NEWS) }
        btnSourceGoogleApp = requireViewById(R.id.btn_source_google_app)
        btnSourceBrowser = requireViewById(R.id.btn_source_browser)
        btnSourceGoogleApp.setOnClickListener { selectFeedSource(FeedSource.GOOGLE_APP) }
        btnSourceBrowser.setOnClickListener { selectFeedSource(FeedSource.BROWSER) }

        val setupContent = requireViewById<View>(R.id.setup_content)
        val webToolbar = requireViewById<View>(R.id.web_toolbar)
        val swipeRefresh = requireViewById<PullToRefreshLayout>(R.id.main_swipe_refresh)
        val webView = requireViewById<WebView>(R.id.main_webview)

        setupContent.setOnApplyWindowInsetsListener { v, insets ->
            val bars = insets.getInsets(
                WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout()
            )
            val hPad = (20 * resources.displayMetrics.density).toInt()
            val topPad = (32 * resources.displayMetrics.density).toInt()
            val botPad = (28 * resources.displayMetrics.density).toInt()
            v.setPadding(bars.left + hPad, bars.top + topPad, bars.right + hPad, bars.bottom + botPad)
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
            }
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

        requireViewById<View>(R.id.btn_preview_feed).setOnClickListener {
            openWebPanel(WebPage.FEED)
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

        updateSetupStatus()
    }

    @Deprecated("Framework back handling is enough for this single screen")
    override fun onBackPressed() {
        when {
            webPanel.visibility != View.VISIBLE -> {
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
            btnToggleClean.visibility = if (isNews) View.GONE else View.VISIBLE
            webViewController.glassThemeEnabled = !isNews
            btnToggleClean.text = getString(R.string.mode_clean_on)
            webViewController.loadFeed()
        }
    }

    private fun closeWebPanel() {
        webViewController.flushCookies()
        // Tell the feed that its page, loaded before this visit, is out of date
        if (webPage != WebPage.FEED) ThemePreferences.noteWebChange(this)
        webViewController.webView.stopLoading()
        webPanel.visibility = View.GONE
        setupContainer.visibility = View.VISIBLE
        updateSetupStatus()
    }

    override fun onResume() {
        super.onResume()
        if (webConfigured) {
            webViewController.webView.onResume()
        }
        updateSetupStatus()
    }

    override fun onPause() {
        if (webConfigured) {
            webViewController.flushCookies()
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
        val canDrawOverlays = Settings.canDrawOverlays(this)
        val batteryOk = OverlayDiagnostics.isBatteryUnrestricted(this)
        val signedIn = webViewController.hasGoogleSessionCookie()
        val serviceReady = isServiceDiscoverable(ACTION_LAUNCHER3_OVERLAY)
        val snap = OverlayDiagnostics.snapshot(this)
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

        updateThemeSelector()
        updateFeedSourceSelector()
        updateOptions()
    }

    private fun dialogTheme(): Int = if (ThemePreferences.isDarkResolved(this)) {
        android.R.style.Theme_DeviceDefault_Dialog_Alert
    } else {
        android.R.style.Theme_DeviceDefault_Light_Dialog_Alert
    }

    /** Fills the three option cards: one line per option, its name left and its value right. */
    private fun updateOptions() {
        fillOptions(optionsLooks, FeedOptions.LOOKS)
        fillOptions(optionsStories, FeedOptions.STORIES)
        val count = FeedOptions.hidden(this).size
        val hiddenValue = if (count == 0) getString(R.string.hidden_none) else count.toString()
        optionsStories.addView(optionRow(getString(R.string.option_hidden_words), hiddenValue) { editHidden() }, 1)
        fillOptions(optionsMoving, FeedOptions.MOVING)
    }

    private fun fillOptions(into: LinearLayout, options: List<FeedOptions.Option>) {
        into.removeAllViews()
        options.forEach { option ->
            val value = getString(option.labels[FeedOptions.get(this, option)])
            into.addView(optionRow(getString(option.title), value) { changeOption(option) })
        }
    }

    private fun optionRow(name: String, value: String, onPress: () -> Unit): View {
        val density = resources.displayMetrics.density
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER_VERTICAL
            minimumHeight = (46 * density).toInt()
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
            textSize = 14f
            setTextColor(getColor(R.color.glass_text_primary))
        }
        val current = TextView(this).apply {
            text = value
            textSize = 14f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            setTextColor(Color.parseColor(if (ThemePreferences.isDarkResolved(this@MainActivity)) "#8AB4F8" else "#1A73E8"))
            setPadding((12 * density).toInt(), 0, 0, 0)
        }
        row.addView(label, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(current)
        return row
    }

    /** Two values switch with one press; more than two open a short list. */
    private fun changeOption(option: FeedOptions.Option) {
        val now = FeedOptions.get(this, option)
        if (option.labels.size == 2) {
            FeedOptions.set(this, option, 1 - now)
            updateOptions()
            return
        }
        AlertDialog.Builder(this, dialogTheme())
            .setTitle(option.title)
            .setSingleChoiceItems(option.labels.map { getString(it) }.toTypedArray(), now) { dialog, which ->
                FeedOptions.set(this, option, which)
                updateOptions()
                dialog.dismiss()
            }
            .setNegativeButton(android.R.string.cancel, null)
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
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun selectFeedSource(source: FeedSource) {
        if (ThemePreferences.getFeedSource(this) == source) return
        ThemePreferences.setFeedSource(this, source)
        updateFeedSourceSelector()
    }

    private fun updateFeedSourceSelector() {
        val source = ThemePreferences.getFeedSource(this)
        val isDarkNow = ThemePreferences.isDarkResolved(this)
        val appName = if (source.opensOtherApp) FeedOpener.label(this, source) else null
        textFeedSourceStatus.text = when {
            source == FeedSource.NEWS -> getString(R.string.step_feed_source_news_status)
            source == FeedSource.DISCOVER -> getString(R.string.step_feed_source_discover_status)
            appName == null -> getString(R.string.other_app_missing)
            source == FeedSource.GOOGLE_APP -> getString(R.string.step_feed_source_google_app_status)
            else -> getString(R.string.step_feed_source_browser_status, appName)
        }
        applyPillSelectedState(btnSourceGoogleApp, source == FeedSource.GOOGLE_APP, isDarkNow)
        applyPillSelectedState(btnSourceBrowser, source == FeedSource.BROWSER, isDarkNow)
        textDiscoverNote.visibility = if (source == FeedSource.DISCOVER) View.VISIBLE else View.GONE
        applyPillSelectedState(btnSourceDiscover, source == FeedSource.DISCOVER, isDarkNow)
        btnDiscoverSwitch.visibility = if (source == FeedSource.DISCOVER) View.VISIBLE else View.GONE
        applyPillSelectedState(btnSourceNews, source == FeedSource.NEWS, isDarkNow)
    }

    private fun selectThemeMode(mode: ThemeMode) {
        if (ThemePreferences.getThemeMode(this) == mode) return
        val wasDark = ThemePreferences.isDarkResolved(this)
        ThemePreferences.setThemeMode(this, mode)
        val nowDark = ThemePreferences.isDarkResolved(this)
        updateThemeSelector()
        if (webConfigured) {
            webViewController.applyWebViewTheme()
            webViewController.applySwipeRefreshColors()
        }
        if (wasDark != nowDark) {
            recreate()
        }
    }

    private fun updateThemeSelector() {
        val mode = ThemePreferences.getThemeMode(this)
        val isDarkNow = ThemePreferences.isDarkResolved(this)
        textThemeStatus.text = when (mode) {
            ThemeMode.SYSTEM -> getString(
                if (isDarkNow) R.string.step_theme_system_dark else R.string.step_theme_system_light
            )
            ThemeMode.LIGHT -> getString(R.string.step_theme_light)
            ThemeMode.DARK -> getString(R.string.step_theme_dark)
        }
        applyPillSelectedState(btnThemeSystem, mode == ThemeMode.SYSTEM, isDarkNow)
        applyPillSelectedState(btnThemeLight, mode == ThemeMode.LIGHT, isDarkNow)
        applyPillSelectedState(btnThemeDark, mode == ThemeMode.DARK, isDarkNow)
    }

    private fun applyPillSelectedState(view: TextView, selected: Boolean, isDark: Boolean) {
        val bgColor = when {
            selected && isDark -> Color.parseColor("#8AB4F8")
            selected && !isDark -> Color.parseColor("#1A73E8")
            !selected && isDark -> Color.parseColor("#35363A")
            else -> Color.parseColor("#EEF0F3")
        }
        val strokeColor = when {
            selected -> bgColor
            isDark -> Color.parseColor("#4DFFFFFF")
            else -> Color.parseColor("#DADCE0")
        }
        val textColor = when {
            selected && isDark -> Color.parseColor("#202124")
            selected && !isDark -> Color.WHITE
            !selected && isDark -> Color.parseColor("#F5F5F7")
            else -> Color.parseColor("#202124")
        }
        val rippleColor = Color.parseColor(if (isDark) "#33FFFFFF" else "#1F000000")
        val shape = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = 999f * resources.displayMetrics.density
            setColor(bgColor)
            setStroke((1f * resources.displayMetrics.density).toInt().coerceAtLeast(1), strokeColor)
        }
        view.background = RippleDrawable(ColorStateList.valueOf(rippleColor), shape, null)
        view.setTextColor(textColor)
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
        private const val ACTION_LAUNCHER3_OVERLAY = "com.android.launcher3.WINDOW_OVERLAY"
    }
}
