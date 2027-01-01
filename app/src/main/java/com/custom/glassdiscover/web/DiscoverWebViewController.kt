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
import com.custom.glassdiscover.mine.MyFeed
import com.custom.glassdiscover.mine.Offline
import com.custom.glassdiscover.mine.ReadLater
import com.custom.glassdiscover.mine.ReadStories
import com.custom.glassdiscover.mine.YouTube
import com.custom.glassdiscover.watch.InlineVideo
import com.custom.glassdiscover.watch.VideoPanel
import com.custom.glassdiscover.watch.WatchNext
import com.custom.glassdiscover.read.ReaderPanel
import com.custom.glassdiscover.theme.FeedOptions
import com.custom.glassdiscover.theme.FeedSource
import com.custom.glassdiscover.theme.Looks
import com.custom.glassdiscover.theme.ThemePreferences

/** What the page and a tab bar that lies over it tell each other. */
interface TabBarRoom {
    /** Height in pixels of the room that the page must keep free at its top, or 0 for none. */
    fun height(): Int

    /** How much of it the status bar takes, which never goes away, and the same at the bottom. Usually 0. */
    fun top(): Int = 0
    fun bottom(): Int = 0

    /** One of the names in Edge, for what the page itself has to draw there. */
    fun edge(): String = ""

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
    /** Takes the person to another app without the home screen in between. Without it, the app opens right from here. */
    private val leave: ((go: (Context) -> Boolean) -> Unit)? = null,
    private val onPageStateChanged: ((url: String?, isLoading: Boolean) -> Unit)? = null,
    private val onFeedReadyChanged: ((ready: Boolean) -> Unit)? = null,
    private val onDiscoverCardCountChanged: ((count: Int) -> Unit)? = null,
    /** Google's page has had its time, which is longer on a slow connection, and there are no stories. */
    private val onNoStories: (() -> Unit)? = null,
    private val tabBar: TabBarRoom? = null,
    private val onWeather: (() -> Unit)? = null,
    /** The page's process ended, so its web view can't be used any more. */
    private val onGone: (() -> Unit)? = null,
    /** Where the reading view opens. Without one, stories only open as web pages. */
    private val readerHost: android.view.ViewGroup? = null,
    private val readerInsets: () -> IntArray = { IntArray(4) },
    /** How much of the feed's top a playing video takes. */
    private val onVideoRoom: ((Int) -> Unit)? = null,
    /** The reading view asks for the phone's status bar to go, or to come back. */
    private val onStatusBar: ((Boolean) -> Unit)? = null,
    /** The list of what My radio plays next. */
    private val onUpNext: (() -> Unit)? = null,
    /** Google's sign-in page wants to open, and the person hasn't read yet what that means in this version. */
    private val onSignIn: (() -> Unit)? = null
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

