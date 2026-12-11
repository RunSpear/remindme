package com.reminderapp.parser

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.reminderapp.data.AppDatabase
import com.reminderapp.data.SettingsStore
import com.reminderapp.data.entity.ChatMessageEntity
import com.reminderapp.data.entity.MessageType
import com.reminderapp.data.entity.ParseStatus
import com.reminderapp.data.entity.ReminderEntity
import com.reminderapp.data.entity.ReminderSource
import com.reminderapp.data.entity.ReminderStatus
import com.reminderapp.engine.AlarmScheduler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.TimeUnit

sealed class IngestResult {
    data class Scheduled(val reminder: ReminderEntity) : IngestResult()
    data class Queued(val userMessageId: Long) : IngestResult()
    data class Failed(val userMessageId: Long, val reason: String) : IngestResult()
}

object ReminderPipeline {

    private const val PENDING_PARSE_WORK_NAME = "pending_parse_queue"
    private const val QUEUED_BOT_TEXT = "Queued — will schedule once online."

    private val TIME_FORMATTER: DateTimeFormatter =
        DateTimeFormatter.ofPattern("h:mm a", Locale.getDefault())

    private val DATE_TIME_FORMATTER: DateTimeFormatter =
        DateTimeFormatter.ofPattern("EEE, MMM d 'at' h:mm a", Locale.getDefault())

    suspend fun ingestText(
        context: Context,
        rawText: String,
        source: ReminderSource = ReminderSource.CHAT,
        createdAtMs: Long = System.currentTimeMillis(),
        containerId: Long = AppDatabase.DEFAULT_CONTAINER_ID
    ): IngestResult = withContext(Dispatchers.IO) {
        val trimmed = rawText.trim()
        if (trimmed.isEmpty()) {
            return@withContext IngestResult.Queued(-1L)
        }

        val appContext = context.applicationContext
        val db = AppDatabase.getInstance(appContext)
        val chatMessageDao = db.chatMessageDao()
        val reminderDao = db.reminderDao()
        val zoneId = ZoneId.systemDefault()

        val userMessage = ChatMessageEntity(
            text = trimmed,
            isFromUser = true,
            timestampMs = createdAtMs,
            linkedReminderId = null,
            parseStatus = ParseStatus.PARSED,
            messageType = MessageType.USER_INPUT,
            containerId = containerId
        )
        val userMsgId = chatMessageDao.insert(userMessage)

        // Tier 1: Deterministic offline fast parser
        val fastParsed = OfflineFastParser.parse(trimmed, createdAtMs, zoneId)
        if (fastParsed != null) {
            val saved = saveAndScheduleReminder(
                appContext = appContext,
                reminderDao = reminderDao,
                chatMessageDao = chatMessageDao,
                parsed = fastParsed,
                source = source,
                createdAtMs = createdAtMs,
                zoneId = zoneId,
                containerId = containerId
            )
            return@withContext IngestResult.Scheduled(saved)
        }

        // Tier 2: OpenAI-compatible natural-language parser with primary + backup failover
        val settings = SettingsStore(appContext)
        val primary = settings.primaryEndpoint
        val backup = settings.backupEndpoint
        if (primary.isConfigured || backup.isConfigured) {
            when (
                val aiResult = OpenAiCompatibleClient.parseNaturalLanguageWithFailover(
                    text = trimmed,
                    createdAtMs = createdAtMs,
                    zoneId = zoneId,
                    primary = primary,
                    backup = backup
                )
            ) {
                is AiParseResult.Success -> {
                    val saved = saveAndScheduleReminder(
                        appContext = appContext,
                        reminderDao = reminderDao,
                        chatMessageDao = chatMessageDao,
                        parsed = aiResult.parsed,
                        source = source,
                        createdAtMs = createdAtMs,
                        zoneId = zoneId,
                        containerId = containerId
                    )
                    return@withContext IngestResult.Scheduled(saved)
                }

                is AiParseResult.PermanentFailure -> {
                    chatMessageDao.update(
                        userMessage.copy(
                            id = userMsgId,
                            parseStatus = ParseStatus.FAILED
                        )
                    )
                    chatMessageDao.insert(
                        ChatMessageEntity(
                            text = "AI config error (${aiResult.reason}) — check provider settings or include a time like 'tomorrow 5pm'.",
                            isFromUser = false,
                            timestampMs = createdAtMs + 1L,
                            linkedReminderId = null,
                            parseStatus = ParseStatus.FAILED,
                            messageType = MessageType.BOT_QUEUED,
                            containerId = containerId
                        )
                    )
                    return@withContext IngestResult.Failed(userMsgId, aiResult.reason)
                }

                is AiParseResult.RetryableFailure -> {
                    // Fall through to Tier 3 for offline/retryable errors
                }
            }
        }

        // Tier 3: Queue for background WorkManager retry once online / key configured
        chatMessageDao.update(
            userMessage.copy(
                id = userMsgId,
                parseStatus = ParseStatus.PENDING_PARSE
            )
        )
        chatMessageDao.insert(
            ChatMessageEntity(
                text = QUEUED_BOT_TEXT,
                isFromUser = false,
                timestampMs = createdAtMs + 1L,
                linkedReminderId = null,
                parseStatus = ParseStatus.PENDING_PARSE,
                messageType = MessageType.BOT_QUEUED,
                containerId = containerId
            )
        )
        enqueuePendingParseWork(appContext)
        IngestResult.Queued(userMsgId)
    }

