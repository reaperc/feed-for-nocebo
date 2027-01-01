package com.custom.glassdiscover.settings

import com.custom.glassdiscover.R
import com.custom.glassdiscover.theme.FeedOptions

/** The pages behind the lines of the settings list, in their order there. */
enum class Page(
    val title: Int, val icon: Int, val box: Int, val rows: Int,
    /** The page whose line leads here, for one that has no line on the list itself. */
    val under: Page? = null
) {
    LOOK(R.string.page_look, R.drawable.ic_set_look, R.id.page_look, R.id.rows_look),
    STORIES(R.string.page_stories, R.drawable.ic_set_stories, R.id.page_stories, R.id.rows_stories),
    /** Has lines of its own: see [BlockedPage]. */
    BLOCKED(R.string.page_blocked, R.drawable.ic_set_blocked, R.id.page_blocked, 0),
    /** How each website opens. It has lines of its own, too: see [WaysPage]. */
    WAYS(R.string.page_ways, R.drawable.ic_set_stories, R.id.page_ways, 0, STORIES),
    READING(R.string.page_reading, R.drawable.ic_set_reading, R.id.page_reading, R.id.rows_reading),
    MINE(R.string.page_mine, R.drawable.ic_set_mine, R.id.page_mine, R.id.rows_mine),
    /** Learn my interests, with the topics it found: see [InterestsPage]. */
    INTERESTS(R.string.page_interests, R.drawable.ic_set_mine, R.id.page_interests, R.id.rows_interests, MINE),
    WIDGETS(R.string.page_widgets, R.drawable.ic_set_widgets, R.id.page_widgets, R.id.rows_widgets),
    MEDIA(R.string.page_media, R.drawable.ic_set_media, R.id.page_media, R.id.rows_media),
    OFFLINE(R.string.page_offline, R.drawable.ic_set_offline, R.id.page_offline, R.id.rows_offline),
    TABS(R.string.page_tabs, R.drawable.ic_set_tabs, R.id.page_tabs, R.id.rows_tabs),
    /** Its lines are the profiles: see [ProfilesPage]. */
    PROFILES(R.string.page_profiles, R.drawable.ic_set_profiles, R.id.page_profiles, 0),
    MODES(R.string.page_modes, R.drawable.ic_set_modes, R.id.page_modes, R.id.rows_modes),
    BACKUP(R.string.page_backup, R.drawable.ic_set_backup, R.id.page_backup, R.id.rows_backup),
    ABOUT(R.string.page_about, R.drawable.ic_set_about, R.id.page_about, R.id.rows_about),
    /** Last while everything works. Until then its cards stand at the top of the list itself. */
    SETUP(R.string.page_setup, R.drawable.ic_set_setup, R.id.page_setup, 0)
}

/** One line on a page: an option, or something with a screen of its own. [find] holds other words people search for. */
class Item(val option: FeedOptions.Option?, val find: Int = 0, val special: Special? = null)

