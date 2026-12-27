package com.custom.glassdiscover.mine

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.CalendarContract
import com.custom.glassdiscover.theme.FeedOptions
import com.custom.glassdiscover.web.Now
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

/**
 * The next events of the phone's own calendar. The app only reads them, each time the page shows them. It keeps none,
 * sends none anywhere, and puts none in the diagnostics or the backup.
 */
class Agenda(private val context: Context) {
    fun forPage(): JSONObject {
        if (!allowed(context)) return JSONObject().put("allowed", false)
        return JSONObject().put("allowed", true).put("days", DAYS[FeedOptions.get(context, FeedOptions.CAL_DAYS)]).put("events", events())
    }

    private fun events(): JSONArray {
        val now = Now.ms()
        val zone = ZoneId.systemDefault()
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        val last = today.plusDays(DAYS[FeedOptions.get(context, FeedOptions.CAL_DAYS)].toLong())
        // All-day events are kept in UTC, so in some places they begin or end on another day than here
        val from = today.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli().coerceAtMost(now)
        val to = last.atStartOfDay(zone).toInstant().toEpochMilli().coerceAtLeast(last.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
        val uri = CalendarContract.Instances.CONTENT_URI.buildUpon().also { ContentUris.appendId(it, from); ContentUris.appendId(it, to) }.build()
        val found = ArrayList<Triple<LocalDate, Long, JSONObject>>()
        context.contentResolver.query(uri, FIELDS, "${CalendarContract.Instances.VISIBLE} = 1", null, "${CalendarContract.Instances.BEGIN} ASC")?.use { c ->
            while (c.moveToNext() && found.size < 200) {
                val allDay = c.getInt(4) == 1
                val begin = c.getLong(1)
                val end = c.getLong(2)
                if (c.getInt(6) == CalendarContract.Attendees.ATTENDEE_STATUS_DECLINED || c.getInt(7) == CalendarContract.Events.STATUS_CANCELED) continue
                val where = if (allDay) ZoneOffset.UTC else zone
                val first = Instant.ofEpochMilli(begin).atZone(where).toLocalDate()
                val ends = Instant.ofEpochMilli((end - 1).coerceAtLeast(begin)).atZone(where).toLocalDate()
                if (if (allDay) ends < today else end <= now && end > begin || begin < now && end == begin) continue
                val day = if (first < today) today else first // one that began before today is still going on
                if (day >= last) continue
                found += Triple(day, if (allDay) 0 else begin, JSONObject().put("id", c.getLong(0)).put("b", begin).put("e", end).put("t", clean(c.getString(3)).take(200))
                    .put("all", allDay).put("on", day.toString()).put("until", ends.toString()).put("w", clean(c.getString(5)).take(120)).put("now", !allDay && begin <= now)
                    .put("c", String.format("#%06x", c.getInt(8) and 0xFFFFFF)))
            }
        }
        return JSONArray(found.sortedWith(compareBy({ it.first }, { it.second })).take(MOST).map { it.third })
    }

    private fun clean(text: String?) = text.orEmpty().replace(Regex("[\\s\\p{Cntrl}]+"), " ").trim()

    companion object {
        private const val MOST = 40
        private val DAYS = intArrayOf(2, 7, 30)
        private val FIELDS = arrayOf(
            CalendarContract.Instances.EVENT_ID, CalendarContract.Instances.BEGIN, CalendarContract.Instances.END, CalendarContract.Instances.TITLE, CalendarContract.Instances.ALL_DAY,
            CalendarContract.Instances.EVENT_LOCATION, CalendarContract.Instances.SELF_ATTENDEE_STATUS, CalendarContract.Instances.STATUS, CalendarContract.Instances.DISPLAY_COLOR
        )

        fun allowed(context: Context) = context.checkSelfPermission(Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED

        /** Shows one event in the phone's calendar app, or the calendar itself. Null when what came from the page is neither. */
        fun open(value: String): Intent? {
            val what = runCatching { JSONObject(value) }.getOrNull() ?: return null
            val at = what.optLong("b", Now.ms())
            val id = what.optLong("id", -1)
            val uri: Uri = if (id < 0) ContentUris.withAppendedId(CalendarContract.CONTENT_URI.buildUpon().appendPath("time").build(), at) else ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, id)
            return Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).also {
                if (id >= 0) it.putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, at).putExtra(CalendarContract.EXTRA_EVENT_END_TIME, what.optLong("e", at))
            }
        }
    }
}
