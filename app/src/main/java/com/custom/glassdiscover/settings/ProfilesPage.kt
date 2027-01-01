package com.custom.glassdiscover.settings

import android.app.Activity
import android.app.AlertDialog
import android.graphics.Typeface
import android.text.InputFilter
import android.text.InputType
import android.view.ViewGroup
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import com.custom.glassdiscover.R
import com.custom.glassdiscover.theme.Looks
import com.custom.glassdiscover.theme.Palette
import com.custom.glassdiscover.theme.Profiles
import com.custom.glassdiscover.theme.SetupColors

/** Feed profiles: which there are, which one is in use, and a way to add another. */
class ProfilesPage(
    private val screen: Activity, private val into: LinearLayout,
    /** A line as on the other pages. What comes back draws its words and colors. */
    private val line: (LinearLayout, String, () -> String, () -> Unit) -> (Palette) -> Unit,
    private val dialogTheme: () -> Int,
    /** Another profile is in use now, so everything may look different. */
    private val onSwitch: () -> Unit
) {
    private val dp = screen.resources.displayMetrics.density
    private fun px(size: Int) = (size * dp).toInt()
    private val full = ViewGroup.LayoutParams.MATCH_PARENT
    private val wrap = ViewGroup.LayoutParams.WRAP_CONTENT
    private val draws = ArrayList<(Palette) -> Unit>()

    fun load() {
        into.removeAllViews()
        draws.clear()
        words(R.string.profiles_note)
        val card = LinearLayout(screen).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(px(4), px(6), px(4), px(6))
            clipToOutline = true
        }
        into.addView(card, LinearLayout.LayoutParams(full, wrap).apply { bottomMargin = px(16) })
        draws += { SetupColors.card(card, it) }
        val all = Profiles.list(screen)
        all.forEach { p ->
            val sites = screen.resources.getQuantityString(R.plurals.backup_sites, p.sites, p.sites)
            draws += line(card, p.name, { screen.getString(if (p.inUse) R.string.profile_in_use else R.string.profile_waits, sites) }) { ask(p) }
        }
        if (all.size < Profiles.MOST) {
            draws += line(card, screen.getString(R.string.profile_add), { screen.getString(R.string.profile_add_says) }) { add() }
            card.getChildAt(card.childCount - 1).id = R.id.row_profile_add
        }
        words(R.string.profiles_where)
        paint(Looks.current(screen))
    }

    fun paint(look: Palette) = draws.forEach { it(look) }

    private fun words(text: Int) {
        val view = TextView(screen).apply {
            setText(text)
            textSize = 14f
            setPadding(px(4), 0, px(4), px(16))
        }
        into.addView(view)
        draws += { view.setTextColor(it.soft) }
    }

    private fun ask(p: Profiles.Profile) {
        if (p.inUse) return name(R.string.profile_rename, p.name) { rename(p, it) }
        AlertDialog.Builder(screen, dialogTheme()).setTitle(p.name)
            .setItems(arrayOf(screen.getString(R.string.profile_switch), screen.getString(R.string.profile_rename), screen.getString(R.string.profile_remove))) { _, i ->
                when (i) {
                    0 -> switchTo(p.id, p.name)
                    1 -> name(R.string.profile_rename, p.name) { rename(p, it) }
                    else -> remove(p)
                }
            }
            .setNegativeButton(android.R.string.cancel, null).show()
    }

    private fun switchTo(id: String, name: String) {
        if (!Profiles.switchTo(screen, id)) return
        Toast.makeText(screen, screen.getString(R.string.profile_now, name), Toast.LENGTH_SHORT).show()
        load()
        onSwitch()
    }

    private fun rename(p: Profiles.Profile, to: String) {
        if (Profiles.rename(screen, p.id, to)) load() else no()
    }

    private fun no() = Toast.makeText(screen, R.string.profile_taken, Toast.LENGTH_LONG).show()

    private fun remove(p: Profiles.Profile) {
        AlertDialog.Builder(screen, dialogTheme()).setTitle(screen.getString(R.string.profile_remove_ask, p.name)).setMessage(R.string.profile_remove_says)
            .setPositiveButton(R.string.profile_remove) { _, _ -> Profiles.remove(screen, p.id); load() }
            .setNegativeButton(android.R.string.cancel, null).show()
    }

    private fun field(now: String) = EditText(screen).apply {
        id = R.id.edit_profile
        setText(now)
        setSelection(text.length)
        hint = screen.getString(R.string.profile_hint)
        isSingleLine = true
        filters = arrayOf(InputFilter.LengthFilter(24))
        inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS
    }

    private fun boxed(field: EditText) = FrameLayout(screen).apply { setPadding(px(20), px(4), px(20), 0); addView(field, FrameLayout.LayoutParams(full, wrap)) }

    private fun name(title: Int, now: String, then: (String) -> Unit) {
        val field = field(now)
        AlertDialog.Builder(screen, dialogTheme()).setTitle(title).setView(boxed(field))
            .setPositiveButton(R.string.profile_save) { _, _ -> then(field.text.toString()) }
            .setNegativeButton(android.R.string.cancel, null).show()
    }

    /** It starts with the look and tabs of now. Only the sites are a question. */
    private fun add() {
        val field = field("")
        fun make(withSites: Boolean) {
            val name = Profiles.clean(field.text.toString())
            val id = Profiles.add(screen, name, withSites) ?: return no()
            switchTo(id, name)
        }
        AlertDialog.Builder(screen, dialogTheme()).setTitle(R.string.profile_add).setMessage(R.string.profile_add_ask).setView(boxed(field))
            .setPositiveButton(R.string.profile_copy) { _, _ -> make(true) }
            .setNeutralButton(R.string.profile_empty) { _, _ -> make(false) }
            .setNegativeButton(android.R.string.cancel, null).show()
    }
}
