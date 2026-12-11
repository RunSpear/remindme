package com.reminderapp.parser

import com.reminderapp.data.AiEndpointConfig
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.SocketException
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.TextStyle
import java.util.Locale
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicBoolean

class OpenAiCompatibleClientTest {

    private val nyZone: ZoneId = ZoneId.of("America/New_York")
    private val utcZone: ZoneId = ZoneId.of("UTC")

    @Test
    fun normalizeChatCompletionsUrl_stripsTrailingSlashes() {
        assertEquals(
            "https://api.groq.com/openai/v1/chat/completions",
            OpenAiCompatibleClient.normalizeChatCompletionsUrl("https://api.groq.com/openai/v1")
        )
        assertEquals(
            "https://api.groq.com/openai/v1/chat/completions",
            OpenAiCompatibleClient.normalizeChatCompletionsUrl("  https://api.groq.com/openai/v1///  ")
        )
        assertEquals(
            "http://127.0.0.1:8080/v1/chat/completions",
            OpenAiCompatibleClient.normalizeChatCompletionsUrl("http://127.0.0.1:8080/v1/")
        )
    }

    @Test
    fun reasoningEffortForModel_mapsKnownPrefixesAndOmitsOthers() {
        assertEquals("none", OpenAiCompatibleClient.reasoningEffortForModel("qwen/qwen3.8-27b"))
        assertEquals("none", OpenAiCompatibleClient.reasoningEffortForModel("  Qwen/Qwen3-32B "))
        assertEquals("low", OpenAiCompatibleClient.reasoningEffortForModel("openai/gpt-oss-20b"))
        assertEquals("low", OpenAiCompatibleClient.reasoningEffortForModel("gemini-3.8-flash"))
        assertEquals("low", OpenAiCompatibleClient.reasoningEffortForModel("GEMINI-2.5-pro"))
        assertNull(OpenAiCompatibleClient.reasoningEffortForModel("openrouter/free"))
        assertNull(OpenAiCompatibleClient.reasoningEffortForModel("llama-3.3-70b"))
    }

    @Test
    fun buildChatCompletionPayload_handlesOptionalFieldsAcrossModels() {
        val qwenPayload = OpenAiCompatibleClient.buildChatCompletionPayload(
            modelName = "qwen/qwen3.8-27b",
            systemPrompt = "sys",
            userPrompt = "usr",
            includeOptionalFields = true
        )
        assertEquals("qwen/qwen3.8-27b", qwenPayload.getString("model"))
        assertEquals(0.2, qwenPayload.getDouble("temperature"), 0.0001)
        assertEquals("json_object", qwenPayload.getJSONObject("response_format").getString("type"))
        assertEquals("none", qwenPayload.getString("reasoning_effort"))
        assertEquals(2, qwenPayload.getJSONArray("messages").length())
        assertEquals("system", qwenPayload.getJSONArray("messages").getJSONObject(0).getString("role"))
        assertEquals("user", qwenPayload.getJSONArray("messages").getJSONObject(1).getString("role"))

        val geminiPayload = OpenAiCompatibleClient.buildChatCompletionPayload(
            modelName = "gemini-3.8-flash",
            systemPrompt = "sys",
            userPrompt = "usr",
            includeOptionalFields = true
        )
        assertEquals("json_object", geminiPayload.getJSONObject("response_format").getString("type"))
        assertEquals("low", geminiPayload.getString("reasoning_effort"))

        val llamaPayload = OpenAiCompatibleClient.buildChatCompletionPayload(
            modelName = "llama-3.3-70b",
            systemPrompt = "sys",
            userPrompt = "usr",
            includeOptionalFields = true
        )
        assertEquals("json_object", llamaPayload.getJSONObject("response_format").getString("type"))
        assertFalse(llamaPayload.has("reasoning_effort"))

        val fallbackPayload = OpenAiCompatibleClient.buildChatCompletionPayload(
            modelName = "qwen/qwen3.8-27b",
            systemPrompt = "sys",
            userPrompt = "usr",
            includeOptionalFields = false
        )
        assertFalse(fallbackPayload.has("response_format"))
        assertFalse(fallbackPayload.has("reasoning_effort"))
        assertEquals("qwen/qwen3.8-27b", fallbackPayload.getString("model"))
    }

