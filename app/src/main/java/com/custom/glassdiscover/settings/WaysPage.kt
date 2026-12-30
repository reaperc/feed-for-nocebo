package com.custom.glassdiscover.settings

import android.app.Activity
import android.app.AlertDialog
import android.graphics.Typeface
import android.text.InputType
import android.view.Gravity
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import com.custom.glassdiscover.R
import com.custom.glassdiscover.mine.Source
import com.custom.glassdiscover.mine.Sources
import com.custom.glassdiscover.theme.FeedOptions
import com.custom.glassdiscover.theme.Looks
import com.custom.glassdiscover.theme.Palette
import com.custom.glassdiscover.theme.SetupColors
import com.custom.glassdiscover.web.Ways

/**
 * How each website opens: a box to type one, the websites that have a choice of their own, and those that were in the
 * feed lately. A press on a line asks how. It moves to the other list the next time the page opens.
 */
class WaysPage(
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

    private val note = words(R.string.ways_note)
    private val field = EditText(screen)
    private val press = TextView(screen)
    private val box = LinearLayout(screen)
    private val lists = LinearLayout(screen)
    private var chosen: List<Source> = emptyList()
    private var others: List<Source> = emptyList()
    private val draws = ArrayList<(Palette) -> Unit>()

    init {
        into.addView(note)
        field.apply {
            id = R.id.edit_way
            hint = screen.getString(R.string.block_hint)
            contentDescription = screen.getString(R.string.way_title)
            background = null
            isSingleLine = true
            textSize = 16f
            minimumHeight = px(52)
            setPadding(px(16), 0, px(8), 0)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            imeOptions = EditorInfo.IME_ACTION_DONE
            setOnEditorActionListener { _, _, _ -> typed(); true }
        }
        press.apply {
            id = R.id.btn_way
            setText(R.string.way_do)
            textSize = 14f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            minHeight = px(44)
            setPadding(px(18), 0, px(18), 0)
            isClickable = true
            isFocusable = true
            setOnClickListener { typed() }
        }
        box.gravity = Gravity.CENTER_VERTICAL
        box.setPadding(0, px(4), px(6), px(4))
        box.addView(field, LinearLayout.LayoutParams(0, wrap, 1f))
        box.addView(press, LinearLayout.LayoutParams(wrap, wrap))
        into.addView(box, LinearLayout.LayoutParams(full, wrap).apply { bottomMargin = px(16) })
        lists.id = R.id.ways_lists
        lists.orientation = LinearLayout.VERTICAL
        into.addView(lists, LinearLayout.LayoutParams(full, wrap))
    }

    private fun words(text: Int) = TextView(screen).apply {
        setText(text)
        textSize = 14f
        setPadding(px(4), 0, px(4), px(16))
    }

    /** What was chosen and what was seen may both have changed since the page was open last. */
    fun load() {
        chosen = Ways.list(screen).map { it.source }
        others = Sources.list(screen).filter { it.host != Sources.YOUTUBE && Ways.of(screen, it) == null }.sortedBy { it.title.lowercase() }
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
        list(R.string.part_ways, chosen)
        list(R.string.part_seen, others)
        if (others.isEmpty()) words(R.string.seen_none).let { view -> lists.addView(view); draws += { view.setTextColor(it.soft) } }
        paint(Looks.current(screen))
    }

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
        sources.forEach { s -> draws += line(card, s.title, { says(s) }) { ask(s) {} } }
    }

    private fun name(way: Int) = screen.getString(FeedOptions.OPEN.labels[way])
    private fun usual() = screen.getString(R.string.way_usual, name(FeedOptions.get(screen, FeedOptions.OPEN)).replaceFirstChar { it.lowercase() })
    private fun says(s: Source): String = (Ways.of(screen, s)?.let(::name) ?: usual()).let { if (s.name.isEmpty() || s.host.isEmpty()) it else "$it \u00b7 ${s.host}" }

    private fun ask(s: Source, then: () -> Unit) {
        val ways: List<Int?> = listOf<Int?>(null) + FeedOptions.OPEN.order.toList()
        AlertDialog.Builder(screen, dialogTheme()).setTitle(screen.getString(R.string.way_for, s.title))
            .setSingleChoiceItems(ways.map { if (it == null) usual() else name(it) }.toTypedArray(), ways.indexOf(Ways.of(screen, s))) { dialog, i ->
                Ways.set(screen, s, ways[i])
                dialog.dismiss()
                then()
                onChange()
                into.announceForAccessibility("${s.title}: ${says(s)}")
            }
            .setNegativeButton(android.R.string.cancel, null).show()
    }

    private fun typed() {
        val source = Sources.typed(screen, field.text.toString()) ?: return
        ask(source) {
            field.setText("")
            load()
        }
    }
}
