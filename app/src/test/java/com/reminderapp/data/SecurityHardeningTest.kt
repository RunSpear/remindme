package com.reminderapp.data

import com.reminderapp.data.entity.ReminderEntity
import com.reminderapp.data.entity.ReminderStatus
import com.reminderapp.parser.AiParseResult
import com.reminderapp.parser.ConnectionTestResult
import com.reminderapp.parser.OpenAiCompatibleClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId

class SecurityHardeningTest {

    @Test
    fun validateEndpointUrl_allowsHttpsAndLocalLanHttpAndRejectsRemoteInsecure() {
        assertNull(OpenAiCompatibleClient.validateEndpointUrl("https://api.groq.com/openai/v1"))
        assertNull(OpenAiCompatibleClient.validateEndpointUrl("http://127.0.0.1:8080/v1"))
        assertNull(OpenAiCompatibleClient.validateEndpointUrl("http://localhost:11434/v1"))
        assertNull(OpenAiCompatibleClient.validateEndpointUrl("http://192.168.1.5:1234/v1"))
        assertNull(OpenAiCompatibleClient.validateEndpointUrl("http://10.0.2.2:8080/v1"))
        assertNull(OpenAiCompatibleClient.validateEndpointUrl("http://172.16.0.10:8080/v1"))
        assertNull(OpenAiCompatibleClient.validateEndpointUrl("http://172.31.255.2:8080/v1"))
        assertNull(OpenAiCompatibleClient.validateEndpointUrl("http://[::1]:11434/v1"))

        assertNotNull(OpenAiCompatibleClient.validateEndpointUrl("http://api.groq.com/openai/v1"))
        assertNotNull(OpenAiCompatibleClient.validateEndpointUrl("http://172.32.0.1:8080/v1"))
        assertNotNull(OpenAiCompatibleClient.validateEndpointUrl("http://localhost.evil.com/v1"))
        assertNotNull(OpenAiCompatibleClient.validateEndpointUrl("ftp://example.com"))
        assertNotNull(OpenAiCompatibleClient.validateEndpointUrl(""))
        assertNotNull(OpenAiCompatibleClient.validateEndpointUrl("   "))
        assertNotNull(OpenAiCompatibleClient.validateEndpointUrl("not a url"))
    }

    @Test
    fun remoteHttpEndpoint_isRejectedBeforeNetworkCall() {
        val insecureEndpoint = AiEndpointConfig(
            baseUrl = "http://api.groq.com/openai/v1",
            apiKey = "gsk_supersecretkey123456",
            modelName = "qwen/qwen3.8-27b"
        )

        val testResult = OpenAiCompatibleClient.testConnection(insecureEndpoint)
        assertTrue(testResult is ConnectionTestResult.Failure)
        val failure = testResult as ConnectionTestResult.Failure
        assertNull(failure.httpStatus)
        assertTrue(failure.message.contains("HTTPS", ignoreCase = true))

        val parseResult = OpenAiCompatibleClient.parseNaturalLanguageWithFailover(
            text = "Buy milk tomorrow at 9am",
            createdAtMs = 1_765_443_600_000L,
            zoneId = ZoneId.of("UTC"),
            primary = insecureEndpoint
        )
        assertTrue(parseResult is AiParseResult.PermanentFailure)
        val parseFailure = parseResult as AiParseResult.PermanentFailure
        assertTrue(parseFailure.reason.contains("HTTPS", ignoreCase = true))
        assertFalse(parseFailure.reason.contains("gsk_supersecretkey123456"))
    }

    @Test
    fun redactSecrets_scrubsExplicitKeysAndKnownTokenFormatsPreservingMessage() {
        val raw = "Auth failed for custom-secret-key-99 with Bearer header_tok_abcdef, " +
            "gsk_1234567890abcdef, sk-proj-9876543210abcd, and AIzaSyDummyKey123456789."
        val redacted = OpenAiCompatibleClient.redactSecrets(
            message = raw,
            secrets = listOf("custom-secret-key-99", "short")
        )

        assertFalse(redacted.contains("custom-secret-key-99"))
        assertFalse(redacted.contains("header_tok_abcdef"))
        assertFalse(redacted.contains("gsk_1234567890abcdef"))
        assertFalse(redacted.contains("sk-proj-9876543210abcd"))
        assertFalse(redacted.contains("AIzaSyDummyKey123456789"))
        assertTrue(redacted.contains("[REDACTED]"))
        assertTrue(redacted.contains("Auth failed for"))

        val normalError = "HTTP 429: Rate limit exceeded; retry in 10s"
        assertEquals(
            normalError,
            OpenAiCompatibleClient.redactSecrets(normalError, listOf("my-api-key-123"))
        )
    }

    @Test
    fun extractErrorMessage_redactsSecretsInsideJsonPayloads() {
        val payload = """{"error":{"message":"Invalid API key provided: gsk_abcdef1234567890 using my-custom-secret-xyz"}}"""
        val extracted = OpenAiCompatibleClient.extractErrorMessage(
            errorBody = payload,
            secrets = listOf("my-custom-secret-xyz")
        )

        assertFalse(extracted.contains("gsk_abcdef1234567890"))
        assertFalse(extracted.contains("my-custom-secret-xyz"))
        assertTrue(extracted.contains("Invalid API key provided:"))
        assertTrue(extracted.contains("[REDACTED]"))
    }

    @Test
    fun keystoreSecretBox_recognizesEncryptedPayloadPrefixAndLegacyPlaintext() {
        assertTrue(KeystoreSecretBox.isEncryptedPayload("enc:v1:abc123=="))
        assertFalse(KeystoreSecretBox.isEncryptedPayload("gsk_legacy_plaintext_key"))
        assertFalse(KeystoreSecretBox.isEncryptedPayload(""))

        val blankResult = KeystoreSecretBox.decrypt("")
        assertEquals("", blankResult.value)
        assertFalse(blankResult.needsMigration)

        val legacyResult = KeystoreSecretBox.decrypt("gsk_legacy_plaintext_key")
        assertEquals("gsk_legacy_plaintext_key", legacyResult.value)
        assertTrue(legacyResult.needsMigration)
    }

    @Test
    fun obsidianVaultManager_sanitizesControlCharsInReminderTitles() {
        val zone = ZoneId.of("UTC")
        val reminders = listOf(
            ReminderEntity(
                id = 1L,
                title = "Pay\r\nrent\u0000today",
                triggerAtMs = 1_765_443_600_000L,
                createdAtMs = 1_765_440_000_000L,
                status = ReminderStatus.PENDING,
                containerId = 1L
            ),
            ReminderEntity(
                id = 2L,
                title = "Call\nAlex\u0000",
                triggerAtMs = 1_765_440_000_000L,
                createdAtMs = 1_765_430_000_000L,
                status = ReminderStatus.DONE,
                containerId = 1L
            )
        )

        val markdown = ObsidianVaultManager.renderBotRemindersMarkdown(
            reminders = reminders,
            containerNamesById = mapOf(1L to "Main"),
            nowMs = 1_765_440_000_000L,
            zoneId = zone
        )

        assertTrue(markdown.contains("- [ ] Pay renttoday —"))
        assertTrue(markdown.contains("- [x] Call Alex #Main"))
        assertFalse(markdown.contains('\u0000'))
    }
}
