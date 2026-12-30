package com.custom.glassdiscover.listen

import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.custom.glassdiscover.R
import com.custom.glassdiscover.settings.DragLines
import com.custom.glassdiscover.theme.FeedOptions
import com.custom.glassdiscover.theme.Looks
import com.custom.glassdiscover.theme.Motion
import com.custom.glassdiscover.watch.WatchNext

/** What My radio plays next, and below it the videos in line, over the feed: hold a line to drag it, or take it out. */
class UpNextPanel(private val context: Context, private val host: ViewGroup, private val insets: IntArray, private val watch: (WatchNext.Item) -> Unit, private val onClosed: () -> Unit) {
    private val look = Looks.current(context)
    private val density = context.resources.displayMetrics.density
    private fun px(dp: Int) = (dp * density).toInt()
    private var shown: List<Radio.Item> = emptyList()
    private val videoLine = WatchNext(context)
    private var videos: List<WatchNext.Item> = emptyList()
    private var closed = false
    private val follow: () -> Unit = { if (!closed && (Radio.upNext(context).map { it.key } != shown.map { it.key } || videoLine.list().map { it.video.id } != videos.map { it.video.id })) draw() }

    private fun words(size: Float, color: Int) = TextView(context).apply { textSize = size; setTextColor(color) }
    private fun button(viewId: Int, text: Int, press: () -> Unit) = words(14f, look.accent).apply {
        id = viewId
        setText(text)
        typeface = Typeface.DEFAULT_BOLD
        gravity = Gravity.CENTER
        setPadding(px(12), 0, px(12), 0)
        isFocusable = true
        Motion.touch(this, look, 12f)
        setOnClickListener { press() }
    }

    private fun lines(viewId: Int, moved: (Int, Int) -> Unit) = DragLines(context).apply {
        id = viewId
        smooth = { FeedOptions.animate(context) }
        raised = GradientDrawable().apply { cornerRadius = 12 * density; setColor(look.card); setStroke(px(2), look.accent) }
        onMoved = moved
    }
    private val lines = lines(R.id.next_lines) { from, to -> move(from, to) }
    private val videoLines = lines(R.id.next_videos) { from, to -> moveVideo(from, to) }
    private fun head(text: Int) = words(15f, look.ink).apply { setText(text); typeface = Typeface.DEFAULT_BOLD; isAccessibilityHeading = true }
    private val radioHead = head(R.string.radio).apply { setPadding(px(20), px(8), px(20), px(4)) }
    private val videoNote = words(14f, look.soft).apply { setText(R.string.next_videos_note); setPadding(px(20), 0, px(20), px(8)) }
    private val videoHead = LinearLayout(context).apply {
        gravity = Gravity.CENTER_VERTICAL
        setPadding(px(20), px(8), px(8), 0)
        addView(head(R.string.next_videos), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        addView(button(R.id.next_watch, R.string.next_watch) { videos.firstOrNull()?.let { close(); watch(it) } }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, px(48)))
    }
    private val note = words(14f, look.soft).apply { id = R.id.next_note; setPadding(px(20), 0, px(20), px(8)) }
    private val play = button(R.id.next_play, R.string.listen_play) { close(); Radio.start(context) }
    private val clear = button(R.id.next_clear, R.string.next_clear) { videoLine.write(emptyList()); Radio.arrange(context, emptyList()); draw() }

