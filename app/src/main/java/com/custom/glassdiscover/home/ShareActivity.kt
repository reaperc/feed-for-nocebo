package com.custom.glassdiscover.home

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.custom.glassdiscover.R
import com.custom.glassdiscover.mine.MySites
import com.custom.glassdiscover.mine.Offline
import com.custom.glassdiscover.mine.PageReader
import com.custom.glassdiscover.mine.ReadLater
import com.custom.glassdiscover.theme.FeedOptions
import com.custom.glassdiscover.theme.Looks
import com.custom.glassdiscover.theme.Motion
import com.custom.glassdiscover.theme.SetupColors
import com.custom.glassdiscover.theme.ThemePreferences
import com.custom.glassdiscover.web.ArticleFinder
import com.custom.glassdiscover.web.SharedStory
import java.util.concurrent.Executors

/**
 * What opens when a story is shared to this app, from the Google app or any other: a small sheet over that app, to save
 * the story to Read later, or to follow its website or a topic on My feed. Nothing happens before the person presses.
 */
class ShareActivity : Activity() {
    private val main = Handler(Looper.getMainLooper())
    private val jobs = Executors.newSingleThreadExecutor()
    private val look by lazy { Looks.current(this) }
    private var finder: ArticleFinder? = null
    private var story: SharedStory? = null
    private lateinit var sheet: LinearLayout
    private lateinit var title: TextView
    private lateinit var from: TextView
    private lateinit var save: Line
    private lateinit var follow: Line
    private lateinit var topics: LinearLayout
    private var field: EditText? = null
    private val dp by lazy { resources.displayMetrics.density }
    private fun px(size: Int) = (size * dp).toInt()
    private val full = ViewGroup.LayoutParams.MATCH_PARENT
    private val wrap = ViewGroup.LayoutParams.WRAP_CONTENT
    private var away = false

