package com.reminderapp.parser

import com.reminderapp.data.entity.ChatMessageEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class SourceLabelTest {

    @Test
    fun formatAiSourceLabelFormatsPrimaryAndBackupModels() {
        assertEquals(
            "Primary · qwen3.8-27b",
            OpenAiCompatibleClient.formatAiSourceLabel(false, "qwen/qwen3.8-27b")
        )
        assertEquals(
            "Backup · openrouter/free",
            OpenAiCompatibleClient.formatAiSourceLabel(true, "openrouter/free")
        )
        assertEquals(
            "Primary · gemini-3.8-flash",
            OpenAiCompatibleClient.formatAiSourceLabel(false, "gemini-3.8-flash")
        )
        assertEquals(
            "Backup · gpt-oss-20b",
            OpenAiCompatibleClient.formatAiSourceLabel(true, "openai/gpt-oss-20b")
        )
    }

    @Test
    fun formatAiSourceLabelHandlesEdgeCases() {
        assertEquals("Primary", OpenAiCompatibleClient.formatAiSourceLabel(false, ""))
        assertEquals("Backup", OpenAiCompatibleClient.formatAiSourceLabel(true, "   "))
        assertEquals(
            "Primary · openrouter/auto",
            OpenAiCompatibleClient.formatAiSourceLabel(false, " openrouter/auto ")
        )
        assertEquals(
            "Backup · vendor/model/latest",
            OpenAiCompatibleClient.formatAiSourceLabel(true, "vendor/model/latest")
        )
        assertEquals(
            "Primary · claude-sonnet",
            OpenAiCompatibleClient.formatAiSourceLabel(false, "  anthropic/claude-sonnet  ")
        )
    }

    @Test
    fun chatMessageEntityDefaultsSourceLabelToNull() {
        val entity = ChatMessageEntity(
            text = "Remind me tomorrow at 9am",
            isFromUser = true,
            timestampMs = 1_700_000_000_000L
        )
        assertNull(entity.sourceLabel)
    }

    @Test
    fun resultSuccessDefaultsModelNameAndUsedBackup() {
        val parsed = ParsedReminder(title = "Call mom", triggerAtMs = 1_700_000_000_000L, isUrgent = false)
        val parseResult = AiParseResult.Success(parsed)
        assertFalse(parseResult.usedBackup)
        assertEquals("", parseResult.modelName)

        val breakdownResult = BreakdownResult.Success(emptyList())
        assertFalse(breakdownResult.usedBackup)
        assertEquals("", breakdownResult.modelName)

        val agentResult = AgentRunResult.Success(AgentAction.Chat("Hi"))
        assertFalse(agentResult.usedBackup)
        assertEquals("", agentResult.modelName)
    }
}
