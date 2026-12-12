package com.reminderapp.widget

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Binder
import android.widget.RemoteViews
import android.widget.RemoteViewsService
import com.reminderapp.R
import com.reminderapp.data.AppDatabase
import com.reminderapp.data.entity.ChatContainerEntity
import com.reminderapp.data.entity.ReminderEntity
import com.reminderapp.data.entity.ReminderStatus
import kotlinx.coroutines.runBlocking
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val WIDGET_TIME_FORMATTER: DateTimeFormatter =
    DateTimeFormatter.ofPattern("h:mm a", Locale.getDefault())

private val WIDGET_DATE_TIME_FORMATTER: DateTimeFormatter =
    DateTimeFormatter.ofPattern("MMM d, h:mm a", Locale.getDefault())

/** Maps a space theme key to its matching light or dark ARGB accent color int. */
fun containerAccentColorInt(themeKey: String?, isDark: Boolean): Int {
    return when (themeKey?.trim()?.uppercase(Locale.ROOT)) {
        "CORAL" -> if (isDark) 0xFFFF98A3.toInt() else 0xFFC83A4E.toInt()
        "MINT" -> if (isDark) 0xFF67D8AC.toInt() else 0xFF0A855C.toInt()
        "VIOLET" -> if (isDark) 0xFFBEB0FF.toInt() else 0xFF5E3EE6.toInt()
        "AMBER" -> if (isDark) 0xFFFFBA6B.toInt() else 0xFFB55606.toInt()
        else -> if (isDark) 0xFF8EB2FF.toInt() else 0xFF2356E8.toInt()
    }
}

/** Formats the widget row metadata line with relative day, space name, and urgency tag. */
fun formatWidgetMetadata(
    reminder: ReminderEntity,
    containerName: String,
    nowMs: Long = System.currentTimeMillis(),
    zoneId: ZoneId = ZoneId.systemDefault()
): String {
    val triggerZdt = Instant.ofEpochMilli(reminder.triggerAtMs).atZone(zoneId)
    val today = Instant.ofEpochMilli(nowMs).atZone(zoneId).toLocalDate()
    val triggerDate = triggerZdt.toLocalDate()

    val whenText = when (triggerDate) {
        today -> "Today, ${triggerZdt.format(WIDGET_TIME_FORMATTER)}"
        today.plusDays(1) -> "Tomorrow, ${triggerZdt.format(WIDGET_TIME_FORMATTER)}"
        else -> triggerZdt.format(WIDGET_DATE_TIME_FORMATTER)
    }

    val cleanContainer = containerName.trim().ifEmpty { "Main" }
    return buildString {
        append(whenText)
        append(" · ")
        append(cleanContainer)
        if (reminder.isUrgentNag) {
            append(" · Urgent")
        }
    }
}

/** Supplies pending reminder rows to the [BeaconRemindersWidgetProvider] ListView. */
class BeaconRemindersRemoteViewsService : RemoteViewsService() {
    override fun onGetViewFactory(intent: Intent): RemoteViewsFactory {
        return BeaconRemindersViewsFactory(applicationContext)
    }
}

private class BeaconRemindersViewsFactory(
    private val context: Context
) : RemoteViewsService.RemoteViewsFactory {

    private var reminders: List<ReminderEntity> = emptyList()
    private var containersById: Map<Long, ChatContainerEntity> = emptyMap()

    override fun onCreate() = Unit

    override fun onDataSetChanged() {
        val token = Binder.clearCallingIdentity()
        try {
            runBlocking {
                val db = AppDatabase.getInstance(context)
                reminders = db.reminderDao()
                    .getByStatus(ReminderStatus.PENDING)
                    .sortedBy { it.triggerAtMs }
                containersById = db.chatContainerDao()
                    .getAll()
                    .associateBy { it.id }
            }
        } finally {
            Binder.restoreCallingIdentity(token)
        }
    }

    override fun onDestroy() {
        reminders = emptyList()
        containersById = emptyMap()
    }

    override fun getCount(): Int = reminders.size

    override fun getViewAt(position: Int): RemoteViews {
        if (position !in reminders.indices) {
            return RemoteViews(context.packageName, R.layout.widget_reminder_item)
        }

        val reminder = reminders[position]
        val container = containersById[reminder.containerId]
        val containerName = container?.name ?: "Main"
        val isDark = (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES

        val rv = RemoteViews(context.packageName, R.layout.widget_reminder_item)
        rv.setTextViewText(R.id.widget_item_title, reminder.title)
        rv.setTextViewText(R.id.widget_item_meta, formatWidgetMetadata(reminder, containerName))
        rv.setInt(
            R.id.dot_view,
            "setColorFilter",
            containerAccentColorInt(container?.themeKey, isDark)
        )

        val openFillIntent = Intent().apply {
            putExtra(
                BeaconRemindersWidgetProvider.EXTRA_ITEM_ACTION,
                BeaconRemindersWidgetProvider.ITEM_ACTION_OPEN
            )
            putExtra(BeaconRemindersWidgetProvider.EXTRA_CONTAINER_ID, reminder.containerId)
        }
        rv.setOnClickFillInIntent(R.id.widget_item_body, openFillIntent)

        val doneFillIntent = Intent().apply {
            putExtra(
                BeaconRemindersWidgetProvider.EXTRA_ITEM_ACTION,
                BeaconRemindersWidgetProvider.ITEM_ACTION_DONE
            )
            putExtra(BeaconRemindersWidgetProvider.EXTRA_REMINDER_ID, reminder.id)
        }
        rv.setOnClickFillInIntent(R.id.widget_item_done, doneFillIntent)

        return rv
    }

    override fun getLoadingView(): RemoteViews? = null

    override fun getViewTypeCount(): Int = 1

    override fun getItemId(position: Int): Long =
        reminders.getOrNull(position)?.id ?: position.toLong()

    override fun hasStableIds(): Boolean = true
}
