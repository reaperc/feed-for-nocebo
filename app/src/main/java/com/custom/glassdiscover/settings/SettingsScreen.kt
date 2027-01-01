package com.custom.glassdiscover.settings

import android.app.Activity
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityNodeInfo
import android.view.animation.DecelerateInterpolator
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import com.custom.glassdiscover.BuildConfig
import com.custom.glassdiscover.R
import com.custom.glassdiscover.mine.MySites
import com.custom.glassdiscover.mine.Offline
import com.custom.glassdiscover.mine.Sources
import com.custom.glassdiscover.mine.Widgets
import com.custom.glassdiscover.theme.Backup
import com.custom.glassdiscover.theme.FeedOptions
import com.custom.glassdiscover.theme.FeedSource
import com.custom.glassdiscover.theme.Looks
import com.custom.glassdiscover.theme.Modes
import com.custom.glassdiscover.theme.Palette
import com.custom.glassdiscover.theme.SetupColors
import com.custom.glassdiscover.theme.ThemeMode
import com.custom.glassdiscover.theme.ThemePreferences
import com.custom.glassdiscover.theme.Tones
import com.custom.glassdiscover.web.Updates

/**
 * The settings as a short list with a page behind each line, and a search over all of them. What a line does when it's
 * pressed belongs to the activity: this class only says where it stands and what it shows.
 */
class SettingsScreen(private val screen: Activity, private val onOption: (FeedOptions.Option) -> Unit, private val onSpecial: (Special) -> Unit, private val onProfile: () -> Unit = {}) {
    private val dp = screen.resources.displayMetrics.density
    private fun px(size: Int) = (size * dp).toInt()
    private val full = ViewGroup.LayoutParams.MATCH_PARENT
    private val wrap = ViewGroup.LayoutParams.WRAP_CONTENT

    private val scroll: ScrollView = screen.requireViewById(R.id.settings_scroll)
    private val content: View = screen.requireViewById(R.id.setup_content)
    private val head: View = screen.requireViewById(R.id.page_head)
    private val title: TextView = screen.requireViewById(R.id.page_title)
    private val homeHead: View = screen.requireViewById(R.id.home_head)
    private val list: LinearLayout = screen.requireViewById(R.id.home_list)
    private val searchBox: View = screen.requireViewById(R.id.search_box)
    private val search: EditText = screen.requireViewById(R.id.settings_search)
    private val clear: View = screen.requireViewById(R.id.search_clear)
    private val results: LinearLayout = screen.requireViewById(R.id.search_results)
    private val setupLeft: TextView = screen.requireViewById(R.id.text_setup_left)

