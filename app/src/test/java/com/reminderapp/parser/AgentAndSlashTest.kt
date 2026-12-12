package com.reminderapp.parser

import com.reminderapp.data.entity.ReminderEntity
import com.reminderapp.data.entity.ReminderStatus
import com.reminderapp.engine.AlarmLauncher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Calendar

class AgentAndSlashTest {

    private val zone: ZoneId = ZoneId.of("UTC")

    @Test
    fun slashCommandFilteringMatchesLivePrefixAndStopsAfterSpace() {
        assertEquals(7, SlashCommands.filterForInput("/").size)
        assertEquals(listOf("/ai", "/alarm"), SlashCommands.filterForInput("/a").map { it.command })
        assertEquals(listOf("/alarm"), SlashCommands.filterForInput("/al").map { it.command })
        assertEquals(listOf("/note"), SlashCommands.filterForInput("/n").map { it.command }.filter { it == "/note" })
        assertTrue(SlashCommands.filterForInput("/alarm 6:30am").isEmpty())
        assertTrue(SlashCommands.filterForInput("hello").isEmpty())
    }

    @Test
    fun slashCommandParserExtractsTypeAndBody() {
        val alarm = SlashCommands.parse("/alarm 6:30am wake up")
        assertEquals(SlashCommandType.ALARM, alarm.type)
        assertEquals("6:30am wake up", alarm.body)

        val list = SlashCommands.parse("/list")
        assertEquals(SlashCommandType.LIST, list.type)
        assertEquals("", list.body)

        val plain = SlashCommands.parse("call dad tomorrow")
        assertNull(plain.type)
        assertEquals("call dad tomorrow", plain.body)
    }

    @Test
    fun parseAgentActionSupportsAllSevenActions() {
        val createJson = """
            {"action":"create_reminder","reply":"Got it!","reminders":[{"title":"Call mom","triggerAtIso":"2026-12-12T18:00:00Z","isUrgent":true}]}
        """.trimIndent()
        val create = OpenAiCompatibleClient.parseAgentActionJson(createJson, zone) as AgentAction.CreateReminder
        assertEquals("Got it!", create.reply)
        assertEquals(1, create.reminders.size)
        assertEquals("Call mom", create.reminders[0].title)
        assertTrue(create.reminders[0].isUrgent)

        val planJson = """
            {"action":"propose_plan","reply":"Here's a plan","proposals":[
              {"title":"Gather docs","triggerAtIso":"2026-12-12T10:00:00Z","isUrgent":false},
              {"title":"Submit taxes","triggerAtIso":"2026-12-12T11:30:00Z","isUrgent":false}
            ]}
        """.trimIndent()
        val plan = OpenAiCompatibleClient.parseAgentActionJson(planJson, zone) as AgentAction.ProposePlan
        assertEquals(2, plan.proposals.size)
        assertEquals("Gather docs", plan.proposals[0].title)

        val alarmJson = """
            {"action":"set_alarm","reply":"Waking you up","alarm":{"hour":6,"minute":30,"label":"Gym","daysOfWeek":[2,4]}}
        """.trimIndent()
        val alarm = OpenAiCompatibleClient.parseAgentActionJson(alarmJson, zone) as AgentAction.SetAlarm
        assertEquals(6, alarm.alarm.hour)
        assertEquals(30, alarm.alarm.minute)
        assertEquals("Gym", alarm.alarm.label)
        assertEquals(listOf(Calendar.MONDAY, Calendar.WEDNESDAY), alarm.alarm.daysOfWeek)

        val editJson = """
            {"action":"edit_reminder","reply":"Moved it","reminderId":12,"title":"Call dad","triggerAtIso":"2026-12-13T09:00:00Z"}
        """.trimIndent()
        val edit = OpenAiCompatibleClient.parseAgentActionJson(editJson, zone) as AgentAction.EditReminder
        assertEquals(12L, edit.reminderId)
        assertEquals("Call dad", edit.title)
        assertNotNull(edit.triggerAtMs)

        val deleteJson = """{"action":"delete_reminder","reply":"Deleted it","reminderId":42}"""
        val del = OpenAiCompatibleClient.parseAgentActionJson(deleteJson, zone) as AgentAction.DeleteReminder
        assertEquals(42L, del.reminderId)

        val noteJson = """{"action":"save_note","reply":"Noted!","noteText":"Buy espresso beans"}"""
        val note = OpenAiCompatibleClient.parseAgentActionJson(noteJson, zone) as AgentAction.SaveNote
        assertEquals("Buy espresso beans", note.noteText)

        val chatJson = """{"action":"ask_clarification","reply":"Wait—9 AM or 8 PM?"}"""
        val chat = OpenAiCompatibleClient.parseAgentActionJson(chatJson, zone) as AgentAction.Chat
        assertEquals("Wait—9 AM or 8 PM?", chat.reply)
    }

    @Test
    fun activeRemindersSnapshotFormatsCompactly() {
        val t = Instant.parse("2026-12-12T18:00:00Z").toEpochMilli()
        val snapshot = OpenAiCompatibleClient.buildActiveRemindersSnapshot(
            reminders = listOf(
                ReminderEntity(
                    id = 12L,
                    title = "Call dad",
                    triggerAtMs = t,
                    createdAtMs = t - 1000L,
                    status = ReminderStatus.PENDING,
                    isUrgentNag = false,
                    containerId = 2L
                )
            ),
            containerNamesById = mapOf(2L to "Home"),
            zoneId = zone
        )
        assertTrue(snapshot.contains("[id=12] Call dad"))
        assertTrue(snapshot.contains("space=Home"))
        assertTrue(snapshot.contains("urgent=false"))
    }

    @Test
    fun alarmWithin24HoursDetectsTodayVsFutureDate() {
        val now = ZonedDateTime.of(2026, 12, 12, 10, 0, 0, 0, zone).toInstant().toEpochMilli()
        val tonight = ZonedDateTime.of(2026, 12, 12, 22, 0, 0, 0, zone).toInstant().toEpochMilli()
        val twoDaysLater = ZonedDateTime.of(2026, 12, 14, 10, 0, 0, 0, zone).toInstant().toEpochMilli()

        assertTrue(AlarmLauncher.isWithin24Hours(tonight, now))
        assertFalse(AlarmLauncher.isWithin24Hours(twoDaysLater, now))
    }
}