    private val mineScript: String by lazy {
        context.assets.open("my_feed.js").bufferedReader().use { it.readText() }
    }
    private var myFeed: MyFeed? = null
    private fun mine(): MyFeed = myFeed ?: MyFeed(
        context,
        runInPage = { if (MyFeed.isPage(webView.url)) webView.evaluateJavascript(it, null) },
        onDone = { if (MyFeed.isPage(webView.url)) swipeRefreshLayout?.isRefreshing = false },
        onWeather = { onWeather?.invoke() },
        onSetup = { step ->
            leaveTo { from -> runCatching { from.startActivity(Intent(from, com.custom.glassdiscover.MainActivity::class.java).putExtra("go", step).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess }
        },
        onOpen = { what -> leaveTo { from -> runCatching { from.startActivity(what) }.isSuccess } }
    ).also { myFeed = it }

    private val searchScript: String by lazy {
        context.assets.open("feed_search.js").bufferedReader().use { it.readText() }
    }
    private val laterScript: String by lazy {
        context.assets.open("read_later.js").bufferedReader().use { it.readText() }
    }

    private fun isLater() = ThemePreferences.getFeedSource(context) == FeedSource.LATER
    private fun isMine() = ThemePreferences.getFeedSource(context) == FeedSource.MINE

    /** For the top bar: what to show, and the town for TalkBack. */
    fun weatherGlance(): Pair<String, String>? = mine().weather.let { w -> w.glance()?.let { it to w.townName() } }

    fun falling(): Pair<Boolean, Int>? = mine().weather.falling()
    fun townName(): String = mine().weather.townName()
    fun feedWasOpen(ms: Long) = mine().recap.open(ms)

    /** For the hidden game: what the stories on this page are and where they stand, and a picture of the page. */
    fun gameStories(then: (List<com.custom.glassdiscover.play.PlayView.Story>, android.graphics.Bitmap?) -> Unit) {
        if (isReading || !isStoryPage(webView.url)) return
        webView.evaluateJavascript("window.__feedTargets ? window.__feedTargets() : null") { answer ->
            val all = runCatching { org.json.JSONArray(answer) }.getOrDefault(org.json.JSONArray())
            val dense = webView.resources.displayMetrics.density
            val found = (0 until minOf(all.length(), 40)).mapNotNull { all.optJSONObject(it) }.mapNotNull { one ->
                val title = one.optString("t").trim().take(200)
                val at = one.optJSONArray("at")?.let { a -> FloatArray(4) { i -> a.optDouble(i, 0.0).toFloat() * dense } }?.takeIf { it.all(Float::isFinite) && it[2] > 0 && it[3] > 0 }
                if (title.isEmpty()) null else com.custom.glassdiscover.play.PlayView.Story(title, one.optString("s").trim().take(60), at)
            }
            if (found.isEmpty()) return@evaluateJavascript
            inline?.hide()
            video?.pause()
            then(found, pageNow())
        }
    }

    /** The page as it is on the screen, at half its size. Null when it can't be drawn. */
    private fun pageNow(): android.graphics.Bitmap? = runCatching {
        android.graphics.Bitmap.createBitmap(webView.width / 2, webView.height / 2, android.graphics.Bitmap.Config.ARGB_8888).also {
            val canvas = android.graphics.Canvas(it)
            canvas.scale(0.5f, 0.5f)
            canvas.translate(-webView.scrollX.toFloat(), -webView.scrollY.toFloat())
            webView.draw(canvas)
        }
    }.getOrNull()

    fun gameOver() = lookForVideo()

    /** Goes to a story that wasn't opened yet, somewhere on this tab. Not over an article or a video. */
    fun surprise(then: (Boolean) -> Unit) {
        if (isReading || video?.isOpen == true || !isStoryPage(webView.url)) return
        webView.evaluateJavascript("window.__feedSurprise ? window.__feedSurprise() : false") { then(it == "true") }
    }

    val isReading get() = panel?.isOpen == true
    /** Swipes to the side go to the next story, or belong to a picture on the whole screen. */
    val readerHolds get() = panel?.holdsSwipes == true

    /** Opens the forecast on the My feed tab, which the caller has chosen. */
    fun showForecast() {
        if (MyFeed.isPage(webView.url)) mine().forecast() else mine().openForecast = true
    }

    /** The feed was opened again with its page still there. */
    fun lookForNews() {
        mine().refreshWeather()
        if (isMine() && MyFeed.isPage(webView.url)) mine().run { refreshIfOld(); lookAtWidgets() }
    }

    private fun injectMyFeed() {
        val dark = ThemePreferences.isDarkResolved(context)
        webView.evaluateJavascript("window.__feedBlack = $dark;\nwindow.__feedLook = ${Looks.forPage(context)};\nwindow.__feedOptions = ${FeedOptions.forPage(context)};\n$sharedScript\n$searchScript\n$mineScript\n$toolsScript\n${roomForPage()}\n$barScript\n${placeForPage()}", null)
        mine().opened()
    }

    // ---- read later and the reading view ------------------------------------------------------

    private val readLater = ReadLater(context)
    private val readStories = ReadStories(context)
    private fun hasSearch(url: String?) = (isMine() && MyFeed.isPage(url)) || (isLater() && MyFeed.isLater(url))
    private val hiddenStories = ReadStories.hidden(context)
    private val saveFinder = ArticleFinder(context)
    private val readFinder = ArticleFinder(context)
    private var panel: ReaderPanel? = null
    private fun reader(): ReaderPanel? = panel ?: readerHost?.let { host ->
        ReaderPanel(
            context, host, readerInsets,
            openPage = { openStoryPage(it) },
            share = { title, link -> sharer.share(title, Uri.parse(link)) },
            leaveTo = { leaveTo(it) },
            beside = ::beside,
            statusBar = { onStatusBar?.invoke(it) },
            openBeside = { readText(it, Uri.parse(it.url), reader() ?: return@ReaderPanel, stay = true) },
            later = { story, on ->
                save(story, on)
                tellSaved()
            }
        ).also {
            panel = it
            it.told = ::tellPaid
        }
    }

    /** The locks on the open page follow what a site just said. */
    private fun tellPaid() {
        if (FeedOptions.get(context, FeedOptions.PAID) != 2) webView.evaluateJavascript("window.__feedPaid && window.__feedPaid(${com.custom.glassdiscover.read.Paid.forPage(context)})", null)
    }

    fun statusBarThere(now: Boolean) = panel?.barThere(now) ?: Unit
    fun showBars() = panel?.showBars() ?: Unit

    private fun openMarks() {
        val view = reader() ?: return
        video?.pause()
        inline?.hide()
        origin = ""
        view.openMarks()
    }

    private fun openMark(id: String) {
        val view = reader() ?: return
        video?.pause()
        inline?.hide()
        origin = ""
        view.openMark(id)
    }

    // ---- in line for My radio ------------------------------------------------------------------

    /** Asked for one after the other, so they go in line that way, however long each takes to look up. */
    private val lining = ArrayDeque<Pair<ReaderPanel.Story, Boolean>>()

    private fun playNext(story: ReaderPanel.Story, on: Boolean) {
        // Videos have a line of their own, which the player at the top of the feed goes through
        WatchNext.item(story.title, story.source, story.url)?.let {
            val line = WatchNext(context)
            if (!on) line.remove(it.video.id) else if (video?.shows(it.video.id) == true) onQueue() else line.add(it)
            return
        }
        lining.add(story to on)
        if (lining.size == 1) lineUp()
    }

    private fun lineUp() {
        val (story, on) = lining.firstOrNull() ?: return
        val done = {
            lining.removeFirst()
            lineUp()
        }
        if (!on) {
            com.custom.glassdiscover.listen.Radio.remove(context, story.url)
            return done()
        }
        mine().episode(story.url) { found ->
            val episode = found ?: Offline(context).episode(story.url)
            val item = if (episode != null) com.custom.glassdiscover.listen.Radio.Item(episode.title, episode.show, story.url, episode.picture, episode)
            else com.custom.glassdiscover.listen.Radio.Item(story.title, story.source, story.url, story.image, null)
            // The one that plays now can't come next, and the button says so again
            if (!com.custom.glassdiscover.listen.Radio.add(context, item)) onQueue()
            done()
        }
    }

    private val onQueue: () -> Unit = {
        if (isStoryPage(webView.url)) webView.evaluateJavascript("window.__feedQueued && window.__feedQueued(${com.custom.glassdiscover.listen.UpNext.inLine(context)})", null)
    }

    private var video: VideoPanel? = null

    /** Plays it at the top of the feed. False when that can't be, or the person wants YouTube itself. */
    private fun watch(link: Uri): Boolean {
        val what = YouTube.video(link) ?: return false
        val host = readerHost ?: return false
        if (!FeedOptions.playsHere(context)) return false
        val player = video ?: VideoPanel(
            context, host, readerInsets,
            room = {
                onVideoRoom?.invoke(it)
                if (it == 0) lookForVideo()
            },
            openOutside = { openStoryPage(it) },
            share = { title, uri -> sharer.share(title, uri) }
        ).also { video = it }
        val small = inline
        if (small == null || !small.shows(what.id)) {
            small?.hide()
            player.play(what)
        } else small.place { at -> // goes on where it was, now with sound
            small.hide()
            player.play(YouTube.Video(what.id, what.tall, at))
        }
        return true
    }

    /** From the list of what is in line: this video now, and the others after it. */
    fun watchNow(item: WatchNext.Item) {
        val link = Uri.parse(item.link)
        com.custom.glassdiscover.listen.Playing.pause()
        if (watch(link)) return
        WatchNext(context).remove(item.video.id)
        openStoryPage(link)
    }

    /** An episode plays at the bottom of the feed. [otherwise] when it isn't one that My feed has. */
    private fun listen(link: String, otherwise: () -> Unit) {
        mine().episode(link) { found ->
            // One that was saved long ago may be gone from My feed
            val episode = found ?: Offline(context).episode(link) ?: return@episode otherwise()
            video?.pause()
            panel?.quiet()
            com.custom.glassdiscover.listen.Podcast.play(context, episode)
        }
    }

    private var inline: InlineVideo? = null

    private fun mayStartAlone() = visible && readerHost != null && isMine() && MyFeed.isPage(webView.url) &&
        video?.isOpen != true && panel?.isOpen != true && FeedOptions.startsAlone(context)

    /** The My feed page says where a video's picture is that came to rest in view, or that it left. */
    private fun videoInView(what: String) {
        if (what.isEmpty() || !mayStartAlone()) return inline?.hide(say = what.isNotEmpty()) ?: Unit
        val at = runCatching { org.json.JSONObject(what) }.getOrNull() ?: return
        val found = YouTube.video(Uri.parse(at.optString("url"))) ?: return
        val (x, y, w, h) = listOf("x", "y", "w", "h").map { at.optDouble(it, -1.0).let { n -> if (n.isNaN()) -1 else n.toInt() } }
        val screen = context.resources.displayMetrics
        val least = 200 * screen.density - 1 // YouTube asks for 200 at least
        if (x < 0 || y < 0 || w < least || h < least || w > screen.widthPixels || h > screen.heightPixels) return
        val player = inline ?: InlineVideo(
            context, webView,
            tell = { said, id -> if (MyFeed.isPage(webView.url)) webView.evaluateJavascript("window.__mineVideo && window.__mineVideo.$said('$id')", null) },
            openOutside = { openStoryPage(it) }
        ).also { inline = it }
        player.show(found, x, y, w, h)
    }

    private fun lookForVideo() {
        if (mayStartAlone()) webView.evaluateJavascript("window.__mineVideo && window.__mineVideo.look()", null)
    }

    /** For Back. False when no video was there. */
    fun closeVideo(): Boolean = video?.back() == true
    fun videoHolds(rawY: Float): Boolean = panel?.isOpen != true && video?.holds(rawY) == true

    /** False when no article was open. */
    fun closeReader(): Boolean {
        if (panel?.isOpen != true) return false
        if (panel?.back() == true) return true
        panel?.close()
        showLater()
        lookForVideo()
        return true
    }

    private fun injectLater() {
        val dark = ThemePreferences.isDarkResolved(context)
        // Its own list stays as it is: no hidden words here, and no button to hide a site
        val options = org.json.JSONObject(FeedOptions.forPage(context)).put("hidden", org.json.JSONArray()).put("breaks", org.json.JSONArray()).put("hideAds", false).put("small", true).put("hideButton", false).put("save", true)
        webView.evaluateJavascript("window.__feedBlack = $dark;\nwindow.__feedLook = ${Looks.forPage(context)};\nwindow.__feedOptions = $options;\n$sharedScript\n$searchScript\n$laterScript\n$toolsScript\n${roomForPage()}\n$barScript\n${placeForPage()}", null)
        showLater()
    }

    /** An episode that was heard in part isn't finished. */
    private fun heardInPart(item: ReadLater.Item): Boolean {
        val e = Offline(context).episode(item.url) ?: return false
        return com.custom.glassdiscover.listen.Podcast.episode?.url == e.url || com.custom.glassdiscover.listen.Heard(context).all()[e.url]?.let { !it.done && it.at > 0 } == true
    }

    private var book: com.custom.glassdiscover.read.Book? = null

    /** Read later as an e-book. The page asks, and hears how far it is. */
    private fun makeBook(what: String, told: org.json.JSONObject) {
        val it = book ?: com.custom.glassdiscover.read.Book(context).also { b -> book = b }
        fun say(how: org.json.JSONObject) { if (isLater() && MyFeed.isLater(webView.url)) webView.evaluateJavascript("window.__later && window.__later.book($how)", null) }
        fun go(to: Intent?) {
            if (to != null) leaveTo { from -> runCatching { from.startActivity(to) }.onFailure { say(org.json.JSONObject().put("step", "noapp")) }.isSuccess }
        }
        when (what) {
            "book" -> it.make(if (told.has("f")) told.optString("f") else null, told.optBoolean("new"), told.optBoolean("pics"), ::say)
            "bookStop" -> it.stop()
            "bookSend" -> go(it.sharing())
            "bookOpen" -> go(it.opening())
        }
    }

    private fun showLater() {
        if (!isLater() || !MyFeed.isLater(webView.url)) return
        readLater.cleanUp(context, ::heardInPart)
        webView.evaluateJavascript("window.__later && window.__later.show(${readLater.forPage(Offline(context).episodes())}, ${org.json.JSONArray(readLater.folders())})", null)
    }

    /** The bookmarks on the open page follow what the reading view saved or removed. */
    private fun tellSaved() {
        val all = org.json.JSONArray(readLater.list().flatMap { listOf(it.url, it.from) }.filter { it.isNotEmpty() })
        webView.evaluateJavascript("window.__feedSaved && window.__feedSaved($all)", null)
        showLater()
    }

    private fun save(story: ReaderPanel.Story, on: Boolean) {
        if (!on) return readLater.remove(story.url).also { Offline.soon(context) }
        if (!readLater.add(story.title, story.url, story.source, story.image)) return
        mine().recap.count("saved")
        com.custom.glassdiscover.start.Tips.did(com.custom.glassdiscover.start.Tips.Tip.SAVE)
        fun text(url: String) { reader()?.keepText(url) { showLater() } }
        val link = Uri.parse(story.url)
        if (!ArticleFinder.isGoogleNews(link)) return mine().episode(story.url) { found ->
            if (found == null) text(story.url)
            else if (FeedOptions.get(context, FeedOptions.OFF_EPISODES) != 3) Offline(context).want(found)
            Offline.soon(context)
            showLater()
        }
        saveFinder.find(link, ArticleFinder.TO_READ_MS) { article ->
            if (article == link || !readLater.has(story.url)) return@find
            readLater.found(story.url, article.toString())
            showLater()
            text(article.toString())
        }
    }

    /** What a page says about one of its stories. Null when that isn't a story on the web. */
    private fun storyOf(title: String?, link: String?, source: String?, image: String?): ReaderPanel.Story? {
        if (!isStoryPage(webView.url)) return null
        val uri = link?.takeIf { it.length < 3_000 }?.let(Uri::parse)?.let { unwrapGoogleRedirect(it) ?: it } ?: return null
        if (uri.scheme != "https" && uri.scheme != "http" || uri.host.isNullOrEmpty()) return null
        return ReaderPanel.Story(title.orEmpty().trim().take(300), uri.toString(), source.orEmpty().trim().take(80), image?.takeIf { it.startsWith("https://") && it.length < 3_000 }.orEmpty())
    }

    private fun isVideo(uri: Uri) = PageOpener.isVideo(uri)

    /** Who wrote the story that was tapped last, and when. The page says so just before it opens. */
    @Volatile private var tapped: Pair<String, Long>? = null

    /** The address of the open article as the page of the feed has it, to find the stories beside it. */
    private var origin = ""

    /** The article before or after the open one in the feed. With [go], the feed counts it as opened and scrolls to it. */
    private fun beside(step: Int, go: Boolean, then: (ReaderPanel.Story?) -> Unit) {
        if (origin.isEmpty() || !isStoryPage(webView.url)) return then(null)
        webView.evaluateJavascript("window.__feedBeside ? window.__feedBeside(${org.json.JSONObject.quote(origin)}, $step, $go) : ''") { answer ->
            val found = runCatching { org.json.JSONObject(org.json.JSONTokener(answer).nextValue() as String) }.getOrNull()
            val story = found?.let { storyOf(it.optString("t"), it.optString("u"), it.optString("s"), it.optString("i")) }
            if (story != null && go) origin = found.optString("u")
            then(story)
        }
    }

    /** The reading view, or the story's own page where there is nothing to read. */
    private fun read(story: ReaderPanel.Story, from: String = story.url) {
        origin = from
        val link = Uri.parse(story.url)
        val view = reader()
        if (view == null || isVideo(link)) {
            readLater.opened(story.url)
            showLater()
            return if (watch(link)) Unit else openStoryPage(link)
        }
        // Its site said so before, so there is nothing to wait for
        if (FeedOptions.isConnected(context) && view.goesToSite(story.url)) {
            readLater.opened(story.url)
            showLater()
            return openStoryPage(link)
        }
        if (mine().sites.everHeard() || Offline(context).episode(story.url) != null) listen(story.url) { readText(story, link, view) } else readText(story, link, view)
    }

    /** What the radio reads aloud, as text. The radio goes on. */
    fun showArticle(title: String, link: String, source: String, image: String) {
        val view = reader() ?: return openStoryPage(Uri.parse(link))
        origin = ""
        readText(ReaderPanel.Story(title, link, source, image), Uri.parse(link), view, stay = true)
    }

    /** On the way without a connection, a browser would only say so. The saved article opens here instead. */
    private fun readWithoutConnection(link: Uri): Boolean {
        if (FeedOptions.isConnected(context)) return false
        val url = link.toString()
        if (readLater.text(url) == null && Offline(context).text(url) == null) return false
        val view = reader() ?: return false
        origin = url
        readText(ReaderPanel.Story("", url, "", ""), link, view)
        return true
    }

    private val onSaved: () -> Unit = {
        if (isMine() && MyFeed.isPage(webView.url)) mine().savedMore()
        showLater()
    }

    private fun readText(story: ReaderPanel.Story, link: Uri, view: ReaderPanel, stay: Boolean = false) {
        video?.pause()
        inline?.hide()
        if (!ArticleFinder.isGoogleNews(link)) return view.open(story, stay = stay)
        readFinder.stop()
        // Saved earlier, and its address is known since then
        readLater.list().firstOrNull { it.from == story.url }?.let { return view.open(ReaderPanel.Story(story.title, it.url, story.source, story.image), stay = stay) }
        view.wait(story)
        // Without the article's own address the reading view says so, and Open page still leads there
        readFinder.find(link, if (FeedOptions.isConnected(context)) ArticleFinder.TO_READ_MS else ArticleFinder.SOON_MS) { article ->
            if (panel?.isWaitingFor(story.url) != true) return@find
            if (article != link) readLater.found(story.url, article.toString())
            view.open(ReaderPanel.Story(story.title, article.toString(), story.source, story.image), stay = stay)
        }
    }

    fun openStoryPage(link: Uri) {
        if (link.scheme != "https" && link.scheme != "http") return
        leaveTo { PageOpener.open(it, link) }
    }

    private fun openInFull(story: ReaderPanel.Story) {
        val link = Uri.parse(story.url)
        readLater.opened(story.url)
        showLater()
        leaveTo { PageOpener.inFullBrowser(it, link) || PageOpener.open(it, link) }
    }

    private fun leaveTo(go: (Context) -> Boolean) {
        leave?.invoke(go) ?: go(context)
    }

    private fun roomForPage() = "window.__feedBarPx = ${tabBar?.height() ?: 0}; window.__feedTopPx = ${tabBar?.top() ?: 0}; window.__feedLowPx = ${tabBar?.bottom() ?: 0}; window.__feedEdge = '${tabBar?.edge().orEmpty()}';"

    /** The screen's edges changed after the page was drawn, as they do when it turns. */
    fun tellRoom() {
        webView.evaluateJavascript("${roomForPage()} window.__feedBar && window.__feedBar.size()", null)
    }

    fun tellTabBarShown(shown: Boolean) {
        webView.evaluateJavascript("window.__feedBar && window.__feedBar.shown($shown)", null)
    }

    /** Asked for by the page near its end, or to refresh it. The answer goes back to the page, which adds it. */
    private fun loadMoreStories(request: String?) {
        if (inGoogleSettings || !shouldInjectGlassTheme(webView.url)) return
        val asked = runCatching { org.json.JSONObject(request.orEmpty()) }.getOrDefault(org.json.JSONObject())
        moreStories.load(FeedOpener.googleUrl(DISCOVER_FEED_URL), request.orEmpty(), asked.optBoolean("refresh"), asked.optBoolean("byHand")) { batch ->
            webView.evaluateJavascript("window.__feedMore && window.__feedMore.receive($batch)", null)
        }
    }

    // ---- a swipe to the right on a story -------------------------------------------------------

    fun takesStorySwipe(rawY: Float): Boolean {
        if (FeedOptions.get(context, FeedOptions.STORY_SWIPE) == 2 || !isStoryPage(webView.url)) return false
        return panel?.isOpen != true && video?.holds(rawY) != true && !isYInHorizontalZone(rawY)
    }

    fun storySwipe(rawX: Float, rawY: Float) {
        // The small player lies over the page and can't go along with its story
        inline?.hide()
        val loc = IntArray(2)
        webView.getLocationOnScreen(loc)
        inSwipe("start(${(rawX - loc[0]).toInt()}, ${(rawY - loc[1]).toInt()})")
    }

    fun storySwipeTo(deltaX: Float) = inSwipe("move(${deltaX.toInt()})")

    fun storySwipeEnd(kept: Boolean) {
        inSwipe("end($kept)")
        lookForVideo()
    }

    private fun inSwipe(what: String) = webView.evaluateJavascript("window.__feedSwipe && window.__feedSwipe.$what", null)

    // ---- changes from the quick settings, on the open page ---------------------------------------

    /** Where the reader was on one of the app's own pages, which is drawn again. */
    private var place = 0
    private var quiet = false

    fun textSizeChanged() {
        webView.settings.textZoom = FeedOptions.textZoom(context)
    }

    /** [asMade]: still dark, or still light, as this web view was made. Only then can Google's pages change in place. */
    fun lookChanged(asMade: Boolean): Boolean {
        if (drawnHere()) drawAgain()
        else if (!asMade) return false
        else if (shouldInjectGlassTheme(webView.url)) injectGlassTheme()
        else if (shouldInjectNewsEnhance(webView.url)) injectNewsEnhance()
        return true
    }

    fun videosChanged() {
        inline?.hide()
        if (drawnHere()) drawAgain()
        else webView.evaluateJavascript("window.__feedOptions && Object.assign(window.__feedOptions, ${FeedOptions.forPage(context)})", null)
    }

    private fun drawnHere() = (isMine() && MyFeed.isPage(webView.url)) || (isLater() && MyFeed.isLater(webView.url))

    /** Its stories are on the phone, so this costs nothing and is there at once. */
    private fun drawAgain() {
        place = webView.scrollY
        quiet = true
        inline?.hide()
        loadReason = "quick settings"
        webView.loadUrl(if (isMine()) MyFeed.URL else MyFeed.LATER_URL)
    }

    /** For a new web view that takes over from an older one. Null when it is on a page of Google's. */
    fun placeNow(): Int? = if (drawnHere()) webView.scrollY else null
    fun startAt(y: Int) { place = y }

    fun goToTop() = webView.evaluateJavascript("window.__feedGoTop ? window.__feedGoTop(${FeedOptions.animate(context)}) : window.scrollTo(0, 0)", null)

    private fun placeForPage() = "window.__feedPlace = $place;".also { place = 0 }

    // ---- never an empty feed ----------------------------------------------------------------

    private val kept get() = MoreStories.kept(context).also { it.open(context) }
    private val pace get() = MoreStories.pace(context)
    private val main = android.os.Handler(android.os.Looper.getMainLooper())
    private val kindScript: String by lazy { context.assets.open("feed_kind.js").bufferedReader().use { it.readText() } }

    /** From the load of Google's page until it has shown stories, or has had its time. */
    private var judging = false
    private var judgedMs = 0L
    private var startedMs = 0L
    private var allowedMs = 0L
    private var visible = true

    /** Google's page asks for something that only the person can do there, so it stays this time. */
    private var letStand = false
    private var lastKind = ""
    private var keptGiven = false

    /** Stories are kept for the case that Google sends none, so nobody needs the notice about an empty feed. */
    fun canStandIn() = kept.enough()

    private val judge = object : Runnable {
        override fun run() {
            if (!judging) return
            // A page out of sight may not load on, so only the time on the screen counts
            if (!visible) return
            judgedMs += JUDGE_MS
            if (judgedMs < allowedMs) { main.postDelayed(this, JUDGE_MS); return }
            webView.evaluateJavascript("$sharedScript\n$kindScript") { found -> if (judging) judged(MoreStories.kindOf(found)) }
        }
    }

    private fun startJudging() {
        if (judging) {
            // A slow connection gets more time
            allowedMs = minOf(20_000L, judgedMs + (2 * (android.os.SystemClock.elapsedRealtime() - startedMs)).coerceIn(6_000L, 12_000L))
        }
    }

    private fun stopJudging() {
        judging = false
        main.removeCallbacks(judge)
    }

    private fun judged(what: String) {
        stopJudging()
        lastKind = what
        OverlayDiagnostics.recordGoogle(context, "page", what)
        GoogleAccount.saw(context, what)
        val now = Now.ms()
        if (what.startsWith("stories")) return pace.worked()
        when {
            what == "check" || what == "code 429" || what == "code 503" -> pace.empty(now, refused = true)
            what.startsWith("still loading") || what.startsWith("code ") || what == "no reply" || what == "no connection" -> pace.noAnswer(now)
            else -> pace.empty(now)
        }
        // Consent and checks are the person's to answer. The page stays when they came for it
        if (letStand || !glassThemeEnabled || !kept.enough()) { onNoStories?.invoke(); return }
        // Not in the middle of one of the page's own callbacks
        main.post { if (!judging) showKept() }
    }

    /** The app's own page with the stories kept on the phone. */
    private fun showKept() {
        stopJudging()
        webView.stopLoading()
        webView.removeCallbacks(readyFallbackRunnable)
        onFeedReadyChanged?.invoke(false)
        loadReason = "kept stories"
        webView.loadUrl(MyFeed.KEPT_URL)
    }

    private fun keptData(): String {
        val some = kept.all()
        val wait = pace.resting(Now.ms())
        val from = clock(kept.newestAt())
        val why = when {
            lastKind.startsWith("signed out") -> if (GoogleAccount.state(context) == GoogleAccount.State.ENDED) "Your Google sign-in has expired." else "You're signed out of Google."
            lastKind.startsWith("consent") -> "Google needs your consent before it shows stories."
            lastKind == "check" -> "Google wants to make sure you're not a robot."
            lastKind == "code 429" || lastKind == "code 503" -> "Google is limiting requests right now."
            lastKind == "no connection" || lastKind.startsWith("code ") || lastKind.startsWith("still loading") -> "Couldn't reach Google."
            else -> "No new stories right now."
        }
        return kept.answer(some, emptySet()).put("frame", kept.frame()).put("wait", wait).put("signIn", lastKind.startsWith("signed out")).put("note", "$why These stories are from $from.").toString()
    }

    private fun clock(at: Long): String {
        val today = android.text.format.DateUtils.isToday(at)
        return android.text.format.DateUtils.formatDateTime(context, at, android.text.format.DateUtils.FORMAT_SHOW_TIME or (if (today) 0 else android.text.format.DateUtils.FORMAT_SHOW_DATE))
    }

    /** New stories go on top of those that are there. Only a page without stories is loaded again. */
    fun refreshStories(byHand: Boolean) {
        main.removeCallbacks(spinnerTimeout)
        main.postDelayed(spinnerTimeout, 20_000L)
        if (!shouldInjectGlassTheme(webView.url)) return loadFeed(byHand)
        webView.evaluateJavascript("!!(window.__feedMore && window.__feedMore.refresh && window.__feedMore.refresh($byHand))") { took ->
            if (took != "true") loadFeed(byHand)
        }
    }

    private val spinnerTimeout = Runnable { swipeRefreshLayout?.isRefreshing = false }

    /** The person pressed Try again. What only Google's own page can ask for, opens that page. */
    private fun tryAgain() {
        if (lastKind == "check" || lastKind.startsWith("consent") || lastKind.startsWith("signed out")) {
            loadReason = "tried again"
            loadFeed(byHand = true, stand = true)
        } else refreshStories(byHand = true)
    }

    /** Whether the feed is on the screen. */
    fun shown(now: Boolean) {
        if (visible == now) return
        visible = now
        if (myFeed != null || isMine()) mine().looking(now && isMine())
        if (!now) panel?.keepPlace()
        video?.feedShown(now)
        if (now) lookForVideo() else inline?.hide()
        if (!now) moreStories.pause()
        else if (judging) { main.removeCallbacks(judge); main.postDelayed(judge, JUDGE_MS) }
        else if (MyFeed.isKept(webView.url) && pace.wait(Now.ms()) == 0L) refreshStories(byHand = false)
    }

    private val sharer = StorySharer(context) { leaveTo(it) }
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
        !inGoogleSettings && (shouldInjectGlassTheme(url) || shouldInjectNewsEnhance(url) || (isMine() && MyFeed.isPage(url)) || (isLater() && MyFeed.isLater(url)))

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
        if (zones.isEmpty() || panel?.isOpen == true) return false
        val loc = IntArray(2)
        webView.getLocationOnScreen(loc)
        val localY = rawY - loc[1]
        return zones.any { (top, bottom) -> localY >= top && localY <= bottom }
    }

    private inner class GlassJsBridge {
        @JavascriptInterface
        fun seenStories(keys: String?) {
            webView.post { moreStories.seen(keys.orEmpty()) }
        }

        @JavascriptInterface
        fun fillStories() {
            webView.post {
                if (inGoogleSettings || !shouldInjectGlassTheme(webView.url)) return@post
                mine().storiesForDiscover { webView.evaluateJavascript("window.__feedMore && window.__feedMore.fill($it)", null) }
            }
        }

        /** For One mixed feed. */
        @JavascriptInterface
        fun mixStories() {
            webView.post {
                if (inGoogleSettings || !shouldInjectGlassTheme(webView.url)) return@post
                mine().storiesToMix { webView.evaluateJavascript("window.__feedMore && window.__feedMore.mix($it)", null) }
            }
        }

        @JavascriptInterface
        fun loadMore(request: String?) {
            webView.post { loadMoreStories(request) }
        }

        @JavascriptInterface
        fun refreshed(new: Int) {
            webView.post {
                main.removeCallbacks(spinnerTimeout)
                swipeRefreshLayout?.isRefreshing = false
            }
        }

        @JavascriptInterface
        fun signIn() {
            webView.post { if (MyFeed.isKept(webView.url)) askBeforeSignIn() }
        }

        @JavascriptInterface
        fun tryAgain() {
            webView.post { if (!inGoogleSettings && shouldInjectGlassTheme(webView.url)) this@DiscoverWebViewController.tryAgain() }
        }

        @JavascriptInterface
        fun setScrolledInside(above: Boolean, below: Boolean) {
            webView.post {
                scrolledInside = above
                moreInside = below
            }
        }

        /** From the My feed page only: a site to add, a town, and the like. */
        @JavascriptInterface
        fun myFeed(what: String?, value: String?) {
            webView.post { if (isMine() && MyFeed.isPage(webView.url)) mine().ask(what.orEmpty(), value.orEmpty()) }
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

        /** The bookmark on a story. */
        @JavascriptInterface
        fun saveLater(title: String?, link: String?, source: String?, image: String?, on: Boolean) {
            webView.post { storyOf(title, link, source, image)?.let { save(it, on) } }
        }

        /** A tap on a story, while stories open in the reading view. */
        @JavascriptInterface
        fun read(title: String?, link: String?, source: String?, image: String?) {
            webView.post { storyOf(title, link, source, image)?.let { this@DiscoverWebViewController.read(it, link.orEmpty()) } }
        }

        /** From our own three-dot menu: the full browser for this one story, whatever is chosen for its website. */
        @JavascriptInterface
        fun openFull(title: String?, link: String?, source: String?, image: String?) {
            webView.post { storyOf(title, link, source, image)?.let { openInFull(it) } }
        }

        /** A line that was marked, from a search. */
        @JavascriptInterface
        fun openMark(id: String?) {
            webView.post { if (hasSearch(webView.url)) this@DiscoverWebViewController.openMark(id.orEmpty().take(60)) }
        }

        @JavascriptInterface
        fun marks() {
            webView.post { if (drawnHere()) openMarks() }
        }

        /** Puts a story or an episode in line for My radio, or takes it out. */
        @JavascriptInterface
        fun playNext(title: String?, link: String?, source: String?, image: String?, on: Boolean) {
            webView.post { storyOf(title, link, source, image)?.let { playNext(it, on) } }
        }

        @JavascriptInterface
        fun upNext() {
            webView.post { if (isStoryPage(webView.url)) onUpNext?.invoke() }
        }

        /** The button for My radio, on My feed and Read later. */
        @JavascriptInterface
        fun radio() {
            webView.post {
                if (!drawnHere()) return@post
                video?.pause()
                inline?.hide()
                panel?.quiet()
                com.custom.glassdiscover.listen.Radio.start(context)
            }
        }

        /** The button for the briefing, on My feed. */
        @JavascriptInterface
        fun briefing() {
            webView.post {
                if (!drawnHere()) return@post
                video?.pause()
                inline?.hide()
                panel?.quiet()
                com.custom.glassdiscover.listen.Radio.brief(context)
            }
        }

        /** A tap on an episode. */
        @JavascriptInterface
        fun episode(link: String?) {
            webView.post { link?.let { if (isStoryPage(webView.url) && it.length < 3_000) listen(it) { openStoryPage(Uri.parse(it)) } } }
        }

        /** From the My feed page only: where a video came to rest, or nothing once it left. */
        @JavascriptInterface
        fun videoAt(what: String?) {
            webView.post { videoInView(what.orEmpty().take(600)) }
        }

        @JavascriptInterface
        fun videoSound(on: Boolean) {
            webView.post { if (mayStartAlone()) inline?.sound(on) }
        }

        /** A story was opened, in any way. The page only passes a number made from its address. */
        @JavascriptInterface
        fun tick() {
            webView.post { webView.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK) }
        }

        /** From the My feed page only: a finger rested on a widget and moves it now, so no swipe or pull may begin until it's let go. */
        @JavascriptInterface
        fun widgetHeld() {
            webView.post {
                if (!isMine() || !MyFeed.isPage(webView.url)) return@post
                swipeRefreshLayout?.keepOut()
                webView.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
            }
        }

        /** What came of a swipe, for Copy Diagnostics. */
        @JavascriptInterface
        fun swiped(what: String?) {
            webView.post { if (isStoryPage(webView.url)) OverlayDiagnostics.recordStorySwipe(context, what.orEmpty()) }
        }

        /** One story was swiped away, or brought back. Also only its number. */
        @JavascriptInterface
        fun hideStory(number: Int, on: Boolean) {
            webView.post { if (isStoryPage(webView.url)) { if (on) hiddenStories.add(number) else hiddenStories.remove(number) } }
        }

        @JavascriptInterface
        fun opened(number: Int) {
            webView.post { if (isStoryPage(webView.url) && FeedOptions.remembersOpened(context)) readStories.add(number) }
        }

        /** For the monthly recap: that something was opened, and the name of its site. Never its address. */
        @JavascriptInterface
        fun counted(what: String?, source: String?) {
            tapped = source.orEmpty().take(80) to android.os.SystemClock.elapsedRealtime()
            webView.post { if (isStoryPage(webView.url) && what != "saved") mine().recap.count(what.orEmpty(), source.orEmpty()) }
        }

        @JavascriptInterface
        fun search(asked: String?) {
            webView.post {
                val on = webView.url
                if (!hasSearch(on)) return@post
                val words = asked.orEmpty().take(200)
                mine().search(words) { found ->
                    if (hasSearch(webView.url)) webView.evaluateJavascript("window.__search && window.__search.results(${org.json.JSONObject.quote(words)}, $found)", null)
                }
            }
        }

        /** From the Read later page only. */
        @JavascriptInterface
        fun readLater(what: String?, value: String?) {
            webView.post {
                if (!isLater() || !MyFeed.isLater(webView.url)) return@post
                val told = runCatching { org.json.JSONObject(value.orEmpty().take(4_000)) }.getOrDefault(org.json.JSONObject())
                val folder = told.optString("f")
                when (what) {
                    "clear" -> readLater.removeOpened(if (told.has("f")) folder else null)
                    "move" -> readLater.move(told.optString("u"), folder)
                    "addFolder" -> readLater.addFolder(folder)
                    "renameFolder" -> readLater.renameFolder(folder, told.optString("n"))
                    "removeFolder" -> readLater.removeFolder(folder)
                    "book", "bookStop", "bookSend", "bookOpen" -> return@post makeBook(what, told)
                }
                showLater()
            }
        }

        /** For Blocked sources: who published what is on the page. */
        @JavascriptInterface
        fun sourcesSeen(json: String?) {
            webView.post { if (isStoryPage(webView.url)) com.custom.glassdiscover.mine.Sources.note(context, json.orEmpty().take(30_000)) }
        }

        /** For Learn my interests: headlines of Discover's own stories. They're counted on the phone and go nowhere. */
        @JavascriptInterface
        fun headlinesSeen(json: String?) {
            webView.post {
                if (inGoogleSettings || !shouldInjectGlassTheme(webView.url) || !com.custom.glassdiscover.mine.Interests.isOn(context)) return@post
                val told = runCatching { org.json.JSONArray(json.orEmpty().take(60_000)) }.getOrNull() ?: return@post
                mine().learn((0 until minOf(told.length(), 200)).map { told.optString(it) })
            }
        }

        /** The same for a story that was opened, on any tab. */
        @JavascriptInterface
        fun learnFrom(title: String?) {
            webView.post { if (isStoryPage(webView.url) && com.custom.glassdiscover.mine.Interests.isOn(context)) mine().learnOpened(title.orEmpty().take(300)) }
        }

        /** The buttons after a site was hidden: not for good, but for some days. 0 ends it. */
        @JavascriptInterface
        fun takeBreak(name: String?, host: String?, days: Int) {
            webView.post { if (isStoryPage(webView.url)) com.custom.glassdiscover.mine.Breaks.set(context, com.custom.glassdiscover.mine.Source(name.orEmpty().take(200), host.orEmpty().take(200)), days.coerceIn(0, 31)) }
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
        Offline.listen(onSaved)
        com.custom.glassdiscover.listen.UpNext.listen(onQueue)
        if (BuildConfig.DEBUG) {
            WebView.setWebContentsDebuggingEnabled(true)
        } else SignIn.closePages()
        val cookieManager = CookieManager.getInstance()
        cookieManager.setAcceptCookie(true)
        cookieManager.setAcceptThirdPartyCookies(webView, true)

        webView.setBackgroundColor(Looks.current(context).page)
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
                if (isMine() && MyFeed.isPage(webView.url)) mine().refresh(force = true)
                else if (ThemePreferences.getFeedSource(context) == FeedSource.DISCOVER) refreshStories(byHand = true)
                else loadFeed()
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
                if (newProgress >= 80 && !MyFeed.isKept(url)) {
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
                                if (count > 1 && judging) judged("stories $count")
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
            override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): android.webkit.WebResourceResponse? {
                if (request.url?.host != MyFeed.HOST) return if (isMine() || isLater()) MyFeed.savedPicture(context, request) else null
                return MyFeed.page(context, request.isForMainFrame && request.url.path.orEmpty().trim('/') in listOf("", MyFeed.KEPT, MyFeed.LATER))
            }

            override fun onReceivedError(view: WebView, request: WebResourceRequest, error: android.webkit.WebResourceError) {
                if (request.isForMainFrame && judging) judged("no connection")
            }

            override fun onReceivedHttpError(view: WebView, request: WebResourceRequest, response: android.webkit.WebResourceResponse) {
                if (request.isForMainFrame && judging && !MoreStories.isRefusal(request.url)) judged("code ${response.statusCode}")
            }

            override fun onRenderProcessGone(view: WebView, detail: android.webkit.RenderProcessGoneDetail): Boolean {
                OverlayDiagnostics.recordError(context, if (detail.didCrash()) "The page crashed" else "The phone needed the page's memory")
                stopJudging()
                moreStories.stop()
                main.post { onGone?.invoke() }
                return true
            }

            override fun shouldOverrideUrlLoading(
                view: WebView,
                request: WebResourceRequest
            ): Boolean {
                val uri = request.url ?: return false
                val scheme = uri.scheme?.lowercase() ?: return false

                if (scheme != "http" && scheme != "https") {
                    leaveTo { PageOpener.plainly(it, uri) }
                    return true
                }

                if (request.isForMainFrame && SignIn.askFirst(context, uri, tapped = request.hasGesture() && !request.isRedirect)) {
                    askBeforeSignIn()
                    return true
                }
                if (shouldKeepInWebView(uri)) {
                    return false
                }

                // Unwrap Google /url?q=... redirect links so Custom Tabs opens the final article directly
                val targetUri = unwrapGoogleRedirect(uri) ?: uri
                if (isStoryPage(view.url) && watch(targetUri)) return true
                if (isStoryPage(view.url) && readWithoutConnection(targetUri)) return true
                // External news articles and third-party sites open in the browser, in a small window or as a whole
                val ownApp = MyFeed.isPage(view.url)
                val name = tapped?.takeIf { android.os.SystemClock.elapsedRealtime() - it.second < 3_000 }?.first.orEmpty()
                // Someone who picked a way for this website, or the full browser for all, gets that and not the site's own app
                val picked = !isVideo(targetUri) && (Ways.isChosen(context, targetUri, name) || Ways.isFull(context, targetUri, name))
                if (isLater() && MyFeed.isLater(view.url) && readLater.has(targetUri.toString())) {
                    readLater.opened(targetUri.toString())
                    showLater()
                }
                leaveTo { ownApp && !picked && PageOpener.inItsOwnApp(it, targetUri) || PageOpener.byWay(it, targetUri, name) }
                return true
            }

            override fun onPageStarted(view: WebView, url: String?, favicon: android.graphics.Bitmap?) {
                super.onPageStarted(view, url, favicon)
                if (url != null && SignIn.askFirst(context, Uri.parse(url), tapped = false)) {
                    // Google brought the page by itself. The feed takes its place, and the warning comes first
                    view.stopLoading()
                    view.post { loadFeed(); askBeforeSignIn() }
                    return
                }
                horizontalZones = emptyList()
                inline?.hide()
                keptGiven = false
                scrolledInside = false
                moreInside = false
                val same = quiet
                quiet = false
                if (!same) tabBar?.onRoom(false)
                swipeRefreshLayout?.rest()
                moreStories.stop()
                if (url != null && judging && MoreStories.isRefusal(Uri.parse(url))) judged("check")
                if (isStoryPage(url)) {
                    OverlayDiagnostics.recordLoad(context, loadReason ?: "the page itself")
                }
                loadReason = null
                if (inGoogleSettings && shouldInjectGlassTheme(url)) {
                    // Google's own link back to its home page: this is the feed again
                    inGoogleSettings = false
                    applyWebViewTheme()
                }
                view.removeCallbacks(readyFallbackRunnable)
                if (same) {
                    // The same stories in another look: no cover over them
                } else if (isStoryPage(url)) {
                    onFeedReadyChanged?.invoke(false)
                } else {
                    onFeedReadyChanged?.invoke(true)
                }
            }

            override fun onPageFinished(view: WebView, url: String?) {
                super.onPageFinished(view, url)
                CookieManager.getInstance().flush()
                swipeRefreshLayout?.isRefreshing = false
                if (isMine() && MyFeed.isPage(url)) {
                    OverlayDiagnostics.recordPage(context, url)
                    injectMyFeed()
                    view.removeCallbacks(readyFallbackRunnable)
                    view.postDelayed(readyFallbackRunnable, 2200L)
                    onPageStateChanged?.invoke(url, false)
                    return
                }
                if (isLater() && MyFeed.isLater(url)) {
                    OverlayDiagnostics.recordPage(context, url)
                    injectLater()
                    view.removeCallbacks(readyFallbackRunnable)
                    view.postDelayed(readyFallbackRunnable, 2200L)
                    onPageStateChanged?.invoke(url, false)
                    return
                }
                OverlayDiagnostics.recordPage(context, url)
                view.evaluateJavascript("document.documentElement.lang") {
                    OverlayDiagnostics.recordPageLanguage(context, it)
                }
                if (inGoogleSettings) view.evaluateJavascript(settingsScript, null)
                else if (shouldInjectGlassTheme(url) && !MyFeed.isKept(url)) startJudging()
                if (shouldInjectGlassTheme(url)) {
                    injectGlassTheme(finished = true)
                    // Safety fallback so an unexpected markup change never leaves the feed covered
                    view.removeCallbacks(readyFallbackRunnable)
                    // With stories to stand in, the cover stays until it is clear which page to show
                    view.postDelayed(readyFallbackRunnable, if (judging && !letStand && kept.enough()) 13_000L else 2200L)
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
                if (MyFeed.isKept(url)) {
                    // Its stories come once, when it has finished
                } else if (shouldInjectGlassTheme(url)) {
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
        webView.setBackgroundColor(Looks.current(context).page)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            webView.settings.isAlgorithmicDarkeningAllowed = isDark
        }
    }

    fun applySwipeRefreshColors() {
        val look = Looks.current(context)
        swipeRefreshLayout?.setColors(spinnerColor = look.ink, badgeColor = look.card)
    }

    /** [byHand]: a person asked for it, so it may ask Google again after an empty answer, though not at once. */
    fun loadFeed(byHand: Boolean = false, stand: Boolean = false) {
        stopJudging()
        letStand = stand
        webView.addJavascriptInterface(GlassJsBridge(), "GlassBridge")

        inGoogleSettings = false
        applyWebViewTheme()
        quiet = false
        applySwipeRefreshColors()
        webView.settings.textZoom = FeedOptions.textZoom(context)
        val source = ThemePreferences.getFeedSource(context)
        if (myFeed != null || source == FeedSource.MINE) mine().looking(visible && source == FeedSource.MINE)
        if (source.opensOtherApp) {
            // The panel is only a black cover here, so it needs no page
            onFeedReadyChanged?.invoke(false)
            webView.loadUrl("about:blank")
        } else if (source == FeedSource.NEWS) {
            webView.removeCallbacks(readyFallbackRunnable)
            onFeedReadyChanged?.invoke(false)
            webView.loadUrl(GOOGLE_NEWS_URL)
        } else if (source == FeedSource.MINE) {
            webView.removeCallbacks(readyFallbackRunnable)
            onFeedReadyChanged?.invoke(false)
            webView.loadUrl(MyFeed.URL)
        } else if (source == FeedSource.LATER) {
            webView.removeCallbacks(readyFallbackRunnable)
            onFeedReadyChanged?.invoke(false)
            webView.loadUrl(MyFeed.LATER_URL)
        } else {
            val now = Now.ms()
            // Google sent nothing a moment ago, so it is left alone for a while
            if (glassThemeEnabled && !letStand && kept.enough() && pace.resting(now) > 0 && (!byHand || pace.wait(now, byHand = true) > 0)) return showKept()
            pace.loaded(now)
            judging = true
            judgedMs = 0L
            allowedMs = 20_000L
            startedMs = android.os.SystemClock.elapsedRealtime()
            main.postDelayed(judge, JUDGE_MS)
            onFeedReadyChanged?.invoke(false)
            webView.loadUrl(FeedOpener.googleUrl(DISCOVER_FEED_URL), FeedOpener.languageHeaders())
        }
    }

    fun loadDiscoverPreferences() {
        stopJudging()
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

    /** To the sign-in page in the app's own screen. In a version that stays open to debugging, the warning comes first there. */
    fun askBeforeSignIn() {
        onSignIn?.invoke() ?: leaveTo { from -> runCatching { from.startActivity(Intent(from, com.custom.glassdiscover.MainActivity::class.java).putExtra("go", "signin").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess }
    }

    fun loadSignIn() {
        webView.removeCallbacks(readyFallbackRunnable)
        onFeedReadyChanged?.invoke(true)
        inGoogleSettings = false
        stopJudging()
        // Another account has other stories
        kept.clear()
        webView.loadUrl(GOOGLE_SIGN_IN_URL)
    }

    /** Must run first, so the page already has its colors when the cover is lifted. */
    private fun injectColors() {
        webView.evaluateJavascript("window.__feedBlack = ${ThemePreferences.isDarkResolved(context)};\nwindow.__feedLook = ${Looks.forPage(context)};\n$blackScript", null)
    }

    fun injectGlassTheme(finished: Boolean = false) {
        if (!glassThemeEnabled || ThemePreferences.getFeedSource(context) != FeedSource.DISCOVER) return
        val stories = MyFeed.isKept(webView.url) && !keptGiven
        if (stories && !finished) return
        injectColors()
        val desired = if (ThemePreferences.isDarkResolved(context)) "dark" else "light"
        val page = if (stories) "window.__feedMore.keptPage(${keptData()});" else ""
        keptGiven = true
        webView.evaluateJavascript("window.__glassDesiredTheme = '$desired';\nwindow.__feedOptions = ${FeedOptions.forPage(context)};\n$sharedScript\n$moreScript\n$page\n$glassScript\n$toolsScript\n${roomForPage()}\n$barScript", null)
    }

    fun injectNewsEnhance() {
        if (ThemePreferences.getFeedSource(context) != FeedSource.NEWS) return
        injectColors()
        webView.evaluateJavascript("window.__feedOptions = ${FeedOptions.forPage(context)};\n$sharedScript\n$newsEnhanceScript\n$toolsScript\n${roomForPage()}\n$barScript", null)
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

    fun destroy() {
        flushCookies()
        stopJudging()
        Offline.forget(onSaved)
        com.custom.glassdiscover.listen.UpNext.forget(onQueue)
        main.removeCallbacksAndMessages(null)
        sharer.stop()
        saveFinder.stop()
        readFinder.stop()
        book?.stop()
        panel?.stop()
        video?.close()
        inline?.destroy()
        moreStories.stop()
        myFeed?.stop()
        webView.stopLoading()
        webView.destroy()
    }

    private fun shouldInjectGlassTheme(url: String?): Boolean {
        if (!glassThemeEnabled || url.isNullOrBlank()) return false
        if (ThemePreferences.getFeedSource(context) != FeedSource.DISCOVER) return false
        if (MyFeed.isKept(url)) return true
        val uri = Uri.parse(url)
        val host = uri.host?.lowercase() ?: return false
        if (isAuthOrAccountHost(host) || isGoogleNewsHost(host)) return false
        val path = uri.path.orEmpty().lowercase()
        return isGoogleDomain(host) && (path.isEmpty() || path == "/" || path.startsWith("/webhp"))
    }

    private fun shouldKeepInWebView(uri: Uri): Boolean {
        val host = uri.host?.lowercase() ?: return false
        val path = uri.path.orEmpty().lowercase()

        if (host == MyFeed.HOST) return true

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

    private fun isGoogleDomain(host: String) = PageOpener.isGoogleDomain(host)

    companion object {
        private const val JUDGE_MS = 500L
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
