package com.custom.glassdiscover.overlay

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import kotlin.math.sqrt

/** Feels a firm shake, back and forth. It only listens while the feed is open, and needs no permission. */
class Shake(private val context: Context, private val onShake: () -> Unit) : SensorEventListener {
    private val feel = Feel()

    var awake = false
        set(value) {
            if (field == value) return
            field = value
            val sensors = context.getSystemService(SensorManager::class.java) ?: return
            if (value) sensors.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)?.let { sensors.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME) }
            else sensors.unregisterListener(this)
        }

    override fun onSensorChanged(event: SensorEvent) {
        if (event.values.size >= 3 && feel.moved(event.values[0], event.values[1], event.values[2], event.timestamp / 1_000_000)) onShake()
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    /** Four hard turns within 1.2 seconds, each against the one before. A step while walking is about a third as hard. */
    class Feel {
        private val rest = FloatArray(3)
        private val turn = FloatArray(3)
        private var started = false
        private var turns = 0
        private var first = 0L
        private var quiet = 0L

        fun moved(x: Float, y: Float, z: Float, ms: Long): Boolean {
            val now = floatArrayOf(x, y, z)
            if (!started) {
                now.copyInto(rest)
                started = true
                return false
            }
            val push = FloatArray(3)
            for (i in 0..2) {
                rest[i] += (now[i] - rest[i]) * 0.1f // what stays is the pull of the earth
                push[i] = now[i] - rest[i]
            }
            val hard = sqrt(push[0] * push[0] + push[1] * push[1] + push[2] * push[2])
            if (turns > 0 && ms - first > WITHIN_MS) turns = 0
            if (hard < HARD || ms < quiet) return false
            val against = push[0] * turn[0] + push[1] * turn[1] + push[2] * turn[2] < 0
            if (turns > 0 && !against) return false
            if (turns == 0) first = ms
            turns++
            push.copyInto(turn)
            if (turns < TURNS) return false
            turns = 0
            quiet = ms + REST_MS
            return true
        }

        private companion object {
            const val HARD = 13f
            const val TURNS = 4
            const val WITHIN_MS = 1_200L
            const val REST_MS = 1_500L
        }
    }
}
