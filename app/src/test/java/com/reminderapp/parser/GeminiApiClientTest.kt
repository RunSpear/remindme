package com.reminderapp.parser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class GeminiApiClientTest {

    private val nyZone: ZoneId = ZoneId.of("America/New_York")
    private val utcZone: ZoneId = ZoneId.of("UTC")

    @Test
    fun parseReminderJson_validWithOffsetAndUrgentFlag() {
        val json = """{"title": "Submit quarterly taxes", "triggerAtIso": "2026-12-08T17:30:00Z", "isUrgent": true}"""
        val parsed = GeminiApiClient.parseReminderJson(json, utcZone)

        assertNotNull(parsed)
        assertEquals("Submit quarterly taxes", parsed!!.title)
        assertEquals(
            ZonedDateTime.of(2026, 12, 8, 17, 30, 0, 0, utcZone).toInstant().toEpochMilli(),
            parsed.triggerAtMs
        )
        assertTrue(parsed.isUrgent)
    }

    @Test
    fun parseReminderJson_withMarkdownCodeFences() {
        val fenced = """
            ```json
            {
              "title": "Call dentist",
              "triggerAtIso": "2026-12-09T09:15:00-05:00",
              "isUrgent": false
            }
            ```
        """.trimIndent()

        val parsed = GeminiApiClient.parseReminderJson(fenced, nyZone)
        assertNotNull(parsed)
        assertEquals("Call dentist", parsed!!.title)
        assertEquals(
            ZonedDateTime.of(2026, 12, 9, 9, 15, 0, 0, nyZone).toInstant().toEpochMilli(),
            parsed.triggerAtMs
        )
        assertFalse(parsed.isUrgent)
    }

    @Test
    fun parseReminderJson_localDateTimeUsesProvidedZoneId() {
        val json = """{"title": "Evening walk", "triggerAtIso": "2026-12-07T20:00:00"}"""
        val parsed = GeminiApiClient.parseReminderJson(json, nyZone)

        assertNotNull(parsed)
        assertEquals("Evening walk", parsed!!.title)
        assertEquals(
            ZonedDateTime.of(2026, 12, 7, 20, 0, 0, 0, nyZone).toInstant().toEpochMilli(),
            parsed.triggerAtMs
        )
        assertFalse(parsed.isUrgent)
    }

    @Test
    fun parseReminderJson_invalidOrMissingFields_returnsNull() {
        assertNull(GeminiApiClient.parseReminderJson("", utcZone))
        assertNull(GeminiApiClient.parseReminderJson("not json at all", utcZone))
        assertNull(GeminiApiClient.parseReminderJson("""{"triggerAtIso": "2026-12-08T09:00:00Z"}""", utcZone))
        assertNull(GeminiApiClient.parseReminderJson("""{"title": "   ", "triggerAtIso": "2026-12-08T09:00:00Z"}""", utcZone))
        assertNull(GeminiApiClient.parseReminderJson("""{"title": "Clean desk"}""", utcZone))
        assertNull(GeminiApiClient.parseReminderJson("""{"title": "Clean desk", "triggerAtIso": "not-a-date"}""", utcZone))
    }

    @Test
    fun parseBreakdownJson_validArrayAndFencedJson() {
        val fenced = """
            ```json
            [
              {"title": "Gather W-2 and 1099 forms", "offsetMinutes": 15, "durationMinutes": 20},
              {"title": "Review deductions folder", "offsetMinutes": 45, "durationMinutes": 25},
              {"title": "Enter income into tax app", "offsetMinutes": 75, "durationMinutes": 30},
              {"title": "Double check summary and submit", "offsetMinutes": 110, "durationMinutes": 15}
            ]
            ```
        """.trimIndent()

        val steps = GeminiApiClient.parseBreakdownJson(fenced)
        assertNotNull(steps)
        assertEquals(4, steps!!.size)
        assertEquals(BreakdownStep("Gather W-2 and 1099 forms", 15, 20), steps[0])
        assertEquals(BreakdownStep("Review deductions folder", 45, 25), steps[1])
        assertEquals(BreakdownStep("Enter income into tax app", 75, 30), steps[2])
        assertEquals(BreakdownStep("Double check summary and submit", 110, 15), steps[3])
    }

    @Test
    fun parseBreakdownJson_defaultsAndClamping() {
        val json = """
            [
              {"title": "Open project doc"},
              {"title": "Outline first section", "durationMinutes": 0},
              {"title": "Draft intro", "offsetMinutes": 70, "durationMinutes": 300}
            ]
        """.trimIndent()

        val steps = GeminiApiClient.parseBreakdownJson(json)
        assertNotNull(steps)
        assertEquals(3, steps!!.size)
        assertEquals(BreakdownStep("Open project doc", 30, 20), steps[0])
        assertEquals(BreakdownStep("Outline first section", 60, 20), steps[1])
        assertEquals(BreakdownStep("Draft intro", 70, 120), steps[2])
    }

    @Test
    fun parseBreakdownJson_emptyOrMalformed_returnsNull() {
        assertNull(GeminiApiClient.parseBreakdownJson(""))
        assertNull(GeminiApiClient.parseBreakdownJson("[]"))
        assertNull(GeminiApiClient.parseBreakdownJson("""[{"title": "   "}]"""))
        assertNull(GeminiApiClient.parseBreakdownJson("not a json array"))
    }
}
