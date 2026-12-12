package com.reminderapp.engine

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.provider.AlarmClock
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.ArrayList
import java.util.Calendar
import java.util.Locale

data class AlarmLaunchResult(
    val usedSystemClock: Boolean,
    val timeLabel: String,
    val label: String,
    val fallbackReason: String? = null
)

object AlarmLauncher {

    private const val TWENTY_FOUR_HOURS_MS = 24L * 60L * 60L * 1000L
    private val ALARM_TIME_FORMATTER: DateTimeFormatter =
        DateTimeFormatter.ofPattern("h:mm a", Locale.getDefault())

    fun isWithin24Hours(
        triggerAtMs: Long,
        nowMs: Long = System.currentTimeMillis()
    ): Boolean {
        val delta = triggerAtMs - nowMs
        return delta in 0L..TWENTY_FOUR_HOURS_MS
    }

    fun computeNextAlarmTriggerMs(
        hour: Int,
        minute: Int,
        nowMs: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Long {
        val safeHour = hour.coerceIn(0, 23)
        val safeMinute = minute.coerceIn(0, 59)
        val nowZdt = Instant.ofEpochMilli(nowMs).atZone(zoneId)
        val candidate = nowZdt.toLocalDate().atTime(safeHour, safeMinute).atZone(zoneId)
        val nextZdt = if (candidate.isAfter(nowZdt)) candidate else candidate.plusDays(1)
        return nextZdt.toInstant().toEpochMilli()
    }

    fun formatAlarmTime(hour: Int, minute: Int): String {
        val safeHour = hour.coerceIn(0, 23)
        val safeMinute = minute.coerceIn(0, 59)
        return LocalTime.of(safeHour, safeMinute).format(ALARM_TIME_FORMATTER)
    }

    fun launchSystemAlarm(
        context: Context,
        hour: Int,
        minute: Int,
        label: String,
        daysOfWeek: List<Int> = emptyList()
    ): AlarmLaunchResult {
        val safeHour = hour.coerceIn(0, 23)
        val safeMinute = minute.coerceIn(0, 59)
        val cleanLabel = label.trim().ifEmpty { "Alarm" }
        val timeLabel = formatAlarmTime(safeHour, safeMinute)

        val validDays = daysOfWeek
            .filter { it in Calendar.SUNDAY..Calendar.SATURDAY }
            .distinct()

        val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
            putExtra(AlarmClock.EXTRA_HOUR, safeHour)
            putExtra(AlarmClock.EXTRA_MINUTES, safeMinute)
            putExtra(AlarmClock.EXTRA_MESSAGE, cleanLabel)
            putExtra(AlarmClock.EXTRA_SKIP_UI, true)
            if (validDays.isNotEmpty()) {
                putIntegerArrayListExtra(AlarmClock.EXTRA_DAYS, ArrayList(validDays))
            }
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

        return try {
            context.startActivity(intent)
            AlarmLaunchResult(
                usedSystemClock = true,
                timeLabel = timeLabel,
                label = cleanLabel
            )
        } catch (_: ActivityNotFoundException) {
            AlarmLaunchResult(
                usedSystemClock = false,
                timeLabel = timeLabel,
                label = cleanLabel,
                fallbackReason = "No Clock app was available to handle system alarms."
            )
        } catch (_: SecurityException) {
            AlarmLaunchResult(
                usedSystemClock = false,
                timeLabel = timeLabel,
                label = cleanLabel,
                fallbackReason = "System alarm permission was denied."
            )
        } catch (_: Exception) {
            AlarmLaunchResult(
                usedSystemClock = false,
                timeLabel = timeLabel,
                label = cleanLabel,
                fallbackReason = "Could not open Clock app for system alarm."
            )
        }
    }
}