enum class Special(val title: Int, val id: Int) {
    HOME_ADD(R.string.home_add, R.id.row_home_add),
    VOICE_BETTER(R.string.voice_better, R.id.row_voice_better),
    VOICE_CHOOSE(R.string.voice_choose, R.id.row_voice_choose),
    HIDDEN_WORDS(R.string.option_hidden_words, R.id.row_hidden_words),
    WAYS(R.string.page_ways, R.id.row_ways),
    BLOCKED(R.string.page_blocked, R.id.row_blocked),
    INTERESTS(R.string.page_interests, R.id.row_interests),
    TAB_ORDER(R.string.option_tab_order, R.id.row_tab_order),
    WIDGET_ORDER(R.string.option_widget_order, R.id.row_widget_order),
    PREVIEW(R.string.action_preview_feed, R.id.btn_preview_feed),
    DIAGNOSTICS(R.string.action_copy_diagnostics, R.id.btn_copy_diagnostics),
    RESET(R.string.action_reset_options, R.id.btn_reset_options),
    TIPS(R.string.help_tips, R.id.row_tips),
    QUICK_START(R.string.help_start, R.id.row_quick_start),
    MORNING_FROM(R.string.option_morning_from, R.id.row_morning_from),
    MORNING_TO(R.string.option_morning_to, R.id.row_morning_to),
    MORNING_LOOK(R.string.option_morning_look, R.id.row_morning_look),
    NIGHT_FROM(R.string.option_night_from, R.id.row_night_from),
    NIGHT_TO(R.string.option_night_to, R.id.row_night_to),
    NIGHT_LOOK(R.string.option_night_look, R.id.row_night_look),
    QUIET_FROM(R.string.option_quiet_from, R.id.row_quiet_from),
    QUIET_TO(R.string.option_quiet_to, R.id.row_quiet_to),
    TRANSLATE_TO(R.string.option_translate_to, R.id.row_translate_to),
    TRANSLATE_KEPT(R.string.option_translate_kept, R.id.row_translate_kept),
    NOTES(R.string.about_notes, R.id.row_notes),
    GITHUB(R.string.about_github, R.id.row_github),
    PROBLEM(R.string.about_problem, R.id.row_problem),
    LICENSES(R.string.about_licenses, R.id.row_licenses),
    STYLE_SHARE(R.string.style_share, R.id.row_style_share),
    STYLE_USE(R.string.style_use, R.id.row_style_use),
    STYLE_BACK(R.string.style_back, R.id.row_style_back)
}

/** A card of lines. With [more], it starts folded away, for what few people ever change. With [needs], it only shows while that is on. */
class Section(val title: Int, val items: List<Item>, val more: Boolean = false, val needs: FeedOptions.Option? = null)

/** What can be searched for but isn't a line: a card on a page, or a button on one. */
class Place(val page: Page, val view: Int, val title: Int, val find: Int)

/** Where everything stands. Every option of [FeedOptions] is here exactly once, and a test holds this to it. */
object Plan {
    private fun on(option: FeedOptions.Option, find: Int = 0) = Item(option, find)
    private fun to(special: Special, find: Int = 0) = Item(null, find, special)

