package com.custom.glassdiscover.settings

import android.app.Activity
import android.app.AlertDialog
import android.graphics.Typeface
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import com.custom.glassdiscover.R
import com.custom.glassdiscover.mine.Interests
import com.custom.glassdiscover.mine.MyFeed
import com.custom.glassdiscover.mine.MySites
import com.custom.glassdiscover.theme.FeedOptions
import com.custom.glassdiscover.theme.Looks
import com.custom.glassdiscover.theme.Palette
import com.custom.glassdiscover.theme.SetupColors
import com.custom.glassdiscover.theme.ThemePreferences

/** Below the switch Learn my interests: what it does, the topics it found, and those that the person doesn't want back. */
class InterestsPage(
    private val screen: Activity, private val into: LinearLayout,
    /** A line as on the other pages. What comes back draws its words and colors. */
    private val line: (LinearLayout, String, () -> String, () -> Unit) -> (Palette) -> Unit,
    private val dialogTheme: () -> Int,
    private val onChange: () -> Unit
) {
    private val dp = screen.resources.displayMetrics.density
    private fun px(size: Int) = (size * dp).toInt()
    private val full = ViewGroup.LayoutParams.MATCH_PARENT
    private val wrap = ViewGroup.LayoutParams.WRAP_CONTENT
    private val draws = ArrayList<(Palette) -> Unit>()
    private var shown = ""

    init { into.id = R.id.interests_lists }

    fun load() {
        shown = ""
        paint(Looks.current(screen))
    }

    /** The lists follow the switch above them. */
    fun paint(look: Palette) {
        val sites = MySites(screen).list().filter { it.auto }
        val gone = Interests.removed(screen)
        val on = Interests.isOn(screen)
        val mix = FeedOptions.get(screen, FeedOptions.MIX) != 3
        val now = "$on $mix ${sites.map { it.id }} $gone"
        if (now != shown) {
            shown = now
            draw(sites, gone, on, mix)
        }
        draws.forEach { it(look) }
    }

    private fun draw(sites: List<MySites.Site>, gone: List<String>, on: Boolean, mix: Boolean) {
        into.removeAllViews()
        draws.clear()
        words(screen.getString(R.string.interests_note))
        words(screen.getString(R.string.interests_private))
        if (!mix) words(screen.getString(R.string.interests_no_mix))
        if (sites.isNotEmpty()) {
            val card = card(R.string.interests_found)
            val holds = MySites(screen)
            sites.forEach { site -> draws += line(card, site.title, { holds.holds(site.id).first.let { n -> screen.resources.getQuantityString(R.plurals.interests_stories, n, n) } }) { ask(site) } }
        } else if (on) words(screen.getString(R.string.interests_none))
        if (gone.isNotEmpty()) {
            val card = card(R.string.interests_removed)
            gone.forEach { topic -> draws += line(card, topic, { screen.getString(R.string.interests_allow) }) { Interests.allow(screen, topic); changed() } }
        }
        if (on) {
            val card = card(R.string.interests_more)
            draws += line(card, screen.getString(R.string.interests_forget), { screen.getString(R.string.interests_forget_says) }) { forget() }
            card.getChildAt(0).id = R.id.btn_interests_forget
        }
    }

    private fun words(text: String) {
        val view = TextView(screen).apply {
            this.text = text
            textSize = 14f
            setPadding(px(4), 0, px(4), px(12))
        }
        into.addView(view)
        draws += { view.setTextColor(it.soft) }
    }

    private fun card(title: Int): LinearLayout {
        val head = TextView(screen).apply {
            setText(title)
            textSize = 14f
            typeface = Typeface.DEFAULT_BOLD
            setPadding(px(4), px(8), px(4), px(8))
            isAccessibilityHeading = true
        }
        val card = LinearLayout(screen).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(px(4), px(6), px(4), px(6))
            clipToOutline = true
        }
        into.addView(head)
        into.addView(card, LinearLayout.LayoutParams(full, wrap).apply { bottomMargin = px(16) })
        draws += { head.setTextColor(it.soft); SetupColors.card(card, it) }
        return card
    }

    private fun changed() {
        ThemePreferences.noteWebChange(screen)
        onChange()
    }

    private fun ask(site: MySites.Site) {
        AlertDialog.Builder(screen, dialogTheme()).setTitle(site.title)
            .setItems(arrayOf(screen.getString(R.string.interests_keep), screen.getString(R.string.interests_drop))) { _, i ->
                if (i == 0) MySites(screen).own(site.id) else MyFeed.leaveOut(screen, MySites(screen), site.id)
                changed()
                into.announceForAccessibility(screen.getString(if (i == 0) R.string.interests_kept else R.string.interests_dropped, site.title))
            }
            .setNegativeButton(android.R.string.cancel, null).show()
    }

    private fun forget() {
        AlertDialog.Builder(screen, dialogTheme()).setTitle(R.string.interests_forget).setMessage(R.string.interests_forget_ask)
            .setPositiveButton(R.string.interests_forget_yes) { _, _ -> Interests(screen).forget(); onChange() }
            .setNegativeButton(android.R.string.cancel, null).show()
    }
}
