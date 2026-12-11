package com.reminderapp.parser

import com.reminderapp.data.AiEndpointConfig
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.time.Instant
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.time.format.TextStyle
import java.util.Locale

data class BreakdownStep(
    val title: String,
    val offsetMinutes: Int,
    val durationMinutes: Int
)

sealed class AiParseResult {
    data class Success(val parsed: ParsedReminder, val usedBackup: Boolean = false) : AiParseResult()
    data class RetryableFailure(val reason: String) : AiParseResult()
    data class PermanentFailure(val reason: String) : AiParseResult()
}

sealed class BreakdownResult {
    data class Success(val steps: List<BreakdownStep>, val usedBackup: Boolean = false) : BreakdownResult()
    data class Error(val message: String) : BreakdownResult()
}

sealed class ConnectionTestResult {
    data class Success(val latencyMs: Long) : ConnectionTestResult()
    data class Failure(val httpStatus: Int?, val message: String) : ConnectionTestResult()
}

object OpenAiCompatibleClient {

    private const val CONNECT_TIMEOUT_MS = 12_000
    private const val READ_TIMEOUT_MS = 20_000
    private const val TEMPERATURE = 0.2
    private const val MAX_ERROR_MESSAGE_LENGTH = 200

    fun parseNaturalLanguageWithFailover(
        text: String,
        createdAtMs: Long,
        zoneId: ZoneId = ZoneId.systemDefault(),
        primary: AiEndpointConfig,
        backup: AiEndpointConfig? = null
    ): AiParseResult {
        val trimmedText = text.trim()
        if (trimmedText.isEmpty()) {
            return AiParseResult.PermanentFailure("Reminder text is empty.")
        }

        val endpoints = configuredEndpoints(primary, backup)
        if (endpoints.isEmpty()) {
            return AiParseResult.RetryableFailure("No AI endpoint is configured.")
        }

        val createdAtIso = ZonedDateTime.ofInstant(Instant.ofEpochMilli(createdAtMs), zoneId)
            .format(DateTimeFormatter.ISO_OFFSET_DATE_TIME)
        val calendarLookup = buildSevenDayCalendarLookup(createdAtMs, zoneId)

        val systemPrompt = buildString {
            appendLine("You are a reminder extraction assistant.")
            appendLine("Convert the user's message into a single scheduled reminder relative to created_at.")
            appendLine("created_at: $createdAtIso")
            appendLine("timezone: ${zoneId.id}")
            appendLine("7-day calendar:")
            appendLine(calendarLookup)
            appendLine()
            appendLine("Return ONLY a strict JSON object with this exact schema:")
            appendLine("""{"title": "clean task text", "triggerAtIso": "ISO-8601 datetime with offset", "isUrgent": false}""")
            appendLine("Rules:")
            appendLine("- Resolve relative expressions (e.g. 'later', 'before bed', 'this weekend', 'Friday morning', 'in an hour') using created_at, timezone, and the 7-day calendar above.")
            appendLine("- Preserve the timezone offset in triggerAtIso.")
            appendLine("- Make title concise and clean without scheduling filler.")
            appendLine("- Set isUrgent to true only if the message conveys urgency (e.g. urgent, ASAP, !).")
        }

        return when (
            val outcome = executeWithEndpointFailover(
                endpoints = endpoints,
                systemPrompt = systemPrompt,
                userPrompt = trimmedText,
                parser = { content -> parseReminderJson(content, zoneId) }
            )
        ) {
            is FailoverOutcome.Succeeded ->
                AiParseResult.Success(outcome.value, usedBackup = outcome.usedBackup)

            is FailoverOutcome.AllFailed -> {
                if (outcome.anyRetryable) {
                    AiParseResult.RetryableFailure(outcome.summaryReason)
                } else {
                    AiParseResult.PermanentFailure(outcome.summaryReason)
                }
            }
        }
    }

