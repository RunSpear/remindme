package com.reminderapp.parser

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.temporal.TemporalAdjusters

data class ParsedReminder(
    val title: String,
    val triggerAtMs: Long,
    val isUrgent: Boolean
)

object OfflineFastParser {

    private val LEADING_BANG_REGEX = Regex("""^!+\s*""")
    private val TRAILING_BANG_REGEX = Regex("""\s*!+$""")
    private val URGENT_WORD_REGEX = Regex("""\burgent\b(?:\s*[:\-!]\s*)?""", RegexOption.IGNORE_CASE)

    private val RELATIVE_DURATION_REGEX = Regex(
        """(?:^|\s)(?:(?:in|at|on|by|for)\s+)?(\d+)\s*(weeks?|wks?|w|days?|d|hours?|hrs?|h|minutes?|mins?|m)\b""",
        RegexOption.IGNORE_CASE
    )

    private val CLOCK_TIME_12H_REGEX = Regex(
        """(?:^|\s)(?:(?:at|in|on|by|for)\s+)?(1[0-2]|0?[1-9])(?::([0-5]\d))?\s*(am|pm)\b""",
        RegexOption.IGNORE_CASE
    )

    private val CLOCK_TIME_24H_REGEX = Regex(
        """(?:^|\s)(?:(?:at|in|on|by|for)\s+)?([01]?\d|2[0-3]):([0-5]\d)\b(?!\s*(?:am|pm)\b)""",
        RegexOption.IGNORE_CASE
    )

    private val DAY_WORD_REGEX = Regex(
        """(?:^|\s)(?:(?:at|in|on|by|for)\s+)?(tomorrow|tmrw|tmw|tonight|today|next\s+(?:monday|mon|tuesday|tues|tue|wednesday|weds|wed|thursday|thurs|thu|friday|fri|saturday|sat|sunday|sun))\b""",
        RegexOption.IGNORE_CASE
    )

    private val MULTI_SPACE_REGEX = Regex("""\s{2,}""")
    private val LEADING_SEP_REGEX = Regex("""^[\s,\-:;]+""")
    private val TRAILING_SEP_REGEX = Regex("""[\s,\-:;]+$""")

    private enum class DayKind {
        TOMORROW,
        TONIGHT,
        TODAY,
        NEXT_WEEKDAY
    }

    private data class ClockTimeMatch(
        val time: LocalTime,
        val range: IntRange
    )

    private data class DayMatch(
        val kind: DayKind,
        val weekday: DayOfWeek?,
        val range: IntRange
    )

    fun parse(
        input: String,
        nowMs: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): ParsedReminder? {
        var working = input.trim()
        if (working.isEmpty()) return null

        var isUrgent = false
        val strippedUrgency = stripUrgency(working)
        working = strippedUrgency.first
        isUrgent = strippedUrgency.second
        if (working.isEmpty()) return null

        val nowZdt = Instant.ofEpochMilli(nowMs).atZone(zoneId)
        val clockMatch = findClockTime(working)
        val dayMatch = findDayWord(working)

        val triggerZdt: ZonedDateTime
        val rangesToRemove = mutableListOf<IntRange>()

        when {
            dayMatch != null && (dayMatch.kind != DayKind.TODAY || clockMatch != null) -> {
                val targetDate = resolveTargetDate(nowZdt.toLocalDate(), dayMatch)
                val defaultTime = if (dayMatch.kind == DayKind.TONIGHT) {
                    LocalTime.of(21, 0)
                } else {
                    LocalTime.of(9, 0)
                }
                val targetTime = clockMatch?.time ?: defaultTime
                triggerZdt = targetDate.atTime(targetTime).atZone(zoneId)
                rangesToRemove.add(dayMatch.range)
                if (clockMatch != null) {
                    rangesToRemove.add(clockMatch.range)
                }
            }

            else -> {
                val relMatch = RELATIVE_DURATION_REGEX.find(working)
                val relHasInPrefix = relMatch != null &&
                    relMatch.value.trimStart().startsWith("in ", ignoreCase = true)
                if (relMatch != null && (clockMatch == null || relHasInPrefix)) {
                    val amount = relMatch.groupValues[1].toLongOrNull() ?: return null
                    if (amount <= 0L) return null
                    val unit = relMatch.groupValues[2].lowercase()
                    triggerZdt = addRelativeDuration(nowZdt, amount, unit)
                    rangesToRemove.add(trimmedMatchRange(working, relMatch.range))
                } else if (clockMatch != null) {
                    val candidate = nowZdt.toLocalDate().atTime(clockMatch.time).atZone(zoneId)
                    triggerZdt = if (candidate.isAfter(nowZdt)) {
                        candidate
                    } else {
                        nowZdt.toLocalDate().plusDays(1).atTime(clockMatch.time).atZone(zoneId)
                    }
                    rangesToRemove.add(clockMatch.range)
                } else {
                    return null
                }
            }
        }

        var cleanedTitle = removeRanges(working, rangesToRemove)
        val postUrgency = stripEdgeBangs(cleanedTitle)
        cleanedTitle = postUrgency.first
        if (postUrgency.second) isUrgent = true

        cleanedTitle = cleanSeparators(cleanedTitle)
        if (cleanedTitle.isBlank()) return null

        return ParsedReminder(
            title = cleanedTitle,
            triggerAtMs = triggerZdt.toInstant().toEpochMilli(),
            isUrgent = isUrgent
        )
    }

