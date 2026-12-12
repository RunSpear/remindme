package com.reminderapp.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import com.reminderapp.R
import com.reminderapp.data.AppDatabase
import com.reminderapp.data.entity.ReminderStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Coordinates home screen widget updates across all Beacon widget providers. */
object BeaconWidgetUpdater {

    /**
     * Thread-safe entrypoint for refreshing every placed Beacon capture and reminders widget
     * after reminder or space mutations.
     */
    fun refreshAll(context: Context) {
        val appContext = context.applicationContext
        val appWidgetManager = AppWidgetManager.getInstance(appContext) ?: return

        updateCaptureWidgets(appContext, appWidgetManager)

        val reminderIds = getReminderWidgetIds(appContext, appWidgetManager)
        if (reminderIds.isNotEmpty()) {
            CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                refreshReminderWidgetsInternal(appContext, appWidgetManager, reminderIds)
            }
        }
    }

    internal suspend fun refreshAllSuspend(context: Context) {
        val appContext = context.applicationContext
        val appWidgetManager = AppWidgetManager.getInstance(appContext) ?: return

        updateCaptureWidgets(appContext, appWidgetManager)

        val reminderIds = getReminderWidgetIds(appContext, appWidgetManager)
        if (reminderIds.isNotEmpty()) {
            refreshReminderWidgetsInternal(appContext, appWidgetManager, reminderIds)
        }
    }

    private fun updateCaptureWidgets(
        appContext: Context,
        appWidgetManager: AppWidgetManager
    ) {
        val captureIds = appWidgetManager.getAppWidgetIds(
            ComponentName(appContext, BeaconCaptureWidgetProvider::class.java)
        )
        for (id in captureIds) {
            BeaconCaptureWidgetProvider.updateWidget(appContext, appWidgetManager, id)
        }
    }

    private fun getReminderWidgetIds(
        appContext: Context,
        appWidgetManager: AppWidgetManager
    ): IntArray {
        return appWidgetManager.getAppWidgetIds(
            ComponentName(appContext, BeaconRemindersWidgetProvider::class.java)
        )
    }

    private suspend fun refreshReminderWidgetsInternal(
        appContext: Context,
        appWidgetManager: AppWidgetManager,
        reminderIds: IntArray
    ) {
        val pendingCount = runCatching {
            AppDatabase.getInstance(appContext)
                .reminderDao()
                .getByStatus(ReminderStatus.PENDING)
                .size
        }.getOrDefault(0)

        for (id in reminderIds) {
            BeaconRemindersWidgetProvider.updateWidget(
                context = appContext,
                appWidgetManager = appWidgetManager,
                appWidgetId = id,
                pendingCount = pendingCount
            )
        }
        appWidgetManager.notifyAppWidgetViewDataChanged(
            reminderIds,
            R.id.widget_reminders_list
        )
    }
}
