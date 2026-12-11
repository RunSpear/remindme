package com.reminderapp

import android.app.Application
import com.reminderapp.engine.MidnightRolloverScheduler
import com.reminderapp.engine.NotificationHelper
import com.reminderapp.service.DailyCheckInScheduler

class ReminderApp : Application() {
    override fun onCreate() {
        super.onCreate()
        NotificationHelper.ensureChannels(this)
        MidnightRolloverScheduler.scheduleNextMidnight(this)
        DailyCheckInScheduler.scheduleDailyCheckIn(this)
    }
}
