package com.reminderapp.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.widget.RemoteViews
import com.reminderapp.R
import com.reminderapp.data.AppDatabase
import com.reminderapp.data.ObsidianVaultManager
import com.reminderapp.data.entity.ReminderSource
import com.reminderapp.data.entity.ReminderStatus
import com.reminderapp.engine.AlarmScheduler
import com.reminderapp.engine.NotificationHelper
import com.reminderapp.ui.MainActivity
import com.reminderapp.ui.QuickCaptureActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * 4x2 home screen widget displaying upcoming pending reminders with inline done
 * actions and container deep-links.
 */
class BeaconRemindersWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val appContext = context.applicationContext
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val pendingCount = AppDatabase.getInstance(appContext)
                    .reminderDao()
                    .getByStatus(ReminderStatus.PENDING)
                    .size
                for (appWidgetId in appWidgetIds) {
                    updateWidget(appContext, appWidgetManager, appWidgetId, pendingCount)
                }
                appWidgetManager.notifyAppWidgetViewDataChanged(
                    appWidgetIds,
                    R.id.widget_reminders_list
                )
            } finally {
                pendingResult.finish()
            }
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == ACTION_WIDGET_ITEM_CLICK) {
            when (intent.getStringExtra(EXTRA_ITEM_ACTION)) {
                ITEM_ACTION_DONE -> {
                    val reminderId = intent.getLongExtra(EXTRA_REMINDER_ID, -1L)
                    if (reminderId > 0L) {
                        val appContext = context.applicationContext
                        val pendingResult = goAsync()
                        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                            try {
                                val reminderDao = AppDatabase.getInstance(appContext).reminderDao()
                                val reminder = reminderDao.getById(reminderId)
                                if (reminder != null && reminder.status != ReminderStatus.DONE) {
                                    reminderDao.update(reminder.copy(status = ReminderStatus.DONE))
                                }
                                AlarmScheduler.cancelReminder(appContext, reminderId)
                                NotificationHelper.cancelNotification(appContext, reminderId)
                                ObsidianVaultManager.syncBotRemindersIfEnabled(appContext)
                                BeaconWidgetUpdater.refreshAllSuspend(appContext)
                            } finally {
                                pendingResult.finish()
                            }
                        }
                    }
                }

                ITEM_ACTION_OPEN -> {
                    val containerId = intent.getLongExtra(
                        EXTRA_CONTAINER_ID,
                        AppDatabase.DEFAULT_CONTAINER_ID
                    ).takeIf { it > 0L } ?: AppDatabase.DEFAULT_CONTAINER_ID

                    val launchIntent = Intent(context, MainActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                        putExtra(MainActivity.EXTRA_OPEN_CONTAINER_ID, containerId)
                    }
                    context.startActivity(launchIntent)
                }
            }
            return
        }
        super.onReceive(context, intent)
    }

    companion object {
        const val ACTION_WIDGET_ITEM_CLICK = "com.reminderapp.widget.ACTION_WIDGET_ITEM_CLICK"
        const val EXTRA_ITEM_ACTION = "extra_item_action"
        const val ITEM_ACTION_DONE = "DONE"
        const val ITEM_ACTION_OPEN = "OPEN"
        const val EXTRA_REMINDER_ID = "extra_reminder_id"
        const val EXTRA_CONTAINER_ID = "extra_container_id"

        private const val REQUEST_CODE_HEADER_BASE = 4100
        private const val REQUEST_CODE_ADD_BASE = 4200
        private const val REQUEST_CODE_TEMPLATE_BASE = 4300

        /** Formats the live subtitle shown beneath the Beacon widget header. */
        fun formatHeaderSubtitle(pendingCount: Int): String {
            return if (pendingCount <= 0) "All clear" else "$pendingCount upcoming"
        }

        /** Rebuilds and pushes the [RemoteViews] card for a single reminders widget instance. */
        fun updateWidget(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int,
            pendingCount: Int
        ) {
            val views = RemoteViews(context.packageName, R.layout.widget_reminders_card)
            views.setTextViewText(
                R.id.widget_reminders_subtitle,
                formatHeaderSubtitle(pendingCount)
            )

            val mainIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val headerPendingIntent = PendingIntent.getActivity(
                context,
                REQUEST_CODE_HEADER_BASE + appWidgetId,
                mainIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_reminders_header, headerPendingIntent)

            val addIntent = Intent(context, QuickCaptureActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(QuickCaptureActivity.EXTRA_SOURCE, ReminderSource.QUICK_TILE.name)
                putExtra(QuickCaptureActivity.EXTRA_PREFILL_TEXT, "")
            }
            val addPendingIntent = PendingIntent.getActivity(
                context,
                REQUEST_CODE_ADD_BASE + appWidgetId,
                addIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_reminders_add, addPendingIntent)

            val serviceIntent = Intent(context, BeaconRemindersRemoteViewsService::class.java).apply {
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
                data = Uri.parse(toUri(Intent.URI_INTENT_SCHEME))
            }
            @Suppress("DEPRECATION")
            views.setRemoteAdapter(R.id.widget_reminders_list, serviceIntent)
            views.setEmptyView(R.id.widget_reminders_list, R.id.widget_reminders_empty)

            val templateIntent = Intent(context, BeaconRemindersWidgetProvider::class.java).apply {
                action = ACTION_WIDGET_ITEM_CLICK
            }
            val templateFlags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
            } else {
                PendingIntent.FLAG_UPDATE_CURRENT
            }
            val templatePendingIntent = PendingIntent.getBroadcast(
                context,
                REQUEST_CODE_TEMPLATE_BASE + appWidgetId,
                templateIntent,
                templateFlags
            )
            views.setPendingIntentTemplate(R.id.widget_reminders_list, templatePendingIntent)

            appWidgetManager.updateAppWidget(appWidgetId, views)
        }
    }
}
