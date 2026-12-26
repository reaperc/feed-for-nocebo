package com.custom.glassdiscover.web

import android.content.SharedPreferences

/**
 * Keeps the visits to Google modest, so that they look like someone reading and not like a machine. Google
 * doesn't say where its limit is, so these numbers are a careful guess. After a page without stories there
 * are no visits for a while, and for longer each time. It lasts over a restart of the app.
 */
class Pace(private val store: SharedPreferences? = null) {
    private val visits = ArrayDeque<Long>()
    private var restUntil = 0L
    private var empty = 0

    init {
        store?.let { s ->
            restUntil = s.getLong("pace_rest", 0L)
            empty = s.getInt("pace_empty", 0)
            s.getString("pace_visits", "").orEmpty().split(',').mapNotNull { it.toLongOrNull() }.forEach(visits::addLast)
        }
    }

    /** How long to leave Google alone. Someone who asks for it by hand gets one try a minute, also then. */
    fun wait(now: Long, byHand: Boolean = false): Long {
        // The phone's clock was set back
        visits.removeAll { it > now || now - it > HOUR }
        if (restUntil - now > REST.last()) restUntil = 0
        var wait = if (!byHand) restUntil - now else if (restUntil > now && visits.isNotEmpty()) visits.last() + 60_000 - now else 0
        LIMITS.forEach { (most, during) ->
            val recent = visits.filter { now - it < during }
            if (recent.size >= most && !(byHand && most == 1)) wait = maxOf(wait, recent[recent.size - most] + during - now)
        }
        return maxOf(0L, wait)
    }

    fun resting(now: Long) = maxOf(0L, if (restUntil - now > REST.last()) 0 else restUntil - now)

    fun loaded(now: Long) { visits.addLast(now); save() }

    /** Google's page came, but without stories, or it asked for fewer visits. */
    fun empty(now: Long, refused: Boolean = false) {
        empty = if (refused) maxOf(empty + 1, 2) else empty + 1
        restUntil = now + REST[minOf(empty, REST.size) - 1]
        save()
    }

    /** No answer at all, as without a connection. That says nothing about Google. */
    fun noAnswer(now: Long) { restUntil = maxOf(restUntil, now + 30_000); save() }

    fun worked() { if (empty > 0 || restUntil > 0) { empty = 0; restUntil = 0; save() } }

    fun clear() { visits.clear(); empty = 0; restUntil = 0; save() }

    private fun save() {
        store?.edit()?.putLong("pace_rest", restUntil)?.putInt("pace_empty", empty)?.putString("pace_visits", visits.takeLast(LIMITS.last().first).joinToString(","))?.apply()
    }

    companion object {
        private const val MINUTE = 60_000L
        private const val HOUR = 60 * MINUTE
        private val LIMITS = listOf(1 to 4_000L, 6 to MINUTE, 20 to 10 * MINUTE, 60 to HOUR)
        private val REST = listOf(10 * MINUTE, 30 * MINUTE, HOUR, 2 * HOUR)
    }
}

/** The time of day. Replaced in tests. */
object Now {
    @JvmField
    var clock: () -> Long = System::currentTimeMillis
    fun ms(): Long = clock()
}
