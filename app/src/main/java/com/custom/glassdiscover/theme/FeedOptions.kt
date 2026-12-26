package com.custom.glassdiscover.theme

import android.animation.ValueAnimator
import android.content.Context
import com.custom.glassdiscover.R
import com.custom.glassdiscover.mine.ReadStories
import org.json.JSONArray
import org.json.JSONObject

/** Everything the settings let a person change about the feed, apart from theme and source. */
object FeedOptions {
    /** One setting with a short list of values. [usual] is the value it starts with. */
    class Option(val key: String, val title: Int, val labels: IntArray, val usual: Int)

    private val ON_OFF = intArrayOf(R.string.option_on, R.string.option_off)
    private val SHOWN_HIDDEN = intArrayOf(R.string.option_shown, R.string.option_hidden)

    val TEXT_SIZE = Option(
        "opt_text_size", R.string.option_text_size,
        intArrayOf(R.string.text_small, R.string.option_usual, R.string.text_large, R.string.text_larger, R.string.text_largest), 1
    )
    private val TEXT_ZOOM = intArrayOf(85, 100, 115, 130, 150)
    val PICTURES = Option("opt_pictures", R.string.option_pictures, SHOWN_HIDDEN, 0)
    val SPACING = Option("opt_spacing", R.string.option_spacing, intArrayOf(R.string.option_usual, R.string.spacing_wide), 0)
    val FULL_WIDTH = Option("opt_full_width", R.string.option_full_width, ON_OFF, 0)
    val GOOGLE_TOP = Option("opt_google_top", R.string.option_google_top, SHOWN_HIDDEN, 0)

    /** First value: ads are left out. */
    val ADS = Option("opt_ads", R.string.option_ads, intArrayOf(R.string.option_hidden, R.string.option_shown), 0)
    val SHARE = Option("opt_share", R.string.option_share, SHOWN_HIDDEN, 0)
    val HIDE_BUTTON = Option("opt_hide_button", R.string.option_hide_button, SHOWN_HIDDEN, 0)
    val SMALL = Option("opt_small", R.string.option_small, SHOWN_HIDDEN, 0)
    val MORE = Option(
        "opt_more", R.string.option_more,
        intArrayOf(R.string.more_auto, R.string.option_off, R.string.more_less, R.string.more_most), 0
    ) // 0 and 1 mean what they did in version 13
    val FILL = Option("opt_fill", R.string.option_fill, intArrayOf(R.string.fill_mine, R.string.fill_nothing), 0)
    val REFRESH = Option(
        "opt_refresh", R.string.option_refresh,
        intArrayOf(R.string.refresh_off, R.string.refresh_15, R.string.refresh_60, R.string.refresh_180), 0
    )
    private val REFRESH_MINUTES = longArrayOf(0, 15, 60, 180)