    private fun stripUrgency(text: String): Pair<String, Boolean> {
        var working = text
        var urgent = false

        val edge1 = stripEdgeBangs(working)
        working = edge1.first
        if (edge1.second) urgent = true

        if (URGENT_WORD_REGEX.containsMatchIn(working)) {
            urgent = true
            working = URGENT_WORD_REGEX.replace(working, " ")
        }

        val edge2 = stripEdgeBangs(working)
        working = edge2.first
        if (edge2.second) urgent = true

        working = cleanSeparators(working)
        return working to urgent
    }

    private fun stripEdgeBangs(text: String): Pair<String, Boolean> {
        var working = text.trim()
        var found = false
        if (LEADING_BANG_REGEX.containsMatchIn(working)) {
            found = true
            working = LEADING_BANG_REGEX.replaceFirst(working, "")
        }
        if (TRAILING_BANG_REGEX.containsMatchIn(working)) {
            found = true
            working = TRAILING_BANG_REGEX.replaceFirst(working, "")
        }
        return working.trim() to found
    }

    private fun findClockTime(text: String): ClockTimeMatch? {
        val m12 = CLOCK_TIME_12H_REGEX.find(text)
        if (m12 != null) {
            val rawHour = m12.groupValues[1].toInt()
            val minute = m12.groupValues[2].ifEmpty { "0" }.toInt()
            val amPm = m12.groupValues[3].lowercase()
            val hour24 = when {
                amPm == "am" && rawHour == 12 -> 0
                amPm == "am" -> rawHour
                amPm == "pm" && rawHour == 12 -> 12
                else -> rawHour + 12
            }
            return ClockTimeMatch(
                time = LocalTime.of(hour24, minute),
                range = trimmedMatchRange(text, m12.range)
            )
        }

        val m24 = CLOCK_TIME_24H_REGEX.find(text)
        if (m24 != null) {
            val hour24 = m24.groupValues[1].toInt()
            val minute = m24.groupValues[2].toInt()
            return ClockTimeMatch(
                time = LocalTime.of(hour24, minute),
                range = trimmedMatchRange(text, m24.range)
            )
        }

        return null
    }

    private fun findDayWord(text: String): DayMatch? {
        val match = DAY_WORD_REGEX.find(text) ?: return null
        val token = match.groupValues[1].lowercase().replace(MULTI_SPACE_REGEX, " ")
        val range = trimmedMatchRange(text, match.range)

        return when {
            token == "tomorrow" || token == "tmrw" || token == "tmw" ->
                DayMatch(DayKind.TOMORROW, null, range)
            token == "tonight" ->
                DayMatch(DayKind.TONIGHT, null, range)
            token == "today" ->
                DayMatch(DayKind.TODAY, null, range)
            token.startsWith("next ") -> {
                val dayPart = token.removePrefix("next ").trim()
                val weekday = parseDayOfWeek(dayPart) ?: return null
                DayMatch(DayKind.NEXT_WEEKDAY, weekday, range)
            }
            else -> null
        }
    }

    private fun parseDayOfWeek(day: String): DayOfWeek? = when (day) {
        "mon", "monday" -> DayOfWeek.MONDAY
        "tue", "tues", "tuesday" -> DayOfWeek.TUESDAY
        "wed", "weds", "wednesday" -> DayOfWeek.WEDNESDAY
        "thu", "thur", "thurs", "thursday" -> DayOfWeek.THURSDAY
        "fri", "friday" -> DayOfWeek.FRIDAY
        "sat", "saturday" -> DayOfWeek.SATURDAY
        "sun", "sunday" -> DayOfWeek.SUNDAY
        else -> null
    }

    private fun resolveTargetDate(today: LocalDate, dayMatch: DayMatch): LocalDate = when (dayMatch.kind) {
        DayKind.TOMORROW -> today.plusDays(1)
        DayKind.TONIGHT, DayKind.TODAY -> today
        DayKind.NEXT_WEEKDAY -> today.with(TemporalAdjusters.next(dayMatch.weekday!!))
    }

    private fun addRelativeDuration(nowZdt: ZonedDateTime, amount: Long, unit: String): ZonedDateTime =
        when (unit) {
            "m", "min", "mins", "minute", "minutes" -> nowZdt.plusMinutes(amount)
            "h", "hr", "hrs", "hour", "hours" -> nowZdt.plusHours(amount)
            "d", "day", "days" -> nowZdt.plusDays(amount)
            "w", "wk", "wks", "week", "weeks" -> nowZdt.plusWeeks(amount)
            else -> nowZdt
        }

    private fun trimmedMatchRange(text: String, range: IntRange): IntRange {
        var start = range.first
        while (start <= range.last && text[start].isWhitespace()) {
            start++
        }
        return start..range.last
    }

    private fun removeRanges(text: String, ranges: List<IntRange>): String {
        val sb = StringBuilder(text)
        for (range in ranges.sortedByDescending { it.first }) {
            if (range.first <= range.last && range.last < sb.length) {
                sb.delete(range.first, range.last + 1)
            }
        }
        return cleanSeparators(sb.toString())
    }

    private fun cleanSeparators(text: String): String {
        var result = MULTI_SPACE_REGEX.replace(text, " ").trim()
        result = LEADING_SEP_REGEX.replace(result, "")
        result = TRAILING_SEP_REGEX.replace(result, "")
        return MULTI_SPACE_REGEX.replace(result, " ").trim()
    }
}
