package com.reminderapp.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.reminderapp.R
import com.reminderapp.data.entity.ReminderSource
import com.reminderapp.ui.QuickCaptureActivity

/**
 * 4x1 home screen quick capture pill widget launching [QuickCaptureActivity]
 * with optional slash-command pre-fill.
 */
class BeaconCaptureWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        for (appWidgetId in appWidgetIds) {
            updateWidget(context, appWidgetManager, appWidgetId)
        }
    }

    companion object {
        private const val REQUEST_CODE_MAIN = 3001
        private const val REQUEST_CODE_ALARM = 3002
        private const val REQUEST_CODE_NOTE = 3003

        /** Builds and pushes the [RemoteViews] layout for a single quick-capture widget instance. */
        fun updateWidget(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int
        ) {
            val views = RemoteViews(context.packageName, R.layout.widget_quick_capture)

            views.setOnClickPendingIntent(
                R.id.widget_capture_main,
                createCapturePendingIntent(context, REQUEST_CODE_MAIN, "")
            )
            views.setOnClickPendingIntent(
                R.id.widget_capture_alarm,
                createCapturePendingIntent(context, REQUEST_CODE_ALARM, "/alarm ")
            )
            views.setOnClickPendingIntent(
                R.id.widget_capture_note,
                createCapturePendingIntent(context, REQUEST_CODE_NOTE, "/note ")
            )

            appWidgetManager.updateAppWidget(appWidgetId, views)
        }

        private fun createCapturePendingIntent(
            context: Context,
            requestCode: Int,
            prefillText: String
        ): PendingIntent {
            val intent = Intent(context, QuickCaptureActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(QuickCaptureActivity.EXTRA_SOURCE, ReminderSource.QUICK_TILE.name)
                putExtra(QuickCaptureActivity.EXTRA_PREFILL_TEXT, prefillText)
            }
            return PendingIntent.getActivity(
                context,
                requestCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }
    }
}
