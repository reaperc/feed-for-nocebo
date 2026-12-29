package com.custom.glassdiscover.theme

import android.content.Context
import android.content.res.Configuration

enum class ThemeMode(val key: String) {
    SYSTEM("system"),
    LIGHT("light"),
    /** Pure black (#000000) for AMOLED screens; the default. */
    DARK("dark");

    companion object {
        fun fromKey(key: String?): ThemeMode =
            entries.firstOrNull { it.key == key } ?: DARK
    }
}

enum class FeedSource(val key: String) {
    /** Google's Discover web page, drawn in the feed panel. */
    DISCOVER("discover"),
    NEWS("news"),
    /** Weather, and stories from the sites and channels that the person added. */
    MINE("mine"),
    /** The stories that the person saved. */
    LATER("later"),
    /** The swipe opens the Google app, whose home screen is Discover. */
    GOOGLE_APP("google_app"),
    /** The swipe opens google.com in the person's own browser. */
    BROWSER("browser");

    /** True when the panel only covers the screen until another app has opened. */
    val opensOtherApp: Boolean get() = this == GOOGLE_APP || this == BROWSER

    companion object {
        fun fromKey(key: String?): FeedSource =
            entries.firstOrNull { it.key == key } ?: NEWS
    }
}

object ThemePreferences {
    private const val PREFS_NAME = "nocebo_feed_prefs"
    private const val KEY_THEME_MODE = "theme_mode"
    private const val KEY_FEED_SOURCE = "feed_source"
    private const val KEY_WEB_CHANGES = "web_changes"

    internal fun prefs(context: Context) =
        (context.applicationContext ?: context).getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getFeedSource(context: Context): FeedSource {
        val prefs = (context.applicationContext ?: context).getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return FeedSource.fromKey(prefs.getString(KEY_FEED_SOURCE, FeedSource.NEWS.key))
    }

    fun setFeedSource(context: Context, source: FeedSource) {
        val prefs = (context.applicationContext ?: context).getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_FEED_SOURCE, source.key).apply()
    }

    /**
     * Counts changes from the setup screen: options, and visits to Google's sign-in and settings. The feed keeps
     * its page in memory, so it compares this number to know when that page is out of date.
     */
    fun getWebChanges(context: Context): Int =
        (context.applicationContext ?: context).getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getInt(KEY_WEB_CHANGES, 0)

    fun noteWebChange(context: Context) {
        val prefs = (context.applicationContext ?: context).getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putInt(KEY_WEB_CHANGES, prefs.getInt(KEY_WEB_CHANGES, 0) + 1).apply()
        com.custom.glassdiscover.home.HomeWidget.changed(context) // it wears the same look
    }

    fun getThemeMode(context: Context): ThemeMode {
        val prefs = (context.applicationContext ?: context).getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return ThemeMode.fromKey(prefs.getString(KEY_THEME_MODE, ThemeMode.DARK.key))
    }

    fun setThemeMode(context: Context, mode: ThemeMode) {
        val prefs = (context.applicationContext ?: context).getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_THEME_MODE, mode.key).apply()
        com.custom.glassdiscover.home.HomeWidget.changed(context)
    }

    /** What shows now. A mode of the day with its own colors decides for itself. */
    fun isDarkResolved(context: Context): Boolean = Modes.style(context)?.dark ?: usuallyDark(context)

    fun usuallyDark(context: Context): Boolean {
        return when (getThemeMode(context)) {
            ThemeMode.DARK -> true
            ThemeMode.LIGHT -> false
            ThemeMode.SYSTEM -> {
                val nightMask = (context.applicationContext ?: context).resources.configuration.uiMode and
                    Configuration.UI_MODE_NIGHT_MASK
                nightMask == Configuration.UI_MODE_NIGHT_YES
            }
        }
    }

    /** Light/dark override for the setup screen, or null to follow the phone's own setting. */
    fun nightOverride(context: Context): Configuration? {
        val night = Modes.style(context)?.let { if (it.dark) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO } ?: when (getThemeMode(context)) {
            ThemeMode.SYSTEM -> return null
            ThemeMode.LIGHT -> Configuration.UI_MODE_NIGHT_NO
            ThemeMode.DARK -> Configuration.UI_MODE_NIGHT_YES
        }
        return Configuration().apply { uiMode = night }
    }
}
