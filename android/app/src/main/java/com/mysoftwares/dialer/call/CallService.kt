package com.mysoftwares.dialer.call

import android.content.Intent
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.InCallService

/** Bound by Telecom while we hold the default-dialer role. */
@Suppress("DEPRECATION")
class CallService : InCallService() {

    override fun onCreate() {
        super.onCreate()
        CallManager.service = this
    }

    override fun onCallAdded(call: Call) {
        CallManager.onCallAdded(this, call)
        // Outgoing calls open the UI immediately; incoming ones use the full-screen notification.
        if (call.state == Call.STATE_DIALING || call.state == Call.STATE_CONNECTING) {
            startActivity(
                Intent(this, InCallActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            )
        }
    }

    override fun onCallRemoved(call: Call) {
        CallManager.onCallRemoved(call)
    }

    @Deprecated("Superseded by CallEndpoint on API 34+")
    override fun onCallAudioStateChanged(audioState: CallAudioState?) {
        CallManager.updateAudio(audioState)
    }

    override fun onDestroy() {
        if (CallManager.service === this) CallManager.service = null
        super.onDestroy()
    }
}
