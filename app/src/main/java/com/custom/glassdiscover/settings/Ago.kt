package com.custom.glassdiscover.settings

import android.content.Context
import android.text.format.DateUtils
import com.custom.glassdiscover.R

/** How long ago something was, for the end of a sentence. */
fun ago(context: Context, at: Long): String {
    val now = System.currentTimeMillis()
    if (now - at in 0 until DateUtils.MINUTE_IN_MILLIS) return context.getString(R.string.just_now)
    val words = DateUtils.getRelativeTimeSpanString(at, now, DateUtils.MINUTE_IN_MILLIS).toString()
    return if (words.none { it.isDigit() }) words.replaceFirstChar { it.lowercase() } else words
}
