package com.mysoftwares.dialer

import android.app.Application
import com.mysoftwares.dialer.data.AppPrefs
import com.mysoftwares.dialer.diag.CrashLog
import com.mysoftwares.dialer.recording.RecordingRetention
import com.mysoftwares.dialer.ui.ThemeState
import com.mysoftwares.dialer.update.UpdateScheduler

class DialerApp : Application() {
    override fun onCreate() {
        super.onCreate()
        CrashLog.install(this)
        ThemeState.mode = AppPrefs.themeMode(this)
        UpdateScheduler.schedule(this)
        Thread { RecordingRetention.purge(this) }.start()
    }
}
