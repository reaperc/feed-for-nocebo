package com.custom.glassdiscover.listen

import android.content.Context
import com.custom.glassdiscover.R

/** What plays now, an episode by itself or an item of the radio, for the buttons in the feed and in the notice. */
object Playing {
    class What(val title: String, val show: String, val picture: String, val link: String, val isArticle: Boolean)

    val isRadio get() = Radio.isOn
    val isBriefing get() = Radio.item?.isBriefing == true
    /** An article is counted in parts, and an episode in milliseconds. */
    val inParts get() = Radio.item?.let { it.episode == null } ?: false
    val state: Podcast.State get() = if (isRadio) Radio.state else Podcast.state
    val sounds get() = state == Podcast.State.PLAYING || state == Podcast.State.LOADING

    val what: What? get() = Radio.item?.let { What(it.title, it.source, it.picture, it.link, it.episode == null && !it.isBriefing) }
        ?: Podcast.episode?.let { What(it.title, it.show, it.picture, if (it.link == it.url) "" else it.link, false) }

    fun position() = if (inParts) Radio.part else Podcast.position()
    fun length() = if (inParts) Radio.parts else Podcast.length()

    /** The line under the title. */
    fun words(context: Context): String {
        val radio = Radio.item
        if (radio != null && Radio.note.isNotEmpty()) return Radio.note
        if (state == Podcast.State.LOADING) return context.getString(if (isBriefing) R.string.brief_loading else R.string.podcast_loading)
        if (radio == null && state == Podcast.State.TROUBLE) return context.getString(R.string.podcast_trouble)
        val show = what?.show.orEmpty()
        val place = if (length() == 0) "" else if (inParts) context.getString(R.string.listen_at, position() + 1, length()) else "${Podcast.clock(position())} / ${Podcast.clock(length())}"
        val turn = if (radio == null || radio.isBriefing) "" else context.getString(R.string.radio_at, Radio.at + 1, Radio.queue.size)
        return listOf(place, turn, show).filter { it.isNotEmpty() }.joinToString(" \u00B7 ")
    }

    fun toggle() = if (isRadio) Radio.toggle() else Podcast.toggle()
    fun pause() = if (isRadio) Radio.pause() else Podcast.pause()
    fun back() = if (isRadio) Radio.back() else Podcast.skip(Podcast.BACK_MS)
    fun on() = if (inParts) Radio.on() else Podcast.skip(Podcast.ON_MS)
    fun next() = Radio.next()
    fun goTo(place: Int) = if (inParts) Radio.goTo(place) else Podcast.goTo(place)
    fun close() = if (isRadio) Radio.stop() else Podcast.close()
    fun speed() = if (inParts) Radio.speed() else Podcast.speed()
    fun nextSpeed() = if (inParts) Radio.nextSpeed() else Podcast.nextSpeed()
}
