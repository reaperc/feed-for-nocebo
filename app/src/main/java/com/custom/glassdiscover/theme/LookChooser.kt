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
        into.removeAllViews()
        val look = Looks.current(screen)
        val follow = ThemePreferences.getThemeMode(screen) == ThemeMode.SYSTEM
        listOf(look.dark, !look.dark).forEach { dark ->
            val name = if (dark) (if (follow) R.string.styles_night else R.string.styles_dark) else if (follow) R.string.styles_day else R.string.styles_light
            into.addView(TextView(screen).apply {
                setText(name)
                textSize = 13f
                setTextColor(look.soft)
                setPadding(0, px(14), 0, px(6))
            })
            into.addView(gallery(dark, look))
        }
        into.addView(View(screen), LinearLayout.LayoutParams(full, px(8)))
        rows.forEach { into.addView(it) }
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
        val counts = look.dark == dark || ThemePreferences.getThemeMode(screen) == ThemeMode.SYSTEM
        var at = 0
        Looks.of(dark).forEachIndexed { i, style ->
            val chosen = counts && style.id == now.id
            if (style.id == now.id) at = i
            val name = screen.getString(style.name)
            val item = LinearLayout(screen).apply {
                orientation = LinearLayout.VERTICAL
                isClickable = true
                isFocusable = true
                tag = style.id
                contentDescription = if (chosen) screen.getString(R.string.style_chosen, name) else name
                setOnClickListener { if (style.id == Looks.OWN_DARK || style.id == Looks.OWN_LIGHT) chooseOwn(style) else choose(style) }
                addView(StylePreview(screen).apply { show(Looks.palette(screen, style), small = true, chosen = chosen) }, LinearLayout.LayoutParams(px(88), px(124)))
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
            row.addView(item, LinearLayout.LayoutParams(wrap, wrap).apply { marginEnd = px(10) })
        }
        return HorizontalScrollView(screen).apply {
            id = if (dark) R.id.styles_dark else R.id.styles_light
            isHorizontalScrollBarEnabled = false
            addView(row)
            val place = places[dark] ?: (at * px(98) - px(60)).coerceAtLeast(0)
            addOnLayoutChangeListener(object : View.OnLayoutChangeListener {
                override fun onLayoutChange(v: View, l: Int, t: Int, r: Int, b: Int, ol: Int, ot: Int, or: Int, ob: Int) {
                    v.removeOnLayoutChangeListener(this)
                    v.scrollTo(place, 0)
                }
            })
        }
    }

    private fun choose(style: Looks.Style) {
        Looks.choose(screen, style)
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
