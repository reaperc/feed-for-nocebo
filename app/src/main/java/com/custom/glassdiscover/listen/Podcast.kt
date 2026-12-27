package com.custom.glassdiscover.listen

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import com.custom.glassdiscover.R
import com.custom.glassdiscover.diagnostics.OverlayDiagnostics
import com.custom.glassdiscover.mine.Net
import com.custom.glassdiscover.mine.Offline
import com.custom.glassdiscover.theme.ThemePreferences
import org.json.JSONObject

/**
 * The one episode that plays, for the whole app. It goes on while the feed is closed and the screen is off: then
 * [PodcastService] keeps it alive and shows its buttons with the phone's own media controls. Main thread only.
 */
object Podcast {
    /** [url] is the sound, and [link] the episode's own page, which some don't have. */
    class Episode(val url: String, val title: String, val show: String, val picture: String, val link: String) {
        fun json(): String = JSONObject().put("url", url).put("title", title).put("show", show).put("picture", picture).put("link", link).toString()

        companion object {
            /** Null unless it is sound from somewhere on the internet. */
            fun from(json: String?): Episode? = runCatching { JSONObject(json.orEmpty()) }.getOrNull()?.let {
                Episode(it.optString("url"), it.optString("title").take(300), it.optString("show").take(120), it.optString("picture"), it.optString("link"))
            }?.takeIf { it.url.length < 3_000 && Net.allowed(it.url) }
        }
    }

    enum class State { OFF, LOADING, PLAYING, PAUSED, TROUBLE }

    /** Replaced in tests. */
    @JvmField
    var maker: () -> MediaPlayer = { MediaPlayer() }

    var state = State.OFF
        private set
    var episode: Episode? = null
        private set

    private val main = Handler(Looper.getMainLooper())
    private val listeners = LinkedHashSet<() -> Unit>()
    private var app: Context? = null
    private var player: MediaPlayer? = null
    private var prepared = false
    private var length = 0
    private var from = 0
    private var interrupted = false
    /** The sound comes from a file that was saved before. */
    var onPhone = false
        private set
    private var listening = false
    private var ticks = 0

