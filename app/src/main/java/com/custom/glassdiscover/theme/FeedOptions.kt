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
    class Option(val key: String, val title: Int, val labels: IntArray, val usual: Int, order: IntArray? = null) {
        /** The values in the order they are shown. The number is what is kept, so later ones go at the end of [labels]. */
        val order: IntArray = order ?: labels.indices.toList().toIntArray()
    }

    private val ON_OFF = intArrayOf(R.string.option_on, R.string.option_off)
    private val SHOWN_HIDDEN = intArrayOf(R.string.option_shown, R.string.option_hidden)

    val TEXT_SIZE = Option(
        "opt_text_size", R.string.option_text_size,
        intArrayOf(R.string.text_small, R.string.option_usual, R.string.text_large, R.string.text_larger, R.string.text_largest, R.string.text_smaller, R.string.text_smallest), 1,
        order = intArrayOf(6, 5, 0, 1, 2, 3, 4)
    )
    private val TEXT_ZOOM = intArrayOf(85, 100, 115, 130, 150, 70, 60)
    val PICTURES = Option("opt_pictures", R.string.option_pictures, SHOWN_HIDDEN, 0)
    val SPACING = Option("opt_spacing", R.string.option_spacing, intArrayOf(R.string.option_usual, R.string.spacing_wide), 0)
    val FULL_WIDTH = Option("opt_full_width", R.string.option_full_width, ON_OFF, 0)
    val GOOGLE_TOP = Option("opt_google_top", R.string.option_google_top, SHOWN_HIDDEN, 0)

    /** First value: ads are left out. */
    val ADS = Option("opt_ads", R.string.option_ads, intArrayOf(R.string.option_hidden, R.string.option_shown), 0)
    val SHARE = Option("opt_share", R.string.option_share, SHOWN_HIDDEN, 0)
    val HIDE_BUTTON = Option("opt_hide_button", R.string.option_hide_button, SHOWN_HIDDEN, 0)
    /** The way to a break, right after a site was hidden: see [com.custom.glassdiscover.mine.Breaks]. */
    val BREAKS = Option("opt_breaks", R.string.option_breaks, ON_OFF, 0)
    val SMALL = Option("opt_small", R.string.option_small, SHOWN_HIDDEN, 0)
    val MORE = Option(
        "opt_more", R.string.option_more,
        intArrayOf(R.string.more_auto, R.string.option_off, R.string.more_less, R.string.more_most), 0
    ) // 0 and 1 mean what they did in version 13
    /** Every so many stories of Discover, one from My feed. The page puts it in: see feed_more.js. */
    val MIX = Option("opt_mix", R.string.option_mix, intArrayOf(R.string.mix_5, R.string.mix_8, R.string.mix_3, R.string.option_off), 0)
    private val MIX_EVERY = intArrayOf(5, 8, 3, 0)
    /** Topics by themselves, from what Discover shows and what is opened: see [com.custom.glassdiscover.mine.Interests]. Off until the person wants it. */
    val LEARN = Option("opt_learn", R.string.option_learn, ON_OFF, 1)
    /** The line between what is new and what was there last time: see [com.custom.glassdiscover.mine.CaughtUp]. */
    val CAUGHT_UP = Option("opt_caught_up", R.string.option_caught_up, ON_OFF, 0)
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
    val DISCOVER_TAB = Option("opt_discover_tab", R.string.option_discover_tab, SHOWN_HIDDEN, 0)
    val NEWS_TAB = Option("opt_news_tab", R.string.option_news_tab, SHOWN_HIDDEN, 0)
    val MY_TAB = Option("opt_my_tab", R.string.option_my_tab, SHOWN_HIDDEN, 0)
    val LATER_CLEAN = Option("opt_later_clean", R.string.option_later_clean, intArrayOf(R.string.later_stay, R.string.later_week, R.string.later_month), 0)
    val PAID = Option("opt_paid", R.string.option_paid, intArrayOf(R.string.paid_lock, R.string.paid_hide, R.string.paid_same), 0)
    val LATER_TAB = Option("opt_later_tab", R.string.option_later_tab, SHOWN_HIDDEN, 0)
    /** The button of the translator: see [com.custom.glassdiscover.read.Translator]. */
    val TRANSLATE = Option("opt_translate", R.string.option_translate, SHOWN_HIDDEN, 0)
    /** Headlines of other languages in English on My feed: see [com.custom.glassdiscover.read.Headlines]. Off until the person wants it. */
    val HEADLINES = Option("opt_headlines", R.string.option_headlines, ON_OFF, 1)
    /** Lists of the person's own on the Read later tab: see [com.custom.glassdiscover.mine.ReadLater.folders]. */
    val FOLDERS = Option("opt_folders", R.string.option_folders, SHOWN_HIDDEN, 0)
    val SAVE = Option("opt_save", R.string.option_save_button, SHOWN_HIDDEN, 0)
    /** For every website without a choice of its own: see [com.custom.glassdiscover.web.Ways]. */
    val OPEN = Option("opt_open", R.string.option_open, intArrayOf(R.string.open_browser, R.string.open_reader, R.string.open_full), 0, order = intArrayOf(0, 2, 1))
    val VIDEOS = Option("opt_videos", R.string.option_videos, intArrayOf(R.string.videos_here, R.string.videos_youtube), 0)
    val AUTOPLAY = Option("opt_autoplay", R.string.option_autoplay, intArrayOf(R.string.autoplay_wifi, R.string.autoplay_always, R.string.autoplay_tap), 0)
    val SEEN = Option("opt_seen", R.string.option_seen, intArrayOf(R.string.seen_dim, R.string.seen_same, R.string.seen_hide), 0)
    private const val SEEN_SAME = 1
    val UPDATES = Option("opt_updates", R.string.option_updates, ON_OFF, 0)
    val ORDER = Option("opt_order", R.string.option_order, intArrayOf(R.string.order_mixed, R.string.order_newest), 0)
    /** How often the phone looks for new videos and episodes, once an alert is on. */
    val ALERTS = Option("opt_alerts", R.string.option_alerts, intArrayOf(R.string.alerts_1, R.string.alerts_3, R.string.alerts_6, R.string.alerts_12), 1)
    /** No notices in these hours, and one for all of them afterwards: see [com.custom.glassdiscover.mine.Quiet]. */
    val QUIET = Option("opt_quiet", R.string.option_quiet, ON_OFF, 1)
    /** What is saved on Wi-Fi, to read and hear without a connection. */
    val OFF_STORIES = Option("opt_offline", R.string.option_off_stories, intArrayOf(R.string.off_stories_30, R.string.off_stories_100, R.string.off_only_later, R.string.option_off), 0)
    val OFF_EPISODES = Option("opt_offline_sound", R.string.option_off_episodes, intArrayOf(R.string.off_episodes_1, R.string.off_episodes_3, R.string.off_only_later, R.string.option_off), 0)
    val OFF_SPACE = Option("opt_offline_space", R.string.option_off_space, intArrayOf(R.string.off_space_250, R.string.off_space_500, R.string.off_space_1000, R.string.off_space_3000), 1)
    /** A round button over the feed: see [com.custom.glassdiscover.overlay.TopButton]. */
    val TOP_BUTTON = Option("opt_top_button", R.string.option_top_button, ON_OFF, 1)
    val WEATHER = Option("opt_weather", R.string.option_weather, SHOWN_HIDDEN, 0)
    /** What a swipe to the right on a story does. To the left closes the feed. */
    val STORY_SWIPE = Option("opt_story_swipe", R.string.option_story_swipe, intArrayOf(R.string.story_swipe_both, R.string.story_swipe_save, R.string.option_off), 0)
    /** Two taps on a story save it. Off at first, because one tap then has to wait for the second. */
    val LATER_BOOK = Option("opt_later_book", R.string.option_later_book, ON_OFF, 0)
    val DOUBLE_TAP = Option("opt_double_tap", R.string.option_double_tap, ON_OFF, 1)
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
    val COUNTDOWNS = Option("opt_countdowns", R.string.option_countdowns, ON_OFF, 0)
    val RECAP = Option("opt_recap", R.string.option_recap, ON_OFF, 0)
    // The other widgets on My feed: see [com.custom.glassdiscover.mine.Widgets]. New ones are off until the person wants them
    val W_WEATHER = Option("opt_w_weather", R.string.widget_weather, ON_OFF, 0)
    val W_CALENDAR = Option("opt_w_calendar", R.string.widget_calendar, ON_OFF, 1)
    val CAL_DAYS = Option("opt_cal_days", R.string.option_cal_days, intArrayOf(R.string.cal_2, R.string.cal_7, R.string.cal_30), 1)
    val W_NOTES = Option("opt_w_notes", R.string.widget_notes, ON_OFF, 1)
    val W_CLOCKS = Option("opt_w_clocks", R.string.widget_clocks, ON_OFF, 1)
    val W_RATES = Option("opt_w_rates", R.string.widget_rates, ON_OFF, 1)
    val W_WORD = Option("opt_w_word", R.string.widget_word, ON_OFF, 1)
    val W_SUN = Option("opt_w_sun", R.string.widget_sun, ON_OFF, 1)
    val W_QUAKES = Option("opt_w_quakes", R.string.widget_quakes, ON_OFF, 1)
    val W_SCORES = Option("opt_w_scores", R.string.widget_scores, ON_OFF, 1)
    val W_SHOWS = Option("opt_w_shows", R.string.widget_shows, ON_OFF, 1)
    /** Hold a widget on My feed to move it. */
    val W_HOLD = Option("opt_w_hold", R.string.option_w_hold, ON_OFF, 0)
    val QUAKES_NEAR = Option("opt_quakes_near", R.string.option_quakes_near, intArrayOf(R.string.near_100, R.string.near_300, R.string.near_1000, R.string.near_all), 1)
    // My radio: see [com.custom.glassdiscover.listen.Radio]
    val RADIO = Option("opt_radio", R.string.option_radio, SHOWN_HIDDEN, 0)
    val RADIO_PLAYS = Option("opt_radio_plays", R.string.option_radio_plays, intArrayOf(R.string.radio_mixed, R.string.radio_articles_first, R.string.radio_episodes_first, R.string.radio_articles, R.string.radio_episodes), 0)
    val RADIO_DATA = Option("opt_radio_data", R.string.option_radio_data, intArrayOf(R.string.radio_data_here, R.string.radio_data_articles, R.string.radio_data_all), 0)
    val RADIO_SLEEP = Option("opt_radio_sleep", R.string.option_radio_sleep, intArrayOf(R.string.option_off, R.string.sleep_15, R.string.sleep_30, R.string.sleep_45, R.string.sleep_60), 0)
    /** The button that puts a story in line for My radio. */
    val PLAY_NEXT = Option("opt_play_next", R.string.option_play_next, intArrayOf(R.string.play_next_mine, R.string.play_next_all, R.string.option_hidden), 0)
    /** The same button on videos: see [com.custom.glassdiscover.watch.WatchNext]. */
    val VIDEO_NEXT = Option("opt_video_next", R.string.option_video_next, ON_OFF, 0)
    // The briefing: see [com.custom.glassdiscover.listen.Briefing]
    /** The button on My feed and on the home screen widget. */
    val BRIEF = Option("opt_brief", R.string.option_brief, SHOWN_HIDDEN, 0)
    val BRIEF_WEATHER = Option("opt_brief_weather", R.string.option_brief_weather, ON_OFF, 0)
    /** Only counts once the app may read the calendar. */
    val BRIEF_CALENDAR = Option("opt_brief_calendar", R.string.option_brief_calendar, ON_OFF, 0)
    val BRIEF_NEWS = Option("opt_brief_news", R.string.option_brief_news, intArrayOf(R.string.brief_news_5, R.string.brief_news_3, R.string.brief_news_10, R.string.option_off), 0)
    // The widget on the home screen: see [com.custom.glassdiscover.home.HomeWidget]
    val HOME_BACK = Option("opt_home_back", R.string.option_home_back, intArrayOf(R.string.home_back_style, R.string.home_back_half, R.string.home_back_none), 0)
    val HOME_PICTURES = Option("opt_home_pictures", R.string.option_home_pictures, SHOWN_HIDDEN, 0)
    val HOME_EVERY = Option("opt_home_every", R.string.option_home_every, intArrayOf(R.string.home_every_60, R.string.home_every_30, R.string.home_every_180, R.string.home_every_feed), 0)
    val SURPRISE = Option("opt_surprise", R.string.option_surprise, intArrayOf(R.string.surprise_shake, R.string.surprise_button, R.string.option_off), 0)
    val SWIPE = Option(
        "opt_swipe", R.string.option_swipe,
        intArrayOf(R.string.swipe_shortest, R.string.swipe_short, R.string.swipe_long), 1
    )

    /** One card for the same news from several sites, on My feed. */
    val ONE_CARD = Option("opt_one_card", R.string.option_one_card, ON_OFF, 0)

    // The morning and the night: see [Modes]
    val MODES = Option("opt_modes", R.string.option_modes, ON_OFF, 1)
    private val MODE_SHAPES = intArrayOf(
        R.string.mode_usual, R.string.option_usual, R.string.shape_cards, R.string.shape_outlined, R.string.shape_bubbles, R.string.shape_glass,
        R.string.shape_big, R.string.shape_tight, R.string.shape_lines
    )
    private val MODE_TABS = intArrayOf(R.string.mode_usual, R.string.tab_discover, R.string.feed_source_news, R.string.tab_mine, R.string.tab_later)
    private val MODE_FIRST = intArrayOf(R.string.mode_usual, R.string.first_news, R.string.first_fun, R.string.first_sound)
    val MORNING_SHAPE = Option("opt_morning_shape", R.string.option_morning_shape, MODE_SHAPES, 0)
    val NIGHT_SHAPE = Option("opt_night_shape", R.string.option_night_shape, MODE_SHAPES, 0)
    val MORNING_TAB = Option("opt_morning_tab", R.string.option_morning_tab, MODE_TABS, 3)
    val NIGHT_TAB = Option("opt_night_tab", R.string.option_night_tab, MODE_TABS, 3)
    val MORNING_FIRST = Option("opt_morning_first", R.string.option_morning_first, MODE_FIRST, 1)
    val NIGHT_FIRST = Option("opt_night_first", R.string.option_night_first, MODE_FIRST, 2)

    // The reading view: see [com.custom.glassdiscover.read.ReaderPanel]
    val READ_STYLE = Option("opt_read_style", R.string.option_read_style, ON_OFF, 0)
    val READ_HIDE = Option("opt_read_hide", R.string.option_read_hide, ON_OFF, 0)
    /** The line at the top and the minutes under the headline. */
    val READ_LINE = Option("opt_read_line", R.string.option_read_line, ON_OFF, 0)
    /** The phone's own status bar, on the way down: see [com.custom.glassdiscover.read.ScrollAway]. */
    val READ_BAR = Option("opt_read_bar", R.string.option_read_bar, ON_OFF, 0)
    /** Hold a word to see what it means: see [com.custom.glassdiscover.read.Dictionary]. */
    val READ_WORDS = Option("opt_read_words", R.string.option_read_words, ON_OFF, 0)
    val READ_MARKS = Option("opt_read_marks", R.string.option_read_marks, ON_OFF, 0)
    val MARK_COLOR = Option("opt_mark_color", R.string.option_mark_color, intArrayOf(R.string.mark_own, R.string.mark_yellow, R.string.mark_green, R.string.mark_blue, R.string.mark_pink), 0)
    val READ_PLACE = Option("opt_read_place", R.string.option_read_place, ON_OFF, 0)
    val READ_PICTURES = Option("opt_read_pictures", R.string.option_read_pictures, ON_OFF, 0)
    /** What lights up while the article is read aloud: see [com.custom.glassdiscover.read.Follow]. */
    val READ_FOLLOW = Option("opt_read_follow", R.string.option_read_follow, intArrayOf(R.string.follow_both, R.string.follow_light, R.string.follow_words, R.string.option_off), 0)
    /** Off until the person wants it, because a swipe to the left closes the feed otherwise. */
    val READ_SWIPE = Option("opt_read_swipe", R.string.option_read_swipe, ON_OFF, 1)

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
    /** What the page does below the status bar: see [Edge]. Chosen from pictures, too. The first one is how it was before version 28. */
    val BAR = Option("opt_bar", R.string.option_bar, intArrayOf(R.string.bar_goes_along, R.string.bar_plain, R.string.bar_frost, R.string.bar_shade, R.string.bar_clear), 0)
    val BAR_THROUGH = Option("opt_bar_through", R.string.option_bar_through, intArrayOf(R.string.bar_little, R.string.option_usual, R.string.bar_lot), 1)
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

    val STYLE = listOf(SHAPE, BAR, GLASS, BAR_THROUGH, CORNERS, FONT, TEXT_STRENGTH, TAB_MARK, PICTURE_TONE)
    /** Every option once. The settings say in Plan which page each one is on. */
    val ALL = STYLE + listOf(
        TEXT_SIZE, PICTURES, SPACING, FULL_WIDTH, GOOGLE_TOP,
        OPEN, VIDEOS, AUTOPLAY, SEEN, ADS, PAID, SMALL, SHARE, HIDE_BUTTON, BREAKS, SAVE, FOLDERS, LATER_CLEAN, LATER_BOOK, TRANSLATE, HEADLINES, MORE, MIX, LEARN, CAUGHT_UP, FILL, REFRESH, ORDER, DAILY, COUNTDOWNS, RECAP, W_WEATHER, W_CALENDAR, CAL_DAYS, W_NOTES, W_CLOCKS, W_RATES, W_WORD, W_SUN, W_QUAKES, W_SCORES, W_SHOWS, QUAKES_NEAR, W_HOLD, RADIO, RADIO_PLAYS, RADIO_DATA, RADIO_SLEEP, PLAY_NEXT, VIDEO_NEXT, BRIEF, BRIEF_WEATHER, BRIEF_CALENDAR, BRIEF_NEWS, HOME_BACK, HOME_PICTURES, HOME_EVERY, ALERTS, QUIET, OFF_STORIES, OFF_EPISODES, OFF_SPACE, ONE_CARD,
        MODES, MORNING_SHAPE, MORNING_TAB, MORNING_FIRST, NIGHT_SHAPE, NIGHT_TAB, NIGHT_FIRST,
        TABS, FIRST_TAB, DISCOVER_TAB, NEWS_TAB, MY_TAB, LATER_TAB, TOP_BUTTON, WEATHER, FALL, SURPRISE, SWIPE, STORY_SWIPE, DOUBLE_TAP, ANIMATIONS, UPDATES,
        READ_STYLE, READ_HIDE, READ_BAR, READ_LINE, READ_PLACE, READ_PICTURES, READ_WORDS, READ_MARKS, MARK_COLOR, READ_FOLLOW, READ_SWIPE
    )

    private const val KEY_HIDDEN = "hidden_words"
    const val MAX_HIDDEN = 500

    /** What counts now. The feed style can be another one in the morning and at night. */
    fun get(context: Context, option: Option): Int = (if (option === SHAPE) Modes.shape(context) else null) ?: chosen(context, option)

    /** What the person chose for the whole day. */
    fun chosen(context: Context, option: Option): Int {
        val prefs = ThemePreferences.prefs(context)
        if (option === BRIEF_CALENDAR && !com.custom.glassdiscover.mine.Agenda.allowed(context)) return 1
        // Version 4 kept this one as a yes or no
        val usual = if (option === GOOGLE_TOP && !prefs.getBoolean("google_top", true)) 1
        else if (option === SHAPE) shapeOf(prefs.getInt(OLD_BOX, 0)) else option.usual
        return prefs.getInt(option.key, usual).coerceIn(0, option.labels.size - 1)
    }

    /** False when it can't be: one tab always stays. */
    fun set(context: Context, option: Option, value: Int): Boolean {
        if (option in TAB_OPTIONS && value != 0 && isLastTab(context, option)) return false
        if (option === SHAPE && Modes.takeShape(context, value)) return true
        ThemePreferences.prefs(context).edit().putInt(option.key, value).apply()
        // A tab that is to come first has to be there
        if (option === FIRST_TAB) TAB_OPTIONS.getOrNull(value - 1)?.let { ThemePreferences.prefs(context).edit().putInt(it.key, 0).apply() }
        if (option in TAB_OPTIONS) settle(context)
        // Nothing is remembered that isn't used
        if (option === SEEN && value == SEEN_SAME) ReadStories(context).clear()
        if (option === READ_PLACE && value == 1) com.custom.glassdiscover.read.Places(context).clear()
        if (option === CAUGHT_UP && value == 1) com.custom.glassdiscover.mine.CaughtUp(context).clear()
        if (option === LEARN && value == 1) com.custom.glassdiscover.mine.Interests(context).forget()
        // Turned off and on again, every language is asked about anew
        if (option === HEADLINES && value == 1) com.custom.glassdiscover.read.Headlines.run { forget(context); skipNone(context) }
        if (option === RECAP && value == 1) com.custom.glassdiscover.mine.Recap(context).clear()
        if (option === OFF_STORIES || option === OFF_EPISODES || option === OFF_SPACE) com.custom.glassdiscover.mine.Offline.chosen(context)
        ThemePreferences.noteWebChange(context)
        return true
    }

    /** Back to the usual values. The hidden words stay, since they took work to write. */
    fun reset(context: Context) {
        val editor = ThemePreferences.prefs(context).edit().remove("google_top").remove(KEY_TAB_ORDER)
        ALL.forEach { if (it !== SHAPE && it !== BAR) editor.remove(it.key) } // those are part of the style
        Modes.reset(editor)
        com.custom.glassdiscover.mine.Widgets.reset(editor)
        editor.apply()
        com.custom.glassdiscover.mine.Offline.chosen(context)
        ThemePreferences.noteWebChange(context)
    }

    // ---- the four tabs -----------------------------------------------------------------------

    /** In the order of [TAB_SOURCES]. */
    private val TAB_OPTIONS = listOf(DISCOVER_TAB, NEWS_TAB, MY_TAB, LATER_TAB)

    /** Whether the person wants this one. Of the places that aren't tabs, always. */
    fun shows(context: Context, tab: FeedSource): Boolean = tab.opensOtherApp || tab in shownTabs(context)

    /** In the person's order. Never none, whatever a backup brought. */
    fun shownTabs(context: Context): List<FeedSource> = tabOrder(context).let { all -> all.filter { isOn(context, TAB_OPTIONS[TAB_SOURCES.indexOf(it)]) }.ifEmpty { listOf(FeedSource.MINE) } }

    private fun isLastTab(context: Context, option: Option) = shownTabs(context).all { TAB_OPTIONS[TAB_SOURCES.indexOf(it)] === option }

    /** Brings a tab back that the person asks for by name. */
    fun showTab(context: Context, tab: FeedSource) { if (!tab.opensOtherApp && !shows(context, tab)) set(context, TAB_OPTIONS[TAB_SOURCES.indexOf(tab)], 0) }

    /** False for the last one, which stays. */
    fun hideTab(context: Context, tab: FeedSource): Boolean = set(context, TAB_OPTIONS[TAB_SOURCES.indexOf(tab)], 1)

    /** The feed never rests on a tab that was hidden. True when it had to go to another one. */
    fun settle(context: Context): Boolean {
        if (shows(context, ThemePreferences.getFeedSource(context))) return false
        ThemePreferences.setFeedSource(context, firstTab(context) ?: shownTabs(context).first())
        return true
    }

    /** The tab that the feed opens with, or null for the one used last. */
    fun firstTab(context: Context): FeedSource? = TAB_SOURCES.getOrNull(get(context, FIRST_TAB) - 1)?.takeIf { shows(context, it) }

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
    fun isMetered(context: Context): Boolean = runCatching {
        context.getSystemService(android.net.ConnectivityManager::class.java)!!.isActiveNetworkMetered
    }.getOrDefault(true)

    /** Whether a tap on a YouTube video plays it in the feed. */
    fun playsHere(context: Context): Boolean = isOn(context, VIDEOS)

    /** Whether videos can be put in line, which needs the player in the feed. */
    fun queuesVideos(context: Context): Boolean = playsHere(context) && isOn(context, VIDEO_NEXT)

    /** Whether a video on My feed may start without a tap right now. */
    fun startsAlone(context: Context): Boolean =
        playsHere(context) && (get(context, AUTOPLAY) == 1 || get(context, AUTOPLAY) == 0 && !isMetered(context))

    /** False when the phone itself says that nothing is connected, or that what is connected leads nowhere. */
    fun isConnected(context: Context): Boolean = runCatching {
        val net = context.getSystemService(android.net.ConnectivityManager::class.java)!!
        net.getNetworkCapabilities(net.activeNetwork)?.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true
    }.getOrDefault(true)

    fun hidden(context: Context): List<String> =
        ThemePreferences.prefs(context).getString(KEY_HIDDEN, "").orEmpty().split('\n').filter { it.isNotBlank() }

    fun setHidden(context: Context, text: String) {
        // The name of a source can have a comma in it
        val lines = text.split('\n').flatMap { if (it.trim().startsWith("site:", ignoreCase = true)) listOf(it) else it.split(',', '\u3001') }.map { it.trim().take(80) }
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
        .put("hold", isOn(context, W_HOLD))
        .put("english", isOn(context, HEADLINES))
        .put("book", isOn(context, LATER_BOOK))
        .put("doubleTap", isOn(context, DOUBLE_TAP))
        .put("radio", isOn(context, RADIO))
        .put("queue", arrayOf("mine", "all", "")[get(context, PLAY_NEXT)])
        .put("queueVideos", queuesVideos(context))
        .put("queued", com.custom.glassdiscover.listen.UpNext.inLine(context))
        .put("marks", com.custom.glassdiscover.read.Highlights(context).list().size)
        .put("briefing", isOn(context, BRIEF))
        .put("caught", isOn(context, CAUGHT_UP))
        .put("learn", isOn(context, LEARN))
        .put("mix", MIX_EVERY[get(context, MIX)])
        .put("more", get(context, MORE) != 1)
        .put("ahead", arrayOf("auto", "", "less", "most")[get(context, MORE)])
        .put("metered", isMetered(context))
        .put("fill", isOn(context, FILL))
        .put("small", isOn(context, SMALL))
        .put("hideButton", isOn(context, HIDE_BUTTON))
        .put("hideLabel", context.getString(R.string.hide_site))
        .put("hiddenLabel", context.getString(R.string.site_hidden))
        .put("read", get(context, OPEN) == com.custom.glassdiscover.web.Ways.READER)
        .put("ways", com.custom.glassdiscover.web.Ways.forPage(context))
        .put("save", isOn(context, SAVE))
        .put("folders", isOn(context, FOLDERS))
        .put("saveLabel", context.getString(R.string.save_later))
        .put("savedLabel", context.getString(R.string.saved_later))
        .put("removedLabel", context.getString(R.string.removed_later))
        .put("later", JSONArray(com.custom.glassdiscover.mine.ReadLater(context).list().flatMap { listOf(it.url, it.from) }.filter { it.isNotEmpty() }))
        .put("laterClean", intArrayOf(0, 7, 30)[get(context, LATER_CLEAN)])
        .put("paid", if (get(context, PAID) == 2) JSONObject.NULL else com.custom.glassdiscover.read.Paid.forPage(context).put("hide", get(context, PAID) == 1))
        .put("paidLabel", context.getString(R.string.paid_says))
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
        .put("breaks", com.custom.glassdiscover.mine.Breaks.forPage(context))
        .put("breakDays", if (isOn(context, BREAKS)) JSONArray(com.custom.glassdiscover.mine.Breaks.DAYS.toList()) else JSONArray())
        .toString()
}
