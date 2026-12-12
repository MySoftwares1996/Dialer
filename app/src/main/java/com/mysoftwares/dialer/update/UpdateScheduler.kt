package com.mysoftwares.dialer.update

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.mysoftwares.dialer.data.AppPrefs
import java.util.concurrent.TimeUnit

/** (Re)schedules the daily update check according to the user's settings. */
object UpdateScheduler {
    fun schedule(ctx: Context) {
        val wm = WorkManager.getInstance(ctx)
        if (!AppPrefs.autoUpdate(ctx)) {
            wm.cancelUniqueWork(UpdateCheckWorker.WORK_NAME)
            return
        }
        val network = if (AppPrefs.updateOnMobile(ctx)) NetworkType.CONNECTED else NetworkType.UNMETERED
        val request = PeriodicWorkRequestBuilder<UpdateCheckWorker>(1, TimeUnit.DAYS)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(network).build())
            .build()
        wm.enqueueUniquePeriodicWork(UpdateCheckWorker.WORK_NAME, ExistingPeriodicWorkPolicy.UPDATE, request)
    }
}
