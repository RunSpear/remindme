package com.reminderapp.data

import com.reminderapp.data.entity.ReminderEntity
import com.reminderapp.data.entity.ReminderStatus
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime

class ObsidianMarkdownTest {

    private val utc: ZoneId = ZoneId.of("UTC")

    @Test
    fun formatInboxLineProducesTimestampedMarkdownBullet() {
        val ts = ZonedDateTime.of(2026, 12, 12, 10, 45, 0, 0, utc).toInstant().toEpochMilli()
        val line = ObsidianVaultManager.formatInboxLine("Pick up\nespresso beans", ts, utc)
        assertTrue(line == "- [2026-12-12 10:45] Pick up espresso beans")
    }

    @Test
    fun renderBotRemindersMarkdownFormatsActiveUrgentSnoozedAndCompleted() {
        val now = ZonedDateTime.of(2026, 12, 12, 10, 0, 0, 0, utc).toInstant().toEpochMilli()
        val evening = Instant.parse("2026-12-12T18:00:00Z").toEpochMilli()
        val morning = Instant.parse("2026-12-12T08:00:00Z").toEpochMilli()

        val md = ObsidianVaultManager.renderBotRemindersMarkdown(
            reminders = listOf(
                ReminderEntity(
                    id = 1L,
                    title = "Call dad",
                    triggerAtMs = evening,
                    createdAtMs = now,
                    status = ReminderStatus.PENDING,
                    isUrgentNag = true,
                    containerId = 2L
                ),
                ReminderEntity(
                    id = 2L,
                    title = "Morning stretch",
                    triggerAtMs = morning,
                    createdAtMs = now,
                    status = ReminderStatus.DONE,
                    containerId = 3L
                )
            ),
            containerNamesById = mapOf(2L to "Home", 3L to "Gym Wellness"),
            nowMs = now,
            zoneId = utc
        )

        assertTrue(md.contains("# Active Reminders"))
        assertTrue(md.contains("- [ ] Call dad"))
        assertTrue(md.contains("#Home 🔥"))
        assertTrue(md.contains("## Recently Completed"))
        assertTrue(md.contains("- [x] Morning stretch #Gym-Wellness"))
        assertTrue(md.contains("Updated: 2026-12-12 10:00"))
        assertFalse(md.contains("All clear"))
    }
}