    @Test
    fun isOptionalFieldRejection400_detectsRelevant400ErrorsOnly() {
        assertTrue(
            OpenAiCompatibleClient.isOptionalFieldRejection400(
                400,
                """{"error":{"message":"Unsupported parameter: reasoning_effort"}}"""
            )
        )
        assertTrue(
            OpenAiCompatibleClient.isOptionalFieldRejection400(
                400,
                """{"error":{"message":"Invalid RESPONSE_FORMAT"}}"""
            )
        )
        assertTrue(
            OpenAiCompatibleClient.isOptionalFieldRejection400(
                400,
                "This model does not support json_object mode"
            )
        )
        assertFalse(
            OpenAiCompatibleClient.isOptionalFieldRejection400(
                400,
                """{"error":{"message":"Model not found"}}"""
            )
        )
        assertFalse(
            OpenAiCompatibleClient.isOptionalFieldRejection400(
                401,
                """{"error":{"message":"reasoning_effort invalid"}}"""
            )
        )
    }

    @Test
    fun buildSevenDayCalendarLookup_producesSevenConsecutiveDays() {
        val createdAtMs = ZonedDateTime.of(2026, 12, 11, 10, 0, 0, 0, nyZone)
            .toInstant().toEpochMilli()

        val table = OpenAiCompatibleClient.buildSevenDayCalendarLookup(createdAtMs, nyZone)
        val lines = table.lines()
        assertEquals(7, lines.size)

        val startDate = LocalDate.of(2026, 12, 11)
        for (offset in 0..6) {
            val expectedDate = startDate.plusDays(offset.toLong())
            val expectedWeekday = expectedDate.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.US)
            assertTrue(
                "Expected line $offset to contain $expectedWeekday",
                lines[offset].contains(expectedWeekday)
            )
            assertTrue(
                "Expected line $offset to contain $expectedDate",
                lines[offset].contains(expectedDate.toString())
            )
        }
    }

    @Test
    fun extractMessageContent_parsesPlainAndFencedJson() {
        val plainResponse = """
            {
              "choices": [
                {
                  "message": {
                    "role": "assistant",
                    "content": "{\"title\": \"Pay rent\", \"triggerAtIso\": \"2026-12-12T09:00:00Z\", \"isUrgent\": false}"
                  }
                }
              ]
            }
        """.trimIndent()
        assertEquals(
            """{"title": "Pay rent", "triggerAtIso": "2026-12-12T09:00:00Z", "isUrgent": false}""",
            OpenAiCompatibleClient.extractMessageContent(plainResponse)
        )

        val fencedInner = "```json\n{\"title\": \"Call mom\"}\n```"
        val fencedResponse = JSONObject().put(
            "choices",
            JSONArray().put(
                JSONObject().put(
                    "message",
                    JSONObject().put("content", fencedInner)
                )
            )
        ).toString()
        assertEquals(
            """{"title": "Call mom"}""",
            OpenAiCompatibleClient.extractMessageContent(fencedResponse)
        )

        assertNull(OpenAiCompatibleClient.extractMessageContent("""{"choices": []}"""))
        assertNull(OpenAiCompatibleClient.extractMessageContent("""{"choices": [{"message": {"content": null}}]}"""))
        assertNull(OpenAiCompatibleClient.extractMessageContent("not json"))
    }

    @Test
    fun parseReminderJson_parsesValidAndRejectsInvalid() {
        val json = """{"title": "Submit quarterly taxes", "triggerAtIso": "2026-12-08T17:30:00Z", "isUrgent": true}"""
        val parsed = OpenAiCompatibleClient.parseReminderJson(json, utcZone)

        assertNotNull(parsed)
        assertEquals("Submit quarterly taxes", parsed!!.title)
        assertEquals(
            ZonedDateTime.of(2026, 12, 8, 17, 30, 0, 0, utcZone).toInstant().toEpochMilli(),
            parsed.triggerAtMs
        )
        assertTrue(parsed.isUrgent)

        val localJson = """{"title": "Evening walk", "triggerAtIso": "2026-12-07T20:00:00"}"""
        val parsedLocal = OpenAiCompatibleClient.parseReminderJson(localJson, nyZone)
        assertNotNull(parsedLocal)
        assertEquals(
            ZonedDateTime.of(2026, 12, 7, 20, 0, 0, 0, nyZone).toInstant().toEpochMilli(),
            parsedLocal!!.triggerAtMs
        )
        assertFalse(parsedLocal.isUrgent)

        assertNull(OpenAiCompatibleClient.parseReminderJson("", utcZone))
        assertNull(OpenAiCompatibleClient.parseReminderJson("not json at all", utcZone))
        assertNull(OpenAiCompatibleClient.parseReminderJson("""{"title": "   ", "triggerAtIso": "2026-12-08T09:00:00Z"}""", utcZone))
        assertNull(OpenAiCompatibleClient.parseReminderJson("""{"title": "Clean desk", "triggerAtIso": "not-a-date"}""", utcZone))
    }

    @Test
    fun parseBreakdownJson_acceptsBothObjectAndArrayFormats() {
        val objectJson = """
            {
              "steps": [
                {"title": "Gather W-2 forms", "offsetMinutes": 15, "durationMinutes": 20},
                {"title": "Review deductions", "offsetMinutes": 45, "durationMinutes": 25}
              ]
            }
        """.trimIndent()
        val objectSteps = OpenAiCompatibleClient.parseBreakdownJson(objectJson)
        assertNotNull(objectSteps)
        assertEquals(2, objectSteps!!.size)
        assertEquals(BreakdownStep("Gather W-2 forms", 15, 20), objectSteps[0])
        assertEquals(BreakdownStep("Review deductions", 45, 25), objectSteps[1])

        val arrayFenced = """
            ```json
            [
              {"title": "Open project doc"},
              {"title": "Outline first section", "durationMinutes": 0},
              {"title": "Draft intro", "offsetMinutes": 70, "durationMinutes": 300}
            ]
            ```
        """.trimIndent()
        val arraySteps = OpenAiCompatibleClient.parseBreakdownJson(arrayFenced)
        assertNotNull(arraySteps)
        assertEquals(3, arraySteps!!.size)
        assertEquals(BreakdownStep("Open project doc", 30, 20), arraySteps[0])
        assertEquals(BreakdownStep("Outline first section", 60, 20), arraySteps[1])
        assertEquals(BreakdownStep("Draft intro", 70, 120), arraySteps[2])

        assertNull(OpenAiCompatibleClient.parseBreakdownJson(""))
        assertNull(OpenAiCompatibleClient.parseBreakdownJson("[]"))
        assertNull(OpenAiCompatibleClient.parseBreakdownJson("""{"steps": []}"""))
        assertNull(OpenAiCompatibleClient.parseBreakdownJson("""[{"title": "   "}]"""))
    }

    @Test
    fun extractErrorMessage_parsesOpenAiAndFallbackPayloads() {
        assertEquals(
            "Incorrect API key provided",
            OpenAiCompatibleClient.extractErrorMessage(
                """{"error": {"message": "Incorrect API key provided", "type": "invalid_request_error"}}"""
            )
        )
        assertEquals(
            "Rate limit reached",
            OpenAiCompatibleClient.extractErrorMessage("""{"error": "Rate limit reached"}""")
        )
        assertEquals(
            "Service unavailable",
            OpenAiCompatibleClient.extractErrorMessage("  Service   unavailable \n ")
        )
    }

    @Test
    fun failover_primary429ThenBackup200_succeedsWithUsedBackupTrue() {
        val primaryServer = MockHttpServer { _, _ ->
            429 to """{"error": {"message": "Rate limit exceeded"}}"""
        }
        val backupServer = MockHttpServer { _, _ ->
            200 to chatSuccessJson("""{"title": "Dentist checkup", "triggerAtIso": "2026-12-12T10:00:00Z", "isUrgent": false}""")
        }

        try {
            val primary = AiEndpointConfig(primaryServer.baseUrl, "pk-1", "qwen/qwen3.8-27b")
            val backup = AiEndpointConfig(backupServer.baseUrl, "bk-1", "llama-3.3-70b")
            val createdAtMs = ZonedDateTime.of(2026, 12, 11, 9, 0, 0, 0, utcZone).toInstant().toEpochMilli()

            val result = OpenAiCompatibleClient.parseNaturalLanguageWithFailover(
                text = "Dentist tomorrow morning",
                createdAtMs = createdAtMs,
                zoneId = utcZone,
                primary = primary,
                backup = backup
            )

            assertTrue(result is AiParseResult.Success)
            val success = result as AiParseResult.Success
            assertTrue(success.usedBackup)
            assertEquals("Dentist checkup", success.parsed.title)
        } finally {
            primaryServer.stop()
            backupServer.stop()
        }
    }

    @Test
    fun failover_primary400ReasoningEffort_retriesSamePrimaryWithoutOptionalFields() {
        val recordedBodies = CopyOnWriteArrayList<JSONObject>()
        val primaryServer = MockHttpServer { body, _ ->
            val json = JSONObject(body)
            recordedBodies.add(json)
            if (recordedBodies.size == 1) {
                400 to """{"error": {"message": "Unknown parameter: reasoning_effort"}}"""
            } else {
                200 to chatSuccessJson("""{"title": "Pay electric bill", "triggerAtIso": "2026-12-11T18:00:00Z", "isUrgent": true}""")
            }
        }
        val backupCalled = CopyOnWriteArrayList<String>()
        val backupServer = MockHttpServer { body, _ ->
            backupCalled.add(body)
            200 to chatSuccessJson("""{"title": "Should not reach backup", "triggerAtIso": "2026-12-11T18:00:00Z", "isUrgent": false}""")
        }

        try {
            val primary = AiEndpointConfig(primaryServer.baseUrl, "pk-1", "qwen/qwen3.8-27b")
            val backup = AiEndpointConfig(backupServer.baseUrl, "bk-1", "llama-3.3-70b")
            val createdAtMs = ZonedDateTime.of(2026, 12, 11, 9, 0, 0, 0, utcZone).toInstant().toEpochMilli()

            val result = OpenAiCompatibleClient.parseNaturalLanguageWithFailover(
                text = "Urgent pay electric bill tonight",
                createdAtMs = createdAtMs,
                zoneId = utcZone,
                primary = primary,
                backup = backup
            )

            assertTrue(result is AiParseResult.Success)
            val success = result as AiParseResult.Success
            assertFalse(success.usedBackup)
            assertEquals("Pay electric bill", success.parsed.title)
            assertTrue(success.parsed.isUrgent)
            assertEquals(2, recordedBodies.size)
            assertTrue(recordedBodies[0].has("reasoning_effort"))
            assertTrue(recordedBodies[0].has("response_format"))
            assertFalse(recordedBodies[1].has("reasoning_effort"))
            assertFalse(recordedBodies[1].has("response_format"))
            assertTrue(backupCalled.isEmpty())
        } finally {
            primaryServer.stop()
            backupServer.stop()
        }
    }

    @Test
    fun failover_primary401AndBackup403_returnsPermanentFailure() {
        val primaryServer = MockHttpServer { _, _ ->
            401 to """{"error": {"message": "Invalid primary key"}}"""
        }
        val backupServer = MockHttpServer { _, _ ->
            403 to """{"error": {"message": "Forbidden backup key"}}"""
        }

        try {
            val primary = AiEndpointConfig(primaryServer.baseUrl, "pk-bad", "qwen/qwen3.8-27b")
            val backup = AiEndpointConfig(backupServer.baseUrl, "bk-bad", "llama-3.3-70b")
            val createdAtMs = ZonedDateTime.of(2026, 12, 11, 9, 0, 0, 0, utcZone).toInstant().toEpochMilli()

            val result = OpenAiCompatibleClient.parseNaturalLanguageWithFailover(
                text = "Call Alex later",
                createdAtMs = createdAtMs,
                zoneId = utcZone,
                primary = primary,
                backup = backup
            )

            assertTrue(result is AiParseResult.PermanentFailure)
            val failure = result as AiParseResult.PermanentFailure
            assertTrue(failure.reason.contains("401"))
            assertTrue(failure.reason.contains("403"))
        } finally {
            primaryServer.stop()
            backupServer.stop()
        }
    }

    @Test
    fun failover_primary401AndBackup503_returnsRetryableFailure() {
        val primaryServer = MockHttpServer { _, _ ->
            401 to """{"error": {"message": "Invalid primary key"}}"""
        }
        val backupServer = MockHttpServer { _, _ ->
            503 to """{"error": {"message": "Service temporarily unavailable"}}"""
        }

        try {
            val primary = AiEndpointConfig(primaryServer.baseUrl, "pk-bad", "qwen/qwen3.8-27b")
            val backup = AiEndpointConfig(backupServer.baseUrl, "bk-ok", "llama-3.3-70b")
            val createdAtMs = ZonedDateTime.of(2026, 12, 11, 9, 0, 0, 0, utcZone).toInstant().toEpochMilli()

            val result = OpenAiCompatibleClient.parseNaturalLanguageWithFailover(
                text = "Call Alex later",
                createdAtMs = createdAtMs,
                zoneId = utcZone,
                primary = primary,
                backup = backup
            )

            assertTrue(result is AiParseResult.RetryableFailure)
        } finally {
            primaryServer.stop()
            backupServer.stop()
        }
    }

    @Test
    fun breakdownFailover_primary500ThenBackup200_succeedsWithUsedBackupTrue() {
        val primaryServer = MockHttpServer { _, _ ->
            500 to """{"error": {"message": "Internal error"}}"""
        }
        val backupServer = MockHttpServer { _, _ ->
            200 to chatSuccessJson(
                """{"steps": [{"title": "Clear desk", "offsetMinutes": 10, "durationMinutes": 15}, {"title": "Sort mail", "offsetMinutes": 30, "durationMinutes": 20}]}"""
            )
        }

        try {
            val primary = AiEndpointConfig(primaryServer.baseUrl, "pk-1", "qwen/qwen3.8-27b")
            val backup = AiEndpointConfig(backupServer.baseUrl, "bk-1", "llama-3.3-70b")

            val result = OpenAiCompatibleClient.breakDownTaskWithFailover(
                taskTitle = "Clean study",
                nowMs = 1_765_443_600_000L,
                zoneId = utcZone,
                primary = primary,
                backup = backup
            )

            assertTrue(result is BreakdownResult.Success)
            val success = result as BreakdownResult.Success
            assertTrue(success.usedBackup)
            assertEquals(2, success.steps.size)
            assertEquals("Clear desk", success.steps[0].title)
        } finally {
            primaryServer.stop()
            backupServer.stop()
        }
    }

    @Test
    fun testConnection_validatesConfigAndReportsSuccessOrFailure() {
        val unconfigured = OpenAiCompatibleClient.testConnection(
            AiEndpointConfig(baseUrl = "", apiKey = "k", modelName = "m")
        )
        assertTrue(unconfigured is ConnectionTestResult.Failure)
        assertNull((unconfigured as ConnectionTestResult.Failure).httpStatus)

        val okServer = MockHttpServer { _, authHeader ->
            assertEquals("Bearer test-key", authHeader)
            200 to chatSuccessJson("""{"ok": true}""")
        }
        val errServer = MockHttpServer { _, _ ->
            401 to """{"error": {"message": "Unauthorized"}}"""
        }

        try {
            val okResult = OpenAiCompatibleClient.testConnection(
                AiEndpointConfig(okServer.baseUrl, "test-key", "qwen/qwen3.8-27b")
            )
            assertTrue(okResult is ConnectionTestResult.Success)

            val errResult = OpenAiCompatibleClient.testConnection(
                AiEndpointConfig(errServer.baseUrl, "bad-key", "qwen/qwen3.8-27b")
            )
            assertTrue(errResult is ConnectionTestResult.Failure)
            val failure = errResult as ConnectionTestResult.Failure
            assertEquals(401, failure.httpStatus)
            assertTrue(failure.message.contains("Unauthorized"))
        } finally {
            okServer.stop()
            errServer.stop()
        }
    }

    private class MockHttpServer(
        private val handler: (requestBody: String, authorizationHeader: String?) -> Pair<Int, String>
    ) {
        private val serverSocket = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
        private val stopped = AtomicBoolean(false)

        val baseUrl: String
            get() = "http://127.0.0.1:${serverSocket.localPort}/v1"

        private val workerThread = Thread {
            while (!stopped.get()) {
                val socket = try {
                    serverSocket.accept()
                } catch (_: SocketException) {
                    break
                }
                try {
                    socket.soTimeout = 5_000
                    val input = socket.getInputStream()
                    val requestLine = readLineCrLf(input) ?: continue
                    if (requestLine.isBlank()) continue

                    var contentLength = 0
                    var authHeader: String? = null
                    while (true) {
                        val line = readLineCrLf(input) ?: break
                        if (line.isEmpty()) break
                        val colonIndex = line.indexOf(':')
                        if (colonIndex > 0) {
                            val name = line.substring(0, colonIndex).trim().lowercase(Locale.ROOT)
                            val value = line.substring(colonIndex + 1).trim()
                            when (name) {
                                "content-length" -> contentLength = value.toIntOrNull() ?: 0
                                "authorization" -> authHeader = value
                            }
                        }
                    }

                    val bodyBytes = ByteArray(contentLength)
                    var read = 0
                    while (read < contentLength) {
                        val n = input.read(bodyBytes, read, contentLength - read)
                        if (n == -1) break
                        read += n
                    }
                    val reqBody = String(bodyBytes, 0, read, Charsets.UTF_8)

                    val (status, respBody) = handler(reqBody, authHeader)
                    val respBytes = respBody.toByteArray(Charsets.UTF_8)
                    val reason = when (status) {
                        200 -> "OK"
                        400 -> "Bad Request"
                        401 -> "Unauthorized"
                        403 -> "Forbidden"
                        429 -> "Too Many Requests"
                        500 -> "Internal Server Error"
                        503 -> "Service Unavailable"
                        else -> "Status"
                    }
                    val header = buildString {
                        append("HTTP/1.1 ").append(status).append(' ').append(reason).append("\r\n")
                        append("Content-Type: application/json; charset=UTF-8\r\n")
                        append("Content-Length: ").append(respBytes.size).append("\r\n")
                        append("Connection: close\r\n")
                        append("\r\n")
                    }
                    val out = socket.getOutputStream()
                    out.write(header.toByteArray(Charsets.US_ASCII))
                    out.write(respBytes)
                    out.flush()
                } finally {
                    try {
                        socket.close()
                    } catch (_: Exception) {
                        // Ignore close failures in test server
                    }
                }
            }
        }.apply {
            isDaemon = true
            start()
        }

        fun stop() {
            if (stopped.compareAndSet(false, true)) {
                try {
                    serverSocket.close()
                } catch (_: Exception) {
                    // Ignore close failures
                }
                workerThread.join(1_000)
            }
        }

        private fun readLineCrLf(input: InputStream): String? {
            val baos = ByteArrayOutputStream()
            var prev = -1
            while (true) {
                val b = input.read()
                if (b == -1) {
                    return if (baos.size() == 0) null else baos.toString(Charsets.UTF_8.name())
                }
                if (b == '\n'.code) {
                    val bytes = baos.toByteArray()
                    val len = if (prev == '\r'.code && bytes.isNotEmpty()) bytes.size - 1 else bytes.size
                    return String(bytes, 0, len, Charsets.UTF_8)
                }
                baos.write(b)
                prev = b
            }
        }
    }

    private fun chatSuccessJson(content: String): String {
        return JSONObject().put(
            "choices",
            JSONArray().put(
                JSONObject().put(
                    "message",
                    JSONObject()
                        .put("role", "assistant")
                        .put("content", content)
                )
            )
        ).toString()
    }
}
