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
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.Typeface
import android.graphics.drawable.InsetDrawable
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
import com.custom.glassdiscover.bridge.Launcher
import com.custom.glassdiscover.compat.PullToRefreshLayout
import com.custom.glassdiscover.listen.PodcastBar
import com.custom.glassdiscover.R
import com.custom.glassdiscover.diagnostics.OverlayDiagnostics
import com.custom.glassdiscover.theme.Edge
import com.custom.glassdiscover.theme.FeedOptions
import com.custom.glassdiscover.theme.FeedSource
import com.custom.glassdiscover.theme.Looks
import com.custom.glassdiscover.theme.Modes
import com.custom.glassdiscover.theme.Motion
import com.custom.glassdiscover.theme.Shape
import com.custom.glassdiscover.theme.Palette
import com.custom.glassdiscover.theme.ThemePreferences
import com.custom.glassdiscover.theme.Tones
import com.custom.glassdiscover.web.DiscoverWebViewController
import com.custom.glassdiscover.web.Updates
import com.custom.glassdiscover.web.TabBarRoom
import com.custom.glassdiscover.web.FeedOpener
import kotlin.math.roundToInt

/**
 * Minus-one (-1) page for a launcher, without Shizuku, ADB, or root.
 *
 * Nocebo is based on Lawnchair and reaches its companion in two steps:
 * 1. it binds this service (action com.android.launcher3.WINDOW_OVERLAY in package
 *    boo.noce.companion) and receives an amirz.aidlbridge.IBridge;
 * 2. it calls IBridge.bindService(), and gets the ILauncherOverlay through the callback.
 * Google's own feed used to be passed on in step 2. This service hands over its own
 * web-based overlay instead.
 *
 * Nova Launcher needs no first step: it binds this service under the name it knows, and gets the ILauncherOverlay.
 */
open class DiscoverOverlayService : Service() {

    private val mainHandler = Handler(Looper.getMainLooper())
    private lateinit var windowManager: WindowManager

    private var rootView: OverlayRootLayout? = null
    private var statusScrim: View? = null
    private var navScrim: View? = null
    private var loadingVeil: View? = null
    private var loadingSpinner: ProgressBar? = null
    private var tabBar: View? = null
    private var tabBarHider: TabBarHider? = null
    private var topButton: TopButton? = null

    /** True once the page has made room at its top for the bar, which then lies over it. */
    private var pageHasRoom = false
    /** The page on the screen left room for the status bar as well, and shows below it. */
    private var underBars = false
    private var roomEdge = -1

    /** What a playing video takes from the feed's top. */
    private var videoRoom = 0
    private var tabDiscover: TextView? = null
    private var tabNews: TextView? = null
    private var tabMine: TextView? = null
    private var tabLater: TextView? = null
    private var updateNotice: View? = null
    private var btnQuick: android.widget.ImageView? = null
    private var quick: QuickPanel? = null
    private var podcast: PodcastBar? = null
    private var fall: FallView? = null
    private var shake: Shake? = null
    private var game: com.custom.glassdiscover.play.PlayView? = null
    private var tabTaps = 0
    private var lastTabTap = 0L
    private var openedAt = 0L
    private var pagePlace = 0
    private var podcastRoom = 0

