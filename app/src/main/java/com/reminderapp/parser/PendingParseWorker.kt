package com.reminderapp.parser

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.reminderapp.data.AppDatabase
import com.reminderapp.data.ObsidianVaultManager
import com.reminderapp.data.SettingsStore
import com.reminderapp.data.entity.ChatMessageEntity
import com.reminderapp.data.entity.MessageType
import com.reminderapp.data.entity.ParseStatus
import com.reminderapp.data.entity.ReminderEntity
import com.reminderapp.data.entity.ReminderSource
import com.reminderapp.data.entity.ReminderStatus
import com.reminderapp.engine.AlarmScheduler
import com.reminderapp.widget.BeaconWidgetUpdater
import java.time.ZoneId

class PendingParseWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val settings = SettingsStore(applicationContext)
        val primary = settings.primaryEndpoint
        val backup = settings.backupEndpoint
        if (!primary.isConfigured && !backup.isConfigured) {
            return Result.success()
        }

        val db = AppDatabase.getInstance(applicationContext)
        val chatMessageDao = db.chatMessageDao()
        val reminderDao = db.reminderDao()
        val zoneId = ZoneId.systemDefault()

        val pendingMessages = chatMessageDao.getByParseStatus(ParseStatus.PENDING_PARSE)
            .sortedWith(compareBy<ChatMessageEntity> { it.timestampMs }.thenBy { it.id })

        val userMessages = pendingMessages.filter {
            it.isFromUser && it.messageType == MessageType.USER_INPUT
        }
        if (userMessages.isEmpty()) {
            return Result.success()
        }

        val queuedBots = pendingMessages.filter {
            !it.isFromUser && it.messageType == MessageType.BOT_QUEUED
        }
        val claimedBotIds = mutableSetOf<Long>()

        var hadRetryable = false
        var anyMutated = false

        for ((index, userMsg) in userMessages.withIndex()) {
            val nextUserMsg = userMessages.getOrNull(index + 1)
            val matchingBot = findMatchingQueuedBot(userMsg, nextUserMsg, queuedBots, claimedBotIds)
            if (matchingBot != null) {
                claimedBotIds.add(matchingBot.id)
            }

            when (
                val result = OpenAiCompatibleClient.parseNaturalLanguageWithFailover(
                    text = userMsg.text,
                    createdAtMs = userMsg.timestampMs,
                    zoneId = zoneId,
                    primary = primary,
                    backup = backup
                )
            ) {
                is AiParseResult.Success -> {
                    val parsed = result.parsed
                    val aiSource = OpenAiCompatibleClient.formatAiSourceLabel(
                        isBackup = result.usedBackup,
                        modelName = result.modelName
                    )
                    val entity = ReminderEntity(
                        title = parsed.title,
                        triggerAtMs = parsed.triggerAtMs,
                        createdAtMs = userMsg.timestampMs,
                        status = ReminderStatus.PENDING,
                        isUrgentNag = parsed.isUrgent,
                        rolloverCount = 0,
                        source = ReminderSource.CHAT,
                        containerId = userMsg.containerId
                    )
                    val reminderId = reminderDao.insert(entity)
                    val savedReminder = entity.copy(id = reminderId)
                    AlarmScheduler.scheduleReminder(applicationContext, savedReminder)
                    anyMutated = true

                    chatMessageDao.update(
                        userMsg.copy(
                            parseStatus = ParseStatus.PARSED,
                            linkedReminderId = reminderId
                        )
                    )

                    val confirmationText = ReminderPipeline.formatConfirmationText(savedReminder, zoneId)
                    if (matchingBot != null) {
                        chatMessageDao.update(
                            matchingBot.copy(
                                text = confirmationText,
                                linkedReminderId = reminderId,
                                parseStatus = ParseStatus.PARSED,
                                messageType = MessageType.BOT_CONFIRMATION,
                                containerId = userMsg.containerId,
                                sourceLabel = aiSource
                            )
                        )
                    } else {
                        chatMessageDao.insert(
                            ChatMessageEntity(
                                text = confirmationText,
                                isFromUser = false,
                                timestampMs = userMsg.timestampMs + 1L,
                                linkedReminderId = reminderId,
                                parseStatus = ParseStatus.PARSED,
                                messageType = MessageType.BOT_CONFIRMATION,
                                containerId = userMsg.containerId,
                                sourceLabel = aiSource
                            )
                        )
                    }
                }

                is AiParseResult.RetryableFailure -> {
                    hadRetryable = true
                }

                is AiParseResult.PermanentFailure -> {
                    chatMessageDao.update(
                        userMsg.copy(parseStatus = ParseStatus.FAILED)
                    )
                    val failText =
                        "AI config error (${result.reason}) — check provider settings or include a time like 'tomorrow 5pm'."
                    if (matchingBot != null) {
                        chatMessageDao.update(
                            matchingBot.copy(
                                text = failText,
                                parseStatus = ParseStatus.FAILED,
                                containerId = userMsg.containerId,
                                sourceLabel = "Local"
                            )
                        )
                    } else {
                        chatMessageDao.insert(
                            ChatMessageEntity(
                                text = failText,
                                isFromUser = false,
                                timestampMs = userMsg.timestampMs + 1L,
                                linkedReminderId = null,
                                parseStatus = ParseStatus.FAILED,
                                messageType = MessageType.BOT_QUEUED,
                                containerId = userMsg.containerId,
                                sourceLabel = "Local"
                            )
                        )
                    }
                }
            }
        }

        if (anyMutated) {
            ObsidianVaultManager.syncBotRemindersIfEnabled(applicationContext)
            BeaconWidgetUpdater.refreshAll(applicationContext)
        }

        return if (hadRetryable) Result.retry() else Result.success()
    }

    private fun findMatchingQueuedBot(
        userMsg: ChatMessageEntity,
        nextUserMsg: ChatMessageEntity?,
        queuedBots: List<ChatMessageEntity>,
        claimedBotIds: Set<Long>
    ): ChatMessageEntity? {
        return queuedBots.firstOrNull { bot ->
            if (bot.id in claimedBotIds) return@firstOrNull false
            if (bot.containerId != userMsg.containerId) return@firstOrNull false
            val afterUser = bot.timestampMs > userMsg.timestampMs ||
                (bot.timestampMs == userMsg.timestampMs && bot.id > userMsg.id)
            val beforeNextUser = nextUserMsg == null ||
                bot.timestampMs < nextUserMsg.timestampMs ||
                (bot.timestampMs == nextUserMsg.timestampMs && bot.id < nextUserMsg.id)
            afterUser && beforeNextUser
        }
    }
}
