package com.custom.glassdiscover.play

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import java.util.Random
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/** The game's few sounds, made from numbers. Nothing is made before the person turns the sound on. */
class Noise {
    private val tracks = HashMap<Rules.Sound, AudioTrack>()
    private val last = HashMap<Rules.Sound, Long>()

    fun play(what: Rules.Sound) {
        val now = System.nanoTime() / 1_000_000
        if (now - (last[what] ?: 0) < 60) return
        last[what] = now
        runCatching {
            val track = tracks.getOrPut(what) { make(wave(what)) }
            track.stop()
            track.reloadStaticData()
            track.play()
        }
    }

    fun close() {
        tracks.values.forEach { runCatching { it.release() } }
        tracks.clear()
    }

    private fun make(sound: ShortArray): AudioTrack = AudioTrack.Builder()
        .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
        .setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(RATE).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
        .setTransferMode(AudioTrack.MODE_STATIC).setBufferSizeInBytes(sound.size * 2).build()
        .apply { write(sound, 0, sound.size) }

    companion object {
        private const val RATE = 22_050

        fun wave(what: Rules.Sound): ShortArray {
            val random = Random(3)
            fun tone(length: Float, loud: Float, at: (Float) -> Float): ShortArray {
                val n = (RATE * length).toInt()
                return ShortArray(n) { i ->
                    val fade = minOf(1f, (n - i) / 200f, (i + 1) / 40f)
                    (at(i / RATE.toFloat()) * fade * loud * 32_000).toInt().coerceIn(-32_000, 32_000).toShort()
                }
            }
            fun note(t: Float, hz: Float) = sin(2 * PI * hz * t).toFloat()
            return when (what) {
                Rules.Sound.THROW -> tone(0.05f, 0.05f) { note(it, 900 - 6000 * it) * exp(-it * 40) }
                Rules.Sound.CRACK -> tone(0.07f, 0.22f) { (random.nextFloat() * 2 - 1) * exp(-it * 55) }
                Rules.Sound.BURST -> tone(0.3f, 0.38f) { ((random.nextFloat() * 2 - 1) * 0.7f + note(it, 130 - 160 * it) * 0.6f) * exp(-it * 13) }
                Rules.Sound.GIFT -> tone(0.24f, 0.2f) { note(it, if (it < 0.08f) 520f else if (it < 0.16f) 660f else 880f) * exp(-it * 5) }
                Rules.Sound.HURT -> tone(0.32f, 0.3f) { note(it, 240 - 420 * it) * exp(-it * 7) }
                Rules.Sound.OVER -> tone(0.7f, 0.28f) { note(it, if (it < 0.2f) 330f else if (it < 0.4f) 262f else 196f) * exp(-it * 2.5f) }
                Rules.Sound.WAVE -> tone(0.3f, 0.18f) { note(it, 390 + 500 * it) * exp(-it * 4) }
            }
        }
    }
}
