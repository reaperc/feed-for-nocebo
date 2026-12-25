package com.custom.glassdiscover.overlay

/**
 * Decides whether a swipe from the launcher should open the feed.
 *
 * Nocebo only reports how far the finger has moved, as a share of the screen width, and
 * when it lifts. It sends no speed, so the speed is worked out here from the last moves.
 */
class SwipeTracker {
    /** 0 is the shortest swipe, 1 the usual short one, 2 a long one. */
    var length = 1

    private val times = ArrayList<Long>()
    private val positions = ArrayList<Float>()

    fun reset() {
        times.clear()
        positions.clear()
    }

    fun move(position: Float, timeMs: Long) {
        times.add(timeMs)
        positions.add(position)
        while (times.size > 2 && timeMs - times[0] > WINDOW_MS) {
            times.removeAt(0)
            positions.removeAt(0)
        }
    }

    /** How far open the feed is drawn: it moves faster than the finger. */
    fun shown(position: Float): Float = (position * GAIN[length]).coerceIn(0f, 1f)

    fun shouldOpen(releaseMs: Long): Boolean {
        if (positions.isEmpty()) return false
        val travelled = positions[positions.size - 1]
        val speed = speed(releaseMs)
        return when {
            speed <= -FLICK_SPEED[length] -> false
            speed >= FLICK_SPEED[length] -> travelled >= FLICK_MIN_TRAVEL[length]
            else -> travelled >= OPEN_TRAVEL[length]
        }
    }

    /** Screen widths per second at release, or 0 if the finger had stopped. */
    private fun speed(releaseMs: Long): Float {
        val last = times.size - 1
        if (last < 1 || releaseMs - times[last] > STOPPED_MS) return 0f
        var first = 0
        while (first < last - 1 && times[last] - times[first] > WINDOW_MS) first++
        val elapsed = times[last] - times[first]
        if (elapsed <= 0L) return 0f
        return (positions[last] - positions[first]) * 1000f / elapsed
    }

    companion object {
        private val GAIN = floatArrayOf(2f, 1.6f, 1.2f)
        private val OPEN_TRAVEL = floatArrayOf(0.08f, 0.12f, 0.3f)
        private val FLICK_SPEED = floatArrayOf(0.4f, 0.5f, 0.8f)
        private val FLICK_MIN_TRAVEL = floatArrayOf(0.02f, 0.03f, 0.08f)
        private const val WINDOW_MS = 50L     // short, so turning back counts straight away
        private const val STOPPED_MS = 100L
    }
}
