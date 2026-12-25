package com.custom.glassdiscover.theme

import android.animation.ValueAnimator
import android.content.Context
import com.custom.glassdiscover.R
import org.json.JSONArray
import org.json.JSONObject

/** Everything the setup screen lets a person change about the feed, apart from theme and source. */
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
    val MORE = Option("opt_more", R.string.option_more, ON_OFF, 0)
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
    val SWIPE = Option(
        "opt_swipe", R.string.option_swipe,
        intArrayOf(R.string.swipe_shortest, R.string.swipe_short, R.string.swipe_long), 1
    )

    val ANIMATIONS = Option("opt_animations", R.string.option_animations, ON_OFF, 0)

    val LOOKS = listOf(TEXT_SIZE, PICTURES, SPACING, FULL_WIDTH, GOOGLE_TOP)
    val STORIES = listOf(ADS, SMALL, SHARE, HIDE_BUTTON, MORE, REFRESH)
    val MOVING = listOf(TABS, SWIPE, ANIMATIONS)
    val ALL = LOOKS + STORIES + MOVING

    private const val KEY_HIDDEN = "hidden_words"
    private const val MAX_HIDDEN = 200

    fun get(context: Context, option: Option): Int {
        val prefs = ThemePreferences.prefs(context)
        // Version 4 kept this one as a yes or no
        val usual = if (option === GOOGLE_TOP && !prefs.getBoolean("google_top", true)) 1 else option.usual
        return prefs.getInt(option.key, usual).coerceIn(0, option.labels.size - 1)
    }

    fun set(context: Context, option: Option, value: Int) {
        ThemePreferences.prefs(context).edit().putInt(option.key, value).apply()
        ThemePreferences.noteWebChange(context)
    }

    /** Back to the usual values. The hidden words stay, since they took work to write. */
    fun reset(context: Context) {
        val editor = ThemePreferences.prefs(context).edit().remove("google_top")
        ALL.forEach { editor.remove(it.key) }
        editor.apply()
        ThemePreferences.noteWebChange(context)
    }

    fun isOn(context: Context, option: Option): Boolean = get(context, option) == 0
    fun hasTabs(context: Context): Boolean = get(context, TABS) != TABS_NONE
    fun textZoom(context: Context): Int = TEXT_ZOOM[get(context, TEXT_SIZE)]
    /** Also off when the phone itself is set to remove animations. */
    fun animate(context: Context): Boolean = isOn(context, ANIMATIONS) && ValueAnimator.areAnimatorsEnabled()
    fun refreshAfterMs(context: Context): Long = REFRESH_MINUTES[get(context, REFRESH)] * 60_000L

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
        .put("share", isOn(context, SHARE))
        .put("shareLabel", context.getString(R.string.share_story))
        .put("animate", animate(context))
        .put("more", isOn(context, MORE))
        .put("small", isOn(context, SMALL))
        .put("hideButton", isOn(context, HIDE_BUTTON))
        .put("hideLabel", context.getString(R.string.hide_site))
        .put("hiddenLabel", context.getString(R.string.site_hidden))
        .put("undoLabel", context.getString(R.string.action_undo))
        .put("hidden", JSONArray(hidden(context)))
        .toString()
}
