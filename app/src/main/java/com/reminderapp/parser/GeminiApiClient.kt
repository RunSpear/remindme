package com.reminderapp.parser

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

data class BreakdownStep(
    val title: String,
    val offsetMinutes: Int,
    val durationMinutes: Int
)

sealed class GeminiResult {
    data class Success(val parsed: ParsedReminder) : GeminiResult()
    data class RetryableFailure(val reason: String) : GeminiResult()
    data class PermanentFailure(val reason: String) : GeminiResult()
}

sealed class BreakdownResult {
    data class Success(val steps: List<BreakdownStep>) : BreakdownResult()
    data class Error(val message: String) : BreakdownResult()
}

object GeminiApiClient {

    private const val BASE_URL = "https://generativelanguage.googleapis.com/v1beta/models"
    private const val DEFAULT_MODEL = "gemini-2.5-flash-lite"
    private const val CONNECT_TIMEOUT_MS = 15_000
    private const val READ_TIMEOUT_MS = 20_000

    fun parseNaturalLanguage(
        text: String,
        createdAtMs: Long,
        zoneId: ZoneId = ZoneId.systemDefault(),
        apiKey: String,
        modelName: String
    ): GeminiResult {
        val trimmedKey = apiKey.trim()
        if (trimmedKey.isEmpty()) {
            return GeminiResult.RetryableFailure("Gemini API key is missing.")
        }
        val trimmedText = text.trim()
        if (trimmedText.isEmpty()) {
            return GeminiResult.PermanentFailure("Reminder text is empty.")
        }

        val createdAtIso = ZonedDateTime.ofInstant(Instant.ofEpochMilli(createdAtMs), zoneId)
            .format(DateTimeFormatter.ISO_OFFSET_DATE_TIME)

        val prompt = buildString {
            appendLine("You are a reminder extraction assistant.")
            appendLine("Convert the user's message into a single scheduled reminder relative to created_at.")
            appendLine("created_at: $createdAtIso")
            appendLine("timezone: ${zoneId.id}")
            appendLine("user_message: $trimmedText")
            appendLine()
            appendLine("Return ONLY a strict JSON object with this exact schema:")
            appendLine("""{"title": "clean task text", "triggerAtIso": "ISO-8601 datetime with offset", "isUrgent": false}""")
            appendLine("Rules:")
            appendLine("- Resolve relative expressions (e.g. 'later', 'before bed', 'this weekend', 'in an hour') relative to created_at in the given timezone.")
            appendLine("- Preserve the timezone offset in triggerAtIso.")
            appendLine("- Make title concise and clean without scheduling filler.")
            appendLine("- Set isUrgent to true only if the message conveys urgency (e.g. urgent, ASAP, !).")
        }

        return when (val http = executeGenerateContent(prompt, trimmedKey, modelName)) {
            is HttpOutcome.NetworkError ->
                GeminiResult.RetryableFailure(http.message)

            is HttpOutcome.HttpError -> {
                if (http.code == 429 || http.code in 500..599) {
                    GeminiResult.RetryableFailure("Gemini temporary error (HTTP ${http.code}): ${http.message}")
                } else {
                    GeminiResult.PermanentFailure("Gemini request error (HTTP ${http.code}): ${http.message}")
                }
            }

            is HttpOutcome.Success -> {
                val candidateText = extractCandidateText(http.body)
                if (candidateText.isNullOrBlank()) {
                    return GeminiResult.PermanentFailure("Gemini returned an empty response.")
                }
                val parsed = parseReminderJson(candidateText, zoneId)
                if (parsed != null) {
                    GeminiResult.Success(parsed)
                } else {
                    GeminiResult.PermanentFailure("Could not parse reminder JSON from Gemini response.")
                }
            }
        }
    }

