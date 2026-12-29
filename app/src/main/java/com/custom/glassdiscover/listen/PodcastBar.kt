package com.custom.glassdiscover.listen

import android.content.Context
import android.content.res.ColorStateList
import android.net.Uri
import android.text.SpannableString
import android.text.Spanned
import android.text.TextUtils
import android.text.style.ImageSpan
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import com.custom.glassdiscover.R
import com.custom.glassdiscover.theme.Looks
import com.custom.glassdiscover.theme.Motion

/** The buttons for what plays, an episode or the radio, at the bottom of the feed on every tab. */
class PodcastBar(
    private val context: Context,
    private val host: ViewGroup,
    private val insets: () -> IntArray,
    /** How much of the feed's bottom it takes, in pixels. */
    private val room: (Int) -> Unit,
    private val openPage: (Uri) -> Unit,
    /** An article of the radio opens as text. */
    private val openArticle: (Playing.What) -> Unit = {},
    /** The list of what plays next. */
    private val openList: () -> Unit = {}
) {
    private val density = context.resources.displayMetrics.density
    private fun px(dp: Int) = (dp * density).toInt()
    private var view: LinearLayout? = null
    private lateinit var title: TextView
    private lateinit var below: TextView
    private lateinit var play: ImageView
    private lateinit var speed: TextView
    private lateinit var sleep: TextView
    private lateinit var line: SeekBar
    private var dragging = false
    private var fresh = true
    private val follow: () -> Unit = { show() }

    val height get() = if (view == null) 0 else px(HIGH_DP)

    fun start() {
        Podcast.remember(context)
        Podcast.listen(follow)
        show()
    }

    fun stop() {
        Podcast.forget(follow)
        view?.let(host::removeView)
        view = null
    }

    /** In the colors of now. */
    fun redraw() {
        if (view == null) return
        view?.let(host::removeView)
        view = null
        fresh = false // it was there all along
        show()
    }

    fun holds(rawY: Float): Boolean {
        val bar = view ?: return false
        val at = IntArray(2)
        bar.getLocationOnScreen(at)
        return rawY >= at[1]
    }

    /** The screen's edges are known, or have changed. */
    fun place() {
        val bar = view ?: return
        val (left, _, right, bottom) = insets()
        bar.setPadding(left, 0, right, bottom)
        bar.layoutParams = (bar.layoutParams as FrameLayout.LayoutParams).apply { height = px(HIGH_DP) + bottom }
    }

    private var builtFor = false
    private var builtBrief = false
    private var said = ""
    private val hush = Runnable { said = ""; show() }

    /** A few words under the title for a moment. */
    private fun say(words: String) {
        said = words
        host.removeCallbacks(hush)
        host.postDelayed(hush, 4_000L)
        show()
    }

    private fun show() {
        val what = Playing.what
        if (what == null || Playing.state == Podcast.State.OFF) {
            host.removeCallbacks(hush)
            said = ""
            if (view == null) return
            val gone = view
            view = null
            gone?.let { Motion.leave(it, 40f) { host.removeView(it) } }
            return room(0)
        }
        if (view != null && (builtFor != Playing.isRadio || builtBrief != Playing.isBriefing)) {
            view?.let(host::removeView)
            view = null
            fresh = false
        }
        if (view == null) {
            build()
            if (fresh) view?.let { Motion.comeIn(it, 60f) }
            fresh = true
            room(height)
        }
        title.text = what.title
        val at = Playing.position()
        val of = Playing.length()
        below.text = said.ifEmpty { Playing.words(context) }
        val on = Playing.sounds
        play.setImageResource(if (on) R.drawable.ic_pause else R.drawable.ic_play)
        play.contentDescription = context.getString(if (on) R.string.listen_pause else R.string.listen_play)
        speed.text = "${java.text.DecimalFormat("0.#").format(Playing.speed() / 100.0)}\u00D7"
        speed.contentDescription = context.getString(R.string.listen_speed_says, speed.text)
        val left = Sleep.left()
        sleep.text = if (Sleep.atEnd) context.getString(R.string.sleep_end_short) else if (left > 0) context.getString(R.string.sleep_short, left) else moon()
        sleep.contentDescription = context.getString(R.string.sleep_says, Sleep.words(context))
        sleep.setTextColor(Looks.current(context).let { if (Sleep.isOn) it.accent else it.soft })
        line.isEnabled = of > 0
        if (!dragging) {
            line.max = if (Playing.inParts) maxOf(1, of - 1) else maxOf(1, of / 1000)
            line.progress = if (Playing.inParts) at else at / 1000
        }
    }

    private fun moon() = SpannableString(" ").apply {
        val icon = context.getDrawable(R.drawable.ic_moon)!!.mutate()
        icon.setTint(Looks.current(context).ink)
        icon.setBounds(0, 0, px(20), px(20))
        setSpan(ImageSpan(icon, ImageSpan.ALIGN_CENTER), 0, 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
    }

    private fun button(viewId: Int, icon: Int, says: Int, size: Int, press: () -> Unit) = ImageView(context).apply {
        id = viewId
        setImageResource(icon)
        contentDescription = context.getString(says)
        imageTintList = ColorStateList.valueOf(Looks.current(context).ink)
        scaleType = ImageView.ScaleType.FIT_CENTER
        val pad = px((48 - size) / 2)
        setPadding(pad, pad, pad, pad)
        isFocusable = true
        Motion.touch(this, Looks.current(context), round = true)
        setOnClickListener { press() }
    }

    private fun build() {
        val look = Looks.current(context)
        builtFor = Playing.isRadio
        builtBrief = Playing.isBriefing
        val bar = LinearLayout(context).apply {
            id = R.id.podcast_bar
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(look.card)
            isClickable = true
        }
        bar.addView(View(context).apply { setBackgroundColor(look.line) }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, px(1).coerceAtLeast(1)))
        val row = LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL; setPadding(px(16), 0, 0, 0) }
        title = TextView(context).apply {
            textSize = 14f
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setTextColor(look.ink)
        }
        below = TextView(context).apply {
            id = R.id.podcast_words
            textSize = 12f
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setTextColor(look.soft)
        }
        row.addView(LinearLayout(context).apply {
            id = R.id.podcast_page
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            isFocusable = true
            addView(title)
            addView(below)
            // Its notes are on its own page
            setOnClickListener { Playing.what?.let { if (it.isArticle) openArticle(it) else if (it.link.isNotEmpty()) openPage(Uri.parse(it.link)) } }
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f))
        val size = px(48)
        val back = button(R.id.podcast_back, R.drawable.ic_back, if (builtFor) R.string.radio_back else R.string.podcast_back, 24) { Playing.back() }
        if (!builtFor) row.addView(back, size, size)
        play = button(R.id.podcast_play, R.drawable.ic_play, R.string.listen_play, 32) { Playing.toggle() }
        row.addView(play, size, size)
        val on = button(R.id.podcast_on, R.drawable.ic_on, if (builtFor) R.string.radio_on_a_bit else R.string.podcast_on, 24) { Playing.on() }
        // Nothing comes after a briefing
        if (!builtFor) row.addView(on, size, size) else if (!builtBrief) row.addView(button(R.id.radio_next, R.drawable.ic_next, R.string.radio_next, 24) { Playing.next() }, size, size)
        row.addView(button(R.id.podcast_close, R.drawable.ic_close, if (builtBrief) R.string.brief_stop else if (builtFor) R.string.radio_stop else R.string.podcast_close, 20) { Playing.close() }, size, size)
        bar.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, px(52)))
        val low = LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL }
        line = SeekBar(context).apply {
            id = R.id.podcast_line
            contentDescription = context.getString(R.string.podcast_place)
            progressTintList = ColorStateList.valueOf(look.accent)
            thumbTintList = ColorStateList.valueOf(look.accent)
            progressBackgroundTintList = ColorStateList.valueOf(look.soft)
            setPadding(px(16), 0, px(16), 0)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(bar: SeekBar, value: Int, byPerson: Boolean) {
                    if (byPerson) below.text = if (Playing.inParts) context.getString(R.string.listen_at, value + 1, Playing.length()) else "${Podcast.clock(value * 1000)} / ${Podcast.clock(Playing.length())}"
                    if (byPerson && !dragging) go(value) // with TalkBack or keys
                }
                override fun onStartTrackingTouch(bar: SeekBar) { dragging = true }
                override fun onStopTrackingTouch(bar: SeekBar) {
                    dragging = false
                    go(bar.progress)
                }
            })
        }
        low.addView(line, LinearLayout.LayoutParams(0, px(36), 1f))
        // With the radio there is one button more, and the title keeps its room
        if (builtFor) listOf(back, on).forEach { low.addView(it.apply { setPadding(px(9), px(7), px(9), px(7)) }, px(42), px(36)) }
        if (builtFor && !builtBrief) low.addView(button(R.id.radio_list, R.drawable.ic_list, R.string.next_title, 22) { openList() }.apply { setPadding(px(10), px(7), px(10), px(7)) }, px(42), px(36))
        sleep = TextView(context).apply {
            id = R.id.sleep_timer
            textSize = 13f
            maxLines = 1
            gravity = Gravity.CENTER
            isFocusable = true
            Motion.touch(this, look, round = true)
            setOnClickListener { Sleep.press(context); say(Sleep.words(context)) }
        }
        low.addView(sleep, px(52), px(36))
        speed = TextView(context).apply {
            id = R.id.podcast_speed
            textSize = 13f
            gravity = Gravity.CENTER
            setTextColor(look.accent)
            isFocusable = true
            Motion.touch(this, look, round = true)
            setOnClickListener { Playing.nextSpeed() }
        }
        low.addView(speed, px(56), px(36))
        bar.addView(low)
        view = bar
        host.addView(bar, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, px(HIGH_DP), Gravity.BOTTOM))
        place()
    }

    private fun go(to: Int) = Playing.goTo(if (Playing.inParts) to else to * 1000)

    private companion object {
        const val HIGH_DP = 90
    }
}