    fun breakDownTaskWithFailover(
        taskTitle: String,
        nowMs: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault(),
        primary: AiEndpointConfig,
        backup: AiEndpointConfig? = null
    ): BreakdownResult {
        val trimmedTitle = taskTitle.trim()
        if (trimmedTitle.isEmpty()) {
            return BreakdownResult.Error("Task title is empty.")
        }

        val endpoints = configuredEndpoints(primary, backup)
        if (endpoints.isEmpty()) {
            return BreakdownResult.Error("Configure an AI provider in Settings to use Break down.")
        }

        val nowIso = ZonedDateTime.ofInstant(Instant.ofEpochMilli(nowMs), zoneId)
            .format(DateTimeFormatter.ISO_OFFSET_DATE_TIME)

        val systemPrompt = buildString {
            appendLine("You are an ADHD-friendly task coach.")
            appendLine("Break down the user's task into 3 to 5 concrete, low-friction micro-tasks (15 to 30 minutes each).")
            appendLine("current_time: $nowIso")
            appendLine("timezone: ${zoneId.id}")
            appendLine()
            appendLine("Return ONLY a strict JSON object with this exact schema:")
            appendLine("""{"steps": [{"title": "short actionable step", "offsetMinutes": 15, "durationMinutes": 20}]}""")
            appendLine("Rules:")
            appendLine("- Each step must be specific, small, and easy to start.")
            appendLine("- offsetMinutes is minutes from now when the step should start (staggered sequentially).")
            appendLine("- durationMinutes is estimated duration between 15 and 30 minutes.")
        }

        return when (
            val outcome = executeWithEndpointFailover(
                endpoints = endpoints,
                systemPrompt = systemPrompt,
                userPrompt = trimmedTitle,
                parser = { content -> parseBreakdownJson(content) }
            )
        ) {
            is FailoverOutcome.Succeeded ->
                BreakdownResult.Success(outcome.value, usedBackup = outcome.usedBackup)

            is FailoverOutcome.AllFailed ->
                BreakdownResult.Error(outcome.summaryReason)
        }
    }

    fun testConnection(endpoint: AiEndpointConfig): ConnectionTestResult {
        if (!endpoint.isConfigured) {
            return ConnectionTestResult.Failure(
                httpStatus = null,
                message = "Fill in Base URL, API Key, and Model Name"
            )
        }

        val startNs = System.nanoTime()
        val http = executeChatCompletionWithOptionalFallback(
            endpoint = endpoint,
            systemPrompt = """Reply with {"ok": true}""",
            userPrompt = """Reply with {"ok": true}"""
        )
        val latencyMs = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(0L)

        return when (http) {
            is HttpOutcome.Success -> ConnectionTestResult.Success(latencyMs)
            is HttpOutcome.HttpError -> {
                val shortMsg = extractErrorMessage(http.body).ifBlank { "Request failed" }
                ConnectionTestResult.Failure(http.code, "HTTP ${http.code}: $shortMsg")
            }
            is HttpOutcome.NetworkError ->
                ConnectionTestResult.Failure(null, http.message.ifBlank { "Connection failed" })
        }
    }

    fun normalizeChatCompletionsUrl(baseUrl: String): String {
        val trimmed = baseUrl.trim().trimEnd('/')
        return "$trimmed/chat/completions"
    }

    fun reasoningEffortForModel(modelName: String): String? {
        val normalized = modelName.trim().lowercase(Locale.ROOT)
        return when {
            normalized.startsWith("qwen/") -> "none"
            normalized.startsWith("openai/gpt-oss") || normalized.startsWith("gemini-") -> "low"
            else -> null
        }
    }

    fun buildChatCompletionPayload(
        modelName: String,
        systemPrompt: String,
        userPrompt: String,
        includeOptionalFields: Boolean = true
    ): JSONObject {
        val trimmedModel = modelName.trim()
        val messages = JSONArray()
            .put(JSONObject().put("role", "system").put("content", systemPrompt))
            .put(JSONObject().put("role", "user").put("content", userPrompt))

        return JSONObject().apply {
            put("model", trimmedModel)
            put("messages", messages)
            put("temperature", TEMPERATURE)
            if (includeOptionalFields) {
                put("response_format", JSONObject().put("type", "json_object"))
                val effort = reasoningEffortForModel(trimmedModel)
                if (effort != null) {
                    put("reasoning_effort", effort)
                }
            }
        }
    }