    private val sound = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()
    private val focus by lazy {
        AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN).setAudioAttributes(sound).setWillPauseWhenDucked(true)
            .setOnAudioFocusChangeListener({ change -> focusChanged(change) }, main).build()
    }

    /** Headphones came out. */
    private val unplugged = object : BroadcastReceiver() {
        override fun onReceive(c: Context?, i: Intent?) = pause()
    }

    fun listen(listener: () -> Unit) { listeners.add(listener) }
    fun forget(listener: () -> Unit) { listeners.remove(listener) }

    private fun changed() = app?.let(::tell) ?: Unit

    /** Something about what plays is different now: for the notice and the buttons in the feed. */
    internal fun tell(context: Context) {
        PodcastService.follow(context)
        listeners.toList().forEach { it() }
    }

    /** In milliseconds. The length is 0 until it is known. */
    fun length(): Int = length
    fun position(): Int = if (prepared) runCatching { player?.currentPosition }.getOrNull() ?: from else from

    /** The episode from last time, silent, until the person presses play. Nothing is loaded for it. */
    fun remember(context: Context) {
        if (state != State.OFF || episode != null || Radio.isOn) return
        app = context.applicationContext ?: context
        val last = Episode.from(ThemePreferences.prefs(context).getString(LAST, null)) ?: return
        val place = Heard(context).of(last.url)
        episode = last
        from = place?.at ?: 0
        length = place?.of ?: 0
        state = State.PAUSED
    }

    /** Something that the person picks ends the radio. */
    @JvmOverloads
    fun play(context: Context, what: Episode, forRadio: Boolean = false) {
        if (!forRadio && Radio.makeWay(what)) return
        app = context.applicationContext ?: context
        if (episode?.url == what.url && state != State.OFF && state != State.TROUBLE) {
            if (state == State.PAUSED) toggle()
            return
        }
        letGo()
        episode = what
        val place = Heard(context).of(what.url)
        // Heard to the end before, or nearly: from the start again
        from = if (place == null || place.done || place.of > 0 && place.at > place.of - NEAR_END_MS) 0 else place.at
        length = place?.of ?: 0
        ThemePreferences.prefs(context).edit().putString(LAST, what.json()).apply()
        load()
    }

    private fun load() {
        val context = app ?: return
        val what = episode ?: return
        state = State.LOADING
        interrupted = false
        if (!takeFocus()) return fail("busy")
        val new = runCatching { maker() }.getOrNull() ?: return fail("no player")
        player = new
        prepared = false
        runCatching {
            new.setAudioAttributes(sound)
            new.setWakeMode(context, PowerManager.PARTIAL_WAKE_LOCK)
            new.setOnPreparedListener { if (it === player) ready() }
            new.setOnCompletionListener { if (it === player) finished() }
            new.setOnErrorListener { which, code, more ->
                if (which === player) fail("$code/$more")
                true
            }
            val here = Offline(context).sound(what.url)
            onPhone = here != null
            if (here != null) new.setDataSource(here.path) else new.setDataSource(context, Uri.parse(what.url), mapOf("User-Agent" to Net.USER_AGENT))
            new.prepareAsync()
        }.onFailure { return fail(it.javaClass.simpleName) }
        main.removeCallbacks(noAnswer)
        main.postDelayed(noAnswer, ANSWER_MS)
        changed()
    }

    private val noAnswer = Runnable { if (state == State.LOADING) fail("no answer") }

    private fun ready() {
        main.removeCallbacks(noAnswer)
        val now = player ?: return
        prepared = true
        length = now.duration.coerceAtLeast(0)
        if (from > 0) runCatching { now.seekTo(from) }
        // Paused while it was still loading
        if (state == State.PAUSED) return changed()
        begin()
    }

    private fun begin() {
        val now = player ?: return
        runCatching {
            now.start()
            now.playbackParams = now.playbackParams.setSpeed(speed() / 100f)
        }
        state = State.PLAYING
        OverlayDiagnostics.recordPodcast(app ?: return, if (onPhone) "played from the phone" else "played")
        Radio.sounds()
        listenForUnplugging(true)
        ticks = 0
        main.removeCallbacks(tick)
        main.postDelayed(tick, 1_000L)
        changed()
    }

    private val tick = object : Runnable {
        override fun run() {
            if (state != State.PLAYING) return
            if (++ticks % 10 == 0) keepPlace()
            listeners.toList().forEach { it() }
            main.postDelayed(this, 1_000L)
        }
    }

    private fun keepPlace(done: Boolean = false) {
        val context = app ?: return
        val what = episode ?: return
        if (prepared) from = position()
        if (from > 0 || done) Heard(context).keep(what.url, from, length, done)
    }

    private fun finished() {
        keepPlace(done = true)
        OverlayDiagnostics.recordPodcast(app ?: return, "to the end")
        release() // so that closing doesn't write down the place again
        close()
        Radio.over()
    }

    private fun fail(why: String) {
        val context = app ?: return
        keepPlace()
        release()
        OverlayDiagnostics.recordPodcast(context, (if (onPhone) "saved file, " else "") + "error $why")
        if (onPhone) {
            // A file that doesn't play is worth nothing. The internet may still have the episode
            episode?.let { Offline(context).noSound(it.url) }
            onPhone = false
            return load()
        }
        state = State.TROUBLE
        quiet()
        changed()
        Radio.broke(why)
    }

    fun words(context: Context): Int = when (state) {
        State.LOADING -> R.string.podcast_loading
        State.TROUBLE -> R.string.podcast_trouble
        else -> 0
    }

    fun toggle() {
        when (state) {
            State.PLAYING, State.LOADING -> pause()
            State.PAUSED -> if (prepared) { interrupted = false; if (takeFocus()) begin() } else if (player == null) load() else if (takeFocus()) { state = State.LOADING; changed() }
            State.TROUBLE -> load()
            State.OFF -> {}
        }
    }

    fun pause() {
        interrupted = false
        if (state != State.PLAYING && state != State.LOADING) return
        hold()
        quiet()
    }

    private fun hold() {
        if (prepared) runCatching { player?.pause() }
        state = State.PAUSED
        main.removeCallbacks(tick)
        keepPlace()
        changed()
    }

    /** Between 0 and 1, for the sleep timer. */
    fun volume(how: Float) { if (prepared) runCatching { player?.setVolume(how, how) } }

    fun skip(by: Int) = goTo(position() + by)

    fun goTo(ms: Int) {
        if (state == State.OFF) return
        val to = ms.coerceIn(0, if (length > 0) maxOf(0, length - 1_000) else Int.MAX_VALUE)
        from = to
        if (prepared) runCatching { player?.seekTo(to) } else keepPlace()
        changed()
    }

    fun speed(): Int = app?.let { ThemePreferences.prefs(it).getInt(SPEED, 100).coerceIn(50, 300) } ?: 100

    fun nextSpeed() {
        val next = SPEEDS.firstOrNull { it > speed() } ?: SPEEDS.first()
        ThemePreferences.prefs(app ?: return).edit().putInt(SPEED, next).apply()
        // Setting it on a player that is paused would start it
        if (state == State.PLAYING) runCatching { player?.let { it.playbackParams = it.playbackParams.setSpeed(next / 100f) } }
        changed()
    }

    /** The person is done with it. Where they were is kept. */
    fun close() {
        if (state == State.OFF) return
        letGo()
        app?.let { ThemePreferences.prefs(it).edit().remove(LAST).apply() }
        episode = null
        state = State.OFF
        if (!Radio.isOn) Sleep.cancel()
        changed()
    }

    private fun letGo() {
        if (prepared) keepPlace()
        release()
        quiet()
        from = 0
        length = 0
    }

    private fun release() {
        main.removeCallbacks(noAnswer)
        main.removeCallbacks(tick)
        prepared = false
        player?.let { old ->
            player = null
            runCatching { old.release() }
        }
    }

    private fun audio() = app?.getSystemService(AudioManager::class.java)
    private fun takeFocus() = audio()?.requestAudioFocus(focus) != AudioManager.AUDIOFOCUS_REQUEST_FAILED

    private fun focusChanged(change: Int) {
        when (change) {
            AudioManager.AUDIOFOCUS_GAIN -> if (interrupted && state == State.PAUSED && prepared) { interrupted = false; begin() }
            AudioManager.AUDIOFOCUS_LOSS -> pause()
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT, AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> if (state == State.PLAYING) {
                hold()
                interrupted = true // a call or a direction: go on afterwards
            }
        }
    }

    private fun quiet() {
        audio()?.abandonAudioFocusRequest(focus)
        listenForUnplugging(false)
    }

    private fun listenForUnplugging(on: Boolean) {
        if (on == listening) return
        listening = on
        val context = app ?: return
        runCatching {
            if (!on) context.unregisterReceiver(unplugged)
            else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) context.registerReceiver(unplugged, IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY), Context.RECEIVER_NOT_EXPORTED)
            else context.registerReceiver(unplugged, IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY))
        }
    }

    fun clock(ms: Int): String {
        val s = ms / 1000
        return if (s >= 3600) String.format(java.util.Locale.ROOT, "%d:%02d:%02d", s / 3600, s / 60 % 60, s % 60) else String.format(java.util.Locale.ROOT, "%d:%02d", s / 60, s % 60)
    }

    const val BACK_MS = -15_000
    const val ON_MS = 30_000
    private const val LAST = "podcast_last"
    private const val SPEED = "podcast_speed"
    private val SPEEDS = intArrayOf(80, 100, 120, 150, 180, 200)
    private const val ANSWER_MS = 40_000L
    private const val NEAR_END_MS = 15_000
}