    private val sheet = LinearLayout(context).apply {
        id = R.id.next_panel
        orientation = LinearLayout.VERTICAL
        isClickable = true
        val round = Looks.corners(context).let { if (it < 0) 24 else it.coerceAtMost(28) } * density
        background = GradientDrawable().apply { cornerRadii = floatArrayOf(round, round, round, round, 0f, 0f, 0f, 0f); setColor(look.card); setStroke(px(1).coerceAtLeast(1), if (look.dark) 0x33FFFFFF else 0x1F000000) }
        setPadding(insets[0], px(12), insets[2], insets[3])
        addView(LinearLayout(context).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(px(20), 0, px(8), 0)
            addView(words(20f, look.ink).apply { setText(R.string.next_title); typeface = Typeface.DEFAULT_BOLD; isAccessibilityHeading = true }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            listOf(play, clear, button(R.id.next_close, R.string.next_close) { close() }).forEach { addView(it, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, px(48))) }
        })
        addView(ScrollView(context).apply {
            addView(LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                listOf(radioHead, note, lines, videoHead, videoNote, videoLines).forEach { addView(it) }
            })
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
    }
    private val shade = FrameLayout(context).apply {
        id = R.id.next_shade
        elevation = 20 * density // over an open article
        setBackgroundColor(0x99000000.toInt())
        setOnClickListener { close() }
        addView(sheet, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM).apply { topMargin = insets[1] + px(72) })
    }

    init {
        draw()
        host.addView(shade, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        Motion.comeIn(sheet, 60f)
        Podcast.listen(follow)
        UpNext.listen(follow)
    }

    private fun move(from: Int, to: Int) {
        val now = shown.toMutableList()
        // Whatever is moved by hand counts as chosen, and stays for the next time
        now.add(to, now.removeAt(from).let { if (it.own) it else it.chosen() })
        Radio.arrange(context, now)
        draw()
    }

    private fun draw() {
        shown = Radio.upNext(context)
        videos = videoLine.list()
        lines.removeAllViews()
        videoLines.removeAllViews()
        listOf(videoHead, videoNote).forEach { it.visibility = if (videos.isEmpty()) View.GONE else View.VISIBLE }
        radioHead.visibility = if (shown.isEmpty() || videos.isEmpty()) View.GONE else View.VISIBLE
        note.visibility = if (shown.isEmpty() && videos.isNotEmpty()) View.GONE else View.VISIBLE
        note.setText(if (shown.isEmpty()) R.string.next_none else if (shown.size == 1) R.string.next_one else R.string.next_hint)
        play.visibility = if (shown.isEmpty() || Radio.isOn) View.GONE else View.VISIBLE
        clear.visibility = if (shown.isEmpty() && videos.isEmpty()) View.GONE else View.VISIBLE
        shown.forEachIndexed { i, one -> lines.addView(line(one.title, one.source, if (one.episode != null) R.string.next_episode else R.string.next_article, i, shown.size, ::move) { Radio.arrange(context, shown.filter { it !== one }); draw() }) }
        videos.forEachIndexed { i, one -> videoLines.addView(line(one.title, one.source, R.string.next_video, i, videos.size, ::moveVideo) { videoLine.remove(one.video.id); draw() }) }
    }

    private fun moveVideo(from: Int, to: Int) {
        val now = videos.toMutableList()
        now.add(to, now.removeAt(from))
        videoLine.write(now)
        draw()
    }

    private fun line(title: String, source: String, kind: Int, i: Int, of: Int, move: (Int, Int) -> Unit, remove: () -> Unit) = LinearLayout(context).apply {
        gravity = Gravity.CENTER_VERTICAL
        setPadding(px(20), px(8), px(8), px(8))
        minimumHeight = px(60)
        addView(LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            addView(words(16f, look.ink).apply { text = title; maxLines = 2; ellipsize = TextUtils.TruncateAt.END })
            addView(words(13f, look.soft).apply { text = listOf(source, context.getString(kind)).filter { it.isNotEmpty() }.joinToString(" \u00B7 "); maxLines = 1; ellipsize = TextUtils.TruncateAt.END })
        }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        addView(ImageView(context).apply {
            id = R.id.next_remove
            setImageResource(R.drawable.ic_close)
            imageTintList = android.content.res.ColorStateList.valueOf(look.soft)
            contentDescription = context.getString(R.string.next_remove, title)
            setPadding(px(14), px(14), px(14), px(14))
            isFocusable = true
            Motion.touch(this, look, round = true)
            setOnClickListener { remove() }
        }, px(48), px(48))
        isFocusable = true
        // For someone who can't drag
        accessibilityDelegate = object : View.AccessibilityDelegate() {
            override fun onInitializeAccessibilityNodeInfo(host: View, info: AccessibilityNodeInfo) {
                super.onInitializeAccessibilityNodeInfo(host, info)
                if (i > 0) info.addAction(AccessibilityNodeInfo.AccessibilityAction(R.id.next_up, context.getString(R.string.next_up)))
                if (i < of - 1) info.addAction(AccessibilityNodeInfo.AccessibilityAction(R.id.next_down, context.getString(R.string.next_down)))
            }
            override fun performAccessibilityAction(host: View, action: Int, args: Bundle?): Boolean {
                val to = when (action) { R.id.next_up -> i - 1; R.id.next_down -> i + 1; else -> return super.performAccessibilityAction(host, action, args) }
                if (to in 0 until of) move(i, to)
                return true
            }
        }
    }

    /** False when it was closed already. */
    fun close(atOnce: Boolean = false): Boolean {
        if (closed) return false
        closed = true
        Podcast.forget(follow)
        UpNext.forget(follow)
        if (atOnce) host.removeView(shade) else {
            if (FeedOptions.animate(context)) shade.animate().alpha(0f).setDuration(130).start()
            Motion.leave(sheet, 60f) { host.removeView(shade) }
        }
        onClosed()
        return true
    }
}