    /** One line that stays where it is while its words and colors change, so a screen reader keeps its place too. */
    private inner class Row(val view: View, val name: TextView, val value: TextView, val switch: Switch?, val icon: ImageView?, val arrow: ImageView?, val says: () -> String, val isOn: (() -> Boolean)?) {
        fun refresh(look: Palette) {
            val now = says()
            name.setTextColor(look.ink)
            value.text = now
            value.visibility = if (now.isEmpty()) View.GONE else View.VISIBLE
            value.setTextColor(if (icon == null && plain) look.accent else look.soft)
            view.contentDescription = if (now.isEmpty()) name.text else "${name.text}: $now"
            icon?.imageTintList = ColorStateList.valueOf(look.accent)
            arrow?.imageTintList = ColorStateList.valueOf(look.soft)
            switch?.let {
                it.isChecked = isOn!!()
                val states = arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf())
                it.thumbTintList = ColorStateList(states, intArrayOf(look.accent, Tones.mix(look.card, look.ink, 0.65)))
                it.trackTintList = ColorStateList(states, intArrayOf(look.accent, look.ink))
            }
        }
        /** False for a line whose second line explains it and isn't a choice. */
        var plain = true
    }

    private class Folded(val head: View, val sign: ImageView, val inside: View)

    private val rows = ArrayList<Row>()
    private val lines = HashMap<Page, Row>()
    private val byItem = HashMap<Item, Row>()
    private val cards = ArrayList<View>()
    private val titles = ArrayList<TextView>()
    private val folded = HashMap<Item, Folded>()
    /** Cards that only show while an option is on. */
    private val depends = ArrayList<Pair<View, FeedOptions.Option>>()

    var page: Page? = null
        private set
    private val blocked: BlockedPage
    private val ways: WaysPage
    private val interests: InterestsPage
    private val profiles: ProfilesPage
    private var homeAt = 0
    private var stepsLeft = 0
    private var tip = false

    init {
        if (screen.resources.configuration.fontScale > 1.3f) stackButtons()
        Page.values().forEach { p ->
            if (p.rows == 0) return@forEach
            val into: LinearLayout = screen.requireViewById(p.rows)
            Plan.SECTIONS.getValue(p).forEach { section -> build(into, section) }
        }
        val card = card(list)
        Page.values().filter { it.under == null }.forEach { p -> lines[p] = row(card, screen.getString(p.title), p.icon, { summary(p) }, null) { open(p) } }
        cards += results
        cards += searchBox
        blocked = BlockedPage(screen, screen.requireViewById(R.id.page_blocked), { into, name, says, isOn, press ->
            // Not one of the lines that stay, so it isn't kept with them
            row(into, name, 0, says, isOn, press = press).also { rows -= it; it.plain = false }::refresh
        }, ::dialogTheme) { refresh() }
        ways = WaysPage(screen, screen.requireViewById(R.id.page_ways), { into, name, says, press ->
            row(into, name, 0, says, null, press = press).also { rows -= it }::refresh
        }, ::dialogTheme) { refresh() }
        interests = InterestsPage(screen, screen.requireViewById(R.id.interests_lists), { into, name, says, press ->
            row(into, name, 0, says, null, press = press).also { rows -= it }::refresh
        }, ::dialogTheme) { refresh() }
        profiles = ProfilesPage(screen, screen.requireViewById(R.id.page_profiles), { into, name, says, press ->
            row(into, name, 0, says, null, press = press).also { rows -= it; it.plain = false }::refresh
        }, ::dialogTheme) { onProfile() }
        screen.requireViewById<View>(R.id.page_back).setOnClickListener { back() }
        clear.setOnClickListener { search.setText("") }
        search.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) = Unit
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) = Unit
            override fun afterTextChanged(s: Editable?) = show()
        })
        search.setOnEditorActionListener { _, _, _ -> hideKeyboard(); true }
        show()
    }

    private fun dialogTheme() = if (ThemePreferences.isDarkResolved(screen)) android.R.style.Theme_DeviceDefault_Dialog_Alert else android.R.style.Theme_DeviceDefault_Light_Dialog_Alert

    /** With large letters, a button beside the words of a setup card leaves them no room, so it goes below. */
    private fun stackButtons() {
        listOf(R.id.btn_allow_overlay, R.id.btn_sign_in, R.id.btn_open_launcher, R.id.btn_battery_settings).forEach { id ->
            val button: View = screen.requireViewById(id)
            val card = button.parent as LinearLayout
            val words = card.getChildAt(1) as LinearLayout
            card.removeView(button)
            words.addView(button, LinearLayout.LayoutParams(wrap, wrap).apply { topMargin = px(8) })
        }
    }

    // ---- building ----------------------------------------------------------------------------

    private fun card(into: LinearLayout): LinearLayout = LinearLayout(screen).also {
        it.orientation = LinearLayout.VERTICAL
        it.setPadding(px(4), px(6), px(4), px(6))
        it.clipToOutline = true
        into.addView(it, LinearLayout.LayoutParams(full, wrap).apply { bottomMargin = px(16) })
        cards += it
    }

    private fun build(into: LinearLayout, section: Section) {
        if (!section.more) into.addView(TextView(screen).apply {
            setText(section.title)
            textSize = 14f
            typeface = Typeface.DEFAULT_BOLD
            setPadding(px(4), px(4), px(4), px(8))
            isAccessibilityHeading = true
            titles += this
            section.needs?.let { depends += this to it }
        })
        val card = card(into)
        section.needs?.let { depends += card to it }
        var inside = card
        if (section.more) {
            val names = section.items.joinToString(", ") { screen.getString(nameOf(it)) }
            val top = row(card, screen.getString(section.title), 0, { names }, null) { fold(section) }
            top.plain = false
            inside = LinearLayout(screen).apply { orientation = LinearLayout.VERTICAL; visibility = View.GONE }
            card.addView(inside)
            section.items.forEach { folded[it] = Folded(top.view, top.arrow!!, inside) }
            top.arrow!!.rotation = 90f
            top.view.stateDescription = screen.getString(R.string.more_closed)
        }
        section.items.forEach { item ->
            val option = item.option
            val two = option != null && isSwitch(option)
            byItem[item] = row(inside, screen.getString(nameOf(item)), 0, { valueOf(item) }, if (two) ({ isOn(option!!) }) else null, arrow = item.special != null && item.special !in TIMED && item.special != Special.DIAGNOSTICS && item.special != Special.RESET) {
                if (option != null) onOption(option) else onSpecial(item.special!!)
            }.also {
                item.special?.let { s -> it.view.id = s.id }
                it.plain = option != null || item.special == Special.HIDDEN_WORDS || item.special == Special.WAYS || item.special == Special.INTERESTS || item.special == Special.BLOCKED || item.special == Special.TAB_ORDER || item.special == Special.WIDGET_ORDER || item.special!! in TIMED
            }
        }
    }

    private fun row(into: LinearLayout, name: String, icon: Int, says: () -> String, isOn: (() -> Boolean)?, arrow: Boolean = isOn == null, press: () -> Unit): Row {
        val line = LinearLayout(screen).apply {
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = px(60)
            isClickable = true
            isFocusable = true
            setPadding(px(12), px(8), px(12), px(8))
            setBackgroundResource(android.util.TypedValue().also { screen.theme.resolveAttribute(android.R.attr.selectableItemBackground, it, true) }.resourceId)
            setOnClickListener { press() }
        }
        val sign = if (icon == 0) null else ImageView(screen).apply { setImageResource(icon) }
        sign?.let { line.addView(it, LinearLayout.LayoutParams(px(24), px(24)).apply { marginEnd = px(16) }) }
        val label = TextView(screen).apply { text = name; textSize = 16f }
        val value = TextView(screen).apply { textSize = 14f; setPadding(0, px(1), 0, 0) }
        line.addView(LinearLayout(screen).apply {
            orientation = LinearLayout.VERTICAL
            addView(label)
            addView(value)
        }, LinearLayout.LayoutParams(0, wrap, 1f))
        val switch = isOn?.let {
            Switch(screen).apply {
                background = null
                isClickable = false
                isFocusable = false
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            }
        }
        switch?.let { line.addView(it, LinearLayout.LayoutParams(wrap, wrap).apply { marginStart = px(12) }) }
        val point = if (arrow && isOn == null) ImageView(screen).apply { setImageResource(R.drawable.ic_chevron) } else null
        point?.let { line.addView(it, LinearLayout.LayoutParams(px(20), px(20)).apply { marginStart = px(12) }) }
        if (switch != null) line.accessibilityDelegate = object : View.AccessibilityDelegate() {
            override fun onInitializeAccessibilityNodeInfo(host: View, info: AccessibilityNodeInfo) {
                super.onInitializeAccessibilityNodeInfo(host, info)
                info.className = Switch::class.java.name
                info.isCheckable = true
                info.isChecked = switch.isChecked
            }
        } else line.accessibilityDelegate = object : View.AccessibilityDelegate() {
            override fun onInitializeAccessibilityNodeInfo(host: View, info: AccessibilityNodeInfo) {
                super.onInitializeAccessibilityNodeInfo(host, info)
                info.className = android.widget.Button::class.java.name
            }
        }
        into.addView(line, LinearLayout.LayoutParams(full, wrap))
        return Row(line, label, value, switch, sign, point, says, isOn).also { rows += it }
    }

    /** A minute of the day the way the phone writes times. */
    fun clock(minute: Int): String = android.text.format.DateFormat.getTimeFormat(screen).format(java.util.Calendar.getInstance().apply { set(java.util.Calendar.HOUR_OF_DAY, minute / 60); set(java.util.Calendar.MINUTE, minute % 60) }.time)

    private fun colorsOf(mode: Modes.Mode) = screen.getString(Modes.styleOf(screen, mode)?.name ?: R.string.mode_usual)

    private fun nameOf(item: Item) = item.option?.title ?: item.special!!.title

    private fun valueOf(item: Item): String = item.option?.let { screen.getString(it.labels[FeedOptions.get(screen, it)]) } ?: when (item.special!!) {
        Special.HIDDEN_WORDS -> FeedOptions.hidden(screen).size.let { if (it == 0) screen.getString(R.string.hidden_none) else it.toString() }
        Special.WAYS -> com.custom.glassdiscover.web.Ways.list(screen).size.let { if (it == 0) screen.getString(R.string.ways_none) else count(R.plurals.sum_ways, it) }
        Special.INTERESTS -> learning()
        Special.BLOCKED -> leftOut().ifEmpty { screen.getString(R.string.blocked_none) }
        Special.TAB_ORDER -> FeedOptions.tabOrder(screen).joinToString(", ") { screen.getString(FeedOptions.tabName(it)) }
        Special.WIDGET_ORDER -> shown()
        Special.HOME_ADD -> screen.getString(if (com.custom.glassdiscover.home.HomeWidget.ids(screen).isEmpty()) R.string.home_add_says else R.string.home_add_there)
        Special.VOICE_BETTER -> screen.getString(if (com.custom.glassdiscover.listen.Voices.hasBetter(screen)) R.string.voice_better_there else R.string.voice_better_says)
        Special.VOICE_CHOOSE -> com.custom.glassdiscover.listen.Voices.now(screen).let { if (it.isEmpty()) screen.getString(R.string.voice_choose_says) else screen.getString(R.string.voice_choose_now, it) }
        Special.PREVIEW -> screen.getString(R.string.preview_says)
        Special.DIAGNOSTICS -> screen.getString(R.string.diagnostics_says)
        Special.RESET -> screen.getString(R.string.reset_says)
        Special.MORNING_FROM -> clock(Modes.from(screen, Modes.Mode.MORNING))
        Special.MORNING_TO -> clock(Modes.to(screen, Modes.Mode.MORNING))
        Special.MORNING_LOOK -> colorsOf(Modes.Mode.MORNING)
        Special.NIGHT_FROM -> clock(Modes.from(screen, Modes.Mode.NIGHT))
        Special.NIGHT_TO -> clock(Modes.to(screen, Modes.Mode.NIGHT))
        Special.NIGHT_LOOK -> colorsOf(Modes.Mode.NIGHT)
        Special.QUIET_FROM -> clock(com.custom.glassdiscover.mine.Quiet.from(screen))
        Special.QUIET_TO -> clock(com.custom.glassdiscover.mine.Quiet.to(screen))
        Special.TRANSLATE_TO -> com.custom.glassdiscover.read.Languages.let { l -> if (l.chosen(screen).isEmpty()) screen.getString(R.string.tr_phone, l.name(l.phone(screen))) else l.name(l.chosen(screen)) }
        Special.TRANSLATE_KEPT -> com.custom.glassdiscover.read.Languages.kept(screen).let { k -> if (k.isEmpty()) screen.getString(R.string.tr_none) else screen.getString(R.string.tr_size, Math.ceil(k.sumOf { it.second } / 1_000_000.0).toInt()) }
        Special.NOTES -> screen.getString(R.string.about_notes_says)
        Special.GITHUB -> screen.getString(R.string.about_github_says)
        Special.PROBLEM -> screen.getString(R.string.about_problem_says)
        Special.LICENSES -> screen.getString(R.string.about_licenses_says)
        Special.STYLE_SHARE -> screen.getString(R.string.style_share_says)
        Special.STYLE_USE -> screen.getString(R.string.style_use_says)
        Special.STYLE_BACK -> screen.getString(R.string.style_back_says)
    }

    /** Whether it learns, and how many topics it found. */
    private fun learning() = if (!FeedOptions.isOn(screen, FeedOptions.LEARN)) screen.getString(R.string.option_off) else MySites(screen).list().count { it.auto }.let { if (it == 0) screen.getString(R.string.interests_on) else count(R.plurals.sum_interests, it) }

    /** How many sources are blocked, and how many take a break. */
    private fun leftOut() = listOf(R.plurals.sum_blocked to Sources.blocked(screen).size, R.plurals.sum_resting to com.custom.glassdiscover.mine.Breaks.list(screen).size)
        .filter { it.second > 0 }.joinToString(", ") { (words, n) -> screen.resources.getQuantityString(words, n, n) }

    /** The widgets that are on, in their order. */
    private fun shown() = Widgets.order(screen).filter { Widgets.isOn(screen, it) }.joinToString(", ") { screen.getString(it.title) }.ifEmpty { screen.getString(R.string.widgets_none) }

    // ---- what shows --------------------------------------------------------------------------

    /** How much of the setup still waits, and whether there's only a tip left. */
    fun steps(left: Int, tip: Boolean) {
        stepsLeft = left
        this.tip = tip
        if (left > 0 && page == Page.SETUP) page = null
    }

    /** New words and colors on everything. */
    fun refresh() {
        val look = Looks.current(screen)
        cards.forEach { SetupColors.card(it, look) }
        titles.forEach { it.setTextColor(look.soft) }
        blocked.paint(look)
        ways.paint(look)
        interests.paint(look)
        profiles.paint(look)
        depends.forEach { (view, option) -> view.visibility = if (FeedOptions.isOn(screen, option)) View.VISIBLE else View.GONE }
        rows.forEach { it.refresh(look) }
        // Only once there is something to go back to
        byItem.entries.first { it.key.special == Special.STYLE_BACK }.value.view.visibility = if (com.custom.glassdiscover.theme.StyleCode.hasBefore(screen)) View.VISIBLE else View.GONE
        search.setHintTextColor(look.soft)
        screen.requireViewById<ImageView>(R.id.search_icon).imageTintList = ColorStateList.valueOf(look.soft)
        (clear as ImageView).imageTintList = ColorStateList.valueOf(look.soft)
        screen.requireViewById<ImageView>(R.id.page_back).imageTintList = ColorStateList.valueOf(look.ink)
        val sites = MySites(screen).list().size
        screen.requireViewById<TextView>(R.id.text_sites).text = if (sites == 0) screen.getString(R.string.sites_none) else screen.resources.getQuantityString(R.plurals.sites_some, sites, sites)
        screen.requireViewById<TextView>(R.id.text_offline).text = offline()
        screen.requireViewById<TextView>(R.id.text_media).text = screen.getString(R.string.radio_note) + "\n\n" + screen.getString(R.string.brief_note) + "\n\n" + screen.getString(R.string.media_note)
        setupLeft.text = screen.resources.getQuantityString(R.plurals.setup_left, stepsLeft, stepsLeft)
        show()
    }

    private fun count(words: Int, n: Int) = screen.resources.getQuantityString(words, n, n)

    private fun saved(holds: Offline.Holds): String {
        val stories = count(R.plurals.offline_stories, holds.stories)
        val episodes = count(R.plurals.offline_episodes, holds.episodes)
        return if (holds.episodes == 0) stories else if (holds.stories == 0) episodes else screen.getString(R.string.offline_both, stories, episodes)
    }

    /** What is on the phone for the way without a connection. */
    private fun offline(): String {
        val holds = Offline(screen).holds()
        val at = Offline.lastLook(screen)
        if (holds.stories + holds.episodes == 0) return screen.getString(if (Offline.isOn(screen)) R.string.offline_none else R.string.offline_off)
        return screen.getString(R.string.offline_holds, saved(holds), android.text.format.Formatter.formatShortFileSize(screen, holds.bytes)) +
            if (at == 0L) "" else " " + screen.getString(R.string.offline_looked, ago(screen, at))
    }

    /** What stands under a line of the list: its page in a few words. */
    private fun summary(page: Page): String {
        fun now(option: FeedOptions.Option) = screen.getString(option.labels[FeedOptions.get(screen, option)])
        return when (page) {
            Page.SETUP -> screen.getString(if (stepsLeft > 0) R.string.sum_setup_left else if (tip) R.string.sum_setup_tip else R.string.sum_setup_ok)
            Page.LOOK -> screen.getString(R.string.sum_look, screen.getString(Looks.chosen(screen, ThemePreferences.isDarkResolved(screen)).name), now(FeedOptions.TEXT_SIZE).lowercase()) +
                if (ThemePreferences.getThemeMode(screen) == ThemeMode.SYSTEM) screen.getString(R.string.sum_look_follow) else ""
            Page.STORIES -> FeedOptions.hidden(screen).size.let { screen.getString(intArrayOf(R.string.sum_stories_web, R.string.sum_stories_reader, R.string.sum_stories_full)[FeedOptions.get(screen, FeedOptions.OPEN)]) + if (it == 0) "" else ", " + screen.resources.getQuantityString(R.plurals.sum_hidden, it, it) }
            Page.WAYS, Page.INTERESTS -> ""
            Page.PROFILES -> if (com.custom.glassdiscover.theme.Profiles.hasMore(screen)) screen.getString(R.string.sum_profiles, com.custom.glassdiscover.theme.Profiles.name(screen)) else screen.getString(R.string.sum_profiles_none)
            Page.BLOCKED -> leftOut().ifEmpty { screen.getString(R.string.sum_blocked_none) }
            Page.READING -> Plan.SECTIONS.getValue(Page.READING).flatMap { it.items }.filter { it.option != null && it.option !== FeedOptions.MARK_COLOR }.count { if (it.option === FeedOptions.READ_FOLLOW) com.custom.glassdiscover.read.Follow.isOn(screen) else FeedOptions.isOn(screen, it.option!!) }.let { if (it == 0) screen.getString(R.string.sum_reading_plain) else screen.resources.getQuantityString(R.plurals.sum_reading, it, it) }
            Page.MINE -> MySites(screen).list().size.let { if (it == 0) screen.getString(R.string.sum_mine_none) else screen.resources.getQuantityString(R.plurals.backup_sites, it, it) }
            Page.WIDGETS -> Widgets.order(screen).filter { Widgets.isOn(screen, it) }.map { screen.getString(it.title) }.let { if (it.size < 4) shown() else screen.getString(R.string.sum_widgets, it[0], it[1], it.size - 2) }
            Page.MEDIA -> if (!FeedOptions.playsHere(screen)) screen.getString(R.string.sum_media_outside) else screen.getString(R.string.sum_media, now(FeedOptions.AUTOPLAY).replaceFirstChar { it.lowercase() })
            Page.OFFLINE -> Offline(screen).holds().let {
                if (!Offline.isOn(screen)) screen.getString(R.string.sum_offline_off)
                else if (it.stories + it.episodes == 0) screen.getString(R.string.sum_offline_none)
                else screen.getString(R.string.sum_offline, saved(it))
            }
            Page.TABS -> {
                val source = ThemePreferences.getFeedSource(screen)
                if (source.opensOtherApp) screen.getString(R.string.sum_tabs_other, screen.getString(if (source == FeedSource.GOOGLE_APP) R.string.feed_source_google_app else R.string.feed_source_browser))
                else FeedOptions.tabOrder(screen).filterNot { (it == FeedSource.MINE && FeedOptions.get(screen, FeedOptions.MY_TAB) == 1) || (it == FeedSource.LATER && FeedOptions.get(screen, FeedOptions.LATER_TAB) == 1) }
                    .joinToString(", ") { screen.getString(FeedOptions.tabName(it)) }
            }
            Page.MODES -> if (!Modes.isOn(screen)) screen.getString(R.string.option_off) else Modes.now(screen).let { now ->
                if (now == null) screen.getString(R.string.sum_modes_on, clock(Modes.from(screen, Modes.Mode.MORNING)), clock(Modes.from(screen, Modes.Mode.NIGHT)))
                else screen.getString(if (now == Modes.Mode.MORNING) R.string.sum_modes_morning else R.string.sum_modes_night, clock(Modes.to(screen, now)))
            }
            Page.ABOUT -> Updates.known(screen).let { if (it == null) screen.getString(R.string.about, Updates.name()) else screen.getString(R.string.sum_about_newer, Updates.name(), Updates.name(it.version)) }
            Page.BACKUP -> Backup.state(screen).let {
                screen.getString(if (it == null) R.string.sum_backup_none else if (it.lost || it.held) R.string.sum_backup_look else if (it.stays) R.string.sum_backup_kept else R.string.sum_backup_once)
            }
        }
    }

    private fun show() {
        val words = search.text.toString().trim()
        val home = page == null
        val looking = home && words.isNotEmpty()
        head.visibility = if (home) View.GONE else View.VISIBLE
        page?.let { title.setText(it.title) }
        homeHead.visibility = if (home && !looking) View.VISIBLE else View.GONE
        searchBox.visibility = if (home) View.VISIBLE else View.GONE
        clear.visibility = if (looking) View.VISIBLE else View.GONE
        list.visibility = if (home && !looking) View.VISIBLE else View.GONE
        // Until everything works, the cards of the setup stand on the list itself
        val setupHere = home && !looking && stepsLeft > 0
        setupLeft.visibility = if (setupHere) View.VISIBLE else View.GONE
        lines.getValue(Page.SETUP).view.visibility = if (stepsLeft > 0) View.GONE else View.VISIBLE
        Page.values().forEach { screen.requireViewById<View>(it.box).visibility = if (page == it || it == Page.SETUP && setupHere) View.VISIBLE else View.GONE }
        results.visibility = if (looking) View.VISIBLE else View.GONE
        if (looking) find(words)
        val update = screen.requireViewById<View>(R.id.text_update)
        if (update.tag == NEWS) update.visibility = if (home && !looking) View.VISIBLE else View.GONE
        content.accessibilityPaneTitle = screen.getString(page?.title ?: R.string.app_name)
    }

    /** The line about a newer version, which only belongs on the list. */
    fun news(there: Boolean) {
        val update = screen.requireViewById<View>(R.id.text_update)
        update.tag = if (there) NEWS else null
        update.visibility = if (there && page == null && search.text.isBlank()) View.VISIBLE else View.GONE
    }

    // ---- moving about ------------------------------------------------------------------------

    /** Opens a page, at one of its lines or cards if [at] names one. */
    fun open(to: Page, at: View? = null) {
        if (page == null) homeAt = scroll.scrollY
        hideKeyboard()
        val setupOnList = to == Page.SETUP && stepsLeft > 0
        page = if (setupOnList) null else to
        if (setupOnList) search.setText("")
        if (page == Page.BLOCKED) blocked.load()
        if (page == Page.WAYS) ways.load()
        if (page == Page.INTERESTS) interests.load()
        if (page == Page.PROFILES) profiles.load()
        show()
        scroll.scrollTo(0, 0)
        if (at == null) slide(24) else scroll.post { point(at) }
    }

    /** False when there is no page or search to leave, so that Back leaves the app. */
    fun back(): Boolean {
        if (page == null) {
            if (search.text.isEmpty()) return false
            search.setText("")
            hideKeyboard()
            return true
        }
        val under = page?.under
        page = under
        show()
        val to = if (under == null) homeAt else 0
        scroll.post { scroll.scrollTo(0, to) }
        slide(-24)
        return true
    }

    private fun slide(from: Int) {
        if (!FeedOptions.animate(screen)) return
        content.animate().cancel()
        content.alpha = 0f
        content.translationX = px(from).toFloat()
        content.animate().alpha(1f).translationX(0f).setDuration(180).setInterpolator(DecelerateInterpolator()).start()
    }

    /** Scrolls to a line, lets it light up once, and puts a screen reader on it. */
    private fun point(at: View) {
        folded.entries.firstOrNull { byItem[it.key]?.view === at }?.let { (_, it) -> if (it.inside.visibility != View.VISIBLE) unfold(it, true) }
        scroll.post {
            var y = 0
            var v: View = at
            while (v !== content) { y += v.top; v = v.parent as? View ?: return@post }
            scroll.scrollTo(0, (y - px(80)).coerceAtLeast(0))
            if (FeedOptions.animate(screen)) {
                at.alpha = 0.25f
                at.animate().alpha(1f).setDuration(700).start()
            }
            at.performAccessibilityAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null)
        }
    }

    private fun fold(section: Section) = folded.getValue(section.items.first()).let { unfold(it, it.inside.visibility != View.VISIBLE) }

    private fun unfold(part: Folded, open: Boolean) {
        part.inside.visibility = if (open) View.VISIBLE else View.GONE
        part.head.stateDescription = screen.getString(if (open) R.string.more_open else R.string.more_closed)
        val to = if (open) -90f else 90f
        if (FeedOptions.animate(screen)) {
            part.sign.animate().rotation(to).setDuration(160).start()
            if (open) { part.inside.alpha = 0f; part.inside.animate().alpha(1f).setDuration(200).start() }
        } else part.sign.rotation = to
    }

    private fun hideKeyboard() {
        search.clearFocus()
        (screen.getSystemService(Activity.INPUT_METHOD_SERVICE) as? InputMethodManager)?.hideSoftInputFromWindow(search.windowToken, 0)
    }

    fun save(out: Bundle) {
        out.putString("page", page?.name)
        out.putInt("page_at", scroll.scrollY)
        out.putInt("home_at", homeAt)
        out.putIntArray("unfolded", folded.values.distinct().mapIndexedNotNull { i, it -> if (it.inside.visibility == View.VISIBLE) i else null }.toIntArray())
    }

    /** After the screen was made anew, as it is when a style changes from dark to light. */
    fun restore(from: Bundle) {
        page = Page.values().firstOrNull { it.name == from.getString("page") }
        if (page == Page.BLOCKED) blocked.load()
        if (page == Page.WAYS) ways.load()
        if (page == Page.INTERESTS) interests.load()
        if (page == Page.PROFILES) profiles.load()
        homeAt = from.getInt("home_at")
        val open = from.getIntArray("unfolded") ?: IntArray(0)
        folded.values.distinct().forEachIndexed { i, it -> if (i in open) { it.inside.visibility = View.VISIBLE; it.sign.rotation = -90f } }
        show()
        val at = from.getInt("page_at")
        scroll.post { scroll.scrollTo(0, at) }
    }

    // ---- search ------------------------------------------------------------------------------

    class Hit(val page: Page, val title: String, val now: String, val at: () -> View?)

    /** Every word has to be somewhere in the name, its choices, its page, or the other words for it. Names go first. */
    fun hits(words: String): List<Hit> {
        val asked = words.lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (asked.isEmpty()) return emptyList()
        val found = ArrayList<Pair<Int, Hit>>()
        fun look(page: Page, title: Int, find: Int, choices: String, now: String, at: () -> View?) {
            val name = screen.getString(title)
            val all = "$name ${screen.getString(page.title)} $choices ${if (find == 0) "" else screen.getString(find)}".lowercase()
            if (asked.any { it !in all }) return
            val low = name.lowercase()
            found += (if (low.startsWith(asked[0])) 0 else if (asked.all { it in low }) 1 else 2) to Hit(page, name, now, at)
        }
        Plan.PLACES.forEach { p -> look(p.page, p.title, p.find, "", "") { screen.findViewById(p.view) } }
        Plan.SECTIONS.forEach { (page, sections) ->
            sections.filter { s -> s.needs?.let { FeedOptions.isOn(screen, it) } ?: true }.flatMap { it.items }.filter { it.special != Special.STYLE_BACK || com.custom.glassdiscover.theme.StyleCode.hasBefore(screen) }.forEach { item ->
                val choices = item.option?.labels?.joinToString(" ") { screen.getString(it) }.orEmpty()
                val plain = item.option != null || item.special == Special.TAB_ORDER || item.special == Special.WIDGET_ORDER || item.special == Special.HIDDEN_WORDS || item.special == Special.WAYS || item.special == Special.INTERESTS || item.special == Special.BLOCKED || item.special in TIMED
                look(page, nameOf(item), item.find, choices, if (plain) valueOf(item) else "") { byItem[item]?.view }
            }
        }
        return found.sortedBy { it.first }.map { it.second }
    }

    private fun find(words: String) {
        val look = Looks.current(screen)
        results.removeAllViews()
        results.setPadding(px(4), px(6), px(4), px(6))
        val found = hits(words)
        if (found.isEmpty()) {
            results.addView(TextView(screen).apply {
                text = screen.getString(R.string.search_nothing, words)
                textSize = 15f
                setTextColor(look.soft)
                setPadding(px(12), px(14), px(12), px(14))
            })
            return
        }
        found.take(MOST).forEach { hit ->
            val under = screen.getString(hit.page.title) + if (hit.now.isEmpty()) "" else " \u00b7 ${hit.now}"
            // Not one of the lines that stay, so it isn't kept with them
            row(results, hit.title, hit.page.icon, { under }, null) { open(hit.page, hit.at()) }.also { rows -= it }.refresh(look)
        }
    }

    companion object {
        private const val NEWS = "news"
        private const val MOST = 12
        private val TIMED = listOf(Special.MORNING_FROM, Special.MORNING_TO, Special.MORNING_LOOK, Special.NIGHT_FROM, Special.NIGHT_TO, Special.NIGHT_LOOK, Special.QUIET_FROM, Special.QUIET_TO, Special.TRANSLATE_TO, Special.TRANSLATE_KEPT)

        /** An option that is only there or not gets a switch. All others open their choices. */
        fun isSwitch(option: FeedOptions.Option) = option.labels.size == 2 && option.labels.toSet().let { it == setOf(R.string.option_on, R.string.option_off) || it == setOf(R.string.option_shown, R.string.option_hidden) }
    }

    private fun isOn(option: FeedOptions.Option) = option.labels[FeedOptions.get(screen, option)].let { it == R.string.option_on || it == R.string.option_shown }
}
