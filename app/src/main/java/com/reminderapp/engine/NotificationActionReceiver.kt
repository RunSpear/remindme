package com.reminderapp.engine

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.RemoteInput
import com.reminderapp.data.AppDatabase
import com.reminderapp.data.ObsidianVaultManager
import com.reminderapp.data.entity.ChatMessageEntity
import com.reminderapp.data.entity.MessageType
import com.reminderapp.data.entity.ParseStatus
import com.reminderapp.data.entity.ReminderStatus
import com.reminderapp.parser.OfflineFastParser
import com.reminderapp.widget.BeaconWidgetUpdater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

class NotificationActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val reminderId = intent.getLongExtra(EXTRA_REMINDER_ID, -1L)
        if (reminderId <= 0L) return

        val replyText = if (action == ACTION_REPLY) {
            RemoteInput.getResultsFromIntent(intent)
                ?.getCharSequence(NotificationHelper.KEY_TEXT_REPLY)
                ?.toString()
                ?.trim()
        } else {
            null
        }

        val appContext = context.applicationContext
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val db = AppDatabase.getInstance(appContext)
                val reminderDao = db.reminderDao()
                val chatMessageDao = db.chatMessageDao()
                val reminder = reminderDao.getById(reminderId)

                when (action) {
                    ACTION_DONE -> {
                        if (reminder != null && reminder.status != ReminderStatus.DONE) {
                            reminderDao.update(reminder.copy(status = ReminderStatus.DONE))
                            ObsidianVaultManager.syncBotRemindersIfEnabled(appContext)
                        }
                        AlarmScheduler.cancelReminder(appContext, reminderId)
                        NotificationHelper.cancelNotification(appContext, reminderId)
                        BeaconWidgetUpdater.refreshAll(appContext)
                    }

                    ACTION_SNOOZE -> {
                        if (reminder == null) {
                            NotificationHelper.cancelNotification(appContext, reminderId)
                            return@launch
                        }
                        val snoozeTriggerAtMs = System.currentTimeMillis() + SNOOZE_DURATION_MS
                        val snoozed = reminder.copy(
                            triggerAtMs = snoozeTriggerAtMs,
                            status = ReminderStatus.SNOOZED
                        )
                        reminderDao.update(snoozed)
                        AlarmScheduler.scheduleReminder(appContext, snoozed)
                        NotificationHelper.cancelNotification(appContext, reminderId)
                        ObsidianVaultManager.syncBotRemindersIfEnabled(appContext)
                        BeaconWidgetUpdater.refreshAll(appContext)
                    }

                    ACTION_REPLY -> {
                        if (reminder == null) {
                            NotificationHelper.cancelNotification(appContext, reminderId)
                            return@launch
                        }
                        if (replyText.isNullOrBlank()) {
                            NotificationHelper.showReplyErrorNotification(appContext, reminder)
                            return@launch
                        }

                        val nowMs = System.currentTimeMillis()
                        val parsed = OfflineFastParser.parse(replyText, nowMs)
                            ?: OfflineFastParser.parse("task $replyText", nowMs)

                        if (parsed != null) {
                            val updated = reminder.copy(
                                triggerAtMs = parsed.triggerAtMs,
                                status = ReminderStatus.PENDING,
                                isUrgentNag = reminder.isUrgentNag || parsed.isUrgent
                            )
                            reminderDao.update(updated)
                            AlarmScheduler.scheduleReminder(appContext, updated)
                            NotificationHelper.cancelNotification(appContext, reminderId)
                            ObsidianVaultManager.syncBotRemindersIfEnabled(appContext)
                            BeaconWidgetUpdater.refreshAll(appContext)

                            val formattedDateTime = Instant.ofEpochMilli(updated.triggerAtMs)
                                .atZone(ZoneId.systemDefault())
                                .format(CONFIRMATION_FORMATTER)
                            chatMessageDao.insert(
                                ChatMessageEntity(
                                    text = "Rescheduled \"${updated.title}\" for $formattedDateTime",
                                    isFromUser = false,
                                    timestampMs = System.currentTimeMillis(),
                                    linkedReminderId = updated.id,
                                    parseStatus = ParseStatus.PARSED,
                                    messageType = MessageType.BOT_CONFIRMATION,
                                    sourceLabel = "Local · Regex"
                                )
                            )
                        } else {
                            NotificationHelper.showReplyErrorNotification(appContext, reminder)
                        }
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val ACTION_DONE = "com.reminderapp.ACTION_DONE"
        const val ACTION_SNOOZE = "com.reminderapp.ACTION_SNOOZE"
        const val ACTION_REPLY = "com.reminderapp.ACTION_REPLY"
        const val EXTRA_REMINDER_ID = "extra_reminder_id"

        private const val SNOOZE_DURATION_MS = 15L * 60_000L
        private val CONFIRMATION_FORMATTER: DateTimeFormatter =
            DateTimeFormatter.ofPattern("EEE, MMM d 'at' h:mm a", Locale.getDefault())
    }
}
