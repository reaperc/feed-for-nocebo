package com.custom.glassdiscover.overlay

import android.animation.ValueAnimator
import android.app.Service
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Parcel
import android.os.RemoteException
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.WindowInsets
import android.view.WindowManager
import android.view.accessibility.AccessibilityManager
import android.view.animation.PathInterpolator
import android.webkit.WebView
import android.graphics.Insets
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import amirz.aidlbridge.IBridge
import amirz.aidlbridge.IBridgeCallback
import com.google.android.libraries.launcherclient.ILauncherOverlay
import com.google.android.libraries.launcherclient.ILauncherOverlayCallback
import com.custom.glassdiscover.BuildConfig
import com.custom.glassdiscover.bridge.CallerGuard
import com.custom.glassdiscover.compat.PullToRefreshLayout
import com.custom.glassdiscover.R
import com.custom.glassdiscover.diagnostics.OverlayDiagnostics
import com.custom.glassdiscover.theme.FeedOptions
import com.custom.glassdiscover.theme.FeedSource
import com.custom.glassdiscover.theme.ThemePreferences
import com.custom.glassdiscover.web.DiscoverWebViewController
import com.custom.glassdiscover.web.TabBarRoom
import com.custom.glassdiscover.web.FeedOpener
import kotlin.math.roundToInt

/**
 * Minus-one (-1) page for Nocebo Launcher, without Shizuku, ADB, or root.
 *
 * Nocebo is based on Lawnchair and reaches its companion in two steps:
 * 1. it binds this service (action com.android.launcher3.WINDOW_OVERLAY in package
 *    boo.noce.companion) and receives an amirz.aidlbridge.IBridge;
 * 2. it calls IBridge.bindService(), and gets the ILauncherOverlay through the callback.
 * Google's own feed used to be passed on in step 2. This service hands over its own
 * web-based overlay instead.
 */
class DiscoverOverlayService : Service() {

    private val mainHandler = Handler(Looper.getMainLooper())
    private lateinit var windowManager: WindowManager

    private var rootView: OverlayRootLayout? = null
    private var statusScrim: View? = null
    private var navScrim: View? = null
    private var loadingVeil: View? = null
    private var loadingSpinner: ProgressBar? = null
    private var tabBar: View? = null
    private var tabBarHider: TabBarHider? = null

    /** True once the page has made room at its top for the bar, which then lies over it. */
    private var pageHasRoom = false
    private var tabDiscover: TextView? = null
    private var tabNews: TextView? = null
    private var barInsets: Insets = Insets.NONE
    private var noCardsBanner: View? = null
    private var noCardsTitle: TextView? = null
    private var noCardsBody: TextView? = null
    private var btnNoCardsDismiss: TextView? = null
    private var btnSwitchToNews: TextView? = null
    private var btnGoogleSettings: TextView? = null
    private var swipeRefreshLayout: PullToRefreshLayout? = null
    private var webViewController: DiscoverWebViewController? = null
    private var lastAppliedDark: Boolean? = null
    private var lastAppliedFeedSource: FeedSource? = null
    private var lastAppliedWebChanges = 0
    private var lastFeedLoadMs = 0L
    private var noCardsDismissed = false
    private var lastObservedCardCount = -1
    private val showNoCardsBannerRunnable = Runnable {
        if (!noCardsDismissed &&
            ThemePreferences.getFeedSource(this) == FeedSource.DISCOVER &&
            lastObservedCardCount <= 0
        ) {
            noCardsBanner?.visibility = View.VISIBLE
        }
    }
    private var overlayLayoutParams: WindowManager.LayoutParams? = null
    private var onScrollCallback: ((Float) -> Unit)? = null
    private var onStatusCallback: ((Int) -> Unit)? = null

    private var isWindowAttached = false
    private var isInteractive = false
    private var currentProgress = 0f
    private var isDragging = false
    private val swipe = SwipeTracker()
    private var reopenOnResume = false
    /** Takes the cover away if the other app never came to the front. */
    private val coverTimeout = Runnable {
        if (ThemePreferences.getFeedSource(this).opensOtherApp && currentProgress > 0f) {
            OverlayDiagnostics.recordError(this, "The app for Discover did not open")
            closeImmediately()
        }
    }
    private var screenWidthPx = 1080
    private var progressAnimator: ValueAnimator? = null
    private var screenOffReceiverRegistered = false