    fun enqueuePendingParseWork(context: Context) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val request = OneTimeWorkRequestBuilder<PendingParseWorker>()
            .setConstraints(constraints)
            .setBackoffCriteria(
                BackoffPolicy.EXPONENTIAL,
                30L,
                TimeUnit.SECONDS
            )
            .build()

        WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
            PENDING_PARSE_WORK_NAME,
            ExistingWorkPolicy.REPLACE,
            request
        )
    }

    fun formatConfirmationText(
        reminder: ReminderEntity,
        zoneId: ZoneId = ZoneId.systemDefault(),
        nowMs: Long = System.currentTimeMillis()
    ): String {
        val nowZdt = Instant.ofEpochMilli(nowMs).atZone(zoneId)
        val triggerZdt = Instant.ofEpochMilli(reminder.triggerAtMs).atZone(zoneId)
        val deltaMs = reminder.triggerAtMs - nowMs
        val deltaMinutes = (deltaMs + 30_000L) / 60_000L
        val title = reminder.title.trim()

        val timeStr = triggerZdt.format(TIME_FORMATTER)
        val today = nowZdt.toLocalDate()
        val triggerDate = triggerZdt.toLocalDate()

        val isRelativeMinutes = deltaMs > 0L && deltaMinutes < 60L
        val seed = (reminder.id * 31L + title.lowercase(Locale.ROOT).hashCode().toLong()) and Long.MAX_VALUE

        return if (isRelativeMinutes) {
            val whenPhrase = when {
                deltaMinutes == 0L -> "in under a minute"
                deltaMinutes == 1L -> "in 1 min"
                else -> "in $deltaMinutes mins"
            }
            val templates = listOf(
                "On it! I'll nudge you $whenPhrase — $title",
                "Got it — I'll ping you $whenPhrase: $title",
                "Consider it done! I'll remind you $whenPhrase — $title",
                "Right away — I'll check in $whenPhrase for $title"
            )
            templates[(seed % templates.size).toInt()]
        } else if (triggerDate == today || triggerDate == today.plusDays(1)) {
            val dayLabel = if (triggerDate == today) "today" else "tomorrow"
            val whenPhrase = "$dayLabel at $timeStr"
            val templates = listOf(
                "Got it — I'll ping you $whenPhrase: $title",
                "Locked in for $whenPhrase: $title",
                "All set for $whenPhrase: $title",
                "On it! I'll nudge you $whenPhrase — $title"
            )
            templates[(seed % templates.size).toInt()]
        } else {
            val whenPhrase = triggerZdt.format(DATE_TIME_FORMATTER)
            val templates = listOf(
                "All set for $whenPhrase: $title",
                "Locked in for $whenPhrase: $title",
                "Got it — I'll ping you on $whenPhrase: $title",
                "Saved for $whenPhrase — $title"
            )
            templates[(seed % templates.size).toInt()]
        }
    }

    private suspend fun saveAndScheduleReminder(
        appContext: Context,
        reminderDao: com.reminderapp.data.dao.ReminderDao,
        chatMessageDao: com.reminderapp.data.dao.ChatMessageDao,
        parsed: ParsedReminder,
        source: ReminderSource,
        createdAtMs: Long,
        zoneId: ZoneId,
        containerId: Long
    ): ReminderEntity {
        val entity = ReminderEntity(
            title = parsed.title,
            triggerAtMs = parsed.triggerAtMs,
            createdAtMs = createdAtMs,
            status = ReminderStatus.PENDING,
            isUrgentNag = parsed.isUrgent,
            rolloverCount = 0,
            source = source,
            containerId = containerId
        )
        val reminderId = reminderDao.insert(entity)
        val savedReminder = entity.copy(id = reminderId)
        AlarmScheduler.scheduleReminder(appContext, savedReminder)

        chatMessageDao.insert(
            ChatMessageEntity(
                text = formatConfirmationText(savedReminder, zoneId, createdAtMs),
                isFromUser = false,
                timestampMs = createdAtMs + 1L,
                linkedReminderId = reminderId,
                parseStatus = ParseStatus.PARSED,
                messageType = MessageType.BOT_CONFIRMATION,
                containerId = containerId
            )
        )
        return savedReminder
    }
}
