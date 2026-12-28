package com.custom.glassdiscover.read

import android.content.Context
import java.io.File
import java.security.MessageDigest
import java.util.Locale

/**
 * Where the person stopped in an article. Only on the phone, and only for the newest ones: a number made from the
 * address, how far down it was, and the day. An article that was read to its end, or not begun, isn't in here.
 */
class Places(context: Context) {
    private val file = File((context.applicationContext ?: context).filesDir, "reading_places")

    fun of(url: String): Double = synchronized(LOCK) { read().firstOrNull { it.first == key(url) }?.second ?: 0.0 }

    fun keep(url: String, place: Double) = synchronized(LOCK) {
        val k = key(url)
        val before = read()
        val others = before.filter { it.first != k }
        val worth = place > BEGUN && place < DONE
        if (!worth && others.size == before.size) return@synchronized
        write(if (worth) (others + Triple(k, place, day())).takeLast(MOST) else others)
    }

    fun clear() = synchronized(LOCK) { file.delete() }

    private fun day() = System.currentTimeMillis() / 86_400_000

    private fun write(all: List<Triple<String, Double, Long>>) {
        val part = File(file.path + ".new")
        part.writeText(all.joinToString("\n") { "${it.first} ${"%.4f".format(Locale.ROOT, it.second)} ${it.third}" })
        part.renameTo(file)
    }

    private fun read(): List<Triple<String, Double, Long>> = runCatching {
        file.readLines().mapNotNull { line ->
            val (k, place, day) = line.split(' ').takeIf { it.size == 3 } ?: return@mapNotNull null
            val at = place.toDoubleOrNull()?.takeIf { it > 0 && it < 1 } ?: return@mapNotNull null
            if (day() - (day.toLongOrNull() ?: 0) > KEEP_DAYS) null else Triple(k, at, day.toLong())
        }
    }.getOrDefault(emptyList())

    private companion object {
        val LOCK = Any()
        const val MOST = 200
        const val KEEP_DAYS = 60
        const val BEGUN = 0.02
        const val DONE = 0.97
        fun key(url: String) = MessageDigest.getInstance("SHA-256").digest(url.toByteArray()).take(8).joinToString("") { "%02x".format(it) }
    }
}