    val SECTIONS: Map<Page, List<Section>> = mapOf(
        Page.LOOK to listOf(
            Section(R.string.part_share, listOf(to(Special.STYLE_SHARE, R.string.find_code), to(Special.STYLE_USE, R.string.find_code), to(Special.STYLE_BACK, R.string.find_code))),
            Section(R.string.part_text, listOf(on(FeedOptions.TEXT_SIZE, R.string.find_text_size), on(FeedOptions.FONT, R.string.find_font))),
            Section(R.string.part_pictures, listOf(on(FeedOptions.PICTURES, R.string.find_pictures), on(FeedOptions.WEATHER, R.string.find_weather), on(FeedOptions.FALL, R.string.find_weather), on(FeedOptions.ANIMATIONS, R.string.find_animations))),
            Section(R.string.part_more, listOf(on(FeedOptions.BAR_THROUGH, R.string.find_bar), on(FeedOptions.GLASS, R.string.find_shape), on(FeedOptions.TEXT_STRENGTH, R.string.find_font), on(FeedOptions.TAB_MARK), on(FeedOptions.PICTURE_TONE)), more = true)
        ),
        Page.STORIES to listOf(
            Section(R.string.part_reading, listOf(on(FeedOptions.OPEN, R.string.find_open), to(Special.WAYS, R.string.find_ways), on(FeedOptions.MIX, R.string.find_mix), on(FeedOptions.SEEN, R.string.find_seen), on(FeedOptions.CAUGHT_UP, R.string.find_caught_up), on(FeedOptions.REFRESH, R.string.find_refresh))),
            Section(R.string.part_left_out, listOf(to(Special.BLOCKED, R.string.find_blocked), to(Special.HIDDEN_WORDS, R.string.find_hidden), on(FeedOptions.ADS, R.string.find_hidden), on(FeedOptions.PAID, R.string.find_paid))),
            Section(R.string.part_buttons, listOf(on(FeedOptions.SAVE, R.string.find_save), on(FeedOptions.SHARE), on(FeedOptions.HIDE_BUTTON, R.string.find_hidden), on(FeedOptions.BREAKS, R.string.find_break))),
            Section(
                R.string.part_more,
                listOf(on(FeedOptions.GOOGLE_TOP), on(FeedOptions.SMALL), on(FeedOptions.FULL_WIDTH), on(FeedOptions.SPACING), on(FeedOptions.MORE, R.string.find_data), on(FeedOptions.FILL)), more = true
            )
        ),
        Page.READING to listOf(
            Section(R.string.part_article, listOf(on(FeedOptions.READ_STYLE, R.string.find_read), on(FeedOptions.READ_HIDE, R.string.find_read), on(FeedOptions.READ_BAR, R.string.find_read_bar), on(FeedOptions.READ_LINE, R.string.find_read), on(FeedOptions.READ_PLACE, R.string.find_read), on(FeedOptions.READ_PICTURES, R.string.find_read), on(FeedOptions.READ_SWIPE, R.string.find_read))),
            Section(R.string.part_words, listOf(on(FeedOptions.READ_WORDS, R.string.find_words), on(FeedOptions.READ_MARKS, R.string.find_marks))),
            Section(R.string.part_marks, listOf(on(FeedOptions.MARK_COLOR, R.string.find_marks)), needs = FeedOptions.READ_MARKS),
            Section(R.string.part_translate, listOf(on(FeedOptions.TRANSLATE, R.string.find_translate))),
            Section(R.string.part_translate_more, listOf(to(Special.TRANSLATE_TO, R.string.find_translate), to(Special.TRANSLATE_KEPT, R.string.find_translate)), needs = FeedOptions.TRANSLATE),
            Section(R.string.part_aloud, listOf(on(FeedOptions.READ_FOLLOW, R.string.find_follow)))
        ),
        Page.MINE to listOf(
            Section(R.string.part_interests, listOf(to(Special.INTERESTS, R.string.find_interests))),
            Section(R.string.part_mine_stories, listOf(on(FeedOptions.ORDER, R.string.find_order), on(FeedOptions.ONE_CARD, R.string.find_one_card), on(FeedOptions.HEADLINES, R.string.find_headlines)))
        ),
        Page.INTERESTS to listOf(
            Section(R.string.part_interests, listOf(on(FeedOptions.LEARN, R.string.find_interests)))
        ),
        Page.WIDGETS to listOf(
            Section(R.string.part_widgets_order, listOf(to(Special.WIDGET_ORDER, R.string.find_widgets), on(FeedOptions.W_HOLD, R.string.find_w_hold))),
            Section(R.string.part_widgets, listOf(
                on(FeedOptions.W_WEATHER, R.string.find_widgets), on(FeedOptions.COUNTDOWNS, R.string.find_countdowns), on(FeedOptions.RECAP, R.string.find_recap), on(FeedOptions.DAILY, R.string.find_daily),
                on(FeedOptions.W_CALENDAR, R.string.find_calendar), on(FeedOptions.W_NOTES, R.string.find_notes), on(FeedOptions.W_CLOCKS, R.string.find_clocks), on(FeedOptions.W_RATES, R.string.find_rates),
                on(FeedOptions.W_WORD, R.string.find_word), on(FeedOptions.W_SUN, R.string.find_sun), on(FeedOptions.W_QUAKES, R.string.find_quakes), on(FeedOptions.W_SCORES, R.string.find_scores), on(FeedOptions.W_SHOWS, R.string.find_shows)
            )),
            Section(R.string.widget_calendar, listOf(on(FeedOptions.CAL_DAYS, R.string.find_calendar)), needs = FeedOptions.W_CALENDAR),
            Section(R.string.widget_quakes, listOf(on(FeedOptions.QUAKES_NEAR, R.string.find_quakes)), needs = FeedOptions.W_QUAKES),
            Section(R.string.part_home, listOf(to(Special.HOME_ADD, R.string.find_home), on(FeedOptions.HOME_BACK, R.string.find_home), on(FeedOptions.HOME_PICTURES, R.string.find_home), on(FeedOptions.HOME_EVERY, R.string.find_home)))
        ),
        Page.MEDIA to listOf(
            Section(R.string.part_videos, listOf(on(FeedOptions.VIDEOS, R.string.find_videos), on(FeedOptions.AUTOPLAY, R.string.find_videos), on(FeedOptions.VIDEO_NEXT, R.string.find_video_next))),
            Section(R.string.radio, listOf(on(FeedOptions.RADIO, R.string.find_radio), on(FeedOptions.PLAY_NEXT, R.string.find_play_next), on(FeedOptions.RADIO_PLAYS, R.string.find_radio), on(FeedOptions.RADIO_DATA, R.string.find_radio), on(FeedOptions.RADIO_SLEEP, R.string.find_radio))),
            Section(R.string.part_brief, listOf(on(FeedOptions.BRIEF, R.string.find_brief), on(FeedOptions.BRIEF_WEATHER, R.string.find_brief), on(FeedOptions.BRIEF_CALENDAR, R.string.find_brief), on(FeedOptions.BRIEF_NEWS, R.string.find_brief))),
            Section(R.string.part_voice, listOf(to(Special.VOICE_BETTER, R.string.find_voice), to(Special.VOICE_CHOOSE, R.string.find_voice))),
            Section(R.string.part_alerts, listOf(on(FeedOptions.ALERTS, R.string.find_alerts), on(FeedOptions.QUIET, R.string.find_quiet))),
            Section(R.string.option_quiet, listOf(to(Special.QUIET_FROM, R.string.find_quiet), to(Special.QUIET_TO, R.string.find_quiet)), needs = FeedOptions.QUIET)
        ),
        Page.OFFLINE to listOf(
            Section(R.string.part_offline, listOf(on(FeedOptions.OFF_STORIES, R.string.find_offline), on(FeedOptions.OFF_EPISODES, R.string.find_offline), on(FeedOptions.OFF_SPACE, R.string.find_offline)))
        ),
        Page.TABS to listOf(
            Section(R.string.part_tabs, listOf(on(FeedOptions.FIRST_TAB, R.string.find_first), to(Special.TAB_ORDER, R.string.find_first), on(FeedOptions.TABS), on(FeedOptions.DISCOVER_TAB, R.string.find_tabs), on(FeedOptions.NEWS_TAB, R.string.find_tabs), on(FeedOptions.MY_TAB, R.string.find_tabs), on(FeedOptions.LATER_TAB, R.string.find_save), on(FeedOptions.FOLDERS, R.string.find_folders), on(FeedOptions.LATER_CLEAN, R.string.find_later_clean), on(FeedOptions.LATER_BOOK, R.string.find_later_book))),
            Section(R.string.part_scrolling, listOf(on(FeedOptions.TOP_BUTTON, R.string.find_top_button))),
            Section(R.string.part_swipes, listOf(on(FeedOptions.SWIPE, R.string.find_swipe), on(FeedOptions.STORY_SWIPE, R.string.find_story_swipe), on(FeedOptions.DOUBLE_TAP, R.string.find_double_tap), on(FeedOptions.SURPRISE, R.string.find_surprise)))
        ),
        Page.MODES to listOf(
            Section(R.string.part_modes, listOf(on(FeedOptions.MODES, R.string.find_modes))),
            Section(R.string.mode_morning, listOf(to(Special.MORNING_FROM, R.string.find_modes), to(Special.MORNING_TO, R.string.find_modes), to(Special.MORNING_LOOK, R.string.find_modes), on(FeedOptions.MORNING_SHAPE, R.string.find_modes), on(FeedOptions.MORNING_TAB, R.string.find_modes), on(FeedOptions.MORNING_FIRST, R.string.find_modes)), needs = FeedOptions.MODES),
            Section(R.string.mode_night, listOf(to(Special.NIGHT_FROM, R.string.find_modes), to(Special.NIGHT_TO, R.string.find_modes), to(Special.NIGHT_LOOK, R.string.find_modes), on(FeedOptions.NIGHT_SHAPE, R.string.find_modes), on(FeedOptions.NIGHT_TAB, R.string.find_modes), on(FeedOptions.NIGHT_FIRST, R.string.find_modes)), needs = FeedOptions.MODES)
        ),
        Page.BACKUP to listOf(
            Section(R.string.part_help, listOf(to(Special.PREVIEW), to(Special.TIPS, R.string.find_tips), to(Special.QUICK_START, R.string.find_tips), to(Special.DIAGNOSTICS, R.string.find_diagnostics), to(Special.RESET, R.string.find_reset)))
        ),
        Page.ABOUT to listOf(
            Section(R.string.part_versions, listOf(on(FeedOptions.UPDATES, R.string.find_updates), to(Special.NOTES, R.string.find_updates))),
            Section(R.string.part_project, listOf(to(Special.GITHUB, R.string.find_updates), to(Special.PROBLEM, R.string.find_diagnostics), to(Special.LICENSES, R.string.find_licenses)))
        )
    )