    fun isOptionalFieldRejection400(httpCode: Int, errorBody: String): Boolean {
        if (httpCode != 400) return false
        val lower = errorBody.lowercase(Locale.ROOT)
        return lower.contains("response_format") ||
            lower.contains("reasoning_effort") ||
            lower.contains("json_object")
    }

    fun buildSevenDayCalendarLookup(createdAtMs: Long, zoneId: ZoneId): String {
        val baseDate = Instant.ofEpochMilli(createdAtMs).atZone(zoneId).toLocalDate()
        return buildString {
            for (offset in 0..6) {
                val date = baseDate.plusDays(offset.toLong())
                val weekday = date.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.US)
                val label = when (offset) {
                    0 -> "Day 0 (Today)"
                    1 -> "Day 1 (Tomorrow)"
                    else -> "Day $offset"
                }
                appendLine("$label: $weekday $date")
            }
        }.trimEnd()
    }

    fun extractMessageContent(responseBody: String): String? {
        return try {
            val root = JSONObject(responseBody)
            val choices = root.optJSONArray("choices") ?: return null
            if (choices.length() == 0) return null
            val message = choices.optJSONObject(0)?.optJSONObject("message") ?: return null
            if (!message.has("content") || message.isNull("content")) return null
            val raw = message.optString("content", "")
            val cleaned = stripMarkdownFences(raw)
            cleaned.takeIf { it.isNotBlank() }
        } catch (_: JSONException) {
            null
        }
    }

    fun parseReminderJson(
        jsonText: String,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): ParsedReminder? {
        val cleaned = stripMarkdownFences(jsonText)
        if (cleaned.isEmpty()) return null

        return try {
            val obj = when {
                cleaned.startsWith("{") -> JSONObject(cleaned)
                cleaned.startsWith("[") -> JSONArray(cleaned).optJSONObject(0) ?: return null
                else -> return null
            }

            if (!obj.has("title") || obj.isNull("title")) return null
            val title = obj.optString("title", "").trim()
            if (title.isEmpty()) return null

            if (!obj.has("triggerAtIso") || obj.isNull("triggerAtIso")) return null
            val iso = obj.optString("triggerAtIso", "").trim()
            if (iso.isEmpty()) return null

            val triggerAtMs = parseIsoToEpochMillis(iso, zoneId) ?: return null
            val isUrgent = obj.optBoolean("isUrgent", false)

            ParsedReminder(
                title = title,
                triggerAtMs = triggerAtMs,
                isUrgent = isUrgent
            )
        } catch (_: JSONException) {
            null
        }
    }

    fun parseBreakdownJson(jsonText: String): List<BreakdownStep>? {
        val cleaned = stripMarkdownFences(jsonText)
        if (cleaned.isEmpty()) return null

        return try {
            val array = when {
                cleaned.startsWith("[") -> JSONArray(cleaned)
                cleaned.startsWith("{") -> JSONObject(cleaned).optJSONArray("steps") ?: return null
                else -> return null
            }

            val steps = mutableListOf<BreakdownStep>()
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                if (!obj.has("title") || obj.isNull("title")) continue
                val title = obj.optString("title", "").trim()
                if (title.isEmpty()) continue

                val offsetMinutes = if (obj.has("offsetMinutes") && !obj.isNull("offsetMinutes")) {
                    obj.optInt("offsetMinutes", (steps.size + 1) * 30).coerceAtLeast(0)
                } else {
                    (steps.size + 1) * 30
                }

                val durationMinutes = if (obj.has("durationMinutes") && !obj.isNull("durationMinutes")) {
                    val raw = obj.optInt("durationMinutes", 20)
                    if (raw <= 0) 20 else raw.coerceIn(5, 120)
                } else {
                    20
                }

                steps.add(
                    BreakdownStep(
                        title = title,
                        offsetMinutes = offsetMinutes,
                        durationMinutes = durationMinutes
                    )
                )
            }

            steps.ifEmpty { null }
        } catch (_: JSONException) {
            null
        }
    }

    fun extractErrorMessage(errorBody: String): String {
        val trimmed = errorBody.trim()
        if (trimmed.isEmpty()) return ""

        try {
            val root = JSONObject(trimmed)
            val errorObj = root.optJSONObject("error")
            if (errorObj != null && !errorObj.isNull("message")) {
                val msg = errorObj.optString("message", "").normalizeWhitespace()
                if (msg.isNotEmpty()) return msg.take(MAX_ERROR_MESSAGE_LENGTH)
            }
            if (root.opt("error") is String) {
                val msg = root.optString("error", "").normalizeWhitespace()
                if (msg.isNotEmpty()) return msg.take(MAX_ERROR_MESSAGE_LENGTH)
            }
            if (root.opt("message") is String) {
                val msg = root.optString("message", "").normalizeWhitespace()
                if (msg.isNotEmpty()) return msg.take(MAX_ERROR_MESSAGE_LENGTH)
            }
        } catch (_: JSONException) {
            // Fall back to plain-text trimming below.
        }

        return trimmed.normalizeWhitespace().take(MAX_ERROR_MESSAGE_LENGTH)
    }

    private data class EndpointSlot(
        val label: String,
        val config: AiEndpointConfig,
        val usedBackup: Boolean
    )

    private sealed class FailoverOutcome<out T> {
        data class Succeeded<T>(val value: T, val usedBackup: Boolean) : FailoverOutcome<T>()
        data class AllFailed(val anyRetryable: Boolean, val summaryReason: String) : FailoverOutcome<Nothing>()
    }

    private data class AttemptFailure(
        val label: String,
        val isRetryable: Boolean,
        val reason: String
    )

    private sealed class HttpOutcome {
        data class Success(val body: String) : HttpOutcome()
        data class HttpError(val code: Int, val body: String) : HttpOutcome()
        data class NetworkError(val message: String) : HttpOutcome()
    }

    private fun configuredEndpoints(
        primary: AiEndpointConfig,
        backup: AiEndpointConfig?
    ): List<EndpointSlot> = buildList {
        if (primary.isConfigured) {
            add(EndpointSlot(label = "Primary", config = primary, usedBackup = false))
        }
        if (backup != null && backup.isConfigured) {
            add(EndpointSlot(label = "Backup", config = backup, usedBackup = true))
        }
    }

    private fun <T> executeWithEndpointFailover(
        endpoints: List<EndpointSlot>,
        systemPrompt: String,
        userPrompt: String,
        parser: (String) -> T?
    ): FailoverOutcome<T> {
        val failures = mutableListOf<AttemptFailure>()

        for (slot in endpoints) {
            when (
                val http = executeChatCompletionWithOptionalFallback(
                    endpoint = slot.config,
                    systemPrompt = systemPrompt,
                    userPrompt = userPrompt
                )
            ) {
                is HttpOutcome.NetworkError -> {
                    failures.add(
                        AttemptFailure(
                            label = slot.label,
                            isRetryable = true,
                            reason = http.message.ifBlank { "Network error" }
                        )
                    )
                }

                is HttpOutcome.HttpError -> {
                    val detail = extractErrorMessage(http.body)
                    val reason = if (detail.isNotBlank()) "HTTP ${http.code}: $detail" else "HTTP ${http.code}"
                    val retryable = http.code == 408 || http.code == 429 || http.code in 500..599
                    failures.add(
                        AttemptFailure(
                            label = slot.label,
                            isRetryable = retryable,
                            reason = reason
                        )
                    )
                }

                is HttpOutcome.Success -> {
                    val content = extractMessageContent(http.body)
                    if (content.isNullOrBlank()) {
                        failures.add(
                            AttemptFailure(
                                label = slot.label,
                                isRetryable = true,
                                reason = "AI returned an empty response."
                            )
                        )
                    } else {
                        val parsed = parser(content)
                        if (parsed != null) {
                            return FailoverOutcome.Succeeded(parsed, usedBackup = slot.usedBackup)
                        }
                        failures.add(
                            AttemptFailure(
                                label = slot.label,
                                isRetryable = true,
                                reason = "Could not parse JSON from AI response."
                            )
                        )
                    }
                }
            }
        }

        val anyRetryable = failures.any { it.isRetryable }
        val summary = if (failures.size == 1) {
            failures.first().reason
        } else {
            failures.joinToString("; ") { "${it.label} (${it.reason})" }
        }
        return FailoverOutcome.AllFailed(anyRetryable = anyRetryable, summaryReason = summary)
    }

    private fun executeChatCompletionWithOptionalFallback(
        endpoint: AiEndpointConfig,
        systemPrompt: String,
        userPrompt: String
    ): HttpOutcome {
        val initialPayload = buildChatCompletionPayload(
            modelName = endpoint.modelName,
            systemPrompt = systemPrompt,
            userPrompt = userPrompt,
            includeOptionalFields = true
        )
        val firstAttempt = executeChatCompletion(endpoint, initialPayload)
        if (firstAttempt is HttpOutcome.HttpError &&
            isOptionalFieldRejection400(firstAttempt.code, firstAttempt.body)
        ) {
            val fallbackPayload = buildChatCompletionPayload(
                modelName = endpoint.modelName,
                systemPrompt = systemPrompt,
                userPrompt = userPrompt,
                includeOptionalFields = false
            )
            return executeChatCompletion(endpoint, fallbackPayload)
        }
        return firstAttempt
    }

    private fun executeChatCompletion(
        endpoint: AiEndpointConfig,
        payload: JSONObject
    ): HttpOutcome {
        val requestUrl = normalizeChatCompletionsUrl(endpoint.normalizedBaseUrl)
        val requestBody = payload.toString()

        var connection: HttpURLConnection? = null
        return try {
            connection = (URL(requestUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                doOutput = true
                setRequestProperty("Authorization", "Bearer ${endpoint.apiKey.trim()}")
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                setRequestProperty("Accept", "application/json")
            }

            connection.outputStream.use { os ->
                os.write(requestBody.toByteArray(Charsets.UTF_8))
            }

            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()

            if (code in 200..299) {
                HttpOutcome.Success(body)
            } else {
                HttpOutcome.HttpError(code, body)
            }
        } catch (e: IOException) {
            HttpOutcome.NetworkError(e.message ?: "I/O failure")
        } finally {
            connection?.disconnect()
        }
    }

    private fun stripMarkdownFences(raw: String): String {
        var text = raw.trim()
        if (text.startsWith("```")) {
            val firstNewline = text.indexOf('\n')
            text = if (firstNewline >= 0) {
                text.substring(firstNewline + 1)
            } else {
                text.removePrefix("```json").removePrefix("```")
            }
            if (text.trimEnd().endsWith("```")) {
                val trimmedEnd = text.trimEnd()
                text = trimmedEnd.substring(0, trimmedEnd.length - 3)
            }
        }
        return text.trim()
    }

    private fun parseIsoToEpochMillis(iso: String, zoneId: ZoneId): Long? {
        return try {
            OffsetDateTime.parse(iso).toInstant().toEpochMilli()
        } catch (_: DateTimeParseException) {
            try {
                ZonedDateTime.parse(iso).toInstant().toEpochMilli()
            } catch (_: DateTimeParseException) {
                try {
                    Instant.parse(iso).toEpochMilli()
                } catch (_: DateTimeParseException) {
                    try {
                        LocalDateTime.parse(iso).atZone(zoneId).toInstant().toEpochMilli()
                    } catch (_: DateTimeParseException) {
                        null
                    }
                }
            }
        }
    }

    private fun String.normalizeWhitespace(): String =
        trim().replace(WHITESPACE_REGEX, " ")

    private val WHITESPACE_REGEX = Regex("\\s+")
}
