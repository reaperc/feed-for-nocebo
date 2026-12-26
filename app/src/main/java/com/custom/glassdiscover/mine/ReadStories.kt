package com.custom.glassdiscover.mine

import android.content.Context
import org.json.JSONArray
import java.io.File

/**
 * Which stories the person has opened, so that they can be dimmed. Only a number made from each address is kept,
 * not the address or the title, and only on the phone, for two months. The stories swiped away are kept the same way.
 */
class ReadStories(context: Context, name: String = "opened_stories") {
    private val file = File((context.applicationContext ?: context).filesDir, name)

    fun add(number: Int, now: Long = System.currentTimeMillis()) = synchronized(LOCK) {
        write(read(now).filter { it.first != number }.takeLast(MOST - 1) + (number to now / 60_000))
    }

    fun remove(number: Int) = synchronized(LOCK) { write(read(System.currentTimeMillis()).filter { it.first != number }) }

    fun count(): Int = synchronized(LOCK) { read(System.currentTimeMillis()).size }

    private fun write(all: List<Pair<Int, Long>>) {
        val part = File(file.path + ".new")
        part.writeText(all.joinToString("\n") { "${it.first} ${it.second}" })
        part.renameTo(file)
    }

    fun clear() = synchronized(LOCK) { file.delete() }

    fun forPage(): JSONArray = JSONArray(synchronized(LOCK) { read(System.currentTimeMillis()) }.map { it.first })

    private fun read(now: Long): List<Pair<Int, Long>> = runCatching {
        file.readLines().mapNotNull { line ->
            val number = line.substringBefore(' ').toIntOrNull()
            val minute = line.substringAfter(' ').toLongOrNull()
            if (number == null || minute == null || now / 60_000 - minute > KEEP_MINUTES) null else number to minute
        }
    }.getOrDefault(emptyList())

    companion object {
        fun hidden(context: Context) = ReadStories(context, "hidden_stories")
        private val LOCK = Any()
        private const val MOST = 1500
        private const val KEEP_MINUTES = 60L * 24 * 60
    }
}