    /** What belongs to the morning and the night. */
    val MODES = SECTIONS.getValue(Page.MODES).flatMap { it.items }.mapNotNull { it.option }.toSet()

    /** Options that are chosen from pictures on their page, and so have no line of their own. */
    val PICTURED = mapOf(FeedOptions.SHAPE to Page.LOOK, FeedOptions.CORNERS to Page.LOOK, FeedOptions.BAR to Page.LOOK)

    val PLACES = listOf(
        Place(Page.SETUP, R.id.card_overlay, R.string.step_overlay_title, R.string.find_setup),
        Place(Page.SETUP, R.id.card_launcher, R.string.step_launcher_title, R.string.find_setup),
        Place(Page.SETUP, R.id.card_google, R.string.step_google_title, R.string.find_google),
        Place(Page.LOOK, R.id.card_style, R.string.quick_look, R.string.find_style),
        Place(Page.LOOK, R.id.shapes_title, R.string.option_shape, R.string.find_shape),
        Place(Page.LOOK, R.id.corners_title, R.string.option_corners, R.string.find_corners),
        Place(Page.LOOK, R.id.bars_title, R.string.option_bar, R.string.find_bar),
        Place(Page.LOOK, R.id.row_accent, R.string.option_accent, R.string.find_style),
        Place(Page.BLOCKED, R.id.edit_block, R.string.block_title, R.string.find_blocked),
        Place(Page.BLOCKED, R.id.blocked_lists, R.string.break_title, R.string.find_break),
        Place(Page.WAYS, R.id.edit_way, R.string.way_title, R.string.find_ways),
        Place(Page.PROFILES, R.id.page_profiles, R.string.page_profiles, R.string.find_profiles),
        Place(Page.MINE, R.id.text_sites, R.string.place_sites, R.string.find_sites),
        Place(Page.OFFLINE, R.id.card_offline, R.string.offline_clear, R.string.find_offline),
        Place(Page.TABS, R.id.card_source, R.string.step_feed_source_title, R.string.find_source),
        Place(Page.ABOUT, R.id.card_about, R.string.update_check, R.string.find_updates),
        Place(Page.BACKUP, R.id.text_backup, R.string.backup_title, R.string.find_backup),
        Place(Page.BACKUP, R.id.text_list, R.string.list_title, R.string.find_list)
    )
}
