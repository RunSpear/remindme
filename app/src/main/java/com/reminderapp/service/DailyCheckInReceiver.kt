package com.reminderapp.service

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.RemoteInput
import androidx.core.content.ContextCompat
import com.reminderapp.R
import com.reminderapp.data.entity.ReminderSource
import com.reminderapp.engine.NotificationHelper
import com.reminderapp.parser.ReminderPipeline
import com.reminderapp.ui.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class DailyCheckInReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val appContext = context.applicationContext
        when (intent.action) {
            ACTION_DAILY_CHECKIN -> {
                showCheckInNotification(appContext)
                DailyCheckInScheduler.scheduleDailyCheckIn(appContext)
            }

            ACTION_CHECKIN_REPLY -> {
                val replyText = RemoteInput.getResultsFromIntent(intent)
                    ?.getCharSequence(KEY_CHECKIN_REPLY)
                    ?.toString()
                    ?.trim()

                val pendingResult = goAsync()
                CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                    try {
                        if (!replyText.isNullOrBlank()) {
                            val items = replyText.split(REPLY_SPLIT_REGEX)
                                .map { it.trim() }
                                .filter { it.isNotEmpty() }
                            for (item in items) {
                                ReminderPipeline.ingestText(
                                    context = appContext,
                                    rawText = item,
                                    source = ReminderSource.CHECKIN
                                )
                            }
                        }
                        NotificationManagerCompat.from(appContext).cancel(NOTIFICATION_ID)
                    } finally {
                        pendingResult.finish()
                    }
                }
            }
        }
    }

    private fun showCheckInNotification(context: Context) {
        NotificationHelper.ensureChannels(context)
        if (!hasPostNotificationPermission(context)) return

        val contentIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPendingIntent = PendingIntent.getActivity(
            context,
            REQUEST_CODE_CONTENT,
            contentIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val replyFlags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }
        val replyIntent = Intent(context, DailyCheckInReceiver::class.java).apply {
            action = ACTION_CHECKIN_REPLY
        }
        val replyPendingIntent = PendingIntent.getBroadcast(
            context,
            REQUEST_CODE_REPLY,
            replyIntent,
            replyFlags
        )

        val remoteInput = RemoteInput.Builder(KEY_CHECKIN_REPLY)
            .setLabel("Add reminder for tomorrow...")
            .build()

        val replyAction = NotificationCompat.Action.Builder(
            0,
            "Reply",
            replyPendingIntent
        )
            .addRemoteInput(remoteInput)
            .setAllowGeneratedReplies(true)
            .build()

        val notification = NotificationCompat.Builder(context, NotificationHelper.CHANNEL_REMINDERS)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Beacon · Daily Check-In")
            .setContentText("Anything to remember for tomorrow?")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(contentPendingIntent)
            .addAction(replyAction)
            .build()

        notifyChecked(context, NOTIFICATION_ID, notification)
    }

    private fun hasPostNotificationPermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    }

    @SuppressLint("MissingPermission")
    private fun notifyChecked(context: Context, notificationId: Int, notification: Notification) {
        NotificationManagerCompat.from(context).notify(notificationId, notification)
    }

    companion object {
        const val ACTION_DAILY_CHECKIN = "com.reminderapp.ACTION_DAILY_CHECKIN"
        const val ACTION_CHECKIN_REPLY = "com.reminderapp.ACTION_CHECKIN_REPLY"
        const val KEY_CHECKIN_REPLY = "key_checkin_reply"
        const val NOTIFICATION_ID = 900_001

        private const val REQUEST_CODE_CONTENT = 8002
        private const val REQUEST_CODE_REPLY = 8003
        private val REPLY_SPLIT_REGEX = Regex("[\\r\\n;]+")
    }
}
