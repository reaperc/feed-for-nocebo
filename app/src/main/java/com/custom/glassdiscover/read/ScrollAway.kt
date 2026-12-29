package com.custom.glassdiscover.read

/**
 * Tells when something at the edge of an article should go away: on the way down. A small scroll up, the top, or the
 * end brings it back.
 */
class ScrollAway(private val density: Float, private val hides: () -> Boolean, private val move: (show: Boolean, atOnce: Boolean) -> Unit) {
    private var last = 0
    private var travel = 0

    var shown = true
        private set

    fun scrolledTo(place: Int, most: Int) {
        val by = place - last
        last = place
        if (!hides() || place < 8 * density || place > most - 12 * density) {
            travel = 0
            return show()
        }
        if (by == 0) return
        if ((by > 0) != (travel > 0)) travel = 0
        travel += by
        if (travel > DOWN_DP * density) go(false, atOnce = false) else if (travel < -UP_DP * density) show()
    }

    /** The page went somewhere by itself. That is no scroll. */
    fun jumpedTo(place: Int) {
        last = place
        travel = 0
    }

    fun show(atOnce: Boolean = false) = go(true, atOnce)

    private fun go(show: Boolean, atOnce: Boolean) {
        val changed = shown != show
        shown = show
        if (changed) travel = 0
        if (changed || atOnce) move(show, atOnce)
    }

    private companion object {
        const val DOWN_DP = 10f
        const val UP_DP = 14f
    }
}
