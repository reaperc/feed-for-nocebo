package com.custom.glassdiscover.settings

import com.custom.glassdiscover.R
import com.custom.glassdiscover.theme.FeedOptions

/** The pages behind the lines of the settings list, in their order there. */
enum class Page(val title: Int, val icon: Int, val box: Int, val rows: Int) {
    LOOK(R.string.page_look, R.drawable.ic_set_look, R.id.page_look, R.id.rows_look),
    STORIES(R.string.page_stories, R.drawable.ic_set_stories, R.id.page_stories, R.id.rows_stories),
    MINE(R.string.page_mine, R.drawable.ic_set_mine, R.id.page_mine, R.id.rows_mine),
    MEDIA(R.string.page_media, R.drawable.ic_set_media, R.id.page_media, R.id.rows_media),
    TABS(R.string.page_tabs, R.drawable.ic_set_tabs, R.id.page_tabs, R.id.rows_tabs),
    BACKUP(R.string.page_backup, R.drawable.ic_set_backup, R.id.page_backup, R.id.rows_backup),
    /** Last while everything works. Until then its cards stand at the top of the list itself. */
    SETUP(R.string.page_setup, R.drawable.ic_set_setup, R.id.page_setup, 0)
}

/** One line on a page: an option, or something with a screen of its own. [find] holds other words people search for. */
class Item(val option: FeedOptions.Option?, val find: Int = 0, val special: Special? = null)

enum class Special(val title: Int, val id: Int) {
    HIDDEN_WORDS(R.string.option_hidden_words, R.id.row_hidden_words),
    TAB_ORDER(R.string.option_tab_order, R.id.row_tab_order),
    PREVIEW(R.string.action_preview_feed, R.id.btn_preview_feed),
    DIAGNOSTICS(R.string.action_copy_diagnostics, R.id.btn_copy_diagnostics),
    RESET(R.string.action_reset_options, R.id.btn_reset_options)
}

/** A card of lines. With [more], it starts folded away, for what few people ever change. */
class Section(val title: Int, val items: List<Item>, val more: Boolean = false)

/** What can be searched for but isn't a line: a card on a page, or a button on one. */
class Place(val page: Page, val view: Int, val title: Int, val find: Int)

/** Where everything stands. Every option of [FeedOptions] is here exactly once, and a test holds this to it. */
object Plan {
    private fun on(option: FeedOptions.Option, find: Int = 0) = Item(option, find)
    private fun to(special: Special, find: Int = 0) = Item(null, find, special)

    val SECTIONS: Map<Page, List<Section>> = mapOf(
        Page.LOOK to listOf(
            Section(R.string.part_text, listOf(on(FeedOptions.TEXT_SIZE, R.string.find_text_size), on(FeedOptions.FONT, R.string.find_font))),
            Section(R.string.part_pictures, listOf(on(FeedOptions.PICTURES, R.string.find_pictures), on(FeedOptions.WEATHER, R.string.find_weather), on(FeedOptions.FALL, R.string.find_weather), on(FeedOptions.ANIMATIONS, R.string.find_animations))),
            Section(R.string.part_more, listOf(on(FeedOptions.GLASS, R.string.find_shape), on(FeedOptions.CORNERS), on(FeedOptions.TEXT_STRENGTH, R.string.find_font), on(FeedOptions.TAB_MARK), on(FeedOptions.PICTURE_TONE)), more = true)
        ),
        Page.STORIES to listOf(
            Section(R.string.part_reading, listOf(on(FeedOptions.OPEN, R.string.find_open), on(FeedOptions.SEEN, R.string.find_seen), on(FeedOptions.REFRESH, R.string.find_refresh))),
            Section(R.string.part_left_out, listOf(to(Special.HIDDEN_WORDS, R.string.find_hidden), on(FeedOptions.ADS, R.string.find_hidden))),
            Section(R.string.part_buttons, listOf(on(FeedOptions.SAVE, R.string.find_save), on(FeedOptions.SHARE), on(FeedOptions.HIDE_BUTTON, R.string.find_hidden))),
            Section(
                R.string.part_more,
                listOf(on(FeedOptions.GOOGLE_TOP), on(FeedOptions.SMALL), on(FeedOptions.FULL_WIDTH), on(FeedOptions.SPACING), on(FeedOptions.MORE, R.string.find_data), on(FeedOptions.FILL)), more = true
            )
        ),
        Page.MINE to listOf(
            Section(R.string.part_mine_stories, listOf(on(FeedOptions.ORDER, R.string.find_order))),
            Section(R.string.part_mine_top, listOf(on(FeedOptions.DAILY, R.string.find_daily), on(FeedOptions.COUNTDOWNS, R.string.find_countdowns), on(FeedOptions.RECAP, R.string.find_recap)))
        ),
        Page.MEDIA to listOf(
            Section(R.string.part_videos, listOf(on(FeedOptions.VIDEOS, R.string.find_videos), on(FeedOptions.AUTOPLAY, R.string.find_videos))),
            Section(R.string.part_alerts, listOf(on(FeedOptions.ALERTS, R.string.find_alerts)))
        ),
        Page.TABS to listOf(
            Section(R.string.part_tabs, listOf(on(FeedOptions.FIRST_TAB, R.string.find_first), to(Special.TAB_ORDER, R.string.find_first), on(FeedOptions.TABS), on(FeedOptions.MY_TAB), on(FeedOptions.LATER_TAB, R.string.find_save))),
            Section(R.string.part_swipes, listOf(on(FeedOptions.SWIPE, R.string.find_swipe), on(FeedOptions.STORY_SWIPE, R.string.find_story_swipe), on(FeedOptions.SURPRISE, R.string.find_surprise)))
        ),
        Page.BACKUP to listOf(
            Section(R.string.part_help, listOf(on(FeedOptions.UPDATES, R.string.find_updates), to(Special.PREVIEW), to(Special.DIAGNOSTICS, R.string.find_diagnostics), to(Special.RESET, R.string.find_reset)))
        )
    )

    /** Options that are chosen from pictures on their page, and so have no line of their own. */
    val PICTURED = mapOf(FeedOptions.SHAPE to Page.LOOK)

    val PLACES = listOf(
        Place(Page.SETUP, R.id.card_overlay, R.string.step_overlay_title, R.string.find_setup),
        Place(Page.SETUP, R.id.card_launcher, R.string.step_launcher_title, R.string.find_setup),
        Place(Page.SETUP, R.id.card_google, R.string.step_google_title, R.string.find_google),
        Place(Page.LOOK, R.id.card_style, R.string.quick_look, R.string.find_style),
        Place(Page.LOOK, R.id.shapes_title, R.string.option_shape, R.string.find_shape),
        Place(Page.LOOK, R.id.row_accent, R.string.option_accent, R.string.find_style),
        Place(Page.MINE, R.id.text_sites, R.string.place_sites, R.string.find_sites),
        Place(Page.TABS, R.id.card_source, R.string.step_feed_source_title, R.string.find_source),
        Place(Page.BACKUP, R.id.text_backup, R.string.backup_title, R.string.find_backup),
        Place(Page.BACKUP, R.id.text_list, R.string.list_title, R.string.find_list)
    )
}