    /** Whether the web view was made for a dark feed, which it can't change later. */
    private var madeDark = true
    private var madeShape = Shape.USUAL
    private var tabWeather: TextView? = null
    private var barInsets: Insets = Insets.NONE
    /** The reading view asked for the status bar to go, and it isn't back yet. */
    private var barAway = false
    private var barWasAway = false
    private var noCardsBanner: View? = null
    private var noCardsTitle: TextView? = null
    private var noCardsBody: TextView? = null
    private var btnNoCardsDismiss: TextView? = null
    private var btnSwitchToNews: TextView? = null
    private var btnGoogleSettings: TextView? = null
    private var swipeRefreshLayout: PullToRefreshLayout? = null
    private var webViewController: DiscoverWebViewController? = null
    private var lastAppliedDark: Boolean? = null
    private var lastAppliedLook: String? = null
    private var lastAppliedFeedSource: FeedSource? = null
    private var lastAppliedWebChanges = 0
    private var lastFeedLoadMs = 0L
    private var noCardsDismissed = false
    private var lastObservedCardCount = -1
    private val showNoCardsBannerRunnable = Runnable {
        if (!noCardsDismissed &&
            ThemePreferences.getFeedSource(this) == FeedSource.DISCOVER &&
            lastObservedCardCount <= 0 && webViewController?.canStandIn() != true
        ) {
            val account = com.custom.glassdiscover.web.GoogleAccount.state(this)
            val (title, body) = when (account) {
                com.custom.glassdiscover.web.GoogleAccount.State.IN -> R.string.no_cards_title to R.string.no_cards_body_signed_in
                com.custom.glassdiscover.web.GoogleAccount.State.ENDED -> R.string.no_cards_ended_title to R.string.no_cards_ended_body
                else -> R.string.no_cards_out_title to R.string.no_cards_body
            }
            noCardsTitle?.setText(title)
            noCardsBody?.setText(body)
            btnGoogleSettings?.setText(if (account == com.custom.glassdiscover.web.GoogleAccount.State.IN) R.string.action_google_settings else R.string.action_sign_in)
            noCardsBanner?.let {
                if (it.visibility != View.VISIBLE) Motion.comeIn(it, 12f)
                it.visibility = View.VISIBLE
            }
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
    private var podcastLook = ""
    private var reopenOnResume = false

    /** A while after the feed has closed, so that the tab chosen to open first is ready for the next time. */
    private val goToFirstTab = Runnable {
        val now = ThemePreferences.getFeedSource(this)
        val first = firstTab() ?: FeedOptions.shownTabs(this).first().takeIf { !FeedOptions.shows(this, now) } ?: return@Runnable
        if (currentProgress > 0f || reopenOnResume || now.opensOtherApp || now == first || webViewController == null) return@Runnable
        ThemePreferences.setFeedSource(this, first)
        lastAppliedFeedSource = first
        noCardsDismissed = false
        reloadFeed("opens first")
    }

    /** The tab that always comes first. In the morning and at night that can be another one. */
    private fun firstTab(): FeedSource? = FeedOptions.firstTab(this)?.let { Modes.tab(this) ?: it }

    /** The time of day that the closed feed is ready for. An open feed never changes under the reader. */
    private var modeNow: Modes.Mode? = null
    private val modeTurn = Runnable { if (rootView != null && restsNow()) syncThemeIfChanged(forceReload = true) }
    private fun restsNow() = currentProgress < 0.001f && !reopenOnResume && !leaving

    private fun turnMode() {
        Modes.release()
        modeNow = Modes.now(this)
        // My feed has other stories on top now, also where its colors stay the same
        if (Modes.turned(this) && ThemePreferences.getFeedSource(this) == FeedSource.MINE) ThemePreferences.noteWebChange(this)
        mainHandler.removeCallbacks(modeTurn)
        Modes.untilNext(this)?.let { mainHandler.postDelayed(modeTurn, it + 1_000L) }
    }

    /** The stories have become old while the feed was closed. */
    private var refreshWhenShown = false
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
                    mainHandler.removeCallbacks(noDoorway)
                    leaving = false
                    direct = null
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
                if (Launcher.HAS_BRIDGE) return super.onTransact(code, data, reply, flags)
                return try {
                    super.onTransact(code, data, reply, flags)
                } catch (e: SecurityException) {
                    // It asked for something else under this name. Without a note nobody could tell why nothing happens
                    OverlayDiagnostics.recordError(this@DiscoverOverlayService, "The launcher asked in another way (call $code)")
                    throw e
                }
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
            if (leaving) return@post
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
                opened()
            } else {
                animateToProgress(1f)
            }
        }
    }

    private fun handlePause() {
        mainHandler.post {
            // On the way to another app, the feed stays until something else covers the home screen
            if (!leaving) closeImmediately()
            webViewController?.flushCookies()
            webViewController?.webView?.onPause()
        }
    }

    private fun handleResume() {
        mainHandler.post {
            webViewController?.webView?.onResume()
            syncThemeIfChanged(forceReload = true)
            reopenIfLeft()
        }
    }

    private fun handleSetActivityState(activityState: Int) {
        mainHandler.post {
            val isResumed = (activityState and ACTIVITY_STATE_RESUMED) != 0
            if (isResumed) {
                webViewController?.webView?.onResume()
                syncThemeIfChanged(forceReload = true)
                reopenIfLeft()
            } else {
                if (!leaving) closeImmediately()
                webViewController?.flushCookies()
                webViewController?.webView?.onPause()
            }
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        mainHandler.post {
            // A turned screen or an unfolded one: a closed feed must be a whole screen away again
            screenWidthPx = computeScreenWidth()
            if (rootView != null && progressAnimator?.isRunning != true) applyScrollProgress(currentProgress, notifyLauncher = false)
            syncThemeIfChanged(forceReload = true)
        }
    }

    private var leaving = false

    /** The launcher is back in front, or the feed is about to cover it. */
    private fun reopenIfLeft() {
        mainHandler.removeCallbacks(noLauncher)
        val door = Doorway.here
        if (reopenOnResume) {
            reopenOnResume = false
            showAtOnce()
        }
        // The person came home another way, so nobody is waiting behind it any more
        door?.end()
    }

    private fun showAtOnce() {
        setOverlayVisibility(true)
        setOverlayInteractive(true)
        progressAnimator?.cancel()
        applyScrollProgress(1f, notifyLauncher = true)
        showTips()
    }

    /** The feed is over the screen, but the launcher never came back below it: some other app is there. */
    private val noLauncher = Runnable {
        reopenOnResume = false
        closeImmediately()
    }

    private var direct: (() -> Unit)? = null
    private val noDoorway = Runnable {
        Doorway.next = null
        Doorway.here?.end()
        direct?.invoke()
    }

    /**
     * To another app and, with [returns], back to the feed afterwards. A picture of the feed takes the feed's place
     * first, so the other app opens over that and never over the home screen.
     */
    private fun leave(returns: Boolean, go: (Context) -> Boolean) {
        val root = rootView
        val straight = {
            leaving = false
            direct = null
            if (returns && currentProgress > 0.5f) reopenOnResume = true
            go(this)
            Unit
        }
        if (root == null || !isWindowAttached || currentProgress <= 0.5f) return straight()
        if (leaving) return
        leaving = true
        direct = straight
        mainHandler.postDelayed(noDoorway, DOORWAY_TIMEOUT_MS)
        Snapshot.of(root) { picture ->
            if (!leaving) return@of
            Doorway.next = Doorway.Trip(
                picture, Looks.current(this), go, returns,
                onShown = {
                    mainHandler.removeCallbacks(noDoorway)
                    leaving = false
                    direct = null
                    reopenOnResume = returns
                    closeImmediately()
                },
                onReturn = { covered ->
                    if (rootView == null || !isWindowAttached) covered() else {
                        // Still wanted when the launcher resumes, in case it closes the feed while it wakes up
                        reopenOnResume = true
                        webViewController?.webView?.onResume() // or it would come back as an empty page
                        showAtOnce()
                        mainHandler.postDelayed(noLauncher, NO_LAUNCHER_MS)
                        rootView?.let { Doorway.whenDrawn(it, 260, covered) }
                    }
                }
            )
            val still = android.app.ActivityOptions.makeCustomAnimation(this, 0, 0).toBundle()
            val opened = runCatching {
                startActivity(Intent(this, Doorway::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION or Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS), still)
            }.isSuccess
            if (!opened) {
                mainHandler.removeCallbacks(noDoorway)
                noDoorway.run()
            }
        }
    }

    private fun closeImmediately() {
        if (!reopenOnResume) Modes.release()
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
        com.custom.glassdiscover.mine.Alerts.schedule(this)
        com.custom.glassdiscover.mine.Offline.schedule(this)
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
        if (Launcher.HAS_BRIDGE) return bridgeBinder
        OverlayDiagnostics.recordBind(this, intent?.component?.shortClassName ?: intent?.action, intent?.getIntExtra("googleServiceApiVersion", -1) ?: -1)
        return overlayBinder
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

        val view = rootView ?: run {
            turnMode()
            firstTab()?.let { if (!ThemePreferences.getFeedSource(this).opensOtherApp) ThemePreferences.setFeedSource(this, it) }
            FeedOptions.settle(this)
            inflateOverlayView().also { rootView = it }
        }

        val params = buildWindowLayoutParams(launcherLp)
        val attachError = tryAddView(view, params, launcherLp)
        if (attachError == null) {
            overlayLayoutParams = params
            isWindowAttached = true
            isInteractive = false
            applyScrollProgress(0f, notifyLauncher = false)
            view.visibility = View.INVISIBLE
            webViewController?.shown(false)
            applyOverlayThemeColors()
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

    private fun inflateOverlayView(place: Int = 0): OverlayRootLayout {
        val isDark = ThemePreferences.isDarkResolved(this)
        madeDark = isDark
        madeShape = Looks.current(this).shape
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
            val there = insets.isVisible(WindowInsets.Type.statusBars())
            if (there && !barAway) barWasAway = false
            // While the reading view has it hidden, the feed below keeps its place
            val bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout()).let {
                if (barWasAway) Insets.of(it.left, maxOf(it.top, insets.getInsetsIgnoringVisibility(WindowInsets.Type.statusBars()).top), it.right, it.bottom) else it
            }
            webViewController?.statusBarThere(there)
            val moved = barInsets != bars
            barInsets = bars
            placeTabs()
            if (moved) webViewController?.tellRoom()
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
            leave = { go -> leave(returns = true, go) },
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
                            // With a sign-in, stories can take a while on a slow connection: see onNoStories
                            if (!com.custom.glassdiscover.web.GoogleAccount.isIn(this)) mainHandler.postDelayed(showNoCardsBannerRunnable, 2800L)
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
            onNoStories = { mainHandler.post(showNoCardsBannerRunnable) },
            tabBar = object : TabBarRoom {
                override fun height() = (if (seeThrough()) barInsets.top else 0) + (if (tabsHide() || seeThrough() && tabsShow()) tabHeight() + tabGap() else 0)
                override fun edge() = if (seeThrough()) Edge.IDS[Looks.current(this@DiscoverOverlayService).edge] else ""
                override fun top() = if (seeThrough()) barInsets.top else 0
                override fun bottom() = if (seeThrough()) barInsets.bottom else 0
                override fun onRoom(ready: Boolean) {
                    val now = ready && seeThrough()
                    val how = Looks.current(this@DiscoverOverlayService).edge
                    if (pageHasRoom == ready && underBars == now && roomEdge == how) return
                    roomEdge = how
                    pageHasRoom = ready
                    underBars = now
                    placeTabs()
                }
                override fun onScrolled(place: Int) {
                    tabBarHider?.scrolledTo(place)
                    topButton?.scrolledTo(place)
                    fall?.scrolled((place - pagePlace).takeIf { kotlin.math.abs(it) < 3_000 } ?: 0)
                    pagePlace = place
                }
                override fun onTyping(typing: Boolean) { tabBarHider?.held = typing && pageHasRoom }
            },
            onWeather = { showWeather() },
            onGone = { rebuildOverlay(closed = true) },
            readerHost = root,
            readerInsets = { intArrayOf(barInsets.left, barInsets.top, barInsets.right, barInsets.bottom) },
            onStatusBar = { showStatusBar(it) },
            onUpNext = { openUpNext() },
            onVideoRoom = {
                videoRoom = it
                placeTabs()
            }
        )
        videoRoom = 0
        rootView = root
        pageHasRoom = false
        underBars = false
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
        tabMine = root.requireViewById(R.id.tab_mine)
        tabMine?.setOnClickListener { chooseTab(FeedSource.MINE) }
        tabLater = root.requireViewById(R.id.tab_later)
        tabLater?.setOnClickListener { chooseTab(FeedSource.LATER) }
        tabWeather = root.requireViewById(R.id.tab_weather)
        tabWeather?.setOnClickListener {
            webViewController?.showForecast()
            chooseTab(FeedSource.MINE)
        }
        btnQuick = root.requireViewById(R.id.tab_quick)
        btnQuick?.setOnClickListener { openQuick() }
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
            reloadFeed(byHand = true)
        }
        googleSettingsBtn.setOnClickListener {
            mainHandler.removeCallbacks(showNoCardsBannerRunnable)
            banner.visibility = View.GONE
            if (com.custom.glassdiscover.web.GoogleAccount.isIn(this)) controller.loadDiscoverPreferences() else controller.askBeforeSignIn()
        }

        lastAppliedFeedSource = ThemePreferences.getFeedSource(this)
        swipe.length = FeedOptions.get(this, FeedOptions.SWIPE)
        applyOverlayThemeColors()
        controller.configure()
        reloadFeed()
        controller.startAt(place)
        // Right over the page, and under everything else
        fall = FallView(themedContext) { game != null || controller.isReading || ThemePreferences.getFeedSource(this).opensOtherApp }.also {
            root.addView(it, 1, android.widget.FrameLayout.LayoutParams(android.widget.FrameLayout.LayoutParams.MATCH_PARENT, android.widget.FrameLayout.LayoutParams.MATCH_PARENT))
        }
        topButton = TopButton(root, { !controller.inGoogleSettings && !ThemePreferences.getFeedSource(this).opensOtherApp }) { controller.goToTop() }
        showFall()
        shake = if (FeedOptions.isOn(this, FeedOptions.SURPRISE)) Shake(this) { if (quick == null && game == null && currentProgress > 0.99f) surprise() } else null
        podcastRoom = 0
        tips?.hide()
        tips = null
        podcast = PodcastBar(
            themedContext, root, { intArrayOf(barInsets.left, barInsets.top, barInsets.right, barInsets.bottom) },
            room = {
                podcastRoom = it
                placeTabs()
            },
            openPage = { controller.openStoryPage(it) },
            openArticle = { controller.showArticle(it.title, it.link, it.show, it.picture) },
            openList = { openUpNext() }
        ).also { it.start() }

        root.onBackPressed = {
            if (closeGame()) {
                // Back to the feed, which never moved
            } else if (next?.close() == true) {
                // Back to what was under the list
            } else if (quick?.close() == true) {
                // Back to the feed, with what was chosen
            } else if (controller.closeReader()) {
                // Back to the feed, which stayed as it was
            } else if (controller.closeVideo()) {
                // Out of the whole screen, or without the video
            } else if (controller.inGoogleSettings) {
                // Load the feed again, so a switch changed there shows right away
                reloadFeed(byHand = true)
            } else if (controller.canGoBackInsideFeed()) {
                webView.goBack()
            } else {
                reopenOnResume = false
                animateToProgress(0f)
            }
        }

        var dragStartProgress = 1f
        root.blockSwipeCloseForTouch = { rawY -> quick != null || next != null || game?.steers(rawY) == true || game == null && (podcast?.holds(rawY) == true || controller.readerHolds || controller.isYInHorizontalZone(rawY) || controller.videoHolds(rawY)) }
        root.storySwipeFor = { _, rawY -> quick == null && next == null && game == null && currentProgress > 0.99f && !isOnTabs(rawY) && podcast?.holds(rawY) != true && controller.takesStorySwipe(rawY) }
        root.onStorySwipeStart = { x, y -> controller.storySwipe(x, y) }
        root.onStorySwipeMove = { controller.storySwipeTo(it) }
        root.onStorySwipeEnd = { controller.storySwipeEnd(it) }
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

    private fun isOnTabs(rawY: Float): Boolean {
        val bar = tabBar ?: return false
        if (bar.visibility != View.VISIBLE || tabBarHider?.shown == false) return false
        val at = IntArray(2)
        bar.getLocationOnScreen(at)
        return rawY < at[1] + bar.height
    }

    // ---- quick settings ------------------------------------------------------------------------

    /** Seven quick taps on the name of the tab that is open. */
    private fun startGame() {
        if (game != null || quick != null || currentProgress < 0.99f) return
        webViewController?.gameStories { stories, page ->
            val root = rootView ?: return@gameStories
            if (game != null || root.visibility != View.VISIBLE) return@gameStories
            game = com.custom.glassdiscover.play.PlayView(
                root.context, intArrayOf(barInsets.left, barInsets.top, barInsets.right, barInsets.bottom), stories, page, 0.5f,
                onSound = { if (com.custom.glassdiscover.listen.Podcast.state == com.custom.glassdiscover.listen.Podcast.State.PLAYING) com.custom.glassdiscover.listen.Podcast.pause() },
                onClosed = { closeGame() }
            ).also { root.addView(it, android.widget.FrameLayout.LayoutParams(android.widget.FrameLayout.LayoutParams.MATCH_PARENT, android.widget.FrameLayout.LayoutParams.MATCH_PARENT)) }
        }
    }

    private fun closeGame(): Boolean {
        val now = game ?: return false
        game = null
        rootView?.removeView(now)
        now.end()
        webViewController?.gameOver()
        return true
    }

    private fun surprise() {
        webViewController?.surprise { found ->
            if (found) rootView?.performHapticFeedback(android.view.HapticFeedbackConstants.CONFIRM)
            else android.widget.Toast.makeText(this, R.string.surprise_none, android.widget.Toast.LENGTH_SHORT).show()
        }
    }

    private fun openQuick() {
        val root = rootView ?: return
        if (quick != null) return
        com.custom.glassdiscover.start.Tips.did(com.custom.glassdiscover.start.Tips.Tip.SETTINGS)
        tips?.hide()
        quick = QuickPanel(
            root.context, root, intArrayOf(barInsets.left, barInsets.top, barInsets.right, barInsets.bottom),
            onChange = { what ->
                when (what) {
                    QuickPanel.What.TEXT -> webViewController?.textSizeChanged()
                    QuickPanel.What.VIDEOS -> webViewController?.videosChanged()
                    QuickPanel.What.FALL -> showFall()
                    QuickPanel.What.LOOK -> {
                        applyOverlayThemeColors()
                        lastAppliedLook = Looks.current(this).key
                        val took = webViewController?.lookChanged(asMade = asMade()) != false
                        if (took) madeShape = Looks.current(this).shape
                        quick?.later = !took
                    }
                }
                // Done here already, so the feed needn't load again for it
                lastAppliedWebChanges = ThemePreferences.getWebChanges(this)
            },
            onAll = { page -> openSettings(page) },
            onClosed = {
                quick = null
                mainHandler.post { showTips() }
                // From dark to light or back: Google's pages only follow in a new web view
                if (!asMade()) mainHandler.post { if (!asMade()) rebuildOverlay(closed = false) }
            },
            fallNote = { fallNote() },
            onSurprise = { surprise() },
            onProfile = {
                android.widget.Toast.makeText(this, getString(R.string.profile_now, com.custom.glassdiscover.theme.Profiles.name(this)), android.widget.Toast.LENGTH_SHORT).show()
                // After the panel has made place for another look, if there is one
                mainHandler.post { if (rootView != null) { syncThemeIfChanged(forceReload = true); placeTabs() } }
            }
        ).also { it.open() }
    }

    private var next: com.custom.glassdiscover.listen.UpNextPanel? = null

    private fun openUpNext() {
        val root = rootView ?: return
        if (next != null || quick != null || game != null) return
        next = com.custom.glassdiscover.listen.UpNextPanel(root.context, root, intArrayOf(barInsets.left, barInsets.top, barInsets.right, barInsets.bottom), watch = { webViewController?.watchNow(it) }) { next = null }
    }

    private fun openSettings(page: String) = leave(returns = true) { from ->
        runCatching { from.startActivity(Intent(from, com.custom.glassdiscover.MainActivity::class.java).putExtra("go", page).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess
    }

    /** Google's pages can take other colors in place, but not another shape or a change from dark to light. */
    private fun asMade() = Looks.current(this).let { it.dark == madeDark && it.shape == madeShape }

    private fun applyOverlayThemeColors() {
        val look = Looks.current(this)
        val isDark = look.dark
        lastAppliedDark = isDark
        lastAppliedLook = look.key
        val bg = look.page
        val tint = look.accent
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
        styleEdges()
        loadingVeil?.setBackgroundColor(bg)
        loadingSpinner?.indeterminateTintList = ColorStateList.valueOf(tint)
        styleNoCardsBanner(look)
        styleTabs()
        if (podcastLook != look.key) {
            podcastLook = look.key
            podcast?.redraw()
        }
        webViewController?.applyWebViewTheme()
        webViewController?.applySwipeRefreshColors()
    }

    /** What lies between the page and the clock, and between the page and the phone's own buttons below. */
    private fun styleEdges() {
        val look = Looks.current(this)
        val white = Edge.whiteOnLight(this, look)
        val soft = if (underBars && look.edge == Edge.SHADE) (Edge.SOFT_DP * resources.displayMetrics.density).roundToInt() else 0
        statusScrim?.let {
            if (it.layoutParams.height != barInsets.top + soft) it.layoutParams = it.layoutParams.apply { height = barInsets.top + soft }
            it.background = if (underBars) Edge.top(look, white, barInsets.top, soft) else if (white) ColorDrawable(Color.parseColor("#B3202124")) else null
        }
        navScrim?.background = if (underBars) (if (podcastRoom > 0) null else Edge.low(look, white)) else if (white) ColorDrawable(Color.parseColor("#B3202124")) else null
    }

    private fun styleNoCardsBanner(look: Palette) {
        val density = resources.displayMetrics.density
        val cardBg = look.card
        val cardBorder = Tones.mix(look.line, look.soft, 0.4)
        val titleCol = look.ink
        val bodyCol = look.soft
        val primaryBg = look.accent
        val primaryText = look.onAccent
        val secondaryBg = look.page
        val secondaryText = look.ink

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
        com.custom.glassdiscover.start.Tips.did(com.custom.glassdiscover.start.Tips.Tip.TABS)
        val settingsOpen = webViewController?.inGoogleSettings == true
        if (ThemePreferences.getFeedSource(this) == source && (lastAppliedFeedSource ?: source) == source && !settingsOpen) {
            val now = android.os.SystemClock.uptimeMillis()
            tabTaps = if (now - lastTabTap < 700) tabTaps + 1 else 1
            lastTabTap = now
            if (tabTaps == 7) {
                tabTaps = 0
                return startGame()
            }
            webViewController?.webView?.evaluateJavascript("window.scrollTo({top: 0, behavior: '${if (FeedOptions.animate(this)) "smooth" else "auto"}'})", null)
            return
        }
        ThemePreferences.setFeedSource(this, source)
        lastAppliedFeedSource = source
        noCardsDismissed = false
        reloadFeed("tab")
    }

    private fun tabHeight() = (TAB_HEIGHT_DP * resources.displayMetrics.density).roundToInt()

    /** The page goes on below the status bar and the phone's own buttons. */
    private fun seeThrough() = Looks.current(this).edge != Edge.PLAIN && !ThemePreferences.getFeedSource(this).opensOtherApp

    /** Tabs that float leave a little room below them. */
    private fun tabGap() = if (Looks.current(this).edge == Edge.CLEAR) (Edge.GAP_DP * resources.displayMetrics.density).roundToInt() else 0

    private fun tabsShow() = FeedOptions.hasTabs(this) && !ThemePreferences.getFeedSource(this).opensOtherApp

    private fun tabsHide() = FeedOptions.isOn(this, FeedOptions.TABS) && !ThemePreferences.getFeedSource(this).opensOtherApp

    /**
     * Keeps the page below the tabs, or right below the status bar when there are none. A page that
     * left room for the bar at its own top goes under it, so that the bar can slide away.
     */
    private fun placeTabs() {
        val refresh = swipeRefreshLayout ?: return
        val bar = tabBar ?: return
        val show = tabsShow()
        bar.visibility = if (show) View.VISIBLE else View.GONE
        // Also there while it is the chosen one, as after a tap on the weather, so that the open tab always has its name
        val shown = FeedOptions.shownTabs(this) + ThemePreferences.getFeedSource(this)
        listOf(tabDiscover to FeedSource.DISCOVER, tabNews to FeedSource.NEWS, tabMine to FeedSource.MINE, tabLater to FeedSource.LATER).forEach { (tab, of) -> tab?.visibility = if (of in shown) View.VISIBLE else View.GONE }
        btnSwitchToNews?.visibility = if (FeedSource.NEWS in shown) View.VISIBLE else View.GONE
        orderTabs(bar as android.view.ViewGroup)
        val over = show && (tabsHide() || underBars) && pageHasRoom
        val height = if (show && !over) tabHeight() else 0
        (bar.layoutParams as? android.view.ViewGroup.MarginLayoutParams)?.let {
            if (it.topMargin != barInsets.top + videoRoom) {
                it.topMargin = barInsets.top + videoRoom
                bar.layoutParams = it
            }
        }
        // A page that left room for the status bar too starts at the screen's edge, or that much behind a video
        val top = if (underBars) videoRoom else barInsets.top + videoRoom + height
        val bottom = if (podcastRoom > 0) barInsets.bottom + podcastRoom else if (underBars) 0 else barInsets.bottom
        refresh.setPadding(barInsets.left, top, barInsets.right, bottom)
        podcast?.place()
        topButton?.put(barInsets.right, barInsets.bottom + podcastRoom)
        refresh.coveredTop = (if (over) tabHeight() + tabGap() else 0) + if (underBars) barInsets.top else 0
        styleEdges()
        tabBarHider?.height = tabHeight()
        tabBarHider?.floats = floats()
        val hides = over && tabsHide()
        if (tabBarHider?.enabled != hides) tabBarHider?.enabled = hides
        val how = if (!show) "off" else if (!tabsHide()) "always" else if (over) "hides" else "stays, no room in page"
        OverlayDiagnostics.recordTabBar(this, how)
        styleTabs()
    }

    /** The tabs in the person's own order, before the weather and the quick settings. */
    private fun orderTabs(bar: android.view.ViewGroup) {
        val views = FeedOptions.tabOrder(this).mapNotNull {
            when (it) {
                FeedSource.DISCOVER -> tabDiscover
                FeedSource.NEWS -> tabNews
                FeedSource.MINE -> tabMine
                else -> tabLater
            }
        }
        if (views.withIndex().all { (i, view) -> bar.getChildAt(i) === view }) return
        views.forEach { bar.removeView(it) }
        views.forEachIndexed { i, view -> bar.addView(view, i) }
    }

    /** Snow or rain, as it is in the town or as the person chose. */
    private fun showFall() {
        val view = fall ?: return
        val how = FeedOptions.get(this, FeedOptions.FALL)
        val now = when {
            how == 3 || !FeedOptions.animate(this) -> null
            how == 0 -> webViewController?.falling()
            else -> (how == 1) to 1
        }
        view.show(now?.let { if (it.first) FallView.Kind.SNOW else FallView.Kind.RAIN }, now?.second ?: 0, Looks.current(this))
        view.awake = rootView?.visibility == View.VISIBLE
    }

    private fun fallNote(): String {
        val town = webViewController?.townName().orEmpty()
        return when {
            town.isEmpty() -> getString(R.string.fall_no_town)
            !FeedOptions.animate(this) -> getString(R.string.fall_still)
            webViewController?.falling() == null -> getString(R.string.fall_nothing, town)
            else -> ""
        }
    }

    /** The weather for the chosen town, at the end of the bar on every tab. */
    private fun showWeather() {
        showFall()
        val view = tabWeather ?: return
        val now = if (FeedOptions.isOn(this, FeedOptions.WEATHER)) webViewController?.weatherGlance() else null
        view.visibility = if (now == null) View.GONE else View.VISIBLE
        view.text = now?.first.orEmpty()
        view.contentDescription = now?.let { getString(R.string.weather_in, it.second, it.first) }
    }

    private fun styleTabs() {
        val look = Looks.current(this)
        val mark = FeedOptions.get(this, FeedOptions.TAB_MARK)
        val face = Typeface.create(Looks.font(this).ifEmpty { "sans-serif" }, Typeface.BOLD)
        val source = ThemePreferences.getFeedSource(this)
        val density = resources.displayMetrics.density
        // What passes below shows a little, blurred by the page itself. The bar stays thick enough to read the names on it
        val thin = Edge.veil(look.page, Shape.BAR)
        val side = (Edge.SIDE_DP * density).roundToInt()
        tabBar?.let {
            if (floats()) {
                val round = Looks.corners(this).let { c -> if (c < 0) TAB_HEIGHT_DP / 2f else c.toFloat().coerceAtMost(TAB_HEIGHT_DP / 2f) }
                it.background = InsetDrawable(GradientDrawable().apply {
                    cornerRadius = round * density
                    setColor(thin)
                    setStroke(density.roundToInt().coerceAtLeast(1), if (look.dark) 0x33FFFFFF else 0x1F000000)
                }, side, 0, side, 0)
            } else it.setBackgroundColor(if (look.shape == Shape.GLASS || underBars) thin else look.page)
            val room = if (floats()) side + (4 * density).roundToInt() else 0
            it.setPadding(room, 0, room, 0)
        }
        tabWeather?.setTextColor(look.ink)
        btnQuick?.imageTintList = ColorStateList.valueOf(look.soft)
        btnQuick?.let { Motion.touch(it, look, round = true) }
        tabWeather?.let { Motion.touch(it, look, 12f) }
        topButton?.style()
        showWeather()
        listOf(tabDiscover to FeedSource.DISCOVER, tabNews to FeedSource.NEWS, tabMine to FeedSource.MINE, tabLater to FeedSource.LATER).forEach { (tab, of) ->
            val chosen = source == of
            tab?.isSelected = chosen
            tab?.typeface = face
            tab?.let { Motion.touch(it, look, 14f) }
            tab?.setTextColor(if (!chosen) look.soft else if (mark == 1) look.onAccent else look.accent)
            tab?.background = if (!chosen || mark == 2) null else if (mark == 1) InsetDrawable(
                GradientDrawable().apply {
                    cornerRadius = 999f * density
                    setColor(look.accent)
                }, (6 * density).roundToInt()
            ) else LayerDrawable( // a short line under the chosen tab
                arrayOf(GradientDrawable().apply {
                    cornerRadius = 2f * density
                    setColor(look.accent)
                })
            ).apply {
                setLayerGravity(0, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL)
                setLayerSize(0, (56 * density).roundToInt(), (3 * density).roundToInt())
                if (markedTab != source && markedTab != null && FeedOptions.animate(this@DiscoverOverlayService)) grow(this, density)
            }
        }
        markedTab = source
    }

    private var markedTab: FeedSource? = null

    /** With a clear status bar, a bar from side to side would cut the page in two. The tabs float on it instead. */
    private fun floats() = underBars && Looks.current(this).edge == Edge.CLEAR

    /** The line under a newly chosen tab opens from its middle. */
    private fun grow(line: LayerDrawable, density: Float) {
        ValueAnimator.ofFloat(12f, 56f).apply {
            duration = 190L
            interpolator = android.view.animation.DecelerateInterpolator(1.8f)
            addUpdateListener {
                line.setLayerSize(0, (it.animatedValue as Float * density).roundToInt(), (3 * density).roundToInt())
                line.invalidateSelf()
            }
            start()
        }
    }

    /** True while the notice says that an update is in. */
    private var updatedNow = false

    /** One line at the bottom when GitHub has a newer version, or once after an update. */
    private fun showUpdateNotice() {
        val root = rootView ?: return
        updateNotice?.let { (it.parent as? android.view.ViewGroup)?.removeView(it) }
        updateNotice = null
        val new = Updates.toShow(this)
        if (new == null && !(updatedNow || Updates.justUpdated(this))) return
        updatedNow = new == null
        val look = Looks.current(this)
        val density = resources.displayMetrics.density
        fun px(dp: Int) = (dp * density).roundToInt()
        fun words(id: Int, text: String, color: Int, press: (() -> Unit)?) = TextView(root.context).apply {
            this.id = id
            this.text = text
            textSize = 14f
            gravity = Gravity.CENTER_VERTICAL
            setTextColor(color)
            if (press != null) {
                typeface = Typeface.create(typeface, Typeface.BOLD)
                setPadding(px(12), 0, px(12), 0)
                minHeight = px(48)
                isFocusable = true
                setOnClickListener { press() }
            }
        }
        fun done() {
            updatedNow = false
            new?.let { Updates.pass(this, it.version) }
            showUpdateNotice()
        }
        val news = if (new == null) getString(R.string.update_now_have, Updates.name()) else getString(R.string.update_out, Updates.name(new.version), Updates.name())
        val says = if (new == null) R.string.update_notes else if (new.file == null) R.string.update_see else R.string.update_do
        val bar = android.widget.LinearLayout(root.context).apply {
            id = R.id.update_notice
            gravity = Gravity.CENTER_VERTICAL
            setPadding(px(16), px(4), px(4), px(4))
            elevation = 6 * density
            isClickable = true
            background = GradientDrawable().apply {
                cornerRadius = 14 * density
                setColor(look.card)
                setStroke(px(1).coerceAtLeast(1), Tones.mix(look.line, look.soft, 0.4))
            }
            addView(words(View.NO_ID, news, look.ink, null), android.widget.LinearLayout.LayoutParams(0, android.widget.LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            addView(words(R.id.update_pass, getString(if (new == null) R.string.update_fine else R.string.update_not_now), look.soft) { done() })
            addView(words(R.id.update_open, getString(says), look.accent) {
                if (new?.file != null) {
                    // The settings do it: Android's questions need a screen of the app
                    com.custom.glassdiscover.web.Updater.want(this@DiscoverOverlayService, "feed")
                    openSettings("about")
                } else {
                    webViewController?.openStoryPage(android.net.Uri.parse(new?.page ?: (Updates.home(this@DiscoverOverlayService) + "/releases")))
                    done()
                }
            })
        }
        root.addView(bar, android.widget.FrameLayout.LayoutParams(android.widget.FrameLayout.LayoutParams.MATCH_PARENT, android.widget.FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM).apply {
            setMargins(barInsets.left + px(12), 0, barInsets.right + px(12), barInsets.bottom + podcastRoom + px(16))
        })
        updateNotice = bar
        Motion.comeIn(bar)
    }

    private fun reloadFeed(reason: String = "opened", byHand: Boolean = false) {
        refreshWhenShown = false
        webViewController?.loadReason = reason
        tabBarHider?.reset()
        topButton?.reset()
        placeTabs()
        lastAppliedWebChanges = ThemePreferences.getWebChanges(this)
        lastFeedLoadMs = SystemClock.elapsedRealtime()
        lastObservedCardCount = -1
        mainHandler.removeCallbacks(showNoCardsBannerRunnable)
        noCardsBanner?.visibility = View.GONE
        webViewController?.loadFeed(byHand)
    }

    private fun syncThemeIfChanged(forceReload: Boolean) {
        if (restsNow()) turnMode()
        val desiredDark = ThemePreferences.isDarkResolved(this)
        val desiredSource = ThemePreferences.getFeedSource(this)
        val themeChanged = lastAppliedDark != null && lastAppliedDark != desiredDark
        val sourceChanged = lastAppliedFeedSource != null && lastAppliedFeedSource != desiredSource
        // The phone's own colors change with its wallpaper, without anything changed in this app
        val webChanged = webViewController != null && (lastAppliedWebChanges != ThemePreferences.getWebChanges(this) ||
            lastAppliedLook != null && lastAppliedLook != Looks.current(this).key)
        val hidden = currentProgress < 0.001f
        val emptyAndOld = hidden && desiredSource == FeedSource.DISCOVER && lastObservedCardCount == 0 &&
            SystemClock.elapsedRealtime() - lastFeedLoadMs > EMPTY_FEED_RETRY_MS &&
            com.custom.glassdiscover.web.MoreStories.pace(this).resting(com.custom.glassdiscover.web.Now.ms()) == 0L
        lastAppliedFeedSource = desiredSource
        swipe.length = FeedOptions.get(this, FeedOptions.SWIPE)
        val refreshAfter = FeedOptions.refreshAfterMs(this)
        val stale = hidden && refreshAfter > 0 && !desiredSource.opensOtherApp &&
            SystemClock.elapsedRealtime() - lastFeedLoadMs > refreshAfter
        applyOverlayThemeColors()
        if (stale && !themeChanged && !sourceChanged && !webChanged && desiredSource == FeedSource.DISCOVER && lastObservedCardCount > 1) {
            // Its stories stay. New ones go on top once the feed is on the screen, where a page can load
            refreshWhenShown = true
            lastFeedLoadMs = SystemClock.elapsedRealtime()
        } else if (!(themeChanged && forceReload && isWindowAttached) && (sourceChanged || webChanged || emptyAndOld || stale)) {
            if (sourceChanged || webChanged) noCardsDismissed = false
            madeShape = Looks.current(this).shape // a page that loads now is made in it
            reloadFeed(if (stale) "new stories by themselves" else if (emptyAndOld) "was empty" else "option changed")
        } else if (themeChanged && forceReload) {
            // Recreate the overlay WebView with a fresh UI_MODE_NIGHT_* context so
            // prefers-color-scheme matches System / Light / Dark on Google News natively.
            rebuildOverlay(closed = false)
        } else {
            webViewController?.injectGlassTheme()
        }
    }

    /** A new view and a new web view in the same window place. [closed]: the feed slides away with it. */
    private fun rebuildOverlay(closed: Boolean) {
        if (!isWindowAttached) return
        if (closed) closeImmediately()
        val savedLp = overlayLayoutParams
        val savedScrollCallback = onScrollCallback
        val savedStatusCallback = onStatusCallback
        val place = webViewController?.placeNow() ?: 0
        detachOverlayWindow(destroyWebView = true)
        val newView = inflateOverlayView(place).also { rootView = it }
        val params = savedLp ?: buildWindowLayoutParams(null)
        if (tryAddView(newView, params, null) == null) {
            overlayLayoutParams = params
            isWindowAttached = true
            onScrollCallback = savedScrollCallback
            onStatusCallback = savedStatusCallback
            applyScrollProgress(currentProgress, notifyLauncher = false)
            newView.visibility = if (currentProgress > 0.001f) View.VISIBLE else View.INVISIBLE
            webViewController?.shown(currentProgress > 0.001f)
            showTips()
        }
    }

    /** For the window that has the focus Android follows this. A launcher or a phone that says no just keeps the bar. */
    private fun showStatusBar(show: Boolean) {
        if (barAway == !show) return
        val control = rootView?.windowInsetsController ?: return
        barAway = !show
        if (barAway) barWasAway = true
        control.systemBarsBehavior = android.view.WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (show) control.show(WindowInsets.Type.statusBars()) else control.hide(WindowInsets.Type.statusBars())
        if (!show) mainHandler.postDelayed({
            if (barAway) OverlayDiagnostics.recordStatusBar(this, if (rootView?.rootWindowInsets?.isVisible(WindowInsets.Type.statusBars()) != false) "asked, but Android kept it" else "hides")
        }, 900L)
    }

    private fun updateLoadingVeil(ready: Boolean) {
        val veil = loadingVeil ?: return
        veil.animate().cancel()
        if (!ready) {
            veil.alpha = 1f
            veil.visibility = View.VISIBLE
            // Most pages of the app are there at once. A wheel that only flashes by looks like a fault
            loadingSpinner?.let {
                it.animate().cancel()
                it.alpha = 0f
                it.animate().alpha(1f).setStartDelay(SPINNER_AFTER_MS).setDuration(200L).start()
            }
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
        // Before the home screen shows, its clock has to be back
        if (currentProgress < 1f && barAway) { webViewController?.showBars(); showStatusBar(true) }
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
                opened()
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
                if (value == 1f && clampedTarget == 1f) opened()
            }
            start()
        }
    }

    private var tips: com.custom.glassdiscover.start.Tips? = null

    private fun opened() {
        openOtherAppIfChosen()
        showTips()
    }

    /** For somebody new, once the feed stands still and nothing lies over it. */
    private fun showTips() {
        val root = rootView ?: return
        if (currentProgress < 0.99f || quick != null || next != null || game != null || ThemePreferences.getFeedSource(this).opensOtherApp || webViewController?.isReading == true || com.custom.glassdiscover.start.Tips.next(this) == null) return
        tabBarHider?.show(atOnce = true)
        (tips ?: com.custom.glassdiscover.start.Tips(root.context, root, targetOf = {
            when (it) {
                com.custom.glassdiscover.start.Tips.Tip.TABS -> tabBar
                com.custom.glassdiscover.start.Tips.Tip.ADD -> tabMine
                com.custom.glassdiscover.start.Tips.Tip.SETTINGS -> btnQuick
                else -> null
            }
        }, bottom = {
            // Above the note on an empty Discover, which has buttons of its own
            noCardsBanner?.takeIf { it.visibility == View.VISIBLE && it.height > 0 }?.let { root.height - it.top } ?: (barInsets.bottom + podcastRoom)
        }).also { tips = it }).show()
    }

    /** Once the cover is fully in, opens the Google app or the browser behind it. */
    private fun openOtherAppIfChosen() {
        val source = ThemePreferences.getFeedSource(this)
        if (!source.opensOtherApp) return
        reopenOnResume = false
        if (mainHandler.hasCallbacks(coverTimeout)) return // already opening
        if (FeedOpener.intentFor(this, source) != null) {
            leave(returns = false) { FeedOpener.open(it, source) }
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
            mainHandler.removeCallbacks(goToFirstTab)
            if (visible) Modes.hold(modeNow)
            if (!visible) {
                if (!reopenOnResume) {
                    Modes.release()
                    if (Modes.now(this) != modeNow) mainHandler.postDelayed(modeTurn, FIRST_TAB_MS)
                }
                quick?.close(atOnce = true)
                next?.close(atOnce = true)
                tips?.hide()
                mainHandler.postDelayed(goToFirstTab, FIRST_TAB_MS)
            }
            if (visible) tabBarHider?.show(atOnce = true) else com.custom.glassdiscover.theme.Backup.keepUp(this)
            if (visible) webViewController?.lookForNews()
            if (visible) {
                updatedNow = false
                showUpdateNotice()
                Updates.check(this) { mainHandler.post { showUpdateNotice() } }
            }
            webViewController?.shown(visible)
            fall?.awake = visible
            if (visible) openedAt = android.os.SystemClock.elapsedRealtime()
            else {
                game?.pause()
                if (openedAt > 0) webViewController?.feedWasOpen(android.os.SystemClock.elapsedRealtime() - openedAt)
                openedAt = 0
            }
            shake?.awake = visible
            if (visible && refreshWhenShown) {
                refreshWhenShown = false
                webViewController?.refreshStories(byHand = false)
            }
        }
        // Swiping away Google's settings counts as leaving them
        if (!visible) swipeRefreshLayout?.rest()
        if (!visible && webViewController?.inGoogleSettings == true) reloadFeed(byHand = true)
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
                applyOverlayThemeColors()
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
        barAway = false
        barWasAway = false

        if (destroyWebView) {
            next?.close(atOnce = true)
            closeGame()
            webViewController?.destroy()
            webViewController = null
            rootView = null
            statusScrim = null
            navScrim = null
            tabBar = null
            tabBarHider = null
            topButton = null
            tabDiscover = null
            tabNews = null
            tabMine = null
            tabWeather = null
            btnQuick = null
            podcast?.stop()
            podcast = null
            fall?.awake = false
            shake?.awake = false
            shake = null
            fall = null
            quick = null
            mainHandler.removeCallbacks(goToFirstTab)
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
        private const val FIRST_TAB_MS = 600L
        private const val TAB_HEIGHT_DP = 44
        private const val SPINNER_AFTER_MS = 350L
        private const val DOORWAY_TIMEOUT_MS = 1_200L
        private const val NO_LAUNCHER_MS = 1_500L
        private const val COVER_TIMEOUT_MS = 2_500L
        private const val EMPTY_FEED_RETRY_MS = 60_000L
    }
}
