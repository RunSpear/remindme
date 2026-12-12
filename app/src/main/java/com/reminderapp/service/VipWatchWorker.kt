package com.reminderapp.service

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.reminderapp.data.AppDatabase
import com.reminderapp.data.ObsidianVaultManager
import com.reminderapp.data.entity.ChatMessageEntity
import com.reminderapp.data.entity.MessageType
import com.reminderapp.data.entity.ParseStatus
import com.reminderapp.data.entity.ReminderEntity
import com.reminderapp.data.entity.ReminderSource
import com.reminderapp.data.entity.ReminderStatus
import com.reminderapp.engine.NotificationHelper
import com.reminderapp.widget.BeaconWidgetUpdater
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class VipWatchWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val sbnKey = inputData.getString(KEY_SBN_KEY)?.takeIf { it.isNotBlank() }
            ?: return@withContext Result.success()
        val contactName = inputData.getString(KEY_CONTACT_NAME)?.trim()?.takeIf { it.isNotEmpty() }
            ?: return@withContext Result.success()

        if (!VipNotificationListenerService.isNotificationStillActive(sbnKey)) {
            return@withContext Result.success()
        }

        VipNotificationListenerService.markNotificationHandled(sbnKey)

        val nowMs = System.currentTimeMillis()
        val reminder = ReminderEntity(
            title = "Reply to $contactName",
            triggerAtMs = nowMs,
            createdAtMs = nowMs,
            status = ReminderStatus.PENDING,
            isUrgentNag = false,
            rolloverCount = 0,
            source = ReminderSource.VIP_WATCH
        )

        val db = AppDatabase.getInstance(applicationContext)
        val reminderId = db.reminderDao().insert(reminder)
        val savedReminder = reminder.copy(id = reminderId)

        db.chatMessageDao().insert(
            ChatMessageEntity(
                text = "VIP Watch: ${savedReminder.title}",
                isFromUser = false,
                timestampMs = nowMs,
                linkedReminderId = reminderId,
                parseStatus = ParseStatus.PARSED,
                messageType = MessageType.BOT_CONFIRMATION,
                sourceLabel = "Local"
            )
        )

        NotificationHelper.showReminderNotification(applicationContext, savedReminder)
        ObsidianVaultManager.syncBotRemindersIfEnabled(applicationContext)
        BeaconWidgetUpdater.refreshAll(applicationContext)
        Result.success()
    }

    companion object {
        const val KEY_SBN_KEY = "key_sbn_key"
        const val KEY_CONTACT_NAME = "key_contact_name"
    }
}
