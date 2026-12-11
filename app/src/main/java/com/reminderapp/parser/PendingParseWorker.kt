package com.reminderapp.parser

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.reminderapp.data.AppDatabase
import com.reminderapp.data.SettingsStore
import com.reminderapp.data.entity.ChatMessageEntity
import com.reminderapp.data.entity.MessageType
import com.reminderapp.data.entity.ParseStatus
import com.reminderapp.data.entity.ReminderEntity
import com.reminderapp.data.entity.ReminderSource
import com.reminderapp.data.entity.ReminderStatus
import com.reminderapp.engine.AlarmScheduler
import java.time.ZoneId

class PendingParseWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val settings = SettingsStore(applicationContext)
        val apiKey = settings.apiKey.trim()
        if (apiKey.isEmpty()) {
            return Result.success()
        }

        val modelName = settings.modelName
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

        for ((index, userMsg) in userMessages.withIndex()) {
            val nextUserMsg = userMessages.getOrNull(index + 1)
            val matchingBot = findMatchingQueuedBot(userMsg, nextUserMsg, queuedBots, claimedBotIds)
            if (matchingBot != null) {
                claimedBotIds.add(matchingBot.id)
            }

            when (
                val result = GeminiApiClient.parseNaturalLanguage(
                    text = userMsg.text,
                    createdAtMs = userMsg.timestampMs,
                    zoneId = zoneId,
                    apiKey = apiKey,
                    modelName = modelName
                )
            ) {
                is GeminiResult.Success -> {
                    val parsed = result.parsed
                    val entity = ReminderEntity(
                        title = parsed.title,
                        triggerAtMs = parsed.triggerAtMs,
                        createdAtMs = userMsg.timestampMs,
                        status = ReminderStatus.PENDING,
                        isUrgentNag = parsed.isUrgent,
                        rolloverCount = 0,
                        source = ReminderSource.CHAT
                    )
                    val reminderId = reminderDao.insert(entity)
                    val savedReminder = entity.copy(id = reminderId)
                    AlarmScheduler.scheduleReminder(applicationContext, savedReminder)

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
                                messageType = MessageType.BOT_CONFIRMATION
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
                                messageType = MessageType.BOT_CONFIRMATION
                            )
                        )
                    }
                }

                is GeminiResult.RetryableFailure -> {
                    hadRetryable = true
                }

                is GeminiResult.PermanentFailure -> {
                    chatMessageDao.update(
                        userMsg.copy(parseStatus = ParseStatus.FAILED)
                    )
                    val failText =
                        "Couldn't schedule automatically — check API key/model or add a time like 'tomorrow 5pm'."
                    if (matchingBot != null) {
                        chatMessageDao.update(
                            matchingBot.copy(
                                text = failText,
                                parseStatus = ParseStatus.FAILED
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
                                messageType = MessageType.BOT_QUEUED
                            )
                        )
                    }
                }
            }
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
            val afterUser = bot.timestampMs > userMsg.timestampMs ||
                (bot.timestampMs == userMsg.timestampMs && bot.id > userMsg.id)
            val beforeNextUser = nextUserMsg == null ||
                bot.timestampMs < nextUserMsg.timestampMs ||
                (bot.timestampMs == nextUserMsg.timestampMs && bot.id < nextUserMsg.id)
            afterUser && beforeNextUser
        }
    }
}
