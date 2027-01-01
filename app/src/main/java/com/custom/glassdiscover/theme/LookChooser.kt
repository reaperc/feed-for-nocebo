package com.custom.glassdiscover.theme

import android.app.Activity
import android.app.AlertDialog
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.InsetDrawable
import android.text.Editable
import android.text.InputFilter
import android.text.TextWatcher
import android.view.ContextThemeWrapper
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.GridLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import com.custom.glassdiscover.R

/** The style card on the Look page: rows of styles to tap, the accent color, and colors of the person's own. */
class LookChooser(
    private val screen: Activity, private val into: LinearLayout, private val dialogTheme: () -> Int, private val onChange: () -> Unit
) {
    private val dp = screen.resources.displayMetrics.density
    private fun px(size: Int) = (size * dp).toInt()
    private val wrap = ViewGroup.LayoutParams.WRAP_CONTENT
    private val full = ViewGroup.LayoutParams.MATCH_PARENT
    private val places = HashMap<Boolean, Int>()

    /** Draws everything again. [rows] are the plain options, which the activity makes. */
    fun draw(rows: List<View>) {
        listOf(R.id.styles_dark to true, R.id.styles_light to false).forEach { (id, dark) ->
            into.findViewById<HorizontalScrollView>(id)?.let { if (it.width > 0) places[dark] = it.scrollX }
        }
        into.findViewById<HorizontalScrollView>(R.id.shapes)?.let { if (it.width > 0) shapesAt = it.scrollX }
        into.findViewById<HorizontalScrollView>(R.id.corners)?.let { if (it.width > 0) cornersAt = it.scrollX }
        into.findViewById<HorizontalScrollView>(R.id.bars)?.let { if (it.width > 0) barsAt = it.scrollX }
        into.removeAllViews()
        val look = Looks.current(screen)
        val follow = ThemePreferences.getThemeMode(screen) == ThemeMode.SYSTEM
        into.addView(heading(screen.getString(R.string.option_shape), look).apply { id = R.id.shapes_title })
        into.addView(shapes(look))
        into.addView(heading(screen.getString(R.string.option_corners), look).apply { id = R.id.corners_title })
        into.addView(corners(look))
        into.addView(heading(screen.getString(R.string.option_bar), look).apply { id = R.id.bars_title })
        into.addView(bars(look))
        listOf(look.dark, !look.dark).forEach { dark ->
            val name = if (dark) (if (follow) R.string.styles_night else R.string.styles_dark) else if (follow) R.string.styles_day else R.string.styles_light
            into.addView(heading(screen.getString(name), look))
            into.addView(gallery(dark, look))
        }
        into.addView(View(screen), LinearLayout.LayoutParams(full, px(8)))
        rows.forEach { into.addView(it) }
    }

    /** Only the feed style and the colors, for the quick start. */
    fun drawShort() {
        into.findViewById<HorizontalScrollView>(R.id.styles_dark)?.let { if (it.width > 0) places[true] = it.scrollX }
        into.findViewById<HorizontalScrollView>(R.id.styles_light)?.let { if (it.width > 0) places[false] = it.scrollX }
        into.findViewById<HorizontalScrollView>(R.id.shapes)?.let { if (it.width > 0) shapesAt = it.scrollX }
        into.removeAllViews()
        val look = Looks.current(screen)
        into.addView(heading(screen.getString(R.string.quick_colors), look))
        into.addView(gallery(look.dark, look))
        into.addView(heading(screen.getString(R.string.option_shape), look))
        into.addView(shapes(look))
    }

    private fun heading(words: String, look: Palette) = TextView(screen).apply {
        text = words
        textSize = 13f
        isAccessibilityHeading = true
        setTextColor(look.soft)
        setPadding(0, px(14), 0, px(6))
    }

    private var shapesAt = -1

    /** Every feed style, drawn in the colors in use now. */
    private fun shapes(look: Palette): View {
        val row = LinearLayout(screen)
        val style = Looks.chosen(screen, look.dark)
        FeedOptions.SHAPE.labels.forEachIndexed { value, label ->
            row.addView(item(screen.getString(label), value == look.shape, look, Shape.IDS[value], Looks.palette(screen, style, shape = value)) {
                FeedOptions.set(screen, FeedOptions.SHAPE, value)
                onChange()
            }, LinearLayout.LayoutParams(wrap, wrap).apply { marginEnd = px(10) })
        }
        return sliding(R.id.shapes, row, if (shapesAt >= 0) shapesAt else (look.shape * px(98) - px(60)).coerceAtLeast(0))
    }

    private var cornersAt = -1

    /** Square to round, on the feed style in use now. */
    private fun corners(look: Palette): View {
        val row = LinearLayout(screen)
        val now = FeedOptions.get(screen, FeedOptions.CORNERS)
        FeedOptions.CORNERS.labels.forEachIndexed { value, label ->
            row.addView(item(screen.getString(label), value == now, look, "corners_$value", look, corners = Looks.cornersOf(value)) {
                FeedOptions.set(screen, FeedOptions.CORNERS, value)
                onChange()
            }, LinearLayout.LayoutParams(wrap, wrap).apply { marginEnd = px(10) })
        }
        return sliding(R.id.corners, row, if (cornersAt >= 0) cornersAt else (now * px(98) - px(60)).coerceAtLeast(0))
    }

    private var barsAt = -1

    /** What the feed does below the status bar, in the style in use now. */
    private fun bars(look: Palette): View {
        val row = LinearLayout(screen)
        val style = Looks.chosen(screen, look.dark)
        val now = FeedOptions.get(screen, FeedOptions.BAR)
        FeedOptions.BAR.labels.forEachIndexed { value, label ->
            row.addView(item(screen.getString(label), value == now, look, "bar_$value", Looks.palette(screen, style, bar = value), top = true) {
                FeedOptions.set(screen, FeedOptions.BAR, value)
                onChange()
            }, LinearLayout.LayoutParams(wrap, wrap).apply { marginEnd = px(10) })
        }
        return sliding(R.id.bars, row, if (barsAt >= 0) barsAt else (now * px(98) - px(60)).coerceAtLeast(0))
    }

    private fun item(name: String, chosen: Boolean, look: Palette, mark: String, shown: Palette, top: Boolean = false, corners: Int? = null, press: () -> Unit) = LinearLayout(screen).apply {
        orientation = LinearLayout.VERTICAL
        isClickable = true
        isFocusable = true
        tag = mark
        contentDescription = if (chosen) screen.getString(R.string.style_chosen, name) else name
        setOnClickListener { press() }
        Motion.touch(this, look, 12f)
        addView(StylePreview(screen).apply { show(shown, small = true, chosen = chosen, top = top, corners = corners) }, LinearLayout.LayoutParams(px(88), px(124)))
        addView(TextView(screen).apply {
            text = name
            textSize = 11.5f
            gravity = Gravity.CENTER_HORIZONTAL
            minLines = 2
            maxLines = 2
            setTextColor(if (chosen) look.accent else look.ink)
            setPadding(0, px(4), 0, 0)
        }, LinearLayout.LayoutParams(px(88), wrap))
    }

    private fun sliding(viewId: Int, row: View, place: Int) = HorizontalScrollView(screen).apply {
        id = viewId
        isHorizontalScrollBarEnabled = false
        addView(row)
        addOnLayoutChangeListener(object : View.OnLayoutChangeListener {
            override fun onLayoutChange(v: View, l: Int, t: Int, r: Int, b: Int, ol: Int, ot: Int, or: Int, ob: Int) {
                v.removeOnLayoutChangeListener(this)
                v.scrollTo(place, 0)
            }
        })
    }

    /** The colors of a mode of the day, from pictures of all of them. */
    fun chooseFor(mode: Modes.Mode) {
        val look = Looks.current(screen)
        val now = Modes.lookOf(screen, mode)
        val usual = Looks.usual(screen, ThemePreferences.usuallyDark(screen))
        val grid = GridLayout(ContextThemeWrapper(screen, dialogTheme())).apply { columnCount = 3 }
        var dialog: AlertDialog? = null
        fun add(name: String, id: String, style: Looks.Style) = grid.addView(item(name, id == now, look, "mode_$id", Looks.palette(screen, style)) {
            Modes.setLook(screen, mode, id)
            dialog?.dismiss()
            onChange()
        }, GridLayout.LayoutParams().apply { setMargins(px(3), px(3), px(3), px(3)) })
        add(screen.getString(R.string.mode_usual), Modes.USUAL, usual)
        (Looks.DARK + Looks.LIGHT).forEach { add(screen.getString(it.name), it.id, it) }
        val holder = LinearLayout(screen).apply { gravity = Gravity.CENTER_HORIZONTAL; setPadding(px(4), px(8), px(4), 0); addView(grid, LinearLayout.LayoutParams(wrap, wrap)) }
        dialog = AlertDialog.Builder(screen, dialogTheme()).setTitle(if (mode == Modes.Mode.MORNING) R.string.option_morning_look else R.string.option_night_look)
            .setView(ScrollView(screen).apply { addView(holder) }).setNegativeButton(android.R.string.cancel, null).show()
    }

    fun accentName(): String = when (val accent = Looks.accent(screen)) {
        Looks.ACCENT_STYLE -> screen.getString(R.string.accent_style)
        Looks.ACCENT_PHONE -> screen.getString(R.string.accent_phone)
        else -> accent
    }

    private fun gallery(dark: Boolean, look: Palette): View {
        val row = LinearLayout(screen)
        val now = Looks.chosen(screen, dark)
        // In use now, or kept for when the phone changes over
        val counts = look.dark == dark || ThemePreferences.getThemeMode(screen) == ThemeMode.SYSTEM && Modes.style(screen) == null
        var at = 0
        Looks.of(dark).forEachIndexed { i, style ->
            val chosen = counts && style.id == now.id
            if (style.id == now.id) at = i
            val name = screen.getString(style.name)
            val item = item(name, chosen, look, style.id, Looks.palette(screen, style)) {
                if (style.id == Looks.OWN_DARK || style.id == Looks.OWN_LIGHT) chooseOwn(style) else choose(style)
            }
            row.addView(item, LinearLayout.LayoutParams(wrap, wrap).apply { marginEnd = px(10) })
        }
        return sliding(if (dark) R.id.styles_dark else R.id.styles_light, row, places[dark] ?: (at * px(98) - px(60)).coerceAtLeast(0))
    }

    private fun choose(style: Looks.Style) {
        if (Looks.pick(screen, style)) return onChange()
        // Always light or always dark goes along with the style; following the phone stays as it is
        if (ThemePreferences.getThemeMode(screen) != ThemeMode.SYSTEM) {
            ThemePreferences.setThemeMode(screen, if (style.dark) ThemeMode.DARK else ThemeMode.LIGHT)
        }
        onChange()
    }

    private fun chooseOwn(style: Looks.Style) {
        pickColor(R.string.own_title, Looks.ownColor(screen, style.dark), { Looks.make(Looks.fromBackground(it, style.dark), style.dark, Looks.accentColor(screen, Looks.accent(screen), style.dark), FeedOptions.get(screen, FeedOptions.TEXT_STRENGTH)) }, { it.page }) {
            Looks.setOwnColor(screen, style.dark, it)
            choose(style)
        }
    }

    fun chooseAccent() {
        val style = Looks.chosen(screen, ThemePreferences.isDarkResolved(screen))
        val now = Looks.accent(screen)
        val themed = ContextThemeWrapper(screen, dialogTheme())
        val grid = GridLayout(themed).apply { columnCount = 5 }
        var dialog: AlertDialog? = null
        fun done(value: String) {
            Looks.setAccent(screen, value)
            dialog?.dismiss()
            onChange()
        }
        Looks.SWATCHES.forEach { color ->
            val value = Tones.hex(color)
            grid.addView(View(themed).apply {
                contentDescription = value
                isClickable = true
                isFocusable = true
                background = InsetDrawable(GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(Looks.palette(screen, style, value).accent)
                    if (value == now) setStroke(px(4), if (style.dark) Color.WHITE else Color.BLACK)
                }, px(5))
                setOnClickListener { done(value) }
            }, ViewGroup.LayoutParams(px(50), px(50)))
        }
        val holder = LinearLayout(themed).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(px(20), px(12), px(20), 0)
            addView(grid, LinearLayout.LayoutParams(wrap, wrap).apply { gravity = Gravity.CENTER_HORIZONTAL })
        }
        listOf(R.string.accent_style to Looks.ACCENT_STYLE, R.string.accent_phone to Looks.ACCENT_PHONE, R.string.accent_choose to null).forEach { (name, value) ->
            holder.addView(TextView(themed).apply {
                setText(name)
                textSize = 15f
                gravity = Gravity.CENTER_VERTICAL
                minHeight = px(48)
                isClickable = true
                isFocusable = true
                setTextColor(Looks.palette(screen, style, value ?: now).accent)
                setOnClickListener {
                    if (value != null) done(value) else {
                        dialog?.dismiss()
                        pickColor(R.string.option_accent, Looks.palette(screen, style).accent, { Looks.palette(screen, style, Tones.hex(it)) }, { it.accent }) { done(Tones.hex(it)) }
                    }
                }
            })
        }
        dialog = AlertDialog.Builder(screen, dialogTheme()).setTitle(R.string.option_accent)
            .setView(ScrollView(themed).apply { addView(holder) }).setNegativeButton(android.R.string.cancel, null).show()
    }

    /** Three sliders and a code, with the feed above them in the color being chosen. [used] is what becomes of it. */
    private fun pickColor(title: Int, start: Int, preview: (Int) -> Palette, used: (Palette) -> Int, onSave: (Int) -> Unit) {
        val themed = ContextThemeWrapper(screen, dialogTheme())
        val hsv = FloatArray(3).also { Color.colorToHSV(start, it) }
        var color = start or (0xFF shl 24)
        val sample = StylePreview(screen)
        val code = EditText(themed).apply {
            id = R.id.edit_color_code
            setText(Tones.hex(color))
            isSingleLine = true
            filters = arrayOf(InputFilter.LengthFilter(7))
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            contentDescription = screen.getString(R.string.color_code)
        }
        val adjusted = TextView(themed).apply { setText(R.string.color_adjusted); textSize = 12f }
        fun update() {
            val look = preview(color)
            sample.show(look)
            adjusted.visibility = if (used(look) and 0xFFFFFF == color and 0xFFFFFF) View.INVISIBLE else View.VISIBLE
        }
        val holder = LinearLayout(themed).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(px(20), px(12), px(20), 0)
            addView(sample, LinearLayout.LayoutParams(full, px(190)))
        }
        var typing = false
        val bars = listOf(R.string.color_hue to 360, R.string.color_strength to 100, R.string.color_brightness to 100).mapIndexed { i, (name, most) ->
            holder.addView(TextView(themed).apply { setText(name); textSize = 12f; setPadding(0, px(10), 0, 0) })
            SeekBar(themed).apply {
                contentDescription = screen.getString(name)
                max = most
                progress = (if (i == 0) hsv[0] else hsv[i] * 100).toInt()
                setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(bar: SeekBar, value: Int, byPerson: Boolean) {
                        if (!byPerson) return
                        hsv[i] = if (i == 0) value.toFloat() % 360 else value / 100f
                        color = Color.HSVToColor(hsv)
                        typing = true
                        code.setText(Tones.hex(color))
                        typing = false
                        update()
                    }
                    override fun onStartTrackingTouch(bar: SeekBar) = Unit
                    override fun onStopTrackingTouch(bar: SeekBar) = Unit
                })
                holder.addView(this, LinearLayout.LayoutParams(full, px(36)))
            }
        }
        code.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) = Unit
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) = Unit
            override fun afterTextChanged(s: Editable?) {
                if (typing) return
                color = Tones.parse(s?.toString()) ?: return
                Color.colorToHSV(color, hsv)
                bars.forEachIndexed { i, bar -> bar.progress = (if (i == 0) hsv[0] else hsv[i] * 100).toInt() }
                update()
            }
        })
        holder.addView(code)
        holder.addView(adjusted)
        update()
        AlertDialog.Builder(screen, dialogTheme()).setTitle(title).setView(ScrollView(themed).apply { addView(holder) })
            .setPositiveButton(R.string.action_save) { _, _ -> onSave(color) }
            .setNegativeButton(android.R.string.cancel, null).show()
    }
}
