package com.reminderapp.service

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.reminderapp.data.SettingsStore
import com.reminderapp.engine.AlarmScheduler
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId

object DailyCheckInScheduler {

    private const val REQUEST_CODE_DAILY_CHECKIN = 8001

    fun scheduleDailyCheckIn(context: Context) {
        val appContext = context.applicationContext
        val settings = SettingsStore(appContext)
        if (!settings.dailyCheckInEnabled) {
            cancelDailyCheckIn(appContext)
            return
        }

        val triggerAtMs = computeNextCheckInMs(
            hour = settings.dailyCheckInHour,
            minute = settings.dailyCheckInMinute
        )
        val pendingIntent = buildCheckInPendingIntent(
            context = appContext,
            flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        ) ?: return

        val alarmManager = appContext.getSystemService(AlarmManager::class.java) ?: return
        if (AlarmScheduler.canScheduleExactAlarms(appContext)) {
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

    fun cancelDailyCheckIn(context: Context) {
        val appContext = context.applicationContext
        val alarmManager = appContext.getSystemService(AlarmManager::class.java)
        val existing = buildCheckInPendingIntent(
            context = appContext,
            flags = PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (existing != null) {
            alarmManager?.cancel(existing)
            existing.cancel()
        }
    }

    fun computeNextCheckInMs(
        hour: Int,
        minute: Int,
        nowMs: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Long {
        val targetTime = LocalTime.of(hour.coerceIn(0, 23), minute.coerceIn(0, 59))
        val nowZdt = Instant.ofEpochMilli(nowMs).atZone(zoneId)
        val todayTarget = nowZdt.toLocalDate().atTime(targetTime).atZone(zoneId)
        val nextZdt = if (todayTarget.toInstant().toEpochMilli() > nowMs) {
            todayTarget
        } else {
            nowZdt.toLocalDate().plusDays(1).atTime(targetTime).atZone(zoneId)
        }
        return nextZdt.toInstant().toEpochMilli()
    }

    private fun buildCheckInPendingIntent(context: Context, flags: Int): PendingIntent? {
        val intent = Intent(context, DailyCheckInReceiver::class.java).apply {
            action = DailyCheckInReceiver.ACTION_DAILY_CHECKIN
        }
        return PendingIntent.getBroadcast(
            context,
            REQUEST_CODE_DAILY_CHECKIN,
            intent,
            flags
        )
    }
}