    /** The order keeps what version 8 stored: 0 was shown and 1 was hidden. */
    val TABS = Option(
        "opt_tabs", R.string.option_tabs,
        intArrayOf(R.string.tabs_auto, R.string.option_hidden, R.string.tabs_always), 0
    )
    private const val TABS_NONE = 1
    val MY_TAB = Option("opt_my_tab", R.string.option_my_tab, SHOWN_HIDDEN, 0)
    val LATER_TAB = Option("opt_later_tab", R.string.option_later_tab, SHOWN_HIDDEN, 0)
    val SAVE = Option("opt_save", R.string.option_save_button, SHOWN_HIDDEN, 0)
    val OPEN = Option("opt_open", R.string.option_open, intArrayOf(R.string.open_browser, R.string.open_reader), 0)
    val VIDEOS = Option("opt_videos", R.string.option_videos, intArrayOf(R.string.videos_here, R.string.videos_youtube), 0)
    val AUTOPLAY = Option("opt_autoplay", R.string.option_autoplay, intArrayOf(R.string.autoplay_wifi, R.string.autoplay_always, R.string.autoplay_tap), 0)
    val SEEN = Option("opt_seen", R.string.option_seen, intArrayOf(R.string.seen_dim, R.string.seen_same, R.string.seen_hide), 0)
    private const val SEEN_SAME = 1
    val UPDATES = Option("opt_updates", R.string.option_updates, ON_OFF, 0)
    val ORDER = Option("opt_order", R.string.option_order, intArrayOf(R.string.order_mixed, R.string.order_newest), 0)
    /** How often the phone looks for new videos and episodes, once an alert is on. */
    val ALERTS = Option("opt_alerts", R.string.option_alerts, intArrayOf(R.string.alerts_1, R.string.alerts_3, R.string.alerts_6, R.string.alerts_12), 1)
    val WEATHER = Option("opt_weather", R.string.option_weather, SHOWN_HIDDEN, 0)
    /** What a swipe to the right on a story does. To the left closes the feed. */
    val STORY_SWIPE = Option("opt_story_swipe", R.string.option_story_swipe, intArrayOf(R.string.story_swipe_both, R.string.story_swipe_save, R.string.option_off), 0)
    val FIRST_TAB = Option(
        "opt_first_tab", R.string.option_first_tab,
        intArrayOf(R.string.first_last, R.string.tab_discover, R.string.feed_source_news, R.string.tab_mine, R.string.tab_later), 0
    )
    private val TAB_SOURCES = listOf(FeedSource.DISCOVER, FeedSource.NEWS, FeedSource.MINE, FeedSource.LATER)
    private const val KEY_TAB_ORDER = "tab_order"
    /** Snow or rain over the feed. The two in the middle fall whatever the weather, to see them or just for fun. */
    val FALL = Option("opt_fall", R.string.option_fall, intArrayOf(R.string.fall_outside, R.string.fall_snow, R.string.fall_rain, R.string.option_off), 0)
    /** NASA's picture and an event of the day, at the top of My feed. */
    val DAILY = Option("opt_daily", R.string.option_daily, intArrayOf(R.string.daily_both, R.string.daily_shot, R.string.daily_facts, R.string.option_off), 0)
    /** Days until something, on My feed. */
    val COUNTDOWNS = Option("opt_countdowns", R.string.option_countdowns, SHOWN_HIDDEN, 0)
    val RECAP = Option("opt_recap", R.string.option_recap, ON_OFF, 0)
    val SURPRISE = Option("opt_surprise", R.string.option_surprise, intArrayOf(R.string.surprise_shake, R.string.surprise_button, R.string.option_off), 0)
    val SWIPE = Option(
        "opt_swipe", R.string.option_swipe,
        intArrayOf(R.string.swipe_shortest, R.string.swipe_short, R.string.swipe_long), 1
    )

    val ANIMATIONS = Option("opt_animations", R.string.option_animations, ON_OFF, 0)

    // Details of the chosen style
    /** One of [Shape]. Chosen from pictures on the Look page. New ones go at the end, since the number is what is kept. */
    val SHAPE = Option(
        "opt_shape", R.string.option_shape,
        intArrayOf(
            R.string.option_usual, R.string.shape_cards, R.string.shape_outlined, R.string.shape_bubbles, R.string.shape_glass,
            R.string.shape_big, R.string.shape_tight, R.string.shape_lines
        ), Shape.USUAL
    )
    val GLASS = Option("opt_glass", R.string.option_glass, intArrayOf(R.string.glass_light, R.string.option_usual, R.string.glass_strong), 1)
    /** Until version 25 a story's background was an option of its own: none, filled, or lines between. */
    const val OLD_BOX = "opt_story_box"
    fun shapeOf(oldBox: Int): Int = when (oldBox) { 1 -> Shape.CARDS; 2 -> Shape.LINES; else -> Shape.USUAL }
    val CORNERS = Option(
        "opt_corners", R.string.option_corners,
        intArrayOf(R.string.option_usual, R.string.corners_square, R.string.corners_soft, R.string.corners_round), 0
    )
    val FONT = Option(
        "opt_font", R.string.option_font,
        intArrayOf(R.string.option_usual, R.string.font_serif, R.string.font_narrow, R.string.font_typewriter, R.string.font_playful), 0
    )
    val TEXT_STRENGTH = Option("opt_strength", R.string.option_strength, intArrayOf(R.string.option_usual, R.string.strength_soft, R.string.strength_strong), 0)
    val TAB_MARK = Option("opt_tab_mark", R.string.option_tab_mark, intArrayOf(R.string.mark_line, R.string.mark_pill, R.string.mark_color), 0)
    val PICTURE_TONE = Option("opt_picture_tone", R.string.option_picture_tone, intArrayOf(R.string.option_usual, R.string.tone_soft, R.string.tone_grey), 0)

