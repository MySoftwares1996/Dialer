package com.mysoftwares.dialer

import android.app.Application
import com.mysoftwares.dialer.update.UpdateScheduler

class DialerApp : Application() {
    override fun onCreate() {
        super.onCreate()
        UpdateScheduler.schedule(this)
    }
}