    private val screenOffReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == Intent.ACTION_SCREEN_OFF) {
                mainHandler.post {
                    reopenOnResume = false
                    closeImmediately()
                }
            }
        }
    }

    private val bridgeBinder: IBinder by lazy {
        object : IBridge.Stub() {
            override fun bindService(cb: IBridgeCallback?, flags: Int) {
                CallerGuard.enforce(this@DiscoverOverlayService)
                if (cb == null) return
                OverlayDiagnostics.recordBind(this@DiscoverOverlayService, "bridge", flags)
                try {
                    cb.onServiceConnected(
                        ComponentName(this@DiscoverOverlayService, DiscoverOverlayService::class.java),
                        overlayBinder
                    )
                } catch (e: RemoteException) {
                    Log.w(TAG, "Launcher went away while connecting", e)
                }
            }
        }
    }

    private val overlayBinder: IBinder by lazy {
        object : ILauncherOverlay.Stub() {
            override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean {
                CallerGuard.enforce(this@DiscoverOverlayService)
                return super.onTransact(code, data, reply, flags)
            }

            override fun startScroll() = handleStartScroll()
            override fun onScroll(progress: Float) = handleOnScroll(progress)
            override fun endScroll() = handleEndScroll()
            override fun windowAttached(
                lp: WindowManager.LayoutParams?,
                cb: ILauncherOverlayCallback?,
                flags: Int
            ) = handleWindowAttached(
                lp = lp,
                scrollCb = cb?.let { c -> { p -> c.overlayScrollChanged(p) } },
                statusCb = cb?.let { c -> { s -> c.overlayStatusChanged(s) } }
            )

            override fun windowAttached2(
                bundle: Bundle?,
                cb: ILauncherOverlayCallback?
            ) = handleWindowAttached2(
                bundle = bundle,
                scrollCb = cb?.let { c -> { p -> c.overlayScrollChanged(p) } },
                statusCb = cb?.let { c -> { s -> c.overlayStatusChanged(s) } }
            )

            override fun windowDetached(isChangingConfigurations: Boolean) =
                handleWindowDetached(isChangingConfigurations)

            override fun closeOverlay(flags: Int) = handleCloseOverlay(flags)
            override fun onPause() = handlePause()
            override fun onResume() = handleResume()
            override fun openOverlay(flags: Int) = handleOpenOverlay(flags)
            override fun requestVoiceDetection(start: Boolean) {}
            override fun getVoiceSearchLanguage(): String = ""
            override fun isVoiceDetectionRunning(): Boolean = false
            override fun hasOverlayContent(): Boolean = true
            override fun unusedMethod() {}
            override fun setActivityState(activityState: Int) = handleSetActivityState(activityState)
            override fun startSearch(data: ByteArray?, bundle: Bundle?): Boolean = false
        }
    }

    private fun handleStartScroll() {
        OverlayDiagnostics.recordSwipe(this)
        mainHandler.post {
            progressAnimator?.cancel()
            swipe.reset()
            isDragging = true
            setOverlayVisibility(true)
            setOverlayInteractive(true)
        }
    }

    private fun handleOnScroll(progress: Float) {
        val movedAt = SystemClock.uptimeMillis()
        mainHandler.post {
            val clamped = progress.coerceIn(0f, 1f)
            swipe.move(clamped, movedAt)
            isDragging = true
            if (clamped > 0f) {
                OverlayDiagnostics.recordSwipe(this)
                setOverlayVisibility(true)
                setOverlayInteractive(true)
            }
            applyScrollProgress(swipe.shown(clamped), notifyLauncher = true)
        }
    }

    private fun handleEndScroll() {
        val releasedAt = SystemClock.uptimeMillis()
        mainHandler.post {
            isDragging = false
            animateToProgress(if (swipe.shouldOpen(releasedAt)) 1f else 0f)
        }
    }

    private fun handleWindowAttached(
        lp: WindowManager.LayoutParams?,
        scrollCb: ((Float) -> Unit)?,
        statusCb: ((Int) -> Unit)?
    ) {
        if (BuildConfig.DEBUG) {
            Log.d(TAG, "windowAttached: token=${lp?.token != null} cb=${scrollCb != null}")
        }
        mainHandler.post {
            attachOverlayWindow(lp, scrollCb, statusCb, method = "windowAttached")
        }
    }

    private fun handleWindowAttached2(
        bundle: Bundle?,
        scrollCb: ((Float) -> Unit)?,
        statusCb: ((Int) -> Unit)?
    ) {
        if (BuildConfig.DEBUG) {
            Log.d(TAG, "windowAttached2: keys=${bundle?.keySet()} cb=${scrollCb != null}")
        }
        mainHandler.post {
            val lp = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                bundle?.getParcelable(KEY_LAYOUT_PARAMS, WindowManager.LayoutParams::class.java)
            } else {
                @Suppress("DEPRECATION")
                bundle?.getParcelable(KEY_LAYOUT_PARAMS)
            }
            attachOverlayWindow(lp, scrollCb, statusCb, method = "windowAttached2")
        }
    }

    private fun handleWindowDetached(isChangingConfigurations: Boolean) {
        mainHandler.post {
            detachOverlayWindow(destroyWebView = !isChangingConfigurations)
        }
    }

    private fun handleCloseOverlay(flags: Int) {
        mainHandler.post {
            isDragging = false
            if (flags == 0) {
                progressAnimator?.cancel()
                applyScrollProgress(0f, notifyLauncher = true)
                setOverlayInteractive(false)
                setOverlayVisibility(false)
            } else {
                animateToProgress(0f)
            }
        }
    }

    private fun handleOpenOverlay(flags: Int) {
        OverlayDiagnostics.recordSwipe(this)
        mainHandler.post {
            isDragging = false
            setOverlayVisibility(true)
            setOverlayInteractive(true)
            if (flags == 0) {
                progressAnimator?.cancel()
                applyScrollProgress(1f, notifyLauncher = true)
                openOtherAppIfChosen()
            } else {
                animateToProgress(1f)
            }
        }
    }

    private fun handlePause() {
        mainHandler.post {
            closeImmediately()
            webViewController?.flushCookies()
            webViewController?.webView?.onPause()
        }
    }

    private fun handleResume() {
        mainHandler.post {
            webViewController?.webView?.onResume()
            syncThemeIfChanged(forceReload = true)
            if (reopenOnResume) {
                reopenOnResume = false
                setOverlayVisibility(true)
                setOverlayInteractive(true)
                progressAnimator?.cancel()
                applyScrollProgress(1f, notifyLauncher = true)
            }
        }
    }

    private fun handleSetActivityState(activityState: Int) {
        mainHandler.post {
            val isResumed = (activityState and ACTIVITY_STATE_RESUMED) != 0
            if (isResumed) {
                webViewController?.webView?.onResume()
                syncThemeIfChanged(forceReload = true)
                if (reopenOnResume) {
                    reopenOnResume = false
                    setOverlayVisibility(true)
                    setOverlayInteractive(true)
                    progressAnimator?.cancel()
                    applyScrollProgress(1f, notifyLauncher = true)
                }
            } else {
                closeImmediately()
                webViewController?.flushCookies()
                webViewController?.webView?.onPause()
            }
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        mainHandler.post {
            syncThemeIfChanged(forceReload = true)
        }
    }

    private fun closeImmediately() {
        mainHandler.removeCallbacks(coverTimeout)
        isDragging = false
        progressAnimator?.cancel()
        applyScrollProgress(0f, notifyLauncher = true)
        setOverlayInteractive(false)
        setOverlayVisibility(false)
    }

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        screenWidthPx = computeScreenWidth()
        if (!screenOffReceiverRegistered) {
            registerReceiver(screenOffReceiver, IntentFilter(Intent.ACTION_SCREEN_OFF))
            screenOffReceiverRegistered = true
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (BuildConfig.DEBUG) {
            Log.d(TAG, "onStartCommand: action=${intent?.action} cmp=${intent?.component} extras=${intent?.extras?.keySet()}")
        }
        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder {
        if (BuildConfig.DEBUG) {
            Log.d(TAG, "onBind: action=${intent?.action} data=${intent?.data} cmp=${intent?.component}")
        }
        return bridgeBinder
    }

    override fun onUnbind(intent: Intent?): Boolean {
        mainHandler.post {
            detachOverlayWindow(destroyWebView = true)
        }
        return false
    }

    override fun onDestroy() {
        if (screenOffReceiverRegistered) {
            try {
                unregisterReceiver(screenOffReceiver)
            } catch (_: Exception) {
                // Already unregistered
            }
            screenOffReceiverRegistered = false
        }
        mainHandler.post {
            detachOverlayWindow(destroyWebView = true)
        }
        super.onDestroy()
    }

    private fun attachOverlayWindow(
        launcherLp: WindowManager.LayoutParams?,
        scrollCb: ((Float) -> Unit)?,
        statusCb: ((Int) -> Unit)?,
        method: String
    ) {
        onScrollCallback = scrollCb
        onStatusCallback = statusCb
        screenWidthPx = computeScreenWidth()

        if (isWindowAttached) {
            OverlayDiagnostics.recordAttachResult(
                this,
                method = method,
                ok = true,
                windowType = windowTypeName(overlayLayoutParams?.type ?: -1)
            )
            notifyStatus(STATUS_ATTACHED)
            return
        }

        val view = rootView ?: inflateOverlayView().also { rootView = it }

        val params = buildWindowLayoutParams(launcherLp)
        val attachError = tryAddView(view, params, launcherLp)
        if (attachError == null) {
            overlayLayoutParams = params
            isWindowAttached = true
            isInteractive = false
            applyScrollProgress(0f, notifyLauncher = false)
            view.visibility = View.INVISIBLE
            applyOverlayThemeColors(ThemePreferences.isDarkResolved(this))
            OverlayDiagnostics.recordAttachResult(
                this,
                method = method,
                ok = true,
                windowType = windowTypeName(params.type)
            )
            notifyStatus(STATUS_ATTACHED)
        } else {
            OverlayDiagnostics.recordAttachResult(
                this,
                method = method,
                ok = false,
                windowType = windowTypeName(params.type),
                error = attachError
            )
            notifyStatus(STATUS_DETACHED)
        }
    }

    private fun windowTypeName(type: Int): String = when (type) {
        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY -> "OVERLAY"
        WindowManager.LayoutParams.TYPE_APPLICATION_PANEL -> "PANEL"
        else -> type.toString()
    }

    private fun buildWindowLayoutParams(launcherLp: WindowManager.LayoutParams?): WindowManager.LayoutParams {
        val windowType = if (Settings.canDrawOverlays(this)) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else if (launcherLp?.token != null) {
            WindowManager.LayoutParams.TYPE_APPLICATION_PANEL
        } else {
            WindowManager.LayoutParams.TYPE_APPLICATION_PANEL
        }

        val flags = WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
            WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED or
            WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS or
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE

        return WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            windowType,
            flags,
            PixelFormat.TRANSLUCENT
        ).apply {
            token = if (windowType == WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY) null else launcherLp?.token
            gravity = Gravity.TOP or Gravity.START
            title = "GlassDiscoverOverlay"
            windowAnimations = 0
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                fitInsetsTypes = 0
            }
        }
    }

    private fun tryAddView(
        view: View,
        params: WindowManager.LayoutParams,
        launcherLp: WindowManager.LayoutParams?
    ): String? {
        return try {
            windowManager.addView(view, params)
            null
        } catch (e: WindowManager.BadTokenException) {
            Log.w(TAG, "TYPE_APPLICATION_PANEL failed with BadTokenException; checking overlay fallback", e)
            if (Settings.canDrawOverlays(this) && params.type != WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY) {
                params.type = WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                params.token = null
                return try {
                    windowManager.addView(view, params)
                    null
                } catch (fallbackError: Exception) {
                    Log.e(TAG, "Fallback TYPE_APPLICATION_OVERLAY attach failed", fallbackError)
                    "${fallbackError.javaClass.simpleName}: ${fallbackError.message}"
                }
            }
            Log.e(TAG, "Unable to attach overlay (token=${launcherLp?.token != null})", e)
            "BadTokenException (token=${launcherLp?.token != null}, canDrawOverlays=${Settings.canDrawOverlays(this)})"
        } catch (e: Exception) {
            Log.e(TAG, "Failed to attach overlay window", e)
            "${e.javaClass.simpleName}: ${e.message}"
        }
    }

    private fun createThemedContext(isDark: Boolean): Context {
        val config = Configuration(resources.configuration)
        config.uiMode = (config.uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or
            if (isDark) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
        val configContext = createConfigurationContext(config)
        return android.view.ContextThemeWrapper(configContext, R.style.Theme_GlassDiscover)
    }

    private fun inflateOverlayView(): OverlayRootLayout {
        val isDark = ThemePreferences.isDarkResolved(this)
        val themedContext = createThemedContext(isDark)
        val inflater = LayoutInflater.from(themedContext)
        val root = inflater.inflate(R.layout.overlay_discover, null) as OverlayRootLayout
        val sScrim = root.requireViewById<View>(R.id.overlay_status_scrim)
        val nScrim = root.requireViewById<View>(R.id.overlay_nav_scrim)
        val veil = root.requireViewById<View>(R.id.overlay_loading_veil)
        val spinner = root.requireViewById<ProgressBar>(R.id.overlay_loading_spinner)
        val banner = root.requireViewById<View>(R.id.overlay_no_cards_banner)
        val bannerTitle = root.requireViewById<TextView>(R.id.no_cards_title)
        val bannerBody = root.requireViewById<TextView>(R.id.no_cards_body)
        val bannerDismiss = root.requireViewById<TextView>(R.id.btn_no_cards_dismiss)
        val switchNewsBtn = root.requireViewById<TextView>(R.id.btn_switch_to_news)
        val googleSettingsBtn = root.requireViewById<TextView>(R.id.btn_google_settings)
        val swipeRefresh = root.requireViewById<PullToRefreshLayout>(R.id.overlay_swipe_refresh)
        val webView = root.requireViewById<WebView>(R.id.overlay_webview)

        root.setLayerType(View.LAYER_TYPE_HARDWARE, null)

        // Apply system bar insets inside the feed container so content clears status/nav bars
        swipeRefresh.setOnApplyWindowInsetsListener { v, insets ->
            val bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
            barInsets = bars
            placeTabs()
            sScrim.layoutParams = sScrim.layoutParams.apply { height = bars.top }
            nScrim.layoutParams = nScrim.layoutParams.apply { height = bars.bottom }
            val lp = banner.layoutParams as? android.view.ViewGroup.MarginLayoutParams
            if (lp != null) {
                lp.bottomMargin = bars.bottom + (16 * resources.displayMetrics.density).roundToInt()
                banner.layoutParams = lp
            }
            WindowInsets.CONSUMED
        }

        val controller = DiscoverWebViewController(
            context = themedContext,
            webView = webView,
            swipeRefreshLayout = swipeRefresh,
            glassThemeEnabled = true,
            onOpeningExternalArticle = {
                if (currentProgress > 0.5f) {
                    reopenOnResume = true
                }
            },
            onPageStateChanged = { url, isLoading ->
                if (!isLoading) {
                    mainHandler.post {
                        mainHandler.removeCallbacks(showNoCardsBannerRunnable)
                        val isDiscoverUrl = url?.contains("google.") == true &&
                            !url.contains("news.google.") &&
                            !url.contains("accounts.google.") &&
                            !url.contains("consent.google.") &&
                            !url.contains("/preferences")
                        if (ThemePreferences.getFeedSource(this) == FeedSource.DISCOVER && isDiscoverUrl) {
                            mainHandler.postDelayed(showNoCardsBannerRunnable, 2800L)
                        } else {
                            banner.visibility = View.GONE
                        }
                    }
                }
            },
            onFeedReadyChanged = { ready ->
                mainHandler.post {
                    updateLoadingVeil(ready)
                }
            },
            onDiscoverCardCountChanged = { count ->
                mainHandler.post {
                    lastObservedCardCount = count
                    if (count > 0) {
                        mainHandler.removeCallbacks(showNoCardsBannerRunnable)
                        banner.visibility = View.GONE
                    }
                }
            },
            tabBar = object : TabBarRoom {
                override fun height() = if (tabsHide()) tabHeight() else 0
                override fun onRoom(ready: Boolean) {
                    if (pageHasRoom == ready) return
                    pageHasRoom = ready
                    placeTabs()
                }
                override fun onScrolled(place: Int) { tabBarHider?.scrolledTo(place) }
                override fun onTyping(typing: Boolean) { tabBarHider?.held = typing && pageHasRoom }
            }
        )
        rootView = root
        pageHasRoom = false
        statusScrim = sScrim
        navScrim = nScrim
        loadingVeil = veil
        loadingSpinner = spinner
        noCardsBanner = banner
        val bar = root.requireViewById<View>(R.id.overlay_tabs)
        tabBar = bar
        val touchHelp = getSystemService(AccessibilityManager::class.java)
        tabBarHider = TabBarHider(
            bar,
            animate = { FeedOptions.animate(this) },
            // With TalkBack a bar that comes and goes is hard to find
            mayHide = { touchHelp?.isTouchExplorationEnabled != true },
            onChange = { shown -> webViewController?.tellTabBarShown(shown) }
        )
        tabDiscover = root.requireViewById(R.id.tab_discover)
        tabNews = root.requireViewById(R.id.tab_news)
        tabDiscover?.setOnClickListener { chooseTab(FeedSource.DISCOVER) }
        tabNews?.setOnClickListener { chooseTab(FeedSource.NEWS) }
        noCardsTitle = bannerTitle
        noCardsBody = bannerBody
        btnNoCardsDismiss = bannerDismiss
        btnSwitchToNews = switchNewsBtn
        btnGoogleSettings = googleSettingsBtn
        swipeRefreshLayout = swipeRefresh
        webViewController = controller

        bannerDismiss.setOnClickListener {
            noCardsDismissed = true
            mainHandler.removeCallbacks(showNoCardsBannerRunnable)
            banner.visibility = View.GONE
        }
        switchNewsBtn.setOnClickListener {
            ThemePreferences.setFeedSource(this, FeedSource.NEWS)
            lastAppliedFeedSource = FeedSource.NEWS
            mainHandler.removeCallbacks(showNoCardsBannerRunnable)
            banner.visibility = View.GONE
            reloadFeed()
        }
        googleSettingsBtn.setOnClickListener {
            mainHandler.removeCallbacks(showNoCardsBannerRunnable)
            banner.visibility = View.GONE
            controller.loadDiscoverPreferences()
        }

        lastAppliedFeedSource = ThemePreferences.getFeedSource(this)
        swipe.length = FeedOptions.get(this, FeedOptions.SWIPE)
        applyOverlayThemeColors(ThemePreferences.isDarkResolved(this))
        controller.configure()
        reloadFeed()

        root.onBackPressed = {
            if (controller.inGoogleSettings) {
                // Load the feed again, so a switch changed there shows right away
                reloadFeed()
            } else if (controller.canGoBackInsideFeed()) {
                webView.goBack()
            } else {
                reopenOnResume = false
                animateToProgress(0f)
            }
        }

        var dragStartProgress = 1f
        root.blockSwipeCloseForTouch = { rawY -> controller.isYInHorizontalZone(rawY) }
        root.onSwipeCloseStart = {
            progressAnimator?.cancel()
            isDragging = true
            dragStartProgress = currentProgress
        }
        root.onSwipeCloseProgress = { deltaX ->
            val width = if (screenWidthPx > 0) screenWidthPx.toFloat() else computeScreenWidth().toFloat()
            val next = (dragStartProgress + (deltaX / width)).coerceIn(0f, 1f)
            applyScrollProgress(next, notifyLauncher = true)
        }
        root.onSwipeCloseEnd = { deltaX, velocityX ->
            isDragging = false
            val width = if (screenWidthPx > 0) screenWidthPx.toFloat() else computeScreenWidth().toFloat()
            val shouldClose = velocityX < -FLING_CLOSE_VELOCITY || currentProgress < 0.72f || deltaX < -width * 0.25f
            animateToProgress(if (shouldClose) 0f else 1f)
        }

        return root
    }

    private fun applyOverlayThemeColors(isDark: Boolean) {
        lastAppliedDark = isDark
        val bg = Color.parseColor(if (isDark) "#000000" else "#FFFFFF")
        val tint = Color.parseColor(if (isDark) "#8AB4F8" else "#1A73E8")
        rootView?.let { root ->
            root.setBackgroundColor(bg)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val mask = android.view.WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
                    android.view.WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
                root.windowInsetsController?.setSystemBarsAppearance(if (isDark) 0 else mask, mask)
            }
            @Suppress("DEPRECATION")
            val lightFlags = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
            @Suppress("DEPRECATION")
            root.systemUiVisibility = if (isDark) {
                root.systemUiVisibility and lightFlags.inv()
            } else {
                root.systemUiVisibility or lightFlags
            }
        }
        val systemIsDark = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        val scrimColor = if (!isDark && systemIsDark) Color.parseColor("#B3202124") else Color.TRANSPARENT
        statusScrim?.setBackgroundColor(scrimColor)
        navScrim?.setBackgroundColor(scrimColor)
        loadingVeil?.setBackgroundColor(bg)
        loadingSpinner?.indeterminateTintList = ColorStateList.valueOf(tint)
        styleNoCardsBanner(isDark)
        styleTabs()
        webViewController?.applyWebViewTheme()
        webViewController?.applySwipeRefreshColors()
    }

    private fun styleNoCardsBanner(isDark: Boolean) {
        val density = resources.displayMetrics.density
        val cardBg = Color.parseColor(if (isDark) "#141414" else "#FFFFFF")
        val cardBorder = Color.parseColor(if (isDark) "#5F6368" else "#DADCE0")
        val titleCol = Color.parseColor(if (isDark) "#E8EAED" else "#202124")
        val bodyCol = Color.parseColor(if (isDark) "#BDC1C6" else "#5F6368")
        val primaryBg = Color.parseColor(if (isDark) "#8AB4F8" else "#1A73E8")
        val primaryText = Color.parseColor(if (isDark) "#000000" else "#FFFFFF")
        val secondaryBg = Color.parseColor(if (isDark) "#3C4043" else "#F1F3F4")
        val secondaryText = Color.parseColor(if (isDark) "#E8EAED" else "#202124")

        noCardsBanner?.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = 18f * density
            setColor(cardBg)
            setStroke((1f * density).roundToInt().coerceAtLeast(1), cardBorder)
        }
        noCardsTitle?.setTextColor(titleCol)
        noCardsBody?.setTextColor(bodyCol)
        btnNoCardsDismiss?.setTextColor(bodyCol)
        btnGoogleSettings?.apply {
            setTextColor(primaryText)
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 999f * density
                setColor(primaryBg)
            }
        }
        btnSwitchToNews?.apply {
            setTextColor(secondaryText)
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 999f * density
                setColor(secondaryBg)
                setStroke((1f * density).roundToInt().coerceAtLeast(1), cardBorder)
            }
        }
    }

    private fun chooseTab(source: FeedSource) {
        val settingsOpen = webViewController?.inGoogleSettings == true
        if (ThemePreferences.getFeedSource(this) == source && !settingsOpen) {
            webViewController?.webView?.evaluateJavascript("window.scrollTo({top: 0, behavior: '${if (FeedOptions.animate(this)) "smooth" else "auto"}'})", null)
            return
        }
        ThemePreferences.setFeedSource(this, source)
        lastAppliedFeedSource = source
        noCardsDismissed = false
        reloadFeed("tab")
    }

    private fun tabHeight() = (TAB_HEIGHT_DP * resources.displayMetrics.density).roundToInt()

    private fun tabsHide() = FeedOptions.isOn(this, FeedOptions.TABS) && !ThemePreferences.getFeedSource(this).opensOtherApp

    /**
     * Keeps the page below the tabs, or right below the status bar when there are none. A page that
     * left room for the bar at its own top goes under it, so that the bar can slide away.
     */
    private fun placeTabs() {
        val refresh = swipeRefreshLayout ?: return
        val bar = tabBar ?: return
        val show = FeedOptions.hasTabs(this) && !ThemePreferences.getFeedSource(this).opensOtherApp
        bar.visibility = if (show) View.VISIBLE else View.GONE
        val over = show && tabsHide() && pageHasRoom
        val height = if (show && !over) tabHeight() else 0
        (bar.layoutParams as? android.view.ViewGroup.MarginLayoutParams)?.let {
            if (it.topMargin != barInsets.top) {
                it.topMargin = barInsets.top
                bar.layoutParams = it
            }
        }
        refresh.setPadding(barInsets.left, barInsets.top + height, barInsets.right, barInsets.bottom)
        refresh.coveredTop = if (over) tabHeight() else 0
        tabBarHider?.height = tabHeight()
        if (tabBarHider?.enabled != over) tabBarHider?.enabled = over
        val how = if (!show) "off" else if (!tabsHide()) "always" else if (over) "hides" else "stays, no room in page"
        OverlayDiagnostics.recordTabBar(this, how)
        styleTabs()
    }

    private fun styleTabs() {
        val dark = ThemePreferences.isDarkResolved(this)
        val source = ThemePreferences.getFeedSource(this)
        val density = resources.displayMetrics.density
        tabBar?.setBackgroundColor(Color.parseColor(if (dark) "#000000" else "#FFFFFF"))
        listOf(tabDiscover to FeedSource.DISCOVER, tabNews to FeedSource.NEWS).forEach { (tab, of) ->
            val chosen = source == of
            tab?.isSelected = chosen
            tab?.setTextColor(
                Color.parseColor(if (chosen) (if (dark) "#8AB4F8" else "#1A73E8") else (if (dark) "#9AA0A6" else "#5F6368"))
            )
            // A short line under the chosen tab
            tab?.background = if (!chosen) null else LayerDrawable(
                arrayOf(GradientDrawable().apply {
                    cornerRadius = 2f * density
                    setColor(Color.parseColor(if (dark) "#8AB4F8" else "#1A73E8"))
                })
            ).apply {
                setLayerGravity(0, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL)
                setLayerSize(0, (56 * density).roundToInt(), (3 * density).roundToInt())
            }
        }
    }

    private fun reloadFeed(reason: String = "opened") {
        webViewController?.loadReason = reason
        tabBarHider?.reset()
        placeTabs()
        lastAppliedWebChanges = ThemePreferences.getWebChanges(this)
        lastFeedLoadMs = SystemClock.elapsedRealtime()
        lastObservedCardCount = -1
        mainHandler.removeCallbacks(showNoCardsBannerRunnable)
        noCardsBanner?.visibility = View.GONE
        webViewController?.loadFeed()
    }

    private fun syncThemeIfChanged(forceReload: Boolean) {
        val desiredDark = ThemePreferences.isDarkResolved(this)
        val desiredSource = ThemePreferences.getFeedSource(this)
        val themeChanged = lastAppliedDark != null && lastAppliedDark != desiredDark
        val sourceChanged = lastAppliedFeedSource != null && lastAppliedFeedSource != desiredSource
        val webChanged = webViewController != null &&
            lastAppliedWebChanges != ThemePreferences.getWebChanges(this)
        val hidden = currentProgress < 0.001f
        val emptyAndOld = hidden && desiredSource == FeedSource.DISCOVER && lastObservedCardCount == 0 &&
            SystemClock.elapsedRealtime() - lastFeedLoadMs > EMPTY_FEED_RETRY_MS
        lastAppliedFeedSource = desiredSource
        swipe.length = FeedOptions.get(this, FeedOptions.SWIPE)
        val refreshAfter = FeedOptions.refreshAfterMs(this)
        val stale = hidden && refreshAfter > 0 && !desiredSource.opensOtherApp &&
            SystemClock.elapsedRealtime() - lastFeedLoadMs > refreshAfter
        applyOverlayThemeColors(desiredDark)
        if (sourceChanged || webChanged || emptyAndOld || stale) {
            if (sourceChanged || webChanged) noCardsDismissed = false
            reloadFeed(if (stale) "new stories by themselves" else if (emptyAndOld) "was empty" else "option changed")
        } else if (themeChanged && forceReload) {
            // Recreate the overlay WebView with a fresh UI_MODE_NIGHT_* context so
            // prefers-color-scheme matches System / Light / Dark on Google News natively.
            val wasAttached = isWindowAttached
            val savedLp = overlayLayoutParams
            val savedScrollCallback = onScrollCallback
            val savedStatusCallback = onStatusCallback
            if (wasAttached) {
                detachOverlayWindow(destroyWebView = true)
                val newView = inflateOverlayView().also { rootView = it }
                val params = savedLp ?: buildWindowLayoutParams(null)
                if (tryAddView(newView, params, null) == null) {
                    overlayLayoutParams = params
                    isWindowAttached = true
                    onScrollCallback = savedScrollCallback
                    onStatusCallback = savedStatusCallback
                    applyScrollProgress(currentProgress, notifyLauncher = false)
                    newView.visibility = if (currentProgress > 0.001f) View.VISIBLE else View.INVISIBLE
                }
            }
        } else {
            webViewController?.injectGlassTheme()
        }
    }

    private fun updateLoadingVeil(ready: Boolean) {
        val veil = loadingVeil ?: return
        veil.animate().cancel()
        if (!ready) {
            veil.alpha = 1f
            veil.visibility = View.VISIBLE
        } else if (veil.visibility == View.VISIBLE) {
            veil.animate()
                .alpha(0f)
                .setDuration(160L)
                .withEndAction { veil.visibility = View.GONE }
                .start()
        }
    }

    private fun applyScrollProgress(progress: Float, notifyLauncher: Boolean) {
        currentProgress = progress.coerceIn(0f, 1f)
        val width = if (screenWidthPx > 0) screenWidthPx else computeScreenWidth()

        rootView?.let { root ->
            root.translationX = (currentProgress - 1f) * width
        }

        if (notifyLauncher) {
            notifyScrollChanged(currentProgress)
        }
    }

    private fun animateToProgress(target: Float) {
        progressAnimator?.cancel()
        val start = currentProgress
        val clampedTarget = target.coerceIn(0f, 1f)
        val distance = kotlin.math.abs(clampedTarget - start)
        if (distance < 0.001f) {
            applyScrollProgress(clampedTarget, notifyLauncher = true)
            if (clampedTarget == 0f) {
                setOverlayInteractive(false)
                setOverlayVisibility(false)
            } else {
                openOtherAppIfChosen()
            }
            return
        }

        setOverlayVisibility(true)
        if (clampedTarget > 0f) {
            setOverlayInteractive(true)
        }

        val durationMs = (ANIMATION_MAX_DURATION_MS * distance).roundToInt().coerceIn(70, ANIMATION_MAX_DURATION_MS)
        progressAnimator = ValueAnimator.ofFloat(start, clampedTarget).apply {
            duration = durationMs.toLong()
            interpolator = PathInterpolator(0f, 0f, 0.2f, 1f)
            addUpdateListener { animator ->
                val value = animator.animatedValue as Float
                applyScrollProgress(value, notifyLauncher = true)
                if (value == 0f && clampedTarget == 0f) {
                    setOverlayInteractive(false)
                    setOverlayVisibility(false)
                }
                if (value == 1f && clampedTarget == 1f) openOtherAppIfChosen()
            }
            start()
        }
    }

    /** Once the cover is fully in, opens the Google app or the browser behind it. */
    private fun openOtherAppIfChosen() {
        val source = ThemePreferences.getFeedSource(this)
        if (!source.opensOtherApp) return
        reopenOnResume = false
        if (mainHandler.hasCallbacks(coverTimeout)) return // already opening
        if (FeedOpener.open(this, source)) {
            // Nocebo pauses when the app is in front, and that closes the cover
            mainHandler.postDelayed(coverTimeout, COVER_TIMEOUT_MS)
        } else {
            OverlayDiagnostics.recordError(this, "Could not find the app for Discover")
            Toast.makeText(this, R.string.other_app_missing, Toast.LENGTH_LONG).show()
            animateToProgress(0f)
        }
    }

    private fun setOverlayVisibility(visible: Boolean) {
        val target = if (visible) View.VISIBLE else View.INVISIBLE
        if (rootView?.visibility != target) {
            rootView?.visibility = target
            if (visible) tabBarHider?.show(atOnce = true)
        }
        // Swiping away Google's settings counts as leaving them
        if (!visible) swipeRefreshLayout?.rest()
        if (!visible && webViewController?.inGoogleSettings == true) reloadFeed()
    }

    private fun setOverlayInteractive(interactive: Boolean) {
        if (!isWindowAttached || isInteractive == interactive) return
        val params = overlayLayoutParams ?: return
        val view = rootView ?: return

        params.flags = if (interactive) {
            params.flags and (
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                ).inv()
        } else {
            params.flags or
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        }

        try {
            windowManager.updateViewLayout(view, params)
            isInteractive = interactive
            if (interactive) {
                applyOverlayThemeColors(ThemePreferences.isDarkResolved(this))
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed updating overlay interactivity", e)
        }
    }

    private fun detachOverlayWindow(destroyWebView: Boolean) {
        progressAnimator?.cancel()
        progressAnimator = null

        val view = rootView
        if (isWindowAttached && view != null) {
            try {
                windowManager.removeViewImmediate(view)
            } catch (_: Exception) {
                // Already detached
            }
        }
        isWindowAttached = false
        isInteractive = false
        overlayLayoutParams = null

        if (destroyWebView) {
            webViewController?.destroy()
            webViewController = null
            rootView = null
            statusScrim = null
            navScrim = null
            tabBar = null
            tabBarHider = null
            tabDiscover = null
            tabNews = null
            loadingVeil = null
            loadingSpinner = null
            swipeRefreshLayout = null
            lastAppliedDark = null
        }

        onScrollCallback = null
        onStatusCallback = null
    }

    private fun notifyScrollChanged(progress: Float) {
        try {
            onScrollCallback?.invoke(progress)
        } catch (_: RemoteException) {
            // Launcher disconnected
        }
    }

    private fun notifyStatus(status: Int) {
        try {
            onStatusCallback?.invoke(status)
        } catch (_: RemoteException) {
            // Launcher disconnected
        }
    }

    private fun computeScreenWidth(): Int {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            windowManager.currentWindowMetrics.bounds.width()
        } else {
            resources.displayMetrics.widthPixels
        }
    }

    companion object {
        private const val TAG = "GlassDiscoverOverlay"
        private const val KEY_LAYOUT_PARAMS = "layout_params"
        private const val STATUS_DETACHED = 0
        private const val STATUS_ATTACHED = 1
        private const val ACTIVITY_STATE_RESUMED = 1 shl 1
        private const val FLING_CLOSE_VELOCITY = 600f
        private const val ANIMATION_MAX_DURATION_MS = 170
        private const val TAB_HEIGHT_DP = 44
        private const val COVER_TIMEOUT_MS = 2_500L
        private const val EMPTY_FEED_RETRY_MS = 60_000L
    }
}
