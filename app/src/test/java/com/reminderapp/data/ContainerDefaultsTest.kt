package com.reminderapp.data

import com.reminderapp.data.entity.ChatContainerEntity
import com.reminderapp.data.entity.ChatMessageEntity
import com.reminderapp.data.entity.ReminderEntity
import com.reminderapp.parser.ReminderPipeline
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

class ContainerDefaultsTest {

    private val utc: ZoneId = ZoneId.of("UTC")

    // Monday, December 7, 2026 at 10:00:00 UTC
    private val anchorZdt: ZonedDateTime = ZonedDateTime.of(2026, 12, 7, 10, 0, 0, 0, utc)
    private val anchorMs: Long = anchorZdt.toInstant().toEpochMilli()

    @Test
    fun chatContainerEntity_hasExpectedDefaults() {
        val beforeMs = System.currentTimeMillis()
        val container = ChatContainerEntity(name = "Work")
        val afterMs = System.currentTimeMillis()

        assertEquals(0L, container.id)
        assertEquals("Work", container.name)
        assertEquals("💬", container.iconKey)
        assertEquals("COBALT", container.themeKey)
        assertFalse(container.isDefault)
        assertTrue(container.createdAtMs in beforeMs..afterMs)
    }

    @Test
    fun messageAndReminderEntities_defaultToMainContainerId() {
        val message = ChatMessageEntity(
            text = "Call mom in 15m",
            isFromUser = true,
            timestampMs = anchorMs
        )
        val reminder = ReminderEntity(
            title = "Call mom",
            triggerAtMs = anchorMs + 15 * 60_000L,
            createdAtMs = anchorMs
        )

        assertEquals(1L, AppDatabase.DEFAULT_CONTAINER_ID)
        assertEquals(AppDatabase.DEFAULT_CONTAINER_ID, message.containerId)
        assertEquals(AppDatabase.DEFAULT_CONTAINER_ID, reminder.containerId)
        assertEquals("COBALT", SettingsStore.DEFAULT_APP_THEME_KEY)
        assertEquals("SYSTEM", SettingsStore.DEFAULT_APPEARANCE_MODE)
    }

    @Test
    fun formatConfirmationText_nearTermMinutes_usesRelativeMinutes() {
        val twentyMins = ReminderEntity(
            id = 1L,
            title = "stretch",
            triggerAtMs = anchorZdt.plusMinutes(20).toInstant().toEpochMilli(),
            createdAtMs = anchorMs
        )
        val oneMin = ReminderEntity(
            id = 2L,
            title = "check kettle",
            triggerAtMs = anchorZdt.plusMinutes(1).toInstant().toEpochMilli(),
            createdAtMs = anchorMs
        )

        val twentyMinText = ReminderPipeline.formatConfirmationText(twentyMins, utc, anchorMs)
        val oneMinText = ReminderPipeline.formatConfirmationText(oneMin, utc, anchorMs)

        assertTrue("Expected 'in 20 mins' in: $twentyMinText", twentyMinText.contains("in 20 mins"))
        assertTrue("Expected title in: $twentyMinText", twentyMinText.contains("stretch"))
        assertTrue("Expected 'in 1 min' in: $oneMinText", oneMinText.contains("in 1 min"))
        assertTrue("Expected title in: $oneMinText", oneMinText.contains("check kettle"))
    }

    @Test
    fun formatConfirmationText_todayAndTomorrow_usesNaturalDayPhrasing() {
        val timeFmt = DateTimeFormatter.ofPattern("h:mm a", Locale.getDefault())

        val todayZdt = ZonedDateTime.of(2026, 12, 7, 18, 0, 0, 0, utc)
        val todayReminder = ReminderEntity(
            id = 3L,
            title = "call dad",
            triggerAtMs = todayZdt.toInstant().toEpochMilli(),
            createdAtMs = anchorMs
        )
        val todayText = ReminderPipeline.formatConfirmationText(todayReminder, utc, anchorMs)
        assertTrue(
            "Expected 'today at ${todayZdt.format(timeFmt)}' in: $todayText",
            todayText.contains("today at ${todayZdt.format(timeFmt)}")
        )
        assertTrue("Expected title in: $todayText", todayText.contains("call dad"))

        val tomorrowZdt = ZonedDateTime.of(2026, 12, 8, 9, 0, 0, 0, utc)
        val tomorrowReminder = ReminderEntity(
            id = 4L,
            title = "check notes",
            triggerAtMs = tomorrowZdt.toInstant().toEpochMilli(),
            createdAtMs = anchorMs
        )
        val tomorrowText = ReminderPipeline.formatConfirmationText(tomorrowReminder, utc, anchorMs)
        assertTrue(
            "Expected 'tomorrow at ${tomorrowZdt.format(timeFmt)}' in: $tomorrowText",
            tomorrowText.contains("tomorrow at ${tomorrowZdt.format(timeFmt)}")
        )
        assertTrue("Expected title in: $tomorrowText", tomorrowText.contains("check notes"))
    }

    @Test
    fun formatConfirmationText_futureDate_usesFormattedDateAndDeterministicVariation() {
        val futureZdt = ZonedDateTime.of(2026, 12, 18, 15, 0, 0, 0, utc)
        val expectedDate = futureZdt.format(
            DateTimeFormatter.ofPattern("EEE, MMM d 'at' h:mm a", Locale.getDefault())
        )

        val r1 = ReminderEntity(
            id = 10L,
            title = "dentist",
            triggerAtMs = futureZdt.toInstant().toEpochMilli(),
            createdAtMs = anchorMs
        )
        val r2 = r1.copy(id = 11L)

        val text1a = ReminderPipeline.formatConfirmationText(r1, utc, anchorMs)
        val text1b = ReminderPipeline.formatConfirmationText(r1, utc, anchorMs)
        val text2 = ReminderPipeline.formatConfirmationText(r2, utc, anchorMs)

        assertEquals(text1a, text1b)
        assertTrue("Expected '$expectedDate' in: $text1a", text1a.contains(expectedDate))
        assertTrue("Expected title in: $text1a", text1a.contains("dentist"))
        assertTrue("Expected '$expectedDate' in: $text2", text2.contains(expectedDate))
        assertTrue("Expected varied phrasing across IDs", text1a != text2)
    }
}