    fun breakDownTask(
        taskTitle: String,
        nowMs: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault(),
        apiKey: String,
        modelName: String
    ): BreakdownResult {
        val trimmedKey = apiKey.trim()
        if (trimmedKey.isEmpty()) {
            return BreakdownResult.Error("Add your Gemini API key in Settings to use Break down.")
        }
        val trimmedTitle = taskTitle.trim()
        if (trimmedTitle.isEmpty()) {
            return BreakdownResult.Error("Task title is empty.")
        }

        val nowIso = ZonedDateTime.ofInstant(Instant.ofEpochMilli(nowMs), zoneId)
            .format(DateTimeFormatter.ISO_OFFSET_DATE_TIME)

        val prompt = buildString {
            appendLine("You are an ADHD-friendly task coach.")
            appendLine("Break down the following task into 3 to 5 concrete, low-friction micro-tasks (15 to 30 minutes each).")
            appendLine("current_time: $nowIso")
            appendLine("timezone: ${zoneId.id}")
            appendLine("task: $trimmedTitle")
            appendLine()
            appendLine("Return ONLY a strict JSON array with this exact schema:")
            appendLine("""[{"title": "short actionable step", "offsetMinutes": 15, "durationMinutes": 20}]""")
            appendLine("Rules:")
            appendLine("- Each step must be specific, small, and easy to start.")
            appendLine("- offsetMinutes is minutes from now when the step should start (staggered sequentially).")
            appendLine("- durationMinutes is estimated duration between 15 and 30 minutes.")
        }

        return when (val http = executeGenerateContent(prompt, trimmedKey, modelName)) {
            is HttpOutcome.NetworkError ->
                BreakdownResult.Error("Network error while contacting Gemini: ${http.message}")

            is HttpOutcome.HttpError -> when (http.code) {
                401, 403 -> BreakdownResult.Error("Gemini API key was rejected (HTTP ${http.code}). Check Settings.")
                429 -> BreakdownResult.Error("Gemini rate limit reached. Please try again shortly.")
                else -> BreakdownResult.Error("Gemini request failed (HTTP ${http.code}).")
            }

            is HttpOutcome.Success -> {
                val candidateText = extractCandidateText(http.body)
                if (candidateText.isNullOrBlank()) {
                    return BreakdownResult.Error("Gemini returned an empty breakdown.")
                }
                val steps = parseBreakdownJson(candidateText)
                if (steps != null) {
                    BreakdownResult.Success(steps)
                } else {
                    BreakdownResult.Error("Could not parse breakdown steps from Gemini.")
                }
            }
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

    private fun extractCandidateText(responseBody: String): String? {
        return try {
            val root = JSONObject(responseBody)
            val candidates = root.optJSONArray("candidates") ?: return null
            if (candidates.length() == 0) return null
            val content = candidates.optJSONObject(0)?.optJSONObject("content") ?: return null
            val parts = content.optJSONArray("parts") ?: return null
            if (parts.length() == 0) return null
            parts.optJSONObject(0)?.optString("text", "")?.takeIf { it.isNotBlank() }
        } catch (_: JSONException) {
            null
        }
    }

    private sealed class HttpOutcome {
        data class Success(val body: String) : HttpOutcome()
        data class HttpError(val code: Int, val message: String) : HttpOutcome()
        data class NetworkError(val message: String) : HttpOutcome()
    }

    private fun executeGenerateContent(
        prompt: String,
        apiKey: String,
        modelName: String
    ): HttpOutcome {
        val effectiveModel = modelName.trim().ifEmpty { DEFAULT_MODEL }
        val endpoint = "$BASE_URL/$effectiveModel:generateContent"

        val requestJson = JSONObject().apply {
            put(
                "contents",
                JSONArray().put(
                    JSONObject().put(
                        "parts",
                        JSONArray().put(JSONObject().put("text", prompt))
                    )
                )
            )
            put(
                "generationConfig",
                JSONObject().apply {
                    put("responseMimeType", "application/json")
                    put("temperature", 0.1)
                }
            )
        }.toString()

        var connection: HttpURLConnection? = null
        return try {
            connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                doOutput = true
                setRequestProperty("x-goog-api-key", apiKey)
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            }

            connection.outputStream.use { os ->
                os.write(requestJson.toByteArray(Charsets.UTF_8))
            }

            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()

            if (code in 200..299) {
                HttpOutcome.Success(body)
            } else {
                HttpOutcome.HttpError(code, body.take(300))
            }
        } catch (e: IOException) {
            HttpOutcome.NetworkError(e.message ?: "I/O failure")
        } finally {
            connection?.disconnect()
        }
    }
}
