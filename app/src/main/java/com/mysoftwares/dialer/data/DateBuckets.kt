package com.mysoftwares.dialer.data

import java.util.Calendar
import java.util.TimeZone

enum class DayBucket { TODAY, YESTERDAY, EARLIER }

/** Groups call dates under "Today / Yesterday / Earlier" headings. Pure so it can be unit-tested. */
object DateBuckets {
    private fun dayStart(ms: Long, tz: TimeZone): Long = Calendar.getInstance(tz).run {
        timeInMillis = ms
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        timeInMillis
    }

    fun bucket(dateMs: Long, nowMs: Long, tz: TimeZone = TimeZone.getDefault()): DayBucket {
        val today = dayStart(nowMs, tz)
        val yesterday = Calendar.getInstance(tz).apply { timeInMillis = today; add(Calendar.DAY_OF_YEAR, -1) }.timeInMillis
        return when {
            dateMs >= today -> DayBucket.TODAY
            dateMs >= yesterday -> DayBucket.YESTERDAY
            else -> DayBucket.EARLIER
        }
    }
}
