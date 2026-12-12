package com.mysoftwares.dialer.call

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class CallActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            CallNotifier.ACTION_ANSWER -> CallManager.answer()
            CallNotifier.ACTION_HANGUP -> CallManager.hangUp()
        }
    }
}
