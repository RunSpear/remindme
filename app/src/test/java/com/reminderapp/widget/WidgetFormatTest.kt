package com.reminderapp.widget

import com.reminderapp.data.entity.ReminderEntity
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

class WidgetFormatTest {

    private val utc: ZoneId = ZoneId.of("UTC")
    private val nowZdt: ZonedDateTime = ZonedDateTime.of(2026, 12, 12, 10, 0, 0, 0, utc)
    private val nowMs: Long = nowZdt.toInstant().toEpochMilli()

    @Test
    fun formatHeaderSubtitle_handlesZeroAndPositiveCounts() {
        assertEquals("All clear", BeaconRemindersWidgetProvider.formatHeaderSubtitle(0))
        assertEquals("All clear", BeaconRemindersWidgetProvider.formatHeaderSubtitle(-2))
        assertEquals("1 upcoming", BeaconRemindersWidgetProvider.formatHeaderSubtitle(1))
        assertEquals("5 upcoming", BeaconRemindersWidgetProvider.formatHeaderSubtitle(5))
    }

    @Test
    fun containerAccentColorInt_mapsAllThemesForLightAndDark() {
        assertEquals(0xFF2356E8.toInt(), containerAccentColorInt("COBALT", isDark = false))
        assertEquals(0xFF8EB2FF.toInt(), containerAccentColorInt("COBALT", isDark = true))

        assertEquals(0xFFC83A4E.toInt(), containerAccentColorInt("CORAL", isDark = false))
        assertEquals(0xFFFF98A3.toInt(), containerAccentColorInt("CORAL", isDark = true))

        assertEquals(0xFF0A855C.toInt(), containerAccentColorInt("MINT", isDark = false))
        assertEquals(0xFF67D8AC.toInt(), containerAccentColorInt("MINT", isDark = true))

        assertEquals(0xFF5E3EE6.toInt(), containerAccentColorInt("VIOLET", isDark = false))
        assertEquals(0xFFBEB0FF.toInt(), containerAccentColorInt("VIOLET", isDark = true))

        assertEquals(0xFFB55606.toInt(), containerAccentColorInt("AMBER", isDark = false))
        assertEquals(0xFFFFBA6B.toInt(), containerAccentColorInt("AMBER", isDark = true))

        assertEquals(0xFF2356E8.toInt(), containerAccentColorInt("DYNAMIC", isDark = false))
        assertEquals(0xFF8EB2FF.toInt(), containerAccentColorInt("DYNAMIC", isDark = true))
        assertEquals(0xFF2356E8.toInt(), containerAccentColorInt(null, isDark = false))
        assertEquals(0xFF8EB2FF.toInt(), containerAccentColorInt("unknown", isDark = true))
    }

    @Test
    fun formatWidgetMetadata_formatsTodayTomorrowFutureAndUrgent() {
        val timeFmt = DateTimeFormatter.ofPattern("h:mm a", Locale.getDefault())
        val dateTimeFmt = DateTimeFormatter.ofPattern("MMM d, h:mm a", Locale.getDefault())

        val todayZdt = ZonedDateTime.of(2026, 12, 12, 18, 0, 0, 0, utc)
        val todayReminder = ReminderEntity(
            id = 1L,
            title = "Water plants",
            triggerAtMs = todayZdt.toInstant().toEpochMilli(),
            createdAtMs = nowMs
        )
        assertEquals(
            "Today, ${todayZdt.format(timeFmt)} · Home",
            formatWidgetMetadata(todayReminder, "Home", nowMs, utc)
        )

        val tomorrowZdt = ZonedDateTime.of(2026, 12, 13, 9, 0, 0, 0, utc)
        val tomorrowReminder = todayReminder.copy(
            id = 2L,
            triggerAtMs = tomorrowZdt.toInstant().toEpochMilli()
        )
        assertEquals(
            "Tomorrow, ${tomorrowZdt.format(timeFmt)} · College",
            formatWidgetMetadata(tomorrowReminder, "College", nowMs, utc)
        )

        val futureZdt = ZonedDateTime.of(2026, 12, 15, 15, 0, 0, 0, utc)
        val futureUrgentReminder = todayReminder.copy(
            id = 3L,
            triggerAtMs = futureZdt.toInstant().toEpochMilli(),
            isUrgentNag = true
        )
        assertEquals(
            "${futureZdt.format(dateTimeFmt)} · Main · Urgent",
            formatWidgetMetadata(futureUrgentReminder, "Main", nowMs, utc)
        )
    }
}
