package com.reminderapp.service

import com.reminderapp.data.entity.VipContactEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class CaptureLogicTest {

    private val utc: ZoneId = ZoneId.of("UTC")

    private fun ms(
        year: Int,
        month: Int,
        day: Int,
        hour: Int,
        minute: Int,
        second: Int = 0,
        zoneId: ZoneId = utc
    ): Long = ZonedDateTime.of(year, month, day, hour, minute, second, 0, zoneId)
        .toInstant()
        .toEpochMilli()

    @Test
    fun shouldIgnorePackage_blocksOwnPackageAndNull_allowsExternalPackages() {
        val ownPackage = "com.reminderapp"

        assertTrue(VipWatchMatcher.shouldIgnorePackage(ownPackage, ownPackage))
        assertTrue(VipWatchMatcher.shouldIgnorePackage(null, ownPackage))
        assertTrue(VipWatchMatcher.shouldIgnorePackage("", ownPackage))
        assertTrue(VipWatchMatcher.shouldIgnorePackage("   ", ownPackage))

        assertFalse(VipWatchMatcher.shouldIgnorePackage("com.whatsapp", ownPackage))
        assertFalse(VipWatchMatcher.shouldIgnorePackage("com.google.android.gm", ownPackage))
    }

    @Test
    fun matchVipContact_matchesCaseInsensitiveAndIgnoresDisabledOrBlank() {
        val dad = VipContactEntity(id = 1L, contactName = "Dad", delayMinutes = 30, isEnabled = true)
        val disabledMom = VipContactEntity(id = 2L, contactName = "Mom", delayMinutes = 15, isEnabled = false)
        val blankContact = VipContactEntity(id = 3L, contactName = "   ", delayMinutes = 10, isEnabled = true)
        val contacts = listOf(blankContact, disabledMom, dad)

        val exactMatch = VipWatchMatcher.matchVipContact("Dad", null, contacts)
        assertNotNull(exactMatch)
        assertEquals(1L, exactMatch!!.id)

        val substringMatch = VipWatchMatcher.matchVipContact("dad's message", null, contacts)
        assertNotNull(substringMatch)
        assertEquals(1L, substringMatch!!.id)

        val conversationTitleMatch = VipWatchMatcher.matchVipContact("New message", "Call with DAD", contacts)
        assertNotNull(conversationTitleMatch)
        assertEquals(1L, conversationTitleMatch!!.id)

        assertNull(VipWatchMatcher.matchVipContact("Mom", null, contacts))
        assertNull(VipWatchMatcher.matchVipContact("   ", "   ", contacts))
        assertNull(VipWatchMatcher.matchVipContact(null, null, contacts))
    }

    @Test
    fun computeNextCheckInMs_futureTodayStaysToday_pastRollsToTomorrow() {
        // 2026-12-11 18:00 UTC -> target 21:00 stays on Dec 11
        val afternoonMs = ms(2026, 12, 11, 18, 0)
        assertEquals(
            ms(2026, 12, 11, 21, 0),
            DailyCheckInScheduler.computeNextCheckInMs(21, 0, afternoonMs, utc)
        )

        // 2026-12-11 21:00 exact -> strictly after nowMs, so rolls to Dec 12 21:00
        val exactMs = ms(2026, 12, 11, 21, 0)
        assertEquals(
            ms(2026, 12, 12, 21, 0),
            DailyCheckInScheduler.computeNextCheckInMs(21, 0, exactMs, utc)
        )

        // 2026-12-11 22:15 -> already passed, rolls to Dec 12 21:00
        val nightMs = ms(2026, 12, 11, 22, 15)
        assertEquals(
            ms(2026, 12, 12, 21, 0),
            DailyCheckInScheduler.computeNextCheckInMs(21, 0, nightMs, utc)
        )
    }
}