    val STYLE = listOf(SHAPE, GLASS, CORNERS, FONT, TEXT_STRENGTH, TAB_MARK, PICTURE_TONE)
    /** Every option once. The settings say in Plan which page each one is on. */
    val ALL = STYLE + listOf(
        TEXT_SIZE, PICTURES, SPACING, FULL_WIDTH, GOOGLE_TOP,
        OPEN, VIDEOS, AUTOPLAY, SEEN, ADS, SMALL, SHARE, HIDE_BUTTON, SAVE, MORE, FILL, REFRESH, ORDER, DAILY, COUNTDOWNS, RECAP, ALERTS,
        TABS, FIRST_TAB, MY_TAB, LATER_TAB, WEATHER, FALL, SURPRISE, SWIPE, STORY_SWIPE, ANIMATIONS, UPDATES
    )

    private const val KEY_HIDDEN = "hidden_words"
    private const val MAX_HIDDEN = 200

    fun get(context: Context, option: Option): Int {
        val prefs = ThemePreferences.prefs(context)
        // Version 4 kept this one as a yes or no
        val usual = if (option === GOOGLE_TOP && !prefs.getBoolean("google_top", true)) 1
        else if (option === SHAPE) shapeOf(prefs.getInt(OLD_BOX, 0)) else option.usual
        return prefs.getInt(option.key, usual).coerceIn(0, option.labels.size - 1)
    }

    fun set(context: Context, option: Option, value: Int) {
        ThemePreferences.prefs(context).edit().putInt(option.key, value).apply()
        // Nothing is remembered that isn't used
        if (option === SEEN && value == SEEN_SAME) ReadStories(context).clear()
        if (option === RECAP && value == 1) com.custom.glassdiscover.mine.Recap(context).clear()
        ThemePreferences.noteWebChange(context)
    }

    /** Back to the usual values. The hidden words stay, since they took work to write. */
    fun reset(context: Context) {
        val editor = ThemePreferences.prefs(context).edit().remove("google_top").remove(KEY_TAB_ORDER)
        ALL.forEach { if (it !== SHAPE) editor.remove(it.key) } // that one is part of the style
        editor.apply()
        ThemePreferences.noteWebChange(context)
    }

    /** The tab that the feed opens with, or null for the one used last. */
    fun firstTab(context: Context): FeedSource? = TAB_SOURCES.getOrNull(get(context, FIRST_TAB) - 1)

    fun setFirstTab(context: Context, tab: FeedSource) = set(context, FIRST_TAB, TAB_SOURCES.indexOf(tab) + 1)

    fun tabOrder(context: Context): List<FeedSource> = orderFrom(ThemePreferences.prefs(context).getString(KEY_TAB_ORDER, "").orEmpty().split(','))

    /** Every tab exactly once, whatever the list holds. */
    fun orderFrom(keys: List<String>): List<FeedSource> =
        (keys.mapNotNull { key -> TAB_SOURCES.firstOrNull { it.key == key } } + TAB_SOURCES).distinct()

    fun setTabOrder(context: Context, order: List<FeedSource>) =
        ThemePreferences.prefs(context).edit().putString(KEY_TAB_ORDER, order.joinToString(",") { it.key }).apply()

    fun tabName(source: FeedSource): Int = when (source) {
        FeedSource.DISCOVER -> R.string.tab_discover
        FeedSource.NEWS -> R.string.tab_news
        FeedSource.MINE -> R.string.tab_mine
        else -> R.string.tab_later
    }

    fun remembersOpened(context: Context): Boolean = get(context, SEEN) != SEEN_SAME
    fun isOn(context: Context, option: Option): Boolean = get(context, option) == 0
    fun hasTabs(context: Context): Boolean = get(context, TABS) != TABS_NONE
    fun textZoom(context: Context): Int = TEXT_ZOOM[get(context, TEXT_SIZE)]
    /** Also off when the phone itself is set to remove animations. */
    fun animate(context: Context): Boolean = isOn(context, ANIMATIONS) && ValueAnimator.areAnimatorsEnabled()
    fun refreshAfterMs(context: Context): Long = REFRESH_MINUTES[get(context, REFRESH)] * 60_000L

