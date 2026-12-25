package com.custom.glassdiscover.web

import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.View
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import com.custom.glassdiscover.BuildConfig
import com.custom.glassdiscover.compat.PullToRefreshLayout
import com.custom.glassdiscover.diagnostics.OverlayDiagnostics
import com.custom.glassdiscover.theme.FeedOptions
import com.custom.glassdiscover.theme.FeedSource
import com.custom.glassdiscover.theme.ThemePreferences

/** What the page and a tab bar that lies over it tell each other. */
interface TabBarRoom {
    /** Height in pixels of the room that the page must keep free at its top, or 0 for none. */
    fun height(): Int

    /** The page keeps that room free, or could not make it. */
    fun onRoom(ready: Boolean)
    fun onScrolled(place: Int)
    fun onTyping(typing: Boolean)
}

/**
 * Shared WebView configuration and lifecycle controller used by both
 * MainActivity (for first-time Google sign-in & preview) and DiscoverOverlayService.
 */
class DiscoverWebViewController(
    private val context: Context,
    val webView: WebView,
    private val swipeRefreshLayout: PullToRefreshLayout? = null,
    var glassThemeEnabled: Boolean = true,
    private val onOpeningExternalArticle: (() -> Unit)? = null,
    private val onPageStateChanged: ((url: String?, isLoading: Boolean) -> Unit)? = null,
    private val onFeedReadyChanged: ((ready: Boolean) -> Unit)? = null,
    private val onDiscoverCardCountChanged: ((count: Int) -> Unit)? = null,
    private val tabBar: TabBarRoom? = null
) {

    private val glassScript: String by lazy {
        context.assets.open(GLASS_SCRIPT_ASSET).bufferedReader().use { it.readText() }
    }
    private val newsEnhanceScript: String by lazy {
        context.assets.open(NEWS_ENHANCE_SCRIPT_ASSET).bufferedReader().use { it.readText() }
    }
    private val blackScript: String by lazy {
        context.assets.open(BLACK_SCRIPT_ASSET).bufferedReader().use { it.readText() }
    }
    private val toolsScript: String by lazy {
        context.assets.open(TOOLS_SCRIPT_ASSET).bufferedReader().use { it.readText() }
    }
    private val sharedScript: String by lazy {
        context.assets.open(SHARED_SCRIPT_ASSET).bufferedReader().use { it.readText() }
    }
    private val moreScript: String by lazy {
        context.assets.open("feed_more.js").bufferedReader().use { it.readText() }
    }
    private val barScript: String by lazy {
        context.assets.open("feed_bar.js").bufferedReader().use { it.readText() }
    }
    private val moreStories = MoreStories(context, webView)

    fun tellTabBarShown(shown: Boolean) {
        webView.evaluateJavascript("window.__feedBar && window.__feedBar.shown($shown)", null)
    }

    /** Asked for by the page near its end. The answer goes back to the page, which adds it below. */
    private fun loadMoreStories(knownStyles: String?) {
        if (inGoogleSettings || !shouldInjectGlassTheme(webView.url)) return
        moreStories.load(FeedOpener.googleUrl(DISCOVER_FEED_URL), knownStyles.orEmpty()) { batch ->
            webView.evaluateJavascript("window.__feedMore && window.__feedMore.receive(${batch ?: "null"})", null)
        }
    }

    private val sharer = StorySharer(context) { onOpeningExternalArticle?.invoke() }
    private var lastShareMs = 0L

    /** A press of the share button on a story. The page's words are only passed to the share menu. */
    fun shareStory(title: String?, link: String?) {
        val now = android.os.SystemClock.elapsedRealtime()
        if (now - lastShareMs < 800L || !isStoryPage(webView.url)) return
        val uri = link?.let(Uri::parse) ?: return
        if (uri.scheme != "https" && uri.scheme != "http") return
        lastShareMs = now
        sharer.share(title.orEmpty().trim().take(300), unwrapGoogleRedirect(uri) ?: uri)
    }

    private fun isStoryPage(url: String?): Boolean =
        !inGoogleSettings && (shouldInjectGlassTheme(url) || shouldInjectNewsEnhance(url))

    private val settingsScript: String by lazy {
        context.assets.open(SETTINGS_SCRIPT_ASSET).bufferedReader().use { it.readText() }
    }

    /** True while Google's own settings pages are open. They stay in this web view, untouched. */
    var inGoogleSettings = false
        private set

    private val readyFallbackRunnable = Runnable { onFeedReadyChanged?.invoke(true) }

    /** True while a box inside the page, rather than the page itself, is scrolled down. */
    private var scrolledInside = false

    /** True while such a box can still scroll further down. */
    private var moreInside = false

    /** Why the next page load happens, for Copy Diagnostics. */
    var loadReason: String? = null

    @Volatile
    private var horizontalZones: List<Pair<Int, Int>> = emptyList()

    fun isYInHorizontalZone(rawY: Float): Boolean {
        val zones = horizontalZones
        if (zones.isEmpty()) return false
        val loc = IntArray(2)
        webView.getLocationOnScreen(loc)
        val localY = rawY - loc[1]
        return zones.any { (top, bottom) -> localY >= top && localY <= bottom }
    }

    private inner class GlassJsBridge {
        @JavascriptInterface
        fun loadMore(knownStyles: String?) {
            webView.post { loadMoreStories(knownStyles) }
        }

        @JavascriptInterface
        fun setScrolledInside(above: Boolean, below: Boolean) {
            webView.post {
                scrolledInside = above
                moreInside = below
            }
        }

        @JavascriptInterface
        fun setBarRoom(ready: Boolean) {
            webView.post { if (isStoryPage(webView.url)) tabBar?.onRoom(ready) }
        }

        /** For pages whose stories scroll in a box: its place, in pixels of the screen. */
        @JavascriptInterface
        fun boxScrolledTo(place: Int) {
            webView.post { tabBar?.onScrolled(place) }
        }

        @JavascriptInterface
        fun setTyping(typing: Boolean) {
            webView.post { tabBar?.onTyping(typing) }
        }

        @JavascriptInterface
        fun share(title: String?, link: String?) {
            webView.post { shareStory(title, link) }
        }

        @JavascriptInterface
        fun setHidden(entry: String?, hide: Boolean) {
            webView.post { if (isStoryPage(webView.url)) FeedOptions.changeHidden(context, entry.orEmpty(), hide) }
        }

        @JavascriptInterface
        fun setHorizontalZones(json: String?) {
            if (json.isNullOrBlank()) {
                horizontalZones = emptyList()
                return
            }
            val parsed = mutableListOf<Pair<Int, Int>>()
            try {
                val arr = org.json.JSONArray(json)
                for (i in 0 until arr.length()) {
                    val pair = arr.optJSONArray(i) ?: continue
                    if (pair.length() >= 2) {
                        parsed.add(pair.getInt(0) to pair.getInt(1))
                    }
                }
            } catch (_: Exception) {
                // Ignore malformed payload
            }
            horizontalZones = parsed
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    fun configure() {
        if (BuildConfig.DEBUG) {
            WebView.setWebContentsDebuggingEnabled(true)
        }
        val cookieManager = CookieManager.getInstance()
        cookieManager.setAcceptCookie(true)
        cookieManager.setAcceptThirdPartyCookies(webView, true)

        webView.setBackgroundColor(if (ThemePreferences.isDarkResolved(context)) Color.BLACK else Color.WHITE)
        webView.setLayerType(View.LAYER_TYPE_HARDWARE, null)
        webView.isVerticalScrollBarEnabled = false
        webView.isHorizontalScrollBarEnabled = false
        webView.overScrollMode = View.OVER_SCROLL_NEVER

        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            useWideViewPort = true
            loadWithOverviewMode = true
            loadsImagesAutomatically = true
            setSupportZoom(false)
            builtInZoomControls = false
            displayZoomControls = false
            mediaPlaybackRequiresUserGesture = true
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            cacheMode = WebSettings.LOAD_DEFAULT
            userAgentString = buildMobileChromeUserAgent(context)
        }

        webView.addJavascriptInterface(GlassJsBridge(), "GlassBridge")

        applyWebViewTheme()
        applySwipeRefreshColors()
        swipeRefreshLayout?.apply {
            setPage(
                webView,
                up = { webView.scrollY > 0 || scrolledInside },
                down = { webView.canScrollVertically(1) || moreInside },
                spring = { FeedOptions.animate(context) && !inGoogleSettings }
            )
            setOnRefreshListener {
                loadReason = "pulled down"
                loadFeed()
            }
        }

        webView.setOnScrollChangeListener { _, _, scrollY, _, _ ->
            swipeRefreshLayout?.isEnabled = (scrollY == 0)
            swipeRefreshLayout?.onPageScrolled(scrollY)
            tabBar?.onScrolled(scrollY)
        }

        webView.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                val url = view?.url
                if (newProgress >= 80) {
                    if (shouldInjectGlassTheme(url)) {
                        injectGlassTheme()
                    } else if (shouldInjectNewsEnhance(url)) {
                        injectNewsEnhance()
                    }
                }
            }

            override fun onConsoleMessage(consoleMessage: android.webkit.ConsoleMessage?): Boolean {
                val msg = consoleMessage?.message()
                if (msg?.startsWith("[FeedMore] ") == true) {
                    OverlayDiagnostics.recordMoreStories(context, msg.substringAfter("] "))
                }
                if (msg?.startsWith("[FeedSettings] discover=") == true && inGoogleSettings) {
                    val state = msg.substringAfter("discover=")
                    if (state in listOf("on", "off", "not offered")) {
                        OverlayDiagnostics.recordDiscoverSwitch(context, state)
                    }
                }
                if (msg?.startsWith("[GlassDiscover]") == true) {
                    if (BuildConfig.DEBUG) {
                        android.util.Log.d("GlassDiscoverDOM", msg)
                    }
                    when {
                        msg.contains("RELOADING") -> {
                            loadReason = "theme"
                            webView.removeCallbacks(readyFallbackRunnable)
                            onFeedReadyChanged?.invoke(false)
                        }
                        msg.contains("READY") -> {
                            webView.removeCallbacks(readyFallbackRunnable)
                            onFeedReadyChanged?.invoke(true)
                        }
                        msg.contains("shared=") -> OverlayDiagnostics.recordStoryTools(context, msg.substringAfter("] "))
                        msg.contains("visible=") -> {
                            val match = VISIBLE_CARDS_REGEX.find(msg)
                            val count = match?.groupValues?.getOrNull(1)?.toIntOrNull()
                            if (count != null) {
                                OverlayDiagnostics.recordDiscoverCardCount(context, count)
                                onDiscoverCardCountChanged?.invoke(count)
                            }
                        }
                    }
                }
                return super.onConsoleMessage(consoleMessage)
            }
        }

        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(
                view: WebView,
                request: WebResourceRequest
            ): Boolean {
                val uri = request.url ?: return false
                val scheme = uri.scheme?.lowercase() ?: return false

                if (scheme != "http" && scheme != "https") {
                    return tryLaunchExternalIntent(uri)
                }

                if (shouldKeepInWebView(uri)) {
                    return false
                }

                // Unwrap Google /url?q=... redirect links so Custom Tabs opens the final article directly
                val targetUri = unwrapGoogleRedirect(uri) ?: uri
                // Notify host (overlay service) so pressing Back from the article restores the feed
                onOpeningExternalArticle?.invoke()
                // External news articles and third-party sites open in Chrome Custom Tabs
                openInCustomTab(targetUri)
                return true
            }

            override fun onPageStarted(view: WebView, url: String?, favicon: android.graphics.Bitmap?) {
                super.onPageStarted(view, url, favicon)
                horizontalZones = emptyList()
                scrolledInside = false
                moreInside = false
                tabBar?.onRoom(false)
                swipeRefreshLayout?.rest()
                moreStories.stop()
                if (shouldInjectGlassTheme(url) || shouldInjectNewsEnhance(url)) {
                    OverlayDiagnostics.recordLoad(context, loadReason ?: "the page itself")
                }
                loadReason = null
                if (inGoogleSettings && shouldInjectGlassTheme(url)) {
                    // Google's own link back to its home page: this is the feed again
                    inGoogleSettings = false
                    applyWebViewTheme()
                }
                view.removeCallbacks(readyFallbackRunnable)
                if (shouldInjectGlassTheme(url) || shouldInjectNewsEnhance(url)) {
                    onFeedReadyChanged?.invoke(false)
                } else {
                    onFeedReadyChanged?.invoke(true)
                }
            }

            override fun onPageFinished(view: WebView, url: String?) {
                super.onPageFinished(view, url)
                CookieManager.getInstance().flush()
                swipeRefreshLayout?.isRefreshing = false
                OverlayDiagnostics.recordPage(context, url)
                view.evaluateJavascript("document.documentElement.lang") {
                    OverlayDiagnostics.recordPageLanguage(context, it)
                }
                if (inGoogleSettings) view.evaluateJavascript(settingsScript, null)
                if (shouldInjectGlassTheme(url)) {
                    injectGlassTheme()
                    // Safety fallback so an unexpected markup change never leaves the feed covered
                    view.removeCallbacks(readyFallbackRunnable)
                    view.postDelayed(readyFallbackRunnable, 2200L)
                } else {
                    if (shouldInjectNewsEnhance(url)) {
                        injectNewsEnhance()
                    }
                    view.removeCallbacks(readyFallbackRunnable)
                    onFeedReadyChanged?.invoke(true)
                }
                onPageStateChanged?.invoke(url, false)
            }

            override fun onPageCommitVisible(view: WebView, url: String?) {
                super.onPageCommitVisible(view, url)
                if (shouldInjectGlassTheme(url)) {
                    injectGlassTheme()
                } else if (shouldInjectNewsEnhance(url)) {
                    injectNewsEnhance()
                }
                onPageStateChanged?.invoke(url, true)
            }
        }
    }

    fun applyWebViewTheme() {
        val isDark = ThemePreferences.isDarkResolved(context)
        webView.setBackgroundColor(Color.parseColor(if (isDark) "#000000" else "#FFFFFF"))
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            webView.settings.isAlgorithmicDarkeningAllowed = isDark
        }
    }

    fun applySwipeRefreshColors() {
        val isDark = ThemePreferences.isDarkResolved(context)
        swipeRefreshLayout?.apply {
            setColors(
                spinnerColor = Color.parseColor(if (isDark) "#E8EAED" else "#202124"),
                badgeColor = Color.parseColor(if (isDark) "#141414" else "#FFFFFF")
            )
        }
    }

    fun loadFeed() {
        webView.addJavascriptInterface(GlassJsBridge(), "GlassBridge")

        inGoogleSettings = false
        applyWebViewTheme()
        applySwipeRefreshColors()
        webView.settings.textZoom = FeedOptions.textZoom(context)
        val source = ThemePreferences.getFeedSource(context)
        if (source.opensOtherApp) {
            // The panel is only a black cover here, so it needs no page
            onFeedReadyChanged?.invoke(false)
            webView.loadUrl("about:blank")
        } else if (source == FeedSource.NEWS) {
            webView.removeCallbacks(readyFallbackRunnable)
            onFeedReadyChanged?.invoke(false)
            webView.loadUrl(GOOGLE_NEWS_URL)
        } else {
            onFeedReadyChanged?.invoke(false)
            webView.loadUrl(FeedOpener.googleUrl(DISCOVER_FEED_URL), FeedOpener.languageHeaders())
        }
    }

    fun loadDiscoverPreferences() {
        applySwipeRefreshColors()
        webView.removeCallbacks(readyFallbackRunnable)
        onFeedReadyChanged?.invoke(true)
        inGoogleSettings = true
        webView.settings.textZoom = 100
        // Show Google's page exactly as Google draws it, so its switches are easy to read
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            webView.settings.isAlgorithmicDarkeningAllowed = false
        }
        webView.setBackgroundColor(Color.WHITE)
        webView.loadUrl(FeedOpener.googleUrl(GOOGLE_PREFERENCES_URL), FeedOpener.languageHeaders())
    }

    fun loadSignIn() {
        webView.removeCallbacks(readyFallbackRunnable)
        onFeedReadyChanged?.invoke(true)
        inGoogleSettings = false
        webView.loadUrl(GOOGLE_SIGN_IN_URL)
    }

    /** Must run first, so the page is already black when the cover is lifted. */
    private fun injectBlackTheme() {
        if (!ThemePreferences.isDarkResolved(context)) return
        webView.evaluateJavascript("window.__feedBlack = true;\n$blackScript", null)
    }

    fun injectGlassTheme() {
        if (!glassThemeEnabled || ThemePreferences.getFeedSource(context) != FeedSource.DISCOVER) return
        injectBlackTheme()
        val desired = if (ThemePreferences.isDarkResolved(context)) "dark" else "light"
        webView.evaluateJavascript("window.__glassDesiredTheme = '$desired';\nwindow.__feedOptions = ${FeedOptions.forPage(context)};\n$sharedScript\n$moreScript\n$glassScript\n$toolsScript\nwindow.__feedBarPx = ${tabBar?.height() ?: 0};\n$barScript", null)
    }

    fun injectNewsEnhance() {
        if (ThemePreferences.getFeedSource(context) != FeedSource.NEWS) return
        injectBlackTheme()
        webView.evaluateJavascript("window.__feedOptions = ${FeedOptions.forPage(context)};\n$sharedScript\n$newsEnhanceScript\n$toolsScript\nwindow.__feedBarPx = ${tabBar?.height() ?: 0};\n$barScript", null)
    }

    private fun shouldInjectNewsEnhance(url: String?): Boolean {
        if (url.isNullOrBlank() || ThemePreferences.getFeedSource(context) != FeedSource.NEWS) return false
        val host = Uri.parse(url).host?.lowercase() ?: return false
        return isGoogleNewsHost(host)
    }

    fun canGoBackInsideFeed(): Boolean {
        if (!webView.canGoBack()) return false
        val currentUri = webView.url?.let(Uri::parse) ?: return false
        val host = currentUri.host?.lowercase() ?: return false
        if (isAuthOrAccountHost(host)) return true
        if (isGoogleNewsHost(host)) return true
        if (isGoogleDomain(host)) {
            val path = currentUri.path.orEmpty().lowercase()
            // Google's search box opens over the page and marks that in the address
            if (!currentUri.fragment.isNullOrEmpty() && shouldInjectGlassTheme(currentUri.toString())) return true
            return path.startsWith("/preferences") || path.startsWith("/settings")
        }
        return false
    }

    fun flushCookies() {
        CookieManager.getInstance().flush()
    }

    fun hasGoogleSessionCookie(): Boolean {
        return OverlayDiagnostics.hasGoogleSession()
    }

    fun destroy() {
        flushCookies()
        sharer.stop()
        moreStories.stop()
        webView.stopLoading()
        webView.destroy()
    }

    private fun shouldInjectGlassTheme(url: String?): Boolean {
        if (!glassThemeEnabled || url.isNullOrBlank()) return false
        if (ThemePreferences.getFeedSource(context) != FeedSource.DISCOVER) return false
        val uri = Uri.parse(url)
        val host = uri.host?.lowercase() ?: return false
        if (isAuthOrAccountHost(host) || isGoogleNewsHost(host)) return false
        val path = uri.path.orEmpty().lowercase()
        return isGoogleDomain(host) && (path.isEmpty() || path == "/" || path.startsWith("/webhp"))
    }

    private fun shouldKeepInWebView(uri: Uri): Boolean {
        val host = uri.host?.lowercase() ?: return false
        val path = uri.path.orEmpty().lowercase()

        // Always keep Google authentication, regional consent, and account flows inside the WebView
        if (isAuthOrAccountHost(host)) return true

        // In standard Google News mode, keep News browsing pages inside WebView,
        // while opening article links (/articles/, /read/, /rss/articles/) in Custom Tabs.
        if (isGoogleNewsHost(host)) {
            if (path.startsWith("/read/") || path.startsWith("/articles/") || path.startsWith("/rss/articles/")) {
                return false
            }
            return true
        }

        // Keep the main Google homepage / Discover feed itself inside the WebView
        if (isGoogleDomain(host)) {
            if (path.isEmpty() || path == "/" || path.startsWith("/webhp") || path.startsWith("/servicelogin")) {
                return true
            }
            // Google redirect URLs (/url?...) pointing to external articles should go to Custom Tabs
            if (path == "/url") {
                return false
            }
            // Google's settings can move between addresses; all of them must stay here, because
            // a switch changed in another browser has no effect on this web view
            if (inGoogleSettings) return true
            // Keep Discover card menus/preferences and dark-theme /setprefs toggle inside the WebView
            if (path.startsWith("/preferences") || path.startsWith("/settings") || path.startsWith("/setprefs")) {
                return true
            }
            // Other Google news/article links open in Custom Tabs for full browser UX
            return false
        }

        // Non-Google links (news articles, external publishers) open in Chrome Custom Tabs
        return false
    }

    private fun unwrapGoogleRedirect(uri: Uri): Uri? {
        val host = uri.host?.lowercase() ?: return null
        if (!isGoogleDomain(host) || uri.path?.lowercase() != "/url") return null
        val target = uri.getQueryParameter("q") ?: uri.getQueryParameter("url") ?: return null
        return runCatching { Uri.parse(target) }.getOrNull()
            ?.takeIf { it.scheme?.lowercase() == "https" || it.scheme?.lowercase() == "http" }
    }

    private fun isAuthOrAccountHost(host: String?): Boolean {
        if (host.isNullOrBlank()) return false
        val h = host.lowercase()
        return h == "accounts.google.com" ||
            h.endsWith(".accounts.google.com") ||
            h == "myaccount.google.com" ||
            h == "accounts.youtube.com" ||
            h == "consent.google.com" ||
            // Regional sign-in hop, for example accounts.google.co.jp
            (h.startsWith("accounts.") && isGoogleDomain(h.removePrefix("accounts."))) ||
            (h.startsWith("consent.") && isGoogleDomain(h.removePrefix("consent."))) ||
            h == "consent.youtube.com" ||
            h == "gds.google.com" ||
            h == "oauth2.googleapis.com"
    }

    private fun isGoogleNewsHost(host: String): Boolean {
        return host == "news.google.com" || host.endsWith(".news.google.com")
    }

    private fun isGoogleDomain(host: String): Boolean {
        return host == "www.google.com" ||
            host == "google.com" ||
            host == "m.google.com" ||
            host.matches(Regex("^(www\\.)?google\\.((co|com)\\.)?[a-z]{2}$"))
    }

    private fun openInCustomTab(uri: Uri) {
        try {
            val isDark = ThemePreferences.isDarkResolved(context)
            val barColor = Color.parseColor(if (isDark) "#000000" else "#FFFFFF")
            // Plain-intent form of a Chrome Custom Tab, so no AndroidX library is needed
            val intent = Intent(Intent.ACTION_VIEW, uri).apply {
                putExtras(Bundle().apply { putBinder("android.support.customtabs.extra.SESSION", null) })
                putExtra("android.support.customtabs.extra.TOOLBAR_COLOR", barColor)
                putExtra("android.support.customtabs.extra.TITLE_VISIBILITY", 1)
                putExtra("androidx.browser.customtabs.extra.NAVIGATION_BAR_COLOR", barColor)
                putExtra("androidx.browser.customtabs.extra.COLOR_SCHEME", if (isDark) 2 else 1)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                // Search results go to the browser, not to an app that claims Google's links
                if (isGoogleDomain(uri.host?.lowercase().orEmpty())) {
                    FeedOpener.browserPackage(context)?.let { setPackage(it) }
                }
            }
            context.startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            tryLaunchExternalIntent(uri)
        }
    }

    private fun tryLaunchExternalIntent(uri: Uri): Boolean {
        return try {
            val intent = Intent(Intent.ACTION_VIEW, uri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }

    companion object {
        const val DISCOVER_FEED_URL = "https://www.google.com/"
        const val GOOGLE_NEWS_URL = "https://news.google.com"
        const val GOOGLE_PREFERENCES_URL = "https://www.google.com/preferences#tabVal=1" // "Other settings"
        const val GOOGLE_SIGN_IN_URL = "https://accounts.google.com/ServiceLogin?continue=https://www.google.com"
        const val GLASS_SCRIPT_ASSET = "glass_theme.js"
        const val SHARED_SCRIPT_ASSET = "feed_shared.js"
        const val TOOLS_SCRIPT_ASSET = "feed_tools.js"
        const val SETTINGS_SCRIPT_ASSET = "google_settings.js"
        const val BLACK_SCRIPT_ASSET = "black_theme.js"
        const val NEWS_ENHANCE_SCRIPT_ASSET = "news_enhance.js"
        private const val FALLBACK_CHROME_MAJOR = "131"
        private val CHROME_MAJOR_REGEX = Regex("""Chrome/(\d+)""")
        private val VISIBLE_CARDS_REGEX = Regex("""visible=(\d+)""")

        /**
         * Derives a standard reduced mobile Chrome User-Agent matching the device's
         * installed WebView major version so User-Agent stays aligned with Sec-CH-UA headers.
         */
        fun buildMobileChromeUserAgent(context: Context): String {
            val defaultUa = runCatching { WebSettings.getDefaultUserAgent(context) }.getOrNull().orEmpty()
            val major = CHROME_MAJOR_REGEX.find(defaultUa)?.groupValues?.getOrNull(1)
                ?: FALLBACK_CHROME_MAJOR
            return "Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/$major.0.0.0 Mobile Safari/537.36"
        }
    }
}
