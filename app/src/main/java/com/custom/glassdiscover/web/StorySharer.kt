package com.custom.glassdiscover.web

import android.content.Context
import android.content.Intent
import android.net.Uri

/** Hands a story's title and link to Android's share menu. The app itself sends nothing. */
class StorySharer(private val context: Context, private val leaveTo: ((Context) -> Boolean) -> Unit) {
    private val finder = ArticleFinder(context)

    fun share(title: String, link: Uri) {
        finder.stop() // only the last press counts
        finder.find(link) { show(title, it) }
    }

    private fun show(title: String, link: Uri) {
        val send = Intent(Intent.ACTION_SEND).setType("text/plain")
            .putExtra(Intent.EXTRA_SUBJECT, title)
            .putExtra(Intent.EXTRA_TITLE, title)
            .putExtra(Intent.EXTRA_TEXT, if (title.isEmpty()) link.toString() else "$title\n$link")
        leaveTo { from ->
            runCatching { from.startActivity(Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess
        }
    }

    fun stop() = finder.stop()
}