    /** One thing to press, with a word under it on what came of it. */
    private inner class Line(val view: LinearLayout, val name: TextView, val note: TextView) {
        var done = false
        fun say(text: String, finished: Boolean = false) {
            note.text = text
            note.visibility = if (text.isEmpty()) View.GONE else View.VISIBLE
            note.setTextColor(if (finished) look.accent else look.soft)
            view.contentDescription = if (text.isEmpty()) name.text else "${name.text}. $text"
            if (finished) { done = true; view.isEnabled = false }
        }
    }

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        val first = if (intent?.action == Intent.ACTION_SEND) SharedStory.read(intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString(), (intent.getCharSequenceExtra(Intent.EXTRA_SUBJECT) ?: intent.getCharSequenceExtra(Intent.EXTRA_TITLE))?.toString()) else null
        if (first == null) {
            android.widget.Toast.makeText(applicationContext, R.string.share_nothing, android.widget.Toast.LENGTH_SHORT).show()
            return finish()
        }
        build()
        show(first)
        find(first)
    }

    // ---- what it is about --------------------------------------------------------------------

    /** Behind the short link, and then what the article's page says about itself. The buttons work meanwhile. */
    private fun find(s: SharedStory) = work({ SharedStory.lookUp(s) }) { found ->
        val link = Uri.parse(found.link)
        if (found.link.isNotEmpty() && ArticleFinder.leadsOn(link)) (finder ?: ArticleFinder(this).also { finder = it }).find(link, ArticleFinder.TO_READ_MS) { to ->
            if (to == link || ArticleFinder.leadsOn(to)) settled(found)
            else SharedStory.read(to.toString(), s.title)?.let { next -> work({ SharedStory.lookUp(next) }) { settled(it) } }
        } else settled(found)
    }

    private fun settled(s: SharedStory) {
        if (away) return
        show(s)
        waiting.toList().also { waiting.clear() }.forEach { it(s) }
        ready = true
    }

    private var ready = false
    private val waiting = ArrayList<(SharedStory) -> Unit>()
    /** Once the article's real address is known, which is soon. */
    private fun whenKnown(go: (SharedStory) -> Unit) { val s = story; if (ready && s != null) go(s) else waiting += go }

    private fun show(s: SharedStory) {
        story = s
        title.text = s.title.ifEmpty { s.source.ifEmpty { s.link } }
        from.text = s.source
        from.visibility = if (s.source.isEmpty()) View.GONE else View.VISIBLE
        val hasLink = s.link.isNotEmpty()
        save.view.visibility = if (hasLink) View.VISIBLE else View.GONE
        // One of Google's short links says nothing about the website yet
        val known = hasLink && !ArticleFinder.leadsOn(Uri.parse(s.link))
        follow.view.visibility = if (known && s.home.isNotEmpty()) View.VISIBLE else View.GONE
        if (!follow.done) follow.name.text = getString(R.string.share_follow_site, s.source.ifEmpty { SharedStory.hostOf(s.home) })
        if (!save.done && hasLink && ReadLater(this).has(s.link)) save.say(getString(R.string.share_saved_before), true)
        offer(s.topics)
    }

    // ---- what a press does -------------------------------------------------------------------

    private fun saveIt() {
        if (save.done) return
        save.say(getString(R.string.share_saving))
        whenKnown { s ->
            val ok = ReadLater(this).add(s.title.ifEmpty { s.source }, s.link, s.source, s.image)
            save.say(getString(if (ok) R.string.share_saved else R.string.share_not_saved), ok)
            if (!ok) return@whenKnown
            ThemePreferences.noteWebChange(this)
            // The text comes along on Wi-Fi, as for every other story there
            Offline.soon(this)
            told(save)
        }
    }

    private fun followIt() {
        if (follow.done) return
        follow.say(getString(R.string.share_looking))
        whenKnown { s ->
            val reader = PageReader(applicationContext)
            work({ MySites(applicationContext, reader::read).add(s.home) }) { how ->
                follow.say(words(how), how == MySites.Added.OK || how == MySites.Added.ALREADY)
                if (how == MySites.Added.OK) ThemePreferences.noteWebChange(this)
                told(follow)
            }
        }
    }

    private fun followTopic(topic: String, line: Line) {
        if (line.done || topic.isBlank()) return
        line.say(getString(R.string.share_looking))
        work({ MySites(applicationContext).addTopic(topic) }) { how ->
            line.say(if (how == MySites.Added.OK) getString(R.string.share_topic_added) else words(how), how == MySites.Added.OK || how == MySites.Added.ALREADY)
            if (how == MySites.Added.OK) ThemePreferences.noteWebChange(this)
            told(line)
        }
    }

    private fun told(line: Line) = line.view.announceForAccessibility(line.note.text)

    private fun words(how: MySites.Added): String = getString(when (how) {
        MySites.Added.OK -> R.string.share_followed
        MySites.Added.ALREADY -> R.string.share_already
        MySites.Added.REDDIT -> R.string.share_reddit
        MySites.Added.TOO_MANY -> R.string.share_full
        MySites.Added.NO_FEED, MySites.Added.NO_CHANNEL, MySites.Added.CHANNEL_UNREADABLE, MySites.Added.NOT_AN_ADDRESS -> R.string.share_no_feed
        MySites.Added.NO_PERSON -> R.string.share_no_person
        MySites.Added.NO_PROJECT -> R.string.share_no_project
        MySites.Added.NO_ANSWER -> R.string.share_no_answer
        MySites.Added.NO_NEWS -> R.string.share_no_news
    })

    /** Away from the screen's own thread. The answer only counts while the sheet is there, but what was asked for gets done. */
    private fun <T> work(job: () -> T, then: (T) -> Unit) {
        if (jobs.isShutdown) return
        jobs.execute { val out = runCatching(job); main.post { if (!away) out.onSuccess(then).onFailure { com.custom.glassdiscover.diagnostics.OverlayDiagnostics.recordTrouble(this, it) } } }
    }

    // ---- how it looks ------------------------------------------------------------------------

    private fun build() {
        window.setDecorFitsSystemWindows(false)
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT
        val back = FrameLayout(this).apply {
            id = R.id.share_back
            setBackgroundColor(0x99000000.toInt())
            contentDescription = getString(R.string.share_close)
            setOnClickListener { close() }
        }
        sheet = LinearLayout(this).apply {
            id = R.id.share_sheet
            orientation = LinearLayout.VERTICAL
            isClickable = true
            setPadding(px(12), px(16), px(12), px(12))
            val round = Looks.corners(this@ShareActivity).let { if (it < 0) 24 else it.coerceAtMost(28) } * dp
            background = GradientDrawable().apply {
                cornerRadii = floatArrayOf(round, round, round, round, 0f, 0f, 0f, 0f)
                setColor(look.page)
                setStroke(px(1).coerceAtLeast(1), look.line)
            }
            accessibilityPaneTitle = getString(R.string.share_label)
        }
        title = text(17f, look.ink, bold = true).apply { id = R.id.share_title; maxLines = 3; ellipsize = TextUtils.TruncateAt.END; setPadding(px(8), 0, px(8), 0) }
        from = text(14f, look.soft).apply { setPadding(px(8), px(2), px(8), 0) }
        sheet.addView(title)
        sheet.addView(from)
        val card = card()
        save = line(card, getString(R.string.share_save), R.id.share_save) { saveIt() }
        follow = line(card, "", R.id.share_follow) { followIt() }
        sheet.addView(text(14f, look.soft, bold = true).apply { setText(R.string.share_topics); setPadding(px(8), px(14), px(8), 0); isAccessibilityHeading = true })
        topics = card()
        typed()
        sheet.addView(text(15f, look.accent, bold = true).apply {
            id = R.id.share_close
            setText(R.string.share_done)
            gravity = Gravity.CENTER
            minHeight = px(48)
            isFocusable = true
            setOnClickListener { close() }
            Motion.touch(this, look, 14f)
        }, LinearLayout.LayoutParams(full, wrap).apply { topMargin = px(8) })
        val scroll = ScrollView(this).apply { isVerticalScrollBarEnabled = false; addView(sheet) }
        back.addView(scroll, FrameLayout.LayoutParams(full, wrap, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL))
        setContentView(back)
        back.setOnApplyWindowInsetsListener { _, insets ->
            val bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout() or WindowInsets.Type.ime())
            back.setPadding(bars.left, bars.top, bars.right, insets.getInsets(WindowInsets.Type.ime()).bottom)
            sheet.setPadding(px(12), px(16), px(12), px(12) + if (insets.isVisible(WindowInsets.Type.ime())) 0 else bars.bottom)
            insets
        }
        window.insetsController?.setSystemBarsAppearance(if (look.dark) 0 else WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS, WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS)
        if (FeedOptions.animate(this)) {
            back.alpha = 0f
            back.animate().alpha(1f).setDuration(160).start()
            Motion.comeIn(scroll, 90f)
        }
    }

    private fun text(size: Float, color: Int, bold: Boolean = false) = TextView(this).apply {
        textSize = size
        setTextColor(color)
        if (bold) typeface = Typeface.DEFAULT_BOLD
    }

    private fun card() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        clipToOutline = true
        setPadding(0, px(4), 0, px(4))
        SetupColors.card(this, look)
        sheet.addView(this, LinearLayout.LayoutParams(full, wrap).apply { topMargin = px(10) })
    }

    private fun line(into: LinearLayout, name: String, id: Int, press: () -> Unit): Line {
        val words = text(16f, look.ink).apply { text = name }
        val note = text(13f, look.soft).apply { visibility = View.GONE }
        val view = LinearLayout(this).apply {
            this.id = id
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = px(52)
            setPadding(px(16), px(8), px(16), px(8))
            isFocusable = true
            contentDescription = name
            addView(words)
            addView(note)
            setOnClickListener { press() }
            Motion.touch(this, look, 12f)
        }
        into.addView(view, LinearLayout.LayoutParams(full, wrap))
        return Line(view, words, note)
    }

    private val offered = LinkedHashMap<String, Line>()

    /** A line for each topic. Those already pressed stay, whatever the page says later. */
    private fun offer(names: List<String>) {
        offered.entries.filter { (name, line) -> name !in names && line.note.text.isEmpty() }.forEach { (name, line) -> topics.removeView(line.view); offered.remove(name) }
        names.filter { it !in offered }.forEach { name ->
            lateinit var line: Line
            line = line(topics, name, View.NO_ID) { followTopic(name, line) }
            line.view.contentDescription = getString(R.string.share_follow_topic, name)
            topics.removeView(line.view)
            topics.addView(line.view, topics.childCount - 1, LinearLayout.LayoutParams(full, wrap))
            offered[name] = line
        }
    }

    /** A topic in the person's own words, the last line of the list. */
    private fun typed() {
        val box = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL; setPadding(px(4), 0, px(6), 0) }
        val words = EditText(this).apply {
            id = R.id.share_topic
            setHint(R.string.share_topic_hint)
            setHintTextColor(look.soft)
            setTextColor(look.ink)
            background = null
            isSingleLine = true
            textSize = 16f
            minimumHeight = px(52)
            setPadding(px(12), 0, px(8), 0)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS
            imeOptions = EditorInfo.IME_ACTION_DONE
        }
        val go = text(14f, look.accent, bold = true).apply { id = R.id.share_topic_go; setText(R.string.share_topic_go); gravity = Gravity.CENTER; minHeight = px(48); setPadding(px(14), 0, px(14), 0); isFocusable = true; Motion.touch(this, look, 14f) }
        val send = {
            val topic = words.text.toString().trim().take(60)
            if (topic.isNotEmpty()) {
                words.setText("")
                (getSystemService(INPUT_METHOD_SERVICE) as? android.view.inputmethod.InputMethodManager)?.hideSoftInputFromWindow(words.windowToken, 0)
                if (topic !in offered) offer(offered.keys.toList() + topic)
                followTopic(topic, offered.getValue(topic))
            }
        }
        go.setOnClickListener { send() }
        words.setOnEditorActionListener { _, _, _ -> send(); true }
        box.addView(words, LinearLayout.LayoutParams(0, wrap, 1f))
        box.addView(go, LinearLayout.LayoutParams(wrap, wrap))
        topics.addView(box, LinearLayout.LayoutParams(full, wrap))
        field = words
    }

    private fun close() {
        if (away) return
        finish()
        @Suppress("DEPRECATION")
        overridePendingTransition(0, if (FeedOptions.animate(this)) android.R.anim.fade_out else 0)
    }

    override fun onDestroy() {
        // What was pressed before the address was known still counts, with the address that is known now
        val s = story
        if (s != null && !ready && isFinishing) { val left = waiting.toList(); waiting.clear(); left.forEach { it(s) } }
        away = true
        finder?.stop()
        jobs.shutdown() // what runs goes on to its end
        super.onDestroy()
    }
}
