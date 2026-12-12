package com.mysoftwares.dialer.update

import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.mysoftwares.dialer.data.AppPrefs

/** "Skip" on the update notification: remember the version and dismiss. */
class SkipUpdateReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        intent.getStringExtra(EXTRA_VERSION)?.let { AppPrefs.setSkippedVersion(context, it) }
        context.getSystemService(NotificationManager::class.java).cancel(UpdateCheckWorker.NOTIF_ID)
    }

    companion object { const val EXTRA_VERSION = "version" }
}
