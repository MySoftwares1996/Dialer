package com.mysoftwares.dialer.update

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.IntentCompat
import com.mysoftwares.dialer.R
import com.mysoftwares.dialer.data.AppPrefs

/** Receives PackageInstaller results; shows the system confirm dialog when Android requires it. */
class InstallResultReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, -1)
        when (status) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                IntentCompat.getParcelableExtra(intent, Intent.EXTRA_INTENT, Intent::class.java)?.let {
                    context.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
            }
            PackageInstaller.STATUS_SUCCESS -> {
                Log.i(TAG, "Update installed")
                AppPrefs.setLastUpdateError(context, null)
            }
            else -> {
                val msg = InstallFailure.message(status, intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE))
                Log.w(TAG, "Update failed: $status $msg")
                AppPrefs.setLastUpdateError(context, msg)
                notifyFailure(context, msg)
            }
        }
    }

    private fun notifyFailure(context: Context, msg: String) {
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(UpdateCheckWorker.CHANNEL, context.getString(R.string.updates_channel), NotificationManager.IMPORTANCE_LOW))
        runCatching {
            nm.notify(
                UpdateCheckWorker.NOTIF_ID + 1,
                NotificationCompat.Builder(context, UpdateCheckWorker.CHANNEL)
                    .setSmallIcon(R.drawable.ic_stat_call)
                    .setContentTitle(context.getString(R.string.update_failed))
                    .setContentText(msg)
                    .setStyle(NotificationCompat.BigTextStyle().bigText(msg))
                    .setAutoCancel(true)
                    .build(),
            )
        }
    }

    private companion object { const val TAG = "InstallResult" }
}
