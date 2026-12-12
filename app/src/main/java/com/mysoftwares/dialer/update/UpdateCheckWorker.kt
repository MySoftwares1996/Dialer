package com.mysoftwares.dialer.update

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.mysoftwares.dialer.MainActivity
import com.mysoftwares.dialer.R
import com.mysoftwares.dialer.data.AppPrefs

/** Daily background check; posts a notification when a newer release exists. */
class UpdateCheckWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val info = try {
            UpdateManager(applicationContext).check()
        } catch (e: Exception) {
            return Result.retry()
        } ?: return Result.success()
        // The user chose "Skip this version": stay quiet (a manual check still offers it).
        if (AppPrefs.skippedVersion(applicationContext) == info.version) return Result.success()

        val nm = applicationContext.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, "App updates", NotificationManager.IMPORTANCE_LOW))
        val open = PendingIntent.getActivity(
            applicationContext, 0,
            Intent(applicationContext, MainActivity::class.java)
                .putExtra(MainActivity.EXTRA_TAB, MainActivity.TAB_SETTINGS)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        nm.notify(
            NOTIF_ID,
            NotificationCompat.Builder(applicationContext, CHANNEL)
                .setSmallIcon(R.drawable.ic_stat_call)
                .setContentTitle("Dialer ${info.version} is available")
                .setContentText("Tap to update")
                .setContentIntent(open)
                .setAutoCancel(true)
                .build(),
        )
        return Result.success()
    }

    companion object {
        const val CHANNEL = "updates"
        const val NOTIF_ID = 42
        const val WORK_NAME = "update-check"
    }
}
