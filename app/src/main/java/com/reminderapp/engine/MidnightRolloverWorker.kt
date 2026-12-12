package com.reminderapp.engine

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.reminderapp.data.AppDatabase
import com.reminderapp.data.ObsidianVaultManager
import com.reminderapp.data.entity.ReminderEntity
import com.reminderapp.data.entity.ReminderStatus
import com.reminderapp.widget.BeaconWidgetUpdater
import java.time.Duration
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit

object MidnightRolloverScheduler {

    private const val WORK_NAME = "midnight_rollover_work"

    fun scheduleNextMidnight(context: Context) {
        val now = ZonedDateTime.now()
        val delayMs = computeDelayToNextRolloverMs(now)
        val request = OneTimeWorkRequestBuilder<MidnightRolloverWorker>()
            .setInitialDelay(delayMs, TimeUnit.MILLISECONDS)
            .build()

        WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
            WORK_NAME,
            ExistingWorkPolicy.REPLACE,
            request
        )
    }

    internal fun computeDelayToNextRolloverMs(now: ZonedDateTime): Long {
        val todayRun = now.toLocalDate().atTime(0, 5).atZone(now.zone)
        val nextRun = if (now.isBefore(todayRun)) {
            todayRun
        } else {
            now.toLocalDate().plusDays(1).atTime(0, 5).atZone(now.zone)
        }
        return Duration.between(now, nextRun).toMillis().coerceAtLeast(1_000L)
    }
}

fun computeRolledOverReminder(
    reminder: ReminderEntity,
    today: LocalDate,
    zoneId: ZoneId
): ReminderEntity? {
    if (reminder.status == ReminderStatus.DONE) return null

    val startOfTodayMs = today.atStartOfDay(zoneId).toInstant().toEpochMilli()
    if (reminder.triggerAtMs >= startOfTodayMs) return null

    val nineAmTodayMs = today.atTime(9, 0).atZone(zoneId).toInstant().toEpochMilli()
    return reminder.copy(
        triggerAtMs = nineAmTodayMs,
        status = ReminderStatus.PENDING,
        rolloverCount = reminder.rolloverCount + 1
    )
}

class MidnightRolloverWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val dao = AppDatabase.getInstance(applicationContext).reminderDao()
        val today = LocalDate.now()
        val zoneId = ZoneId.systemDefault()

        val activeReminders =
            dao.getByStatus(ReminderStatus.PENDING) + dao.getByStatus(ReminderStatus.SNOOZED)
        var anyRolled = false
        for (reminder in activeReminders) {
            val rolledOver = computeRolledOverReminder(reminder, today, zoneId)
            if (rolledOver != null) {
                dao.update(rolledOver)
                AlarmScheduler.scheduleReminder(applicationContext, rolledOver)
                anyRolled = true
            }
        }
        if (anyRolled) {
            ObsidianVaultManager.syncBotRemindersIfEnabled(applicationContext)
            BeaconWidgetUpdater.refreshAll(applicationContext)
        }

        MidnightRolloverScheduler.scheduleNextMidnight(applicationContext)
        return Result.success()
    }
}
