package com.reminderapp.engine

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.reminderapp.data.AppDatabase
import com.reminderapp.data.entity.ReminderStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class AlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val reminderId = intent.getLongExtra(EXTRA_REMINDER_ID, -1L)
        if (reminderId <= 0L) return
        val isNag = intent.getBooleanExtra(EXTRA_IS_NAG, false)

        val appContext = context.applicationContext
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val reminderDao = AppDatabase.getInstance(appContext).reminderDao()
                val existing = reminderDao.getById(reminderId)
                if (existing == null || existing.status == ReminderStatus.DONE) {
                    AlarmScheduler.cancelReminder(appContext, reminderId)
                    return@launch
                }

                val activeReminder = if (existing.status == ReminderStatus.SNOOZED) {
                    existing.copy(status = ReminderStatus.PENDING).also { reminderDao.update(it) }
                } else {
                    existing
                }

                NotificationHelper.showReminderNotification(
                    context = appContext,
                    reminder = activeReminder,
                    isNagPing = isNag
                )

                if (activeReminder.isUrgentNag) {
                    AlarmScheduler.scheduleNagPing(appContext, activeReminder.id, 15L)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val EXTRA_REMINDER_ID = "extra_reminder_id"
        const val EXTRA_IS_NAG = "extra_is_nag"
    }
}
