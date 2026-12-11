package com.reminderapp.engine

import com.reminderapp.data.entity.ReminderEntity
import com.reminderapp.data.entity.ReminderSource
import com.reminderapp.data.entity.ReminderStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

class MidnightRolloverTest {

    private val utc: ZoneId = ZoneId.of("UTC")
    private val today: LocalDate = LocalDate.of(2026, 12, 11)

    private fun ms(
        year: Int,
        month: Int,
        day: Int,
        hour: Int,
        minute: Int,
        zoneId: ZoneId = utc
    ): Long = ZonedDateTime.of(year, month, day, hour, minute, 0, 0, zoneId)
        .toInstant()
        .toEpochMilli()

    private fun sampleReminder(
        id: Long = 1L,
        triggerAtMs: Long,
        status: ReminderStatus = ReminderStatus.PENDING,
        rolloverCount: Int = 0,
        isUrgentNag: Boolean = false
    ) = ReminderEntity(
        id = id,
        title = "Pay rent",
        triggerAtMs = triggerAtMs,
        createdAtMs = ms(2026, 12, 9, 12, 0),
        status = status,
        isUrgentNag = isUrgentNag,
        rolloverCount = rolloverCount,
        source = ReminderSource.CHAT
    )

    @Test
    fun previousDayPendingReminder_rollsToNineAmToday_andIncrementsRolloverCount() {
        val yesterdayReminder = sampleReminder(
            id = 42L,
            triggerAtMs = ms(2026, 12, 10, 18, 30),
            status = ReminderStatus.PENDING,
            rolloverCount = 0,
            isUrgentNag = true
        )

        val rolled = computeRolledOverReminder(yesterdayReminder, today, utc)

        assertNotNull(rolled)
        assertEquals(42L, rolled!!.id)
        assertEquals("Pay rent", rolled.title)
        assertEquals(ms(2026, 12, 11, 9, 0), rolled.triggerAtMs)
        assertEquals(ReminderStatus.PENDING, rolled.status)
        assertEquals(1, rolled.rolloverCount)
        assertEquals(true, rolled.isUrgentNag)
    }

    @Test
    fun previousDaySnoozedReminder_rollsToNineAmTodayAsPending_andIncrementsRolloverCount() {
        val snoozedYesterday = sampleReminder(
            id = 7L,
            triggerAtMs = ms(2026, 12, 10, 23, 45),
            status = ReminderStatus.SNOOZED,
            rolloverCount = 2
        )

        val rolled = computeRolledOverReminder(snoozedYesterday, today, utc)

        assertNotNull(rolled)
        assertEquals(ms(2026, 12, 11, 9, 0), rolled!!.triggerAtMs)
        assertEquals(ReminderStatus.PENDING, rolled.status)
        assertEquals(3, rolled.rolloverCount)
    }

    @Test
    fun previousDayBoundary_oneMillisecondBeforeMidnight_rollsOver() {
        val startOfTodayMs = today.atStartOfDay(utc).toInstant().toEpochMilli()
        val justBeforeMidnight = sampleReminder(
            triggerAtMs = startOfTodayMs - 1L,
            status = ReminderStatus.PENDING,
            rolloverCount = 0
        )

        val rolled = computeRolledOverReminder(justBeforeMidnight, today, utc)

        assertNotNull(rolled)
        assertEquals(ms(2026, 12, 11, 9, 0), rolled!!.triggerAtMs)
        assertEquals(1, rolled.rolloverCount)
    }

    @Test
    fun doneReminderFromPreviousDay_isUntouched() {
        val doneYesterday = sampleReminder(
            triggerAtMs = ms(2026, 12, 10, 14, 0),
            status = ReminderStatus.DONE,
            rolloverCount = 1
        )

        assertNull(computeRolledOverReminder(doneYesterday, today, utc))
    }

    @Test
    fun todayAndFutureReminders_areUntouched() {
        val exactMidnightToday = sampleReminder(
            triggerAtMs = ms(2026, 12, 11, 0, 0),
            status = ReminderStatus.PENDING
        )
        val earlyTodayBeforeNine = sampleReminder(
            triggerAtMs = ms(2026, 12, 11, 7, 30),
            status = ReminderStatus.SNOOZED
        )
        val laterToday = sampleReminder(
            triggerAtMs = ms(2026, 12, 11, 16, 0),
            status = ReminderStatus.PENDING
        )
        val tomorrow = sampleReminder(
            triggerAtMs = ms(2026, 12, 12, 9, 0),
            status = ReminderStatus.PENDING
        )

        assertNull(computeRolledOverReminder(exactMidnightToday, today, utc))
        assertNull(computeRolledOverReminder(earlyTodayBeforeNine, today, utc))
        assertNull(computeRolledOverReminder(laterToday, today, utc))
        assertNull(computeRolledOverReminder(tomorrow, today, utc))
    }

    @Test
    fun zoneIdConversion_respectsLocalTimeZoneBoundaries() {
        val nyZone = ZoneId.of("America/New_York")
        // 2026-12-10 23:00 in NY is 2026-12-11 04:00 UTC (previous day in NY, already Dec 11 in UTC)
        val nyPreviousNight = sampleReminder(
            triggerAtMs = ms(2026, 12, 10, 23, 0, nyZone),
            status = ReminderStatus.PENDING,
            rolloverCount = 0
        )

        val rolledInNy = computeRolledOverReminder(nyPreviousNight, today, nyZone)
        assertNotNull(rolledInNy)
        assertEquals(ms(2026, 12, 11, 9, 0, nyZone), rolledInNy!!.triggerAtMs)
        assertEquals(1, rolledInNy.rolloverCount)

        // In UTC, that same timestamp is 04:00 on Dec 11, so it should NOT roll over.
        assertNull(computeRolledOverReminder(nyPreviousNight, today, utc))
    }
}
