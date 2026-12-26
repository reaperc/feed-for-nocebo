package com.custom.glassdiscover.listen

import android.content.Context
import android.content.res.ColorStateList
import android.net.Uri
import android.text.TextUtils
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

/** The buttons for the episode that plays, at the bottom of the feed on every tab. */
class PodcastBar(
    private val context: Context,
    private val host: ViewGroup,
    private val insets: () -> IntArray,
    /** How much of the feed's bottom it takes, in pixels. */
    private val room: (Int) -> Unit,
    private val openPage: (Uri) -> Unit
) {
    private val density = context.resources.displayMetrics.density
    private fun px(dp: Int) = (dp * density).toInt()
    private var view: LinearLayout? = null
    private lateinit var title: TextView
    private lateinit var below: TextView
    private lateinit var play: ImageView
    private lateinit var speed: TextView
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

    private fun show() {
        val what = Podcast.episode
        if (what == null || Podcast.state == Podcast.State.OFF) {
            if (view == null) return
            val gone = view
            view = null
            gone?.let { Motion.leave(it, 40f) { host.removeView(it) } }
            return room(0)
        }
        if (view == null) {
            build()
            if (fresh) view?.let { Motion.comeIn(it, 60f) }
            fresh = true
            room(height)
        }
        title.text = what.title
        val note = Podcast.words(context)
        val at = Podcast.position()
        val of = Podcast.length()
        below.text = when {
            note != 0 -> context.getString(note)
            of > 0 -> "${Podcast.clock(at)} / ${Podcast.clock(of)} · ${what.show}"
            else -> what.show
        }
        val on = Podcast.state == Podcast.State.PLAYING || Podcast.state == Podcast.State.LOADING
        play.setImageResource(if (on) R.drawable.ic_pause else R.drawable.ic_play)
        play.contentDescription = context.getString(if (on) R.string.listen_pause else R.string.listen_play)
        speed.text = "${java.text.DecimalFormat("0.#").format(Podcast.speed() / 100.0)}\u00D7"
        speed.contentDescription = context.getString(R.string.listen_speed_says, speed.text)
        line.isEnabled = of > 0
        if (!dragging) {
            line.max = maxOf(1, of / 1000)
            line.progress = at / 1000
        }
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
            setOnClickListener { Podcast.episode?.link?.takeIf { it.isNotEmpty() && it != Podcast.episode?.url }?.let { openPage(Uri.parse(it)) } }
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f))
        val size = px(48)
        row.addView(button(R.id.podcast_back, R.drawable.ic_back, R.string.podcast_back, 24) { Podcast.skip(Podcast.BACK_MS) }, size, size)
        play = button(R.id.podcast_play, R.drawable.ic_play, R.string.listen_play, 32) { Podcast.toggle() }
        row.addView(play, size, size)
        row.addView(button(R.id.podcast_on, R.drawable.ic_on, R.string.podcast_on, 24) { Podcast.skip(Podcast.ON_MS) }, size, size)
        row.addView(button(R.id.podcast_close, R.drawable.ic_close, R.string.podcast_close, 20) { Podcast.close() }, size, size)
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
                    if (byPerson) below.text = "${Podcast.clock(value * 1000)} / ${Podcast.clock(Podcast.length())}"
                    if (byPerson && !dragging) Podcast.goTo(value * 1000) // with TalkBack or keys
                }
                override fun onStartTrackingTouch(bar: SeekBar) { dragging = true }
                override fun onStopTrackingTouch(bar: SeekBar) {
                    dragging = false
                    Podcast.goTo(bar.progress * 1000)
                }
            })
        }
        low.addView(line, LinearLayout.LayoutParams(0, px(36), 1f))
        speed = TextView(context).apply {
            id = R.id.podcast_speed
            textSize = 13f
            gravity = Gravity.CENTER
            setTextColor(look.accent)
            isFocusable = true
            Motion.touch(this, look, round = true)
            setOnClickListener { Podcast.nextSpeed() }
        }
        low.addView(speed, px(56), px(36))
        bar.addView(low)
        view = bar
        host.addView(bar, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, px(HIGH_DP), Gravity.BOTTOM))
        place()
    }

    private companion object {
        const val HIGH_DP = 90
    }
}
