package com.custom.glassdiscover.start

import android.app.Activity
import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import com.custom.glassdiscover.R
import com.custom.glassdiscover.mine.MySites
import com.custom.glassdiscover.mine.Topics
import com.custom.glassdiscover.theme.FeedOptions
import com.custom.glassdiscover.theme.FeedSource
import com.custom.glassdiscover.theme.LookChooser
import com.custom.glassdiscover.theme.Looks
import com.custom.glassdiscover.theme.Motion
import com.custom.glassdiscover.theme.Palette
import com.custom.glassdiscover.theme.StylePreview
import com.custom.glassdiscover.theme.ThemeMode
import com.custom.glassdiscover.theme.ThemePreferences
import com.custom.glassdiscover.theme.Tones
import com.custom.glassdiscover.web.GoogleAccount

/**
 * The first minutes of somebody new: the tabs, a few sites and a look, one screen each. Every screen can be passed over, and
 * all of it is in the settings too. Somebody who updates the app knows it already and never sees this by itself.
 */
class QuickStart(
    private val screen: Activity, private val dialogTheme: () -> Int,
    /** The look changed, so the settings below follow. */
    private val onLook: () -> Unit,
    private val onRestore: () -> Unit,
    private val onDone: () -> Unit
) {
    enum class Step { HELLO, TABS, SITES, LOOK, DONE }

    private val dp = screen.resources.displayMetrics.density
    private fun px(size: Int) = (size * dp).toInt()
    private val full = ViewGroup.LayoutParams.MATCH_PARENT
    private val wrap = ViewGroup.LayoutParams.WRAP_CONTENT
    private val cover = LinearLayout(screen)
    private var open = false
    private var step = Step.HELLO
    private val main = Handler(Looper.getMainLooper())
    private val waiting = HashSet<String>()
    private var typed = ""
    private var said = ""

    val isOpen get() = open

    fun show() {
        if (open) return
        open = true
        step = Step.values().getOrElse(at(screen)) { Step.HELLO }.takeIf { it in steps() } ?: Step.HELLO
        cover.id = R.id.quick_start
        cover.orientation = LinearLayout.VERTICAL
        cover.isClickable = true // nothing below it can be tapped
        cover.setOnApplyWindowInsetsListener { v, insets ->
            val bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout() or WindowInsets.Type.ime())
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }
        screen.addContentView(cover, FrameLayout.LayoutParams(full, full))
        draw(moved = false)
        cover.requestApplyInsets()
    }

    /** Goes away, and comes again the next time unless it is [over]. */
    fun hide(over: Boolean) {
        if (over) end(screen)
        if (!open) return
        open = false
        (cover.parent as? ViewGroup)?.removeView(cover)
        keys(false)
    }

    /** One screen back. False on the first one. */
    fun back(): Boolean {
        if (!open) return false
        val all = steps()
        val at = all.indexOf(step)
        if (at <= 0) return false
        go(all[at - 1])
        return true
    }

    /** Sites only make sense with the tab that shows them. */
    private fun steps() = Step.values().filter { it != Step.SITES || FeedOptions.shows(screen, FeedSource.MINE) }

    private fun go(to: Step) {
        step = to
        said = ""
        ThemePreferences.prefs(screen).edit().putInt(KEY, to.ordinal).apply()
        keys(false)
        draw(moved = true)
    }

    private fun next() {
        // What was typed and not yet sent still counts
        if (step == Step.SITES && typed.isNotBlank()) add(typed)
        val all = steps()
        val at = all.indexOf(step)
        if (at < all.size - 1) go(all[at + 1]) else finish(tips = true)
    }

    private fun finish(tips: Boolean) {
        if (tips) Tips.start(screen)
        hide(over = true)
        onDone()
    }

    private fun keys(shown: Boolean) {
        if (!shown) screen.getSystemService(InputMethodManager::class.java)?.hideSoftInputFromWindow(cover.windowToken, 0)
    }

    fun draw(moved: Boolean = false) {
        if (!open) return
        val look = Looks.current(screen)
        screen.window.statusBarColor = look.page
        screen.window.navigationBarColor = look.page
        val at = (cover.findViewById<View>(R.id.quick_start_scroll) as? ScrollView)?.scrollY ?: 0
        cover.removeAllViews()
        cover.setBackgroundColor(look.page)
        cover.addView(top(look))
        val box = LinearLayout(screen).apply { orientation = LinearLayout.VERTICAL; setPadding(px(24), px(12), px(24), px(20)) }
        when (step) {
            Step.HELLO -> hello(box, look)
            Step.TABS -> tabs(box, look)
            Step.SITES -> sites(box, look)
            Step.LOOK -> look(box, look)
            Step.DONE -> done(box, look)
        }
        val scroll = ScrollView(screen).apply { id = R.id.quick_start_scroll; isFillViewport = true; addView(box) }
        cover.addView(scroll, LinearLayout.LayoutParams(full, 0, 1f))
        cover.addView(button(R.id.quick_start_next, screen.getString(when (step) { Step.HELLO -> R.string.start_go; Step.DONE -> R.string.action_done; else -> R.string.start_next }), look) { next() },
            LinearLayout.LayoutParams(full, px(52)).apply { setMargins(px(24), px(8), px(24), px(16)) })
        if (moved) Motion.comeIn(box, 16f) else scroll.post { scroll.scrollTo(0, at) }
    }

    /** How far it is, and the way out. */
    private fun top(look: Palette) = LinearLayout(screen).apply {
        gravity = Gravity.CENTER_VERTICAL
        setPadding(px(24), px(8), px(12), 0)
        val all = steps()
        val dots = LinearLayout(screen).apply {
            contentDescription = screen.getString(R.string.start_step, all.indexOf(step) + 1, all.size)
            all.forEach { one ->
                addView(View(screen).apply {
                    background = GradientDrawable().apply { cornerRadius = 4 * dp; setColor(if (one.ordinal <= step.ordinal) look.accent else Tones.mix(look.line, look.soft, 0.3)) }
                }, LinearLayout.LayoutParams(px(if (one == step) 22 else 8), px(8)).apply { marginEnd = px(6) })
            }
        }
        addView(dots, LinearLayout.LayoutParams(0, wrap, 1f))
        if (step != Step.DONE) addView(link(R.id.quick_start_skip, R.string.start_skip, look) { finish(tips = false) })
        else addView(View(screen), LinearLayout.LayoutParams(1, px(48)))
    }

    private fun title(box: LinearLayout, words: String, more: Int, look: Palette) {
        box.addView(TextView(screen).apply {
            text = words
            textSize = 26f
            typeface = Typeface.DEFAULT_BOLD
            isAccessibilityHeading = true
            setTextColor(look.ink)
        })
        box.addView(TextView(screen).apply {
            id = R.id.quick_start_text
            setText(more)
            textSize = 16f
            setLineSpacing(0f, 1.2f)
            setTextColor(look.soft)
            setPadding(0, px(8), 0, px(16))
        })
    }

    private fun hello(box: LinearLayout, look: Palette) {
        box.gravity = Gravity.CENTER_VERTICAL
        box.addView(ImageView(screen).apply { setImageResource(R.drawable.ic_app); importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO }, LinearLayout.LayoutParams(px(84), px(84)).apply { bottomMargin = px(20) })
        title(box, screen.getString(R.string.start_hello, com.custom.glassdiscover.bridge.Launcher.APP), R.string.start_hello_more, look)
        box.addView(link(R.id.quick_start_backup, R.string.start_backup, look) { hide(over = true); onRestore() }.apply { setPadding(0, 0, px(12), 0) })
    }

    // ---- tabs ----------------------------------------------------------------------------------

    private fun tabs(box: LinearLayout, look: Palette) {
        title(box, screen.getString(R.string.start_tabs), R.string.start_tabs_more, look)
        TABS.forEach { (tab, name, says) ->
            val row = LinearLayout(screen).apply {
                gravity = Gravity.CENTER_VERTICAL
                setPadding(px(16), px(12), px(12), px(12))
                background = card(look)
                isFocusable = true
                tag = tab.name
            }
            val words = LinearLayout(screen).apply { orientation = LinearLayout.VERTICAL }
            words.addView(TextView(screen).apply { setText(name); textSize = 17f; typeface = Typeface.DEFAULT_BOLD; setTextColor(look.ink) })
            words.addView(TextView(screen).apply { setText(says); textSize = 14f; setTextColor(look.soft); setPadding(0, px(2), 0, 0) })
            row.addView(words, LinearLayout.LayoutParams(0, wrap, 1f))
            val on = FeedOptions.shows(screen, tab)
            val switch = Switch(screen).apply {
                isChecked = on
                isClickable = false
                isFocusable = false
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                thumbTintList = android.content.res.ColorStateList.valueOf(if (on) look.accent else look.soft)
                trackTintList = android.content.res.ColorStateList.valueOf(if (on) look.accent else look.soft).withAlpha(90)
            }
            row.addView(switch, LinearLayout.LayoutParams(wrap, wrap).apply { marginStart = px(12) })
            row.contentDescription = screen.getString(if (on) R.string.start_tab_on else R.string.start_tab_off, screen.getString(name), screen.getString(says))
            Motion.touch(row, look, 20f)
            row.setOnClickListener { turn(tab, !on) }
            box.addView(row, LinearLayout.LayoutParams(full, wrap).apply { bottomMargin = px(10) })
        }
    }

    private fun turn(tab: FeedSource, on: Boolean) {
        if (on) FeedOptions.showTab(screen, tab)
        else if (!FeedOptions.hideTab(screen, tab)) return Toast.makeText(screen, R.string.tabs_one_stays, Toast.LENGTH_LONG).show()
        FeedOptions.settle(screen)
        draw()
    }

    // ---- sites ---------------------------------------------------------------------------------

    private fun sites(box: LinearLayout, look: Palette) {
        title(box, screen.getString(R.string.start_sites), R.string.start_sites_more, look)
        val line = LinearLayout(screen).apply { gravity = Gravity.CENTER_VERTICAL; background = card(look) }
        val edit = EditText(screen).apply {
            id = R.id.quick_start_edit
            background = null
            setHint(R.string.start_sites_hint)
            setHintTextColor(look.soft)
            setTextColor(look.ink)
            textSize = 16f
            isSingleLine = true
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            imeOptions = EditorInfo.IME_ACTION_DONE or EditorInfo.IME_FLAG_NO_EXTRACT_UI
            setPadding(px(16), 0, px(8), 0)
            setText(typed)
            setSelection(typed.length)
            filters = arrayOf(android.text.InputFilter.LengthFilter(500))
            addTextChangedListener(object : android.text.TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
                override fun afterTextChanged(s: android.text.Editable?) { typed = s?.toString().orEmpty() }
            })
            setOnEditorActionListener { _, _, _ -> if (typed.isNotBlank()) add(typed); true }
        }
        line.addView(edit, LinearLayout.LayoutParams(0, px(54), 1f))
        line.addView(link(R.id.quick_start_add, R.string.start_sites_add, look) { if (typed.isNotBlank()) add(typed) })
        box.addView(line, LinearLayout.LayoutParams(full, wrap))
        if (said.isNotEmpty()) box.addView(TextView(screen).apply {
            id = R.id.quick_start_said
            text = said
            textSize = 14f
            setTextColor(look.ink)
            accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
            setPadding(px(4), px(10), 0, 0)
        })
        val mine = MySites(screen).list()
        val topics = mine.mapNotNull { Topics.of(it.feed)?.lowercase() }.toSet()
        box.addView(TextView(screen).apply {
            setText(R.string.start_topics)
            textSize = 14f
            isAccessibilityHeading = true
            setTextColor(look.soft)
            setPadding(0, px(18), 0, px(10))
        })
        screen.resources.getStringArray(R.array.start_topics).toList().chunked(2).forEach { two ->
            val row = LinearLayout(screen)
            two.forEachIndexed { i, topic ->
                val on = topic.lowercase() in topics
                row.addView(pill(if (topic in waiting) screen.getString(R.string.start_topic_wait, topic) else topic, on, look) { flip(topic, on) }.apply { tag = topic }, LinearLayout.LayoutParams(0, px(48), 1f).apply { if (i == 1) marginStart = px(8) })
            }
            box.addView(row, LinearLayout.LayoutParams(full, wrap).apply { bottomMargin = px(8) })
        }
        val named = mine.filter { Topics.of(it.feed)?.lowercase().let { t -> t == null || screen.resources.getStringArray(R.array.start_topics).none { it.lowercase() == t } } }
        if (named.isNotEmpty()) box.addView(TextView(screen).apply {
            id = R.id.quick_start_named
            text = screen.getString(R.string.start_sites_now, named.joinToString(", ") { it.title })
            textSize = 14f
            setTextColor(look.soft)
            setPadding(0, px(8), 0, 0)
        })
    }

    private fun flip(topic: String, on: Boolean) {
        if (topic in waiting) return
        if (on) {
            MySites(screen).list().firstOrNull { Topics.of(it.feed).equals(topic, ignoreCase = true) }?.let { MySites(screen).remove(it.id) }
            ThemePreferences.noteWebChange(screen)
            return draw()
        }
        waiting += topic
        work { it.addTopic(topic) to topic }
        draw()
    }

    /** An address or a name of a channel, or else a subject to follow. */
    private fun add(what: String) {
        val text = what.trim()
        typed = ""
        said = screen.getString(R.string.start_sites_looking, text.take(60))
        keys(false)
        work { sites -> (sites.add(text).let { if (it == MySites.Added.NOT_AN_ADDRESS || it == MySites.Added.NO_ANSWER && !text.contains('.')) sites.addTopic(text) else it }) to text }
        draw()
    }

    private fun work(find: (MySites) -> Pair<MySites.Added, String>) {
        val app = screen.applicationContext
        Thread {
            val (how, what) = runCatching { find(MySites(app)) }.getOrElse { MySites.Added.NO_ANSWER to "" }
            if (how == MySites.Added.OK) ThemePreferences.noteWebChange(app)
            main.post {
                val topic = waiting.remove(what)
                // A topic that was tapped shows by itself that it is there
                said = if (topic && (how == MySites.Added.OK || how == MySites.Added.ALREADY)) "" else screen.getString(words(how))
                if (open && step == Step.SITES) draw()
                // Somebody who went on already hears what didn't work
                else if (!screen.isDestroyed && how != MySites.Added.OK && how != MySites.Added.ALREADY) Toast.makeText(app, words(how), Toast.LENGTH_LONG).show()
            }
        }.start()
    }

    // ---- look ----------------------------------------------------------------------------------

    private var chooser: LookChooser? = null
    private val choices by lazy { LinearLayout(screen).apply { orientation = LinearLayout.VERTICAL } }

    private fun look(box: LinearLayout, look: Palette) {
        title(box, screen.getString(R.string.start_look), R.string.start_look_more, look)
        box.addView(StylePreview(screen).apply { show(look); importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO }, LinearLayout.LayoutParams(full, px(190)))
        val mode = ThemePreferences.getThemeMode(screen)
        val row = LinearLayout(screen)
        listOf(ThemeMode.SYSTEM to R.string.theme_system, ThemeMode.LIGHT to R.string.theme_light, ThemeMode.DARK to R.string.theme_dark).forEachIndexed { i, (value, name) ->
            row.addView(pill(screen.getString(name), mode == value, look) { ThemePreferences.setThemeMode(screen, value); changed() }.apply { tag = value.name }, LinearLayout.LayoutParams(0, px(44), 1f).apply { if (i > 0) marginStart = px(8) })
        }
        box.addView(row, LinearLayout.LayoutParams(full, wrap).apply { topMargin = px(14) })
        (choices.parent as? ViewGroup)?.removeView(choices)
        val chooser = chooser ?: LookChooser(screen, choices, dialogTheme) { changed() }.also { chooser = it }
        chooser.drawShort()
        box.addView(choices)
    }

    private fun changed() {
        onLook()
        draw()
    }

    // ---- the end -------------------------------------------------------------------------------

    private fun done(box: LinearLayout, look: Palette) {
        box.gravity = Gravity.CENTER_VERTICAL
        title(box, screen.getString(R.string.start_done), R.string.start_done_more, look)
        val left = ArrayList<Int>()
        if (!Settings.canDrawOverlays(screen)) left += R.string.start_left_overlay
        if (FeedOptions.shows(screen, FeedSource.DISCOVER) && !GoogleAccount.isIn(screen)) left += R.string.start_left_google
        if (left.isEmpty()) return
        box.addView(LinearLayout(screen).apply {
            id = R.id.quick_start_left
            orientation = LinearLayout.VERTICAL
            background = card(look)
            setPadding(px(18), px(14), px(18), px(14))
            addView(TextView(screen).apply { setText(R.string.start_left); textSize = 16f; typeface = Typeface.DEFAULT_BOLD; setTextColor(look.ink) })
            left.forEach { addView(TextView(screen).apply { setText(it); textSize = 15f; setTextColor(look.soft); setPadding(0, px(6), 0, 0) }) }
        }, LinearLayout.LayoutParams(full, wrap))
    }

    // ---- pieces --------------------------------------------------------------------------------

    private fun card(look: Palette) = GradientDrawable().apply {
        cornerRadius = 20 * dp
        setColor(look.card)
        setStroke(px(1).coerceAtLeast(1), look.line)
    }

    private fun button(name: Int, words: String, look: Palette, press: () -> Unit) = pill(words, true, look, press).apply { id = name; textSize = 16f; isSelected = false }

    private fun pill(words: String, chosen: Boolean, look: Palette, press: () -> Unit) = TextView(screen).apply {
        text = words
        textSize = 14f
        typeface = Typeface.DEFAULT_BOLD
        gravity = Gravity.CENTER
        maxLines = 2
        setPadding(px(8), 0, px(8), 0)
        isFocusable = true
        isSelected = chosen
        setTextColor(if (chosen) look.onAccent else look.ink)
        background = GradientDrawable().apply {
            cornerRadius = 999 * dp
            if (chosen) setColor(look.accent) else setStroke(px(1).coerceAtLeast(1), Tones.mix(look.line, look.soft, 0.4))
        }
        Motion.touch(this, look, 999f)
        setOnClickListener { press() }
    }

    private fun link(name: Int, words: Int, look: Palette, press: () -> Unit) = TextView(screen).apply {
        id = name
        setText(words)
        textSize = 15f
        typeface = Typeface.DEFAULT_BOLD
        gravity = Gravity.CENTER_VERTICAL
        minHeight = px(48)
        minWidth = px(48)
        setPadding(px(12), 0, px(12), 0)
        isFocusable = true
        setTextColor(look.accent)
        Motion.touch(this, look, 12f)
        setOnClickListener { press() }
    }

    companion object {
        /** Which screen it is on, or [OVER]. Nothing at all: nobody has looked yet whether this person is new. */
        private const val KEY = "quick_start"
        private const val OVER = -1
        private val TABS = listOf(
            Triple(FeedSource.DISCOVER, R.string.feed_source_discover, R.string.start_discover),
            Triple(FeedSource.NEWS, R.string.feed_source_news, R.string.start_news),
            Triple(FeedSource.MINE, R.string.tab_mine, R.string.start_mine),
            Triple(FeedSource.LATER, R.string.tab_later, R.string.start_later)
        )

        private fun at(context: Context) = ThemePreferences.prefs(context).getInt(KEY, 0)

        fun end(context: Context) = ThemePreferences.prefs(context).edit().putInt(KEY, OVER).apply()

        /** From Help, for somebody who wants it again. */
        fun again(context: Context) = ThemePreferences.prefs(context).edit().putInt(KEY, 0).apply()

        /** Only an app that was installed and never updated belongs to somebody new. That is settled once. */
        fun isDue(context: Context): Boolean {
            val prefs = ThemePreferences.prefs(context)
            if (prefs.contains(KEY)) return prefs.getInt(KEY, OVER) != OVER
            val fresh = runCatching { context.packageManager.getPackageInfo(context.packageName, 0).let { it.firstInstallTime == it.lastUpdateTime } }.getOrDefault(false)
            // Sites or a chosen look are there already after a reset or a restore
            val new = fresh && !MySites(context).everHad()
            prefs.edit().putInt(KEY, if (new) 0 else OVER).apply()
            return new
        }

        fun words(how: MySites.Added) = when (how) {
            MySites.Added.OK -> R.string.share_followed
            MySites.Added.ALREADY -> R.string.share_already
            MySites.Added.REDDIT -> R.string.share_reddit
            MySites.Added.TOO_MANY -> R.string.share_full
            MySites.Added.NO_ANSWER -> R.string.share_no_answer
            MySites.Added.NO_NEWS -> R.string.share_no_news
            MySites.Added.NO_PERSON -> R.string.share_no_person
            MySites.Added.NO_PROJECT -> R.string.share_no_project
            else -> R.string.share_no_feed
        }
    }
}
