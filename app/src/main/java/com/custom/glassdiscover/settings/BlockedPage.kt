package com.custom.glassdiscover.settings

import android.app.Activity
import android.app.AlertDialog
import android.graphics.Typeface
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import com.custom.glassdiscover.R
import com.custom.glassdiscover.mine.Breaks
import com.custom.glassdiscover.mine.Source
import com.custom.glassdiscover.mine.Sources
import com.custom.glassdiscover.theme.Looks
import com.custom.glassdiscover.theme.Palette
import com.custom.glassdiscover.theme.SetupColors

/**
 * Blocked sources: a box to type one, those that take a break, those that are blocked, and those that were in the feed
 * lately. Each has a switch, and a button for a break of some days. A line stays where
 * it is when its switch is turned, so that the same press takes it back. It moves the next time the page opens.
 */
class BlockedPage(
    private val screen: Activity, private val into: LinearLayout,
    /** A line with a switch, as on the other pages. What comes back draws its words and colors. */
    private val line: (LinearLayout, String, () -> String, () -> Boolean, () -> Unit) -> (Palette) -> Unit,
    private val dialogTheme: () -> Int,
    private val onChange: () -> Unit
) {
    private val dp = screen.resources.displayMetrics.density
    private fun px(size: Int) = (size * dp).toInt()
    private val full = ViewGroup.LayoutParams.MATCH_PARENT
    private val wrap = ViewGroup.LayoutParams.WRAP_CONTENT

    private val note = words(R.string.blocked_note)
    private val field = EditText(screen)
    private val press = TextView(screen)
    private val box = LinearLayout(screen)
    private val lists = LinearLayout(screen)
    private var resting: List<Source> = emptyList()
    private var blocked: List<Source> = emptyList()
    private var others: List<Source> = emptyList()
    private val draws = ArrayList<(Palette) -> Unit>()

    init {
        into.addView(note)
        field.apply {
            id = R.id.edit_block
            hint = screen.getString(R.string.block_hint)
            contentDescription = screen.getString(R.string.block_title)
            background = null
            isSingleLine = true
            textSize = 16f
            minimumHeight = px(52)
            setPadding(px(16), 0, px(8), 0)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            imeOptions = EditorInfo.IME_ACTION_DONE
            setOnEditorActionListener { _, _, _ -> block(); true }
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) = Unit
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) = Unit
                override fun afterTextChanged(s: Editable?) = draw()
            })
        }
        press.apply {
            id = R.id.btn_block
            setText(R.string.block_do)
            textSize = 14f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            minHeight = px(44)
            setPadding(px(18), 0, px(18), 0)
            isClickable = true
            isFocusable = true
            setOnClickListener { block() }
        }
        box.gravity = Gravity.CENTER_VERTICAL
        box.setPadding(0, px(4), px(6), px(4))
        box.addView(field, LinearLayout.LayoutParams(0, wrap, 1f))
        box.addView(press, LinearLayout.LayoutParams(wrap, wrap))
        into.addView(box, LinearLayout.LayoutParams(full, wrap).apply { bottomMargin = px(16) })
        lists.id = R.id.blocked_lists
        lists.orientation = LinearLayout.VERTICAL
        into.addView(lists, LinearLayout.LayoutParams(full, wrap))
    }

    private fun words(text: Int) = TextView(screen).apply {
        setText(text)
        textSize = 14f
        setPadding(px(4), 0, px(4), px(16))
    }

    /** What is blocked and what was seen may both have changed since the page was open last. */
    fun load() {
        resting = Breaks.list(screen).map { it.source }
        blocked = Sources.blocked(screen)
        others = Sources.list(screen).filter { s -> !Sources.isBlocked(screen, s) && Breaks.of(screen, s) == null }.sortedBy { it.title.lowercase() }
        draw()
    }

    fun paint(look: Palette) {
        note.setTextColor(look.soft)
        field.setTextColor(look.ink)
        field.setHintTextColor(look.soft)
        SetupColors.card(box, look)
        SetupColors.pill(press, look, true)
        press.setTextColor(look.onAccent)
        draws.forEach { it(look) }
    }

    private fun draw() {
        lists.removeAllViews()
        draws.clear()
        val part = field.text.toString().trim().lowercase()
        fun fits(s: Source) = part.isEmpty() || part in s.name.lowercase() || part in s.host
        list(R.string.part_resting, resting.filter(::fits))
        list(R.string.part_blocked, blocked.filter(::fits))
        list(R.string.part_seen, others.filter(::fits))
        if (others.isEmpty()) small(R.string.seen_none)
        small(R.string.blocked_news)
        paint(Looks.current(screen))
    }

    private fun small(text: Int) = words(text).let { view -> lists.addView(view); draws += { view.setTextColor(it.soft) } }

    private fun list(title: Int, sources: List<Source>) {
        if (sources.isEmpty()) return
        val head = TextView(screen).apply {
            setText(title)
            textSize = 14f
            typeface = Typeface.DEFAULT_BOLD
            setPadding(px(4), px(4), px(4), px(8))
            isAccessibilityHeading = true
        }
        val card = LinearLayout(screen).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(px(4), px(6), px(4), px(6))
            clipToOutline = true
        }
        lists.addView(head)
        lists.addView(card, LinearLayout.LayoutParams(full, wrap).apply { bottomMargin = px(16) })
        draws += { head.setTextColor(it.soft); SetupColors.card(card, it) }
        sources.forEach { s ->
            fun shows() = !Sources.isBlocked(screen, s) && Breaks.of(screen, s) == null
            draws += line(card, s.title, { says(s) }, ::shows) {
                Sources.set(screen, s, shows())
                onChange()
            }
            // Before the switch, so that both can be pressed by themselves
            val row = card.getChildAt(card.childCount - 1) as LinearLayout
            val rest = TextView(screen).apply {
                tag = REST
                setText(R.string.break_do)
                contentDescription = screen.getString(R.string.break_from, s.title)
                textSize = 14f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                minHeight = px(48)
                setPadding(px(10), 0, px(10), 0)
                isClickable = true
                isFocusable = true
                setOnClickListener { askHowLong(s) }
            }
            row.addView(rest, row.childCount - 1, LinearLayout.LayoutParams(wrap, wrap))
            draws += { rest.setTextColor(it.accent) }
        }
    }

    private fun askHowLong(s: Source) {
        val now = Breaks.of(screen, s)
        val names = listOf(R.string.break_day, R.string.break_week) + if (now != null) listOf(R.string.break_end) else emptyList()
        AlertDialog.Builder(screen, dialogTheme()).setTitle(screen.getString(R.string.break_from, s.title))
            .setItems(names.map { screen.getString(it) }.toTypedArray()) { _, i ->
                Breaks.set(screen, s, Breaks.DAYS.getOrElse(i) { 0 })
                com.custom.glassdiscover.theme.ThemePreferences.noteWebChange(screen)
                onChange()
                into.announceForAccessibility("${s.title}: ${says(s)}")
            }
            .setNegativeButton(android.R.string.cancel, null).show()
    }

    private fun says(s: Source): String {
        val where = if (s.host == Sources.YOUTUBE) screen.getString(R.string.part_videos) else if (s.name.isEmpty()) "" else s.host
        val rest = Breaks.of(screen, s)
        return listOf(if (Sources.isBlocked(screen, s)) screen.getString(R.string.part_blocked) else if (rest != null) screen.getString(R.string.break_until, whenBack(rest.until)) else "", where).filter { it.isNotEmpty() }.joinToString(" \u00b7 ")
    }

    /** "Thu, Dec 31, 1:15 PM", in the phone's own way of writing it. */
    private fun whenBack(at: Long) = android.text.format.DateUtils.formatDateTime(screen, at, android.text.format.DateUtils.FORMAT_SHOW_DATE or android.text.format.DateUtils.FORMAT_SHOW_TIME or android.text.format.DateUtils.FORMAT_SHOW_WEEKDAY or android.text.format.DateUtils.FORMAT_ABBREV_ALL or android.text.format.DateUtils.FORMAT_NO_YEAR)

    private fun block() {
        val source = Sources.typed(screen, field.text.toString()) ?: return
        Sources.set(screen, source, true)
        field.setText("")
        load()
        into.announceForAccessibility(screen.getString(R.string.blocked_now, source.title))
        onChange()
    }

    companion object {
        /** On the button of a line, for tests. */
        const val REST = "break"
    }
}
