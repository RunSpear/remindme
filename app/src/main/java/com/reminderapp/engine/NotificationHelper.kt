package com.reminderapp.engine

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.RemoteInput
import androidx.core.content.ContextCompat
import com.reminderapp.R
import com.reminderapp.data.entity.ReminderEntity
import com.reminderapp.ui.MainActivity
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

object NotificationHelper {

    const val CHANNEL_REMINDERS = "reminders_standard"
    const val CHANNEL_URGENT = "reminders_urgent"
    const val KEY_TEXT_REPLY = "key_text_reply"

    private const val SLOT_CONTENT = 0
    private const val SLOT_DONE = 1
    private const val SLOT_SNOOZE = 2
    private const val SLOT_REPLY = 3

    private val TIME_FORMATTER: DateTimeFormatter =
        DateTimeFormatter.ofPattern("h:mm a", Locale.getDefault())

    fun ensureChannels(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return

        val standardChannel = NotificationChannel(
            CHANNEL_REMINDERS,
            "Beacon Reminders",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Scheduled Beacon reminder notifications"
            setShowBadge(true)
        }

        val urgentChannel = NotificationChannel(
            CHANNEL_URGENT,
            "Beacon Urgent",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Urgent Beacon reminders with follow-up pings"
            enableVibration(true)
            vibrationPattern = longArrayOf(0L, 300L, 150L, 300L)
            setShowBadge(true)
        }

        manager.createNotificationChannel(standardChannel)
        manager.createNotificationChannel(urgentChannel)
    }

    fun showReminderNotification(
        context: Context,
        reminder: ReminderEntity,
        isNagPing: Boolean = false
    ) {
        val formattedTime = Instant.ofEpochMilli(reminder.triggerAtMs)
            .atZone(ZoneId.systemDefault())
            .format(TIME_FORMATTER)

        val contentText = when {
            isNagPing -> "Urgent reminder · still pending ($formattedTime)"
            reminder.isUrgentNag -> "Urgent · $formattedTime"
            else -> "Scheduled for $formattedTime"
        }

        postReminderNotification(
            context = context,
            reminder = reminder,
            channelId = if (reminder.isUrgentNag || isNagPing) CHANNEL_URGENT else CHANNEL_REMINDERS,
            contentText = contentText
        )
    }

    internal fun showReplyErrorNotification(
        context: Context,
        reminder: ReminderEntity,
        feedbackText: String = "Couldn't parse a time. Try 'tomorrow 5pm' or 'in 30m'."
    ) {
        postReminderNotification(
            context = context,
            reminder = reminder,
            channelId = if (reminder.isUrgentNag) CHANNEL_URGENT else CHANNEL_REMINDERS,
            contentText = feedbackText
        )
    }

    fun cancelNotification(context: Context, reminderId: Long) {
        NotificationManagerCompat.from(context).cancel(reminderId.toInt())
    }

    private fun postReminderNotification(
        context: Context,
        reminder: ReminderEntity,
        channelId: String,
        contentText: String
    ) {
        ensureChannels(context)
        if (!hasPostNotificationPermission(context)) return

        val contentIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPendingIntent = PendingIntent.getActivity(
            context,
            requestCode(reminder.id, SLOT_CONTENT),
            contentIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val donePendingIntent = buildActionPendingIntent(
            context = context,
            reminderId = reminder.id,
            action = NotificationActionReceiver.ACTION_DONE,
            slot = SLOT_DONE,
            flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val snoozePendingIntent = buildActionPendingIntent(
            context = context,
            reminderId = reminder.id,
            action = NotificationActionReceiver.ACTION_SNOOZE,
            slot = SLOT_SNOOZE,
            flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val replyFlags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }
        val replyPendingIntent = buildActionPendingIntent(
            context = context,
            reminderId = reminder.id,
            action = NotificationActionReceiver.ACTION_REPLY,
            slot = SLOT_REPLY,
            flags = replyFlags
        )

        val remoteInput = RemoteInput.Builder(KEY_TEXT_REPLY)
            .setLabel("Reschedule (e.g. tomorrow 5pm)")
            .build()

        val replyAction = NotificationCompat.Action.Builder(
            0,
            "Reply",
            replyPendingIntent
        )
            .addRemoteInput(remoteInput)
            .setAllowGeneratedReplies(true)
            .build()

        val publicBuilder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Beacon")
            .setContentText("Scheduled reminder")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .setContentIntent(contentPendingIntent)

        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(reminder.title)
            .setContentText(contentText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(contentText))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(publicBuilder.build())
            .setAutoCancel(true)
            .setContentIntent(contentPendingIntent)
            .addAction(0, "Done", donePendingIntent)
            .addAction(0, "Snooze 15m", snoozePendingIntent)
            .addAction(replyAction)
            .build()

        notifyChecked(context, reminder.id.toInt(), notification)
    }

    private fun buildActionPendingIntent(
        context: Context,
        reminderId: Long,
        action: String,
        slot: Int,
        flags: Int
    ): PendingIntent {
        val intent = Intent(context, NotificationActionReceiver::class.java).apply {
            this.action = action
            putExtra(NotificationActionReceiver.EXTRA_REMINDER_ID, reminderId)
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode(reminderId, slot),
            intent,
            flags
        )
    }

    private fun requestCode(reminderId: Long, slot: Int): Int =
        ((reminderId and 0x0FFFFFFFL).toInt() shl 3) or (slot and 0x7)

    private fun hasPostNotificationPermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    }

    @SuppressLint("MissingPermission")
    private fun notifyChecked(
        context: Context,
        notificationId: Int,
        notification: android.app.Notification
    ) {
        NotificationManagerCompat.from(context).notify(notificationId, notification)
    }
}
