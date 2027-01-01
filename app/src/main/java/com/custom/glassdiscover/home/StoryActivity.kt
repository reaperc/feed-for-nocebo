package com.custom.glassdiscover.home

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.widget.FrameLayout
import com.custom.glassdiscover.R
import com.custom.glassdiscover.listen.Podcast
import com.custom.glassdiscover.mine.MySites
import com.custom.glassdiscover.mine.ReadLater
import com.custom.glassdiscover.mine.ReadStories
import com.custom.glassdiscover.mine.YouTube
import com.custom.glassdiscover.read.ReaderPanel
import com.custom.glassdiscover.theme.FeedOptions
import com.custom.glassdiscover.theme.Looks
import com.custom.glassdiscover.web.ArticleFinder
import com.custom.glassdiscover.web.PageOpener
import com.custom.glassdiscover.web.StorySharer
import org.json.JSONObject

/**
 * A tap on a story of the home screen widget, or on the notice about a new one. The story opens the way stories open in the feed: in a browser, or in
 * the reading view, which has this screen to itself. An episode plays, and a video opens in the phone's own app for it.
 */
class StoryActivity : Activity() {
    private var panel: ReaderPanel? = null
    private var finder: ArticleFinder? = null
    private var sharer: StorySharer? = null
    private val edges = IntArray(4)

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        show(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        show(intent)
    }

    private fun show(intent: Intent) {
        val s = runCatching { JSONObject(intent.getStringExtra(STORY).orEmpty()) }.getOrNull() ?: return finish()
        val link = Uri.parse(s.optString("u"))
        if (link.scheme != "https" && link.scheme != "http") return finish()
        opened(this, s.optString("u"))
        if (s.has("a")) {
            MySites.episode(s, s.optString("s"))?.let { Podcast.play(this, it) }
            return finish()
        }
        // A post has no article behind it, and its page only works in a browser
        val whole = YouTube.isVideo(s.optString("u")) || s.optString("p") == com.custom.glassdiscover.mine.People.POST
        if (whole || com.custom.glassdiscover.web.Ways.forStory(this, link, s.optString("s")) != com.custom.glassdiscover.web.Ways.READER) {
            if (whole) PageOpener.open(this, link) else PageOpener.byWay(this, link, s.optString("s"))
            return finish()
        }
        read(ReaderPanel.Story(s.optString("t"), s.optString("u"), s.optString("s"), s.optString("i")), link)
    }

    private fun read(story: ReaderPanel.Story, link: Uri) {
        val view = panel ?: build().also { panel = it }
        finder?.stop()
        if (view.goesToSite(story.url)) {
            PageOpener.open(this, link)
            return finish()
        }
        if (!ArticleFinder.isGoogleNews(link)) return view.open(story)
        val saved = ReadLater(this)
        saved.list().firstOrNull { it.from == story.url }?.let { return view.open(ReaderPanel.Story(story.title, it.url, story.source, story.image)) }
        view.wait(story)
        (finder ?: ArticleFinder(this).also { finder = it }).find(link, ArticleFinder.TO_READ_MS) { found ->
            if (panel?.isWaitingFor(story.url) != true) return@find
            if (found != link) saved.found(story.url, found.toString())
            view.open(ReaderPanel.Story(story.title, found.toString(), story.source, story.image))
        }
    }

    private fun build(): ReaderPanel {
        val look = Looks.current(this)
        val host = FrameLayout(this).apply { id = R.id.story_host; }
        window.setDecorFitsSystemWindows(false)
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT
        setContentView(host)
        val bars = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
        window.insetsController?.setSystemBarsAppearance(if (look.dark) 0 else bars, bars)
        // The panel is built with the edges it finds, so they have to be known before
        window.windowManager.currentWindowMetrics.windowInsets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout()).let {
            edges[0] = it.left; edges[1] = it.top; edges[2] = it.right; edges[3] = it.bottom
        }
        host.setOnApplyWindowInsetsListener { _, insets -> panel?.barThere(insets.isVisible(WindowInsets.Type.statusBars())); insets }
        val share = StorySharer(this) { it(this) }.also { sharer = it }
        return ReaderPanel(
            this, host, { edges },
            openPage = { PageOpener.open(this, it) },
            share = { title, to -> share.share(title, Uri.parse(to)) },
            onClosed = { if (panel != null) finish() },
            statusBar = { show ->
                window.insetsController?.let {
                    it.systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                    if (show) it.show(WindowInsets.Type.statusBars()) else it.hide(WindowInsets.Type.statusBars())
                }
            },
            later = { story, on -> save(story, on) }
        )
    }

    private fun save(story: ReaderPanel.Story, on: Boolean) {
        val saved = ReadLater(this)
        if (!on) return saved.remove(story.url)
        if (saved.add(story.title, story.url, story.source, story.image)) panel?.keepText(story.url)
        com.custom.glassdiscover.theme.ThemePreferences.noteWebChange(this) // the feed's own list of what is saved
    }

    @Deprecated("Framework back handling is enough here")
    override fun onBackPressed() {
        if (panel?.back() == true) return
        @Suppress("DEPRECATION")
        super.onBackPressed()
    }

    override fun onPause() {
        panel?.keepPlace()
        super.onPause()
    }

    /** Reading aloud stops with the screen, as it does when the feed closes. My radio and the briefing go on. */
    override fun onStop() {
        panel?.quiet()
        super.onStop()
    }

    override fun onDestroy() {
        finder?.stop()
        sharer?.stop()
        val old = panel
        panel = null
        old?.stop()
        super.onDestroy()
    }

    companion object {
        private const val STORY = "story"

        /** A tap on the notice about a story. The address makes it one of its own, apart from that of the widget. */
        fun open(context: Context, s: JSONObject): Intent = fill(s).setClass(context, StoryActivity::class.java).setData(Uri.parse(s.optString("u")))

        /** What a row of the widget adds to the tap. */
        fun fill(s: JSONObject): Intent = Intent().putExtra(STORY, JSONObject().apply { for (k in listOf("t", "u", "s", "i", "a", "d", "p")) if (s.has(k)) put(k, s.get(k)) }.toString())

        /** The same number that the feed's page makes from an address, so that the story counts as opened there too. */
        fun number(url: String): Int = if (Regex("youtube\\.com/watch").containsMatchIn(url)) url.hashCode() else runCatching {
            val u = java.net.URL(url)
            (u.host.lowercase().replace(Regex("^(www|m|amp)\\."), "") + u.path.replace(Regex("/+$"), "")).hashCode()
        }.getOrDefault(url.hashCode())

        private fun opened(context: Context, url: String) {
            if (FeedOptions.remembersOpened(context)) ReadStories(context).add(number(url))
        }
    }
}
