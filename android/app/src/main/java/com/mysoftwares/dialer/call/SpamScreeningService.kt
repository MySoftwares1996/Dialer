package com.mysoftwares.dialer.call

import android.net.Uri
import android.provider.ContactsContract.PhoneLookup
import android.telecom.Call
import android.telecom.CallScreeningService
import com.mysoftwares.dialer.data.AppPrefs
import com.mysoftwares.dialer.data.SpamFilter
import com.mysoftwares.dialer.data.SpamList
import com.mysoftwares.dialer.data.classify

/**
 * Looks at every incoming call before it rings. Promotional numbers are rejected (and stay in Recents);
 * with "Silence unknown callers" on, callers who are not saved contacts ring silently. A number in the
 * user's contacts is never touched.
 */
class SpamScreeningService : CallScreeningService() {
    override fun onScreenCall(details: Call.Details) {
        val answer = CallResponse.Builder()
        SpamList.refreshIfStale(this)
        try {
            if (details.callDirection == Call.Details.DIRECTION_INCOMING) {
                val number = details.handle?.takeIf { it.scheme == "tel" }?.schemeSpecificPart
                val saved = number != null && isSaved(number)
                val verdict = if (saved) "saved contact" else SpamFilter.classify(this, number).name
                com.mysoftwares.dialer.diag.AppLog.log("screen", "incoming call: $verdict")
                when {
                    saved -> Unit
                    AppPrefs.blockSpam(this) && SpamFilter.classify(this, number) != SpamFilter.Kind.NONE ->
                        answer.setDisallowCall(true).setRejectCall(true).setSkipNotification(true)
                    AppPrefs.silenceUnknown(this) -> answer.setSilenceCall(true)
                }
            }
        } catch (_: Exception) {
            // Screening must never stop a real call from ringing.
        }
        respondToCall(details, answer.build())
    }

    private fun isSaved(number: String): Boolean = runCatching {
        contentResolver.query(Uri.withAppendedPath(PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number)), arrayOf(PhoneLookup._ID), null, null, null)
            ?.use { it.moveToFirst() } == true
    }.getOrDefault(false)
}
