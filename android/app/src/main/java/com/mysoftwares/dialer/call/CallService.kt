package com.mysoftwares.dialer.call

import android.content.Intent
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.InCallService
import com.facebook.react.ReactApplication

/** Bound by Telecom while we hold the default-dialer role. */
@Suppress("DEPRECATION")
class CallService : InCallService() {

    override fun onCreate() {
        super.onCreate()
        CallManager.service = this
    }

    override fun onCallAdded(call: Call) {
        warmUpReact()
        CallManager.onCallAdded(this, call)
        // Outgoing calls open the UI immediately; incoming ones use the full-screen notification.
        if (call.state == Call.STATE_DIALING || call.state == Call.STATE_CONNECTING) {
            startActivity(
                Intent(this, InCallActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            )
        }
    }

    /**
     * Start loading the JavaScript engine the moment a call arrives, so the React Native call screen is
     * ready by the time the user opens it (instead of a black screen while JS boots from cold).
     */
    private fun warmUpReact() {
        runCatching {
            val rim = (application as ReactApplication).reactNativeHost.reactInstanceManager
            if (!rim.hasStartedCreatingInitialContext()) rim.createReactContextInBackground()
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
