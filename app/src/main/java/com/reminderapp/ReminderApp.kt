package com.reminderapp

import android.app.Application
import com.reminderapp.engine.MidnightRolloverScheduler
import com.reminderapp.engine.NotificationHelper

class ReminderApp : Application() {
    override fun onCreate() {
        super.onCreate()
        NotificationHelper.ensureChannels(this)
        MidnightRolloverScheduler.scheduleNextMidnight(this)
    }
}
