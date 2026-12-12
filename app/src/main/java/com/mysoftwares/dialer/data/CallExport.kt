package com.mysoftwares.dialer.data

import android.provider.CallLog
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/** Call history as a CSV spreadsheet. Pure (no Android classes at runtime) so it can be unit-tested. */
object CallExport {
    private fun field(s: String): String {
        // Neutralise spreadsheet formula injection ("=", "+", "-", "@") for text columns, then quote.
        val safe = if (s.isNotEmpty() && s[0] in "=@\t\r") "'$s" else s
        return if (safe.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) "\"" + safe.replace("\"", "\"\"") + "\"" else safe
    }

    fun typeName(type: Int) = when (type) {
        CallLog.Calls.INCOMING_TYPE -> "Incoming"
        CallLog.Calls.OUTGOING_TYPE -> "Outgoing"
        CallLog.Calls.MISSED_TYPE -> "Missed"
        CallLog.Calls.REJECTED_TYPE -> "Declined"
        CallLog.Calls.VOICEMAIL_TYPE -> "Voicemail"
        CallLog.Calls.BLOCKED_TYPE -> "Blocked"
        else -> "Other"
    }

    fun toCsv(calls: List<CallEntry>, nameOf: (CallEntry) -> String?, tz: TimeZone = TimeZone.getDefault()): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).apply { timeZone = tz }
        val sb = StringBuilder("Number,Name,Type,Date,Duration (seconds)\n")
        for (c in calls) {
            sb.append(field(c.number)).append(',')
                .append(field(nameOf(c).orEmpty())).append(',')
                .append(typeName(c.type)).append(',')
                .append(fmt.format(Date(c.date))).append(',')
                .append(c.durationSec).append('\n')
        }
        return sb.toString()
    }
}