    /** Mobile data, or Wi-Fi that the person marked as limited. */
    private fun isMetered(context: Context): Boolean = runCatching {
        context.getSystemService(android.net.ConnectivityManager::class.java)!!.isActiveNetworkMetered
    }.getOrDefault(true)

    /** Whether a tap on a YouTube video plays it in the feed. */
    fun playsHere(context: Context): Boolean = isOn(context, VIDEOS)

    /** Whether a video on My feed may start without a tap right now. */
    fun startsAlone(context: Context): Boolean =
        playsHere(context) && (get(context, AUTOPLAY) == 1 || get(context, AUTOPLAY) == 0 && !isMetered(context))

    fun hidden(context: Context): List<String> =
        ThemePreferences.prefs(context).getString(KEY_HIDDEN, "").orEmpty().split('\n').filter { it.isNotBlank() }

    fun setHidden(context: Context, text: String) {
        val lines = text.split('\n', ',', '\u3001').map { it.trim().take(80) }
            .filter { it.isNotEmpty() }.distinctBy { it.lowercase() }.take(MAX_HIDDEN)
        ThemePreferences.prefs(context).edit().putString(KEY_HIDDEN, lines.joinToString("\n")).apply()
        ThemePreferences.noteWebChange(context)
    }

    /** Adds or takes back one line, from the button on a story. The open page updates itself. */
    fun changeHidden(context: Context, entry: String, hide: Boolean) {
        val line = entry.replace('\n', ' ').trim().take(80)
        if (line.isEmpty()) return
        val others = hidden(context).filter { !it.equals(line, ignoreCase = true) }
        val lines = if (hide) (others + line).takeLast(MAX_HIDDEN) else others
        ThemePreferences.prefs(context).edit().putString(KEY_HIDDEN, lines.joinToString("\n")).apply()
    }

    /** What the page scripts need, as JSON, which is also valid JavaScript. */
    fun forPage(context: Context): String = JSONObject()
        .put("top", isOn(context, GOOGLE_TOP))
        .put("fullWidth", isOn(context, FULL_WIDTH))
        .put("pictures", isOn(context, PICTURES))
        .put("wide", !isOn(context, SPACING))
        .put("hideAds", isOn(context, ADS))
        .put("videos", playsHere(context))
        .put("autoplay", playsHere(context) && get(context, AUTOPLAY) != 2)
        .put("share", isOn(context, SHARE))
        .put("shareLabel", context.getString(R.string.share_story))
        .put("animate", animate(context))
        .put("more", get(context, MORE) != 1)
        .put("ahead", arrayOf("auto", "", "less", "most")[get(context, MORE)])
        .put("metered", isMetered(context))
        .put("fill", isOn(context, FILL))
        .put("small", isOn(context, SMALL))
        .put("hideButton", isOn(context, HIDE_BUTTON))
        .put("hideLabel", context.getString(R.string.hide_site))
        .put("hiddenLabel", context.getString(R.string.site_hidden))
        .put("read", !isOn(context, OPEN))
        .put("save", isOn(context, SAVE))
        .put("saveLabel", context.getString(R.string.save_later))
        .put("savedLabel", context.getString(R.string.saved_later))
        .put("removedLabel", context.getString(R.string.removed_later))
        .put("later", JSONArray(com.custom.glassdiscover.mine.ReadLater(context).list().flatMap { listOf(it.url, it.from) }.filter { it.isNotEmpty() }))
        .put("seen", arrayOf("dim", "", "hide")[get(context, SEEN)])
        .put("seenKeys", if (remembersOpened(context)) ReadStories(context).forPage() else JSONArray())
        .put("goneKeys", ReadStories.hidden(context).forPage())
        .put("goneLabel", context.getString(R.string.story_hidden))
        .put("storySwipe", arrayOf("both", "save", "")[get(context, STORY_SWIPE)])
        .put("swipeSave", context.getString(R.string.swipe_save))
        .put("swipeRemove", context.getString(R.string.swipe_remove))
        .put("swipeHide", context.getString(R.string.swipe_hide))
        .put("undoLabel", context.getString(R.string.action_undo))
        .put("surprise", get(context, SURPRISE) != 2)
        .put("hidden", JSONArray(hidden(context)))
        .toString()
}
