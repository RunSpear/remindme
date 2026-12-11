package com.reminderapp.engine

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.reminderapp.data.AppDatabase
import com.reminderapp.data.entity.ReminderEntity
import com.reminderapp.data.entity.ReminderStatus

object AlarmScheduler {

    private const val ACTION_PRIMARY_ALARM = "com.reminderapp.ALARM_PRIMARY"
    private const val ACTION_NAG_ALARM = "com.reminderapp.ALARM_NAG"

    fun canScheduleExactAlarms(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return false
        return alarmManager.canScheduleExactAlarms()
    }

    fun scheduleReminder(context: Context, reminder: ReminderEntity) {
        cancelReminder(context, reminder.id)
        if (reminder.status != ReminderStatus.PENDING &&
            reminder.status != ReminderStatus.SNOOZED
        ) {
            return
        }

        val pendingIntent = buildAlarmPendingIntent(
            context = context,
            reminderId = reminder.id,
            isNag = false,
            flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        ) ?: return

        scheduleAlarmAt(context, reminder.triggerAtMs, pendingIntent)
    }

    fun scheduleNagPing(context: Context, reminderId: Long, delayMinutes: Long = 15L) {
        val triggerAtMs = System.currentTimeMillis() + delayMinutes * 60_000L
        val pendingIntent = buildAlarmPendingIntent(
            context = context,
            reminderId = reminderId,
            isNag = true,
            flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        ) ?: return

        scheduleAlarmAt(context, triggerAtMs, pendingIntent)
    }

    fun cancelReminder(context: Context, reminderId: Long) {
        val alarmManager = context.getSystemService(AlarmManager::class.java)
        listOf(false, true).forEach { isNag ->
            val existing = buildAlarmPendingIntent(
                context = context,
                reminderId = reminderId,
                isNag = isNag,
                flags = PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
            )
            if (existing != null) {
                alarmManager?.cancel(existing)
                existing.cancel()
            }
        }
    }

    suspend fun rescheduleAllPending(context: Context) {
        val dao = AppDatabase.getInstance(context).reminderDao()
        val active = dao.getByStatus(ReminderStatus.PENDING) + dao.getByStatus(ReminderStatus.SNOOZED)
        for (reminder in active) {
            scheduleReminder(context, reminder)
        }
    }

    private fun scheduleAlarmAt(
        context: Context,
        triggerAtMs: Long,
        pendingIntent: PendingIntent
    ) {
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
        if (canScheduleExactAlarms(context)) {
            try {
                alarmManager.setExactAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerAtMs,
                    pendingIntent
                )
                return
            } catch (_: SecurityException) {
                // Fall back to inexact alarm if exact alarm permission was revoked mid-flight.
            }
        }
        alarmManager.setAndAllowWhileIdle(
            AlarmManager.RTC_WAKEUP,
            triggerAtMs,
            pendingIntent
        )
    }

    private fun buildAlarmPendingIntent(
        context: Context,
        reminderId: Long,
        isNag: Boolean,
        flags: Int
    ): PendingIntent? {
        val intent = Intent(context, AlarmReceiver::class.java).apply {
            action = if (isNag) ACTION_NAG_ALARM else ACTION_PRIMARY_ALARM
            putExtra(AlarmReceiver.EXTRA_REMINDER_ID, reminderId)
            putExtra(AlarmReceiver.EXTRA_IS_NAG, isNag)
        }
        return PendingIntent.getBroadcast(
            context,
            alarmRequestCode(reminderId, isNag),
            intent,
            flags
        )
    }

    private fun alarmRequestCode(reminderId: Long, isNag: Boolean): Int {
        val base = (reminderId and 0x1FFFFFFFL).toInt() shl 1
        return if (isNag) base or 1 else base
    }
}
