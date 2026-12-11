package com.reminderapp.parser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class OfflineFastParserTest {

    private val utc: ZoneId = ZoneId.of("UTC")

    // Monday, December 7, 2026 at 10:00:00 UTC
    private val anchorZdt: ZonedDateTime = ZonedDateTime.of(2026, 12, 7, 10, 0, 0, 0, utc)
    private val anchorMs: Long = anchorZdt.toInstant().toEpochMilli()

    private fun ms(year: Int, month: Int, day: Int, hour: Int, minute: Int): Long =
        ZonedDateTime.of(year, month, day, hour, minute, 0, 0, utc).toInstant().toEpochMilli()

    @Test
    fun relativeDurations_prefixAndSuffix_caseInsensitive() {
        val r1 = OfflineFastParser.parse("15m stretch", anchorMs, utc)
        assertNotNull(r1)
        assertEquals("stretch", r1!!.title)
        assertEquals(anchorZdt.plusMinutes(15).toInstant().toEpochMilli(), r1.triggerAtMs)
        assertFalse(r1.isUrgent)

        val r2 = OfflineFastParser.parse("Call mom in 20m", anchorMs, utc)
        assertNotNull(r2)
        assertEquals("Call mom", r2!!.title)
        assertEquals(anchorZdt.plusMinutes(20).toInstant().toEpochMilli(), r2.triggerAtMs)

        val r3 = OfflineFastParser.parse("in 20 mins take out trash", anchorMs, utc)
        assertNotNull(r3)
        assertEquals("take out trash", r3!!.title)
        assertEquals(anchorZdt.plusMinutes(20).toInstant().toEpochMilli(), r3.triggerAtMs)

        val r4 = OfflineFastParser.parse("Review PR 2h", anchorMs, utc)
        assertNotNull(r4)
        assertEquals("Review PR", r4!!.title)
        assertEquals(anchorZdt.plusHours(2).toInstant().toEpochMilli(), r4.triggerAtMs)

        val r5 = OfflineFastParser.parse("Deploy build IN 2 HOURS", anchorMs, utc)
        assertNotNull(r5)
        assertEquals("Deploy build", r5!!.title)
        assertEquals(anchorZdt.plusHours(2).toInstant().toEpochMilli(), r5.triggerAtMs)

        val r6 = OfflineFastParser.parse("Water plants in 3d", anchorMs, utc)
        assertNotNull(r6)
        assertEquals("Water plants", r6!!.title)
        assertEquals(anchorZdt.plusDays(3).toInstant().toEpochMilli(), r6.triggerAtMs)

        val r7 = OfflineFastParser.parse("Renew passport in 1w", anchorMs, utc)
        assertNotNull(r7)
        assertEquals("Renew passport", r7!!.title)
        assertEquals(anchorZdt.plusWeeks(1).toInstant().toEpochMilli(), r7.triggerAtMs)
    }

    @Test
    fun clockTimes_futureTodayAndPastRolloverToTomorrow() {
        val evening = OfflineFastParser.parse("Call mom 6pm", anchorMs, utc)
        assertNotNull(evening)
        assertEquals("Call mom", evening!!.title)
        assertEquals(ms(2026, 12, 7, 18, 0), evening.triggerAtMs)

        val dinner = OfflineFastParser.parse("Dinner at 6:30 pm", anchorMs, utc)
        assertNotNull(dinner)
        assertEquals("Dinner", dinner!!.title)
        assertEquals(ms(2026, 12, 7, 18, 30), dinner.triggerAtMs)

        val military = OfflineFastParser.parse("Team sync at 18:00", anchorMs, utc)
        assertNotNull(military)
        assertEquals("Team sync", military!!.title)
        assertEquals(ms(2026, 12, 7, 18, 0), military.triggerAtMs)

        // 9am already passed at 10am -> rolls over to tomorrow 9am
        val passedAm = OfflineFastParser.parse("Standup at 9am", anchorMs, utc)
        assertNotNull(passedAm)
        assertEquals("Standup", passedAm!!.title)
        assertEquals(ms(2026, 12, 8, 9, 0), passedAm.triggerAtMs)

        // Exact current time (10am) rolls over to tomorrow 10am
        val exactNow = OfflineFastParser.parse("Check email at 10am", anchorMs, utc)
        assertNotNull(exactNow)
        assertEquals("Check email", exactNow!!.title)
        assertEquals(ms(2026, 12, 8, 10, 0), exactNow.triggerAtMs)

        // 12pm is noon today; 12am already passed today -> tomorrow midnight
        val noon = OfflineFastParser.parse("Lunch 12pm", anchorMs, utc)
        assertNotNull(noon)
        assertEquals("Lunch", noon!!.title)
        assertEquals(ms(2026, 12, 7, 12, 0), noon.triggerAtMs)

        val midnight = OfflineFastParser.parse("Backup 12am", anchorMs, utc)
        assertNotNull(midnight)
        assertEquals("Backup", midnight!!.title)
        assertEquals(ms(2026, 12, 8, 0, 0), midnight.triggerAtMs)
    }

    @Test
    fun dayWords_withAndWithoutClockTime() {
        val tmrwWithTime = OfflineFastParser.parse("tmrw 9am standup", anchorMs, utc)
        assertNotNull(tmrwWithTime)
        assertEquals("standup", tmrwWithTime!!.title)
        assertEquals(ms(2026, 12, 8, 9, 0), tmrwWithTime.triggerAtMs)

        val tomorrowWithTime = OfflineFastParser.parse("Submit report tomorrow 5pm", anchorMs, utc)
        assertNotNull(tomorrowWithTime)
        assertEquals("Submit report", tomorrowWithTime!!.title)
        assertEquals(ms(2026, 12, 8, 17, 0), tomorrowWithTime.triggerAtMs)

        val tomorrowDefault = OfflineFastParser.parse("Pay rent tomorrow", anchorMs, utc)
        assertNotNull(tomorrowDefault)
        assertEquals("Pay rent", tomorrowDefault!!.title)
        assertEquals(ms(2026, 12, 8, 9, 0), tomorrowDefault.triggerAtMs)

        val tonightDefault = OfflineFastParser.parse("Read book tonight", anchorMs, utc)
        assertNotNull(tonightDefault)
        assertEquals("Read book", tonightDefault!!.title)
        assertEquals(ms(2026, 12, 7, 21, 0), tonightDefault.triggerAtMs)

        val tonightWithTime = OfflineFastParser.parse("Watch game tonight 10pm", anchorMs, utc)
        assertNotNull(tonightWithTime)
        assertEquals("Watch game", tonightWithTime!!.title)
        assertEquals(ms(2026, 12, 7, 22, 0), tonightWithTime.triggerAtMs)

        val todayWithTime = OfflineFastParser.parse("Buy groceries today 6pm", anchorMs, utc)
        assertNotNull(todayWithTime)
        assertEquals("Buy groceries", todayWithTime!!.title)
        assertEquals(ms(2026, 12, 7, 18, 0), todayWithTime.triggerAtMs)

        // Anchor is Monday 2026-12-07 -> next mon is 2026-12-14
        val nextMonDefault = OfflineFastParser.parse("next mon dentist", anchorMs, utc)
        assertNotNull(nextMonDefault)
        assertEquals("dentist", nextMonDefault!!.title)
        assertEquals(ms(2026, 12, 14, 9, 0), nextMonDefault.triggerAtMs)

        val nextMondayTime = OfflineFastParser.parse("next monday 10:30am dentist", anchorMs, utc)
        assertNotNull(nextMondayTime)
        assertEquals("dentist", nextMondayTime!!.title)
        assertEquals(ms(2026, 12, 14, 10, 30), nextMondayTime.triggerAtMs)

        val nextFri = OfflineFastParser.parse("Demo next fri 4pm", anchorMs, utc)
        assertNotNull(nextFri)
        assertEquals("Demo", nextFri!!.title)
        assertEquals(ms(2026, 12, 11, 16, 0), nextFri.triggerAtMs)

        val nextSun = OfflineFastParser.parse("Call family next sun", anchorMs, utc)
        assertNotNull(nextSun)
        assertEquals("Call family", nextSun!!.title)
        assertEquals(ms(2026, 12, 13, 9, 0), nextSun.triggerAtMs)
    }

    @Test
    fun urgencyFlags_prefixSuffixAndKeyword() {
        val prefixBang = OfflineFastParser.parse("!Call mom at 6pm", anchorMs, utc)
        assertNotNull(prefixBang)
        assertEquals("Call mom", prefixBang!!.title)
        assertTrue(prefixBang.isUrgent)
        assertEquals(ms(2026, 12, 7, 18, 0), prefixBang.triggerAtMs)

        val suffixBang = OfflineFastParser.parse("Call mom at 6pm!", anchorMs, utc)
        assertNotNull(suffixBang)
        assertEquals("Call mom", suffixBang!!.title)
        assertTrue(suffixBang.isUrgent)

        val urgentPrefix = OfflineFastParser.parse("URGENT: Pay bills tomorrow 9am", anchorMs, utc)
        assertNotNull(urgentPrefix)
        assertEquals("Pay bills", urgentPrefix!!.title)
        assertTrue(urgentPrefix.isUrgent)
        assertEquals(ms(2026, 12, 8, 9, 0), urgentPrefix.triggerAtMs)

        val urgentSuffix = OfflineFastParser.parse("Pay bills tomorrow 9am urgent", anchorMs, utc)
        assertNotNull(urgentSuffix)
        assertEquals("Pay bills", urgentSuffix!!.title)
        assertTrue(urgentSuffix.isUrgent)

        val normal = OfflineFastParser.parse("Pay bills tomorrow 9am", anchorMs, utc)
        assertNotNull(normal)
        assertFalse(normal!!.isUrgent)
    }

    @Test
    fun prepositionCleanup_andEdgeCaseTitlePreservation() {
        val byTomorrow = OfflineFastParser.parse("Submit report by tomorrow at 5pm", anchorMs, utc)
        assertNotNull(byTomorrow)
        assertEquals("Submit report", byTomorrow!!.title)
        assertEquals(ms(2026, 12, 8, 17, 0), byTomorrow.triggerAtMs)

        val onNextMon = OfflineFastParser.parse("Meeting on next monday", anchorMs, utc)
        assertNotNull(onNextMon)
        assertEquals("Meeting", onNextMon!!.title)

        val forTomorrow = OfflineFastParser.parse("Prep slides for tomorrow", anchorMs, utc)
        assertNotNull(forTomorrow)
        assertEquals("Prep slides", forTomorrow!!.title)

        // Preserves "in" inside the actual title
        val checkIn = OfflineFastParser.parse("Check in at 6pm", anchorMs, utc)
        assertNotNull(checkIn)
        assertEquals("Check in", checkIn!!.title)
        assertEquals(ms(2026, 12, 7, 18, 0), checkIn.triggerAtMs)

        // Does not confuse "Tom" with "tomorrow"
        val callTom = OfflineFastParser.parse("Call Tom at 5pm", anchorMs, utc)
        assertNotNull(callTom)
        assertEquals("Call Tom", callTom!!.title)
        assertEquals(ms(2026, 12, 7, 17, 0), callTom.triggerAtMs)

        // Does not confuse "3d" in "3d print" when an explicit clock time is given
        val threeDPrint = OfflineFastParser.parse("3d print model at 5pm", anchorMs, utc)
        assertNotNull(threeDPrint)
        assertEquals("3d print model", threeDPrint!!.title)
        assertEquals(ms(2026, 12, 7, 17, 0), threeDPrint.triggerAtMs)
    }

    @Test
    fun unparseableAndBlankInputs_returnNull() {
        assertNull(OfflineFastParser.parse("", anchorMs, utc))
        assertNull(OfflineFastParser.parse("   ", anchorMs, utc))
        assertNull(OfflineFastParser.parse("Buy milk", anchorMs, utc))
        assertNull(OfflineFastParser.parse("Call mom urgent!", anchorMs, utc))
        assertNull(OfflineFastParser.parse("!Finish report", anchorMs, utc))
        assertNull(OfflineFastParser.parse("in 15m", anchorMs, utc))
        assertNull(OfflineFastParser.parse("tomorrow 9am", anchorMs, utc))
        assertNull(OfflineFastParser.parse("! 6pm", anchorMs, utc))
        assertNull(OfflineFastParser.parse("urgent at 5pm", anchorMs, utc))
        assertNull(OfflineFastParser.parse("Call mom today", anchorMs, utc))
        assertNull(OfflineFastParser.parse("Buy 6 apples", anchorMs, utc))
    }
}
