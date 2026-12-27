package com.custom.glassdiscover.listen

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import com.custom.glassdiscover.R

/** Stops what plays after a while. An episode gets quieter first. Main thread only. */
object Sleep {
    private val STEPS = intArrayOf(15, 30, 45, 60)
    private const val MINUTE = 60_000L
    private const val FADE_STEPS = 20
    private const val FADE_MS = 250L

    private val main = Handler(Looper.getMainLooper())
    private var until = 0L
    /** After what plays now, instead of a time. Only the radio goes on after that. */
    var atEnd = false
        private set
    val isOn get() = atEnd || until > 0

    /** In minutes, or 0 without a time. */
    fun left(): Int = if (until == 0L) 0 else ((until - SystemClock.elapsedRealtime() + MINUTE - 1) / MINUTE).toInt().coerceAtLeast(1)

    fun set(minutes: Int) {
        cancel()
        if (minutes <= 0) return
        until = SystemClock.elapsedRealtime() + minutes * MINUTE
        main.postDelayed(due, minutes * MINUTE)
    }

    /** Each press goes on to the next longer time, then to the end of what plays, then off. */
    fun press(context: Context) {
        val next = STEPS.firstOrNull { it > left() }
        when {
            atEnd -> cancel()
            next != null -> set(next)
            Radio.isOn -> { cancel(); atEnd = true }
            else -> cancel()
        }
        Podcast.tell(context)
    }

    fun cancel() {
        main.removeCallbacks(due)
        main.removeCallbacks(fade)
        if (step > 0) Podcast.volume(1f)
        step = 0
        until = 0
        atEnd = false
    }

    fun words(context: Context): String = when {
        atEnd -> context.getString(R.string.sleep_at_end)
        until > 0 -> left().let { context.resources.getQuantityString(R.plurals.sleep_in, it, it) }
        else -> context.getString(R.string.sleep_off)
    }

    private val due: Runnable = object : Runnable {
        override fun run() {
            // The phone's clock for this stands still while it sleeps
            val more = until - SystemClock.elapsedRealtime()
            if (more > 1_000L) { main.postDelayed(this, more); return }
            until = 0
            step = FADE_STEPS
            fade.run()
        }
    }

    private var step = 0
    private val fade: Runnable = object : Runnable {
        override fun run() {
            step--
            if (step <= 0 || Playing.inParts || Playing.state != Podcast.State.PLAYING) {
                step = 0
                Playing.pause()
                Podcast.volume(1f)
                return
            }
            Podcast.volume(step.toFloat() / FADE_STEPS)
            main.postDelayed(this, FADE_MS)
        }
    }
}
