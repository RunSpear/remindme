package com.reminderapp.parser

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.reminderapp.data.AppDatabase
import com.reminderapp.data.ObsidianNoteResult
import com.reminderapp.data.ObsidianVaultManager
import com.reminderapp.data.SettingsStore
import com.reminderapp.data.entity.ChatMessageEntity
import com.reminderapp.data.entity.MessageType
import com.reminderapp.data.entity.ParseStatus
import com.reminderapp.data.entity.ReminderEntity
import com.reminderapp.data.entity.ReminderSource
import com.reminderapp.data.entity.ReminderStatus
import com.reminderapp.engine.AlarmLauncher
import com.reminderapp.engine.AlarmScheduler
import com.reminderapp.engine.NotificationHelper
import com.reminderapp.widget.BeaconWidgetUpdater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.TimeUnit

sealed class IngestResult {
    data class Scheduled(val reminder: ReminderEntity) : IngestResult()
    data class Queued(val userMessageId: Long) : IngestResult()
    data class Failed(val userMessageId: Long, val reason: String) : IngestResult()
    data class Handled(val summary: String) : IngestResult()
}

object ReminderPipeline {

    private const val PENDING_PARSE_WORK_NAME = "pending_parse_queue"
    private const val QUEUED_BOT_TEXT = "Queued — will schedule once online."
    private const val SOURCE_LOCAL = "Local"
    private const val SOURCE_LOCAL_REGEX = "Local · Regex"
    private const val SOURCE_LOCAL_ALARM = "Local · Alarm"
    private const val SOURCE_LOCAL_OBSIDIAN = "Local · Obsidian"
    private const val SOURCE_LOCAL_DB = "Local · DB"
    private const val SOURCE_LOCAL_QUEUED = "Local · Queued"

    private val TIME_FORMATTER: DateTimeFormatter =
        DateTimeFormatter.ofPattern("h:mm a", Locale.getDefault())

    private val DATE_TIME_FORMATTER: DateTimeFormatter =
        DateTimeFormatter.ofPattern("EEE, MMM d 'at' h:mm a", Locale.getDefault())

    fun isOnline(context: Context): Boolean {
        val cm = context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE)
            as? ConnectivityManager ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            (caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET))
    }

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
        val containerDao = db.chatContainerDao()
        val zoneId = ZoneId.systemDefault()

        // Capture recent 6 messages BEFORE inserting the current user message
        val recentTurns = chatMessageDao.getRecentByContainer(containerId, limit = 6)
            .reversed()
            .map { msg ->
                AgentChatTurn(
                    isFromUser = msg.isFromUser,
                    text = summarizeMessageForMemory(msg)
                )
            }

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

        val command = SlashCommands.parse(trimmed)
        val settings = SettingsStore(appContext)
        val primary = settings.primaryEndpoint
        val backup = settings.backupEndpoint
        val hasAiConfigured = primary.isConfigured || backup.isConfigured
        val online = isOnline(appContext)

        when (command.type) {
            SlashCommandType.LIST -> {
                val upcoming = reminderDao.getUpcomingActive(limit = 20)
                val containersById = containerDao.getAll().associateBy { it.id }
                val payload = encodeUpcomingListJson(upcoming, containersById)
                chatMessageDao.insert(
                    ChatMessageEntity(
                        text = payload,
                        isFromUser = false,
                        timestampMs = createdAtMs + 1L,
                        linkedReminderId = null,
                        parseStatus = ParseStatus.PARSED,
                        messageType = MessageType.BOT_LIST,
                        containerId = containerId,
                        sourceLabel = SOURCE_LOCAL_DB
                    )
                )
                return@withContext IngestResult.Handled("Listed ${upcoming.size} upcoming reminders")
            }

            SlashCommandType.NOTE -> {
                if (command.body.isBlank()) {
                    insertBotChat(
                        chatMessageDao = chatMessageDao,
                        containerId = containerId,
                        timestampMs = createdAtMs + 1L,
                        text = "Write a note after `/note`, e.g. `/note pick up espresso beans`."
                    )
                    return@withContext IngestResult.Handled("Prompted for note text")
                }
                return@withContext handleSaveNote(
                    appContext = appContext,
                    chatMessageDao = chatMessageDao,
                    containerId = containerId,
                    timestampMs = createdAtMs + 1L,
                    noteText = command.body,
                    zoneId = zoneId,
                    customReply = null,
                    sourceLabel = SOURCE_LOCAL_OBSIDIAN
                )
            }

            SlashCommandType.OFF -> {
                if (command.body.isBlank()) {
                    insertBotChat(
                        chatMessageDao = chatMessageDao,
                        containerId = containerId,
                        timestampMs = createdAtMs + 1L,
                        text = "Add a task and time after `/off`, e.g. `/off tmrw 9am check notes`."
                    )
                    return@withContext IngestResult.Handled("Prompted for offline reminder")
                }
                val parsed = OfflineFastParser.parse(command.body, createdAtMs, zoneId)
                if (parsed != null) {
                    val saved = saveAndScheduleReminder(
                        appContext = appContext,
                        reminderDao = reminderDao,
                        chatMessageDao = chatMessageDao,
                        parsed = parsed,
                        source = source,
                        createdAtMs = createdAtMs,
                        zoneId = zoneId,
                        containerId = containerId,
                        sourceLabel = SOURCE_LOCAL_REGEX
                    )
                    return@withContext IngestResult.Scheduled(saved)
                }
                insertBotChat(
                    chatMessageDao = chatMessageDao,
                    containerId = containerId,
                    timestampMs = createdAtMs + 1L,
                    text = "Offline parser couldn't spot a time in that — try `/off 6pm ...`, `/off in 20m ...`, or drop `/off` to let AI handle it."
                )
                return@withContext IngestResult.Handled("Offline parse had no time match")
            }

            SlashCommandType.PLAN -> {
                if (command.body.isBlank()) {
                    insertBotChat(
                        chatMessageDao = chatMessageDao,
                        containerId = containerId,
                        timestampMs = createdAtMs + 1L,
                        text = "Tell me what you want to break down after `/plan`, e.g. `/plan clean the garage`."
                    )
                    return@withContext IngestResult.Handled("Prompted for plan task")
                }
                if (!hasAiConfigured) {
                    insertBotChat(
                        chatMessageDao = chatMessageDao,
                        containerId = containerId,
                        timestampMs = createdAtMs + 1L,
                        text = encodeActionHintJson(
                            text = "Configure an AI provider in Settings to use `/plan`.",
                            action = "open_settings"
                        )
                    )
                    return@withContext IngestResult.Handled("AI not configured for /plan")
                }
                if (!online) {
                    insertBotChat(
                        chatMessageDao = chatMessageDao,
                        containerId = containerId,
                        timestampMs = createdAtMs + 1L,
                        text = "You're offline right now — `/plan` needs an internet connection to break down tasks."
                    )
                    return@withContext IngestResult.Handled("Offline for /plan")
                }

                val activeSnapshot = reminderDao.getUpcomingActive(limit = 20)
                val containerNames = containerDao.getAll().associate { it.id to it.name }
                val obsidianContext = ObsidianVaultManager.readSelectedContextMarkdown(appContext)
                return@withContext executeAgentRoute(
                    appContext = appContext,
                    reminderDao = reminderDao,
                    chatMessageDao = chatMessageDao,
                    userMessage = userMessage,
                    userMsgId = userMsgId,
                    agentPrompt = command.body,
                    recentTurns = recentTurns,
                    activeSnapshot = activeSnapshot,
                    containerNames = containerNames,
                    obsidianContext = obsidianContext,
                    modeHint = AgentModeHint.FORCE_PLAN,
                    forceUrgent = false,
                    allowOfflineFallback = false,
                    source = source,
                    createdAtMs = createdAtMs,
                    zoneId = zoneId,
                    containerId = containerId,
                    primary = primary,
                    backup = backup
                ) ?: IngestResult.Queued(userMsgId)
            }

            SlashCommandType.AI,
            SlashCommandType.ALARM,
            SlashCommandType.NAG,
            null -> {
                val forceUrgent = command.type == SlashCommandType.NAG
                val effectiveText = command.body.ifBlank { trimmed }

                if (command.type != null && command.body.isBlank()) {
                    val cmdLabel = SlashCommands.ALL.first { it.type == command.type }.command
                    insertBotChat(
                        chatMessageDao = chatMessageDao,
                        containerId = containerId,
                        timestampMs = createdAtMs + 1L,
                        text = "Add details after `$cmdLabel`."
                    )
                    return@withContext IngestResult.Handled("Prompted for command body")
                }

                // For /alarm, try fast local extraction first for obvious times
                if (command.type == SlashCommandType.ALARM) {
                    val fastAlarm = OfflineFastParser.parse(effectiveText, createdAtMs, zoneId)
                    if (fastAlarm != null) {
                        return@withContext triggerAlarmOrFallback(
                            appContext = appContext,
                            reminderDao = reminderDao,
                            chatMessageDao = chatMessageDao,
                            triggerAtMs = fastAlarm.triggerAtMs,
                            label = fastAlarm.title,
                            daysOfWeek = emptyList(),
                            customReply = null,
                            source = source,
                            createdAtMs = createdAtMs,
                            zoneId = zoneId,
                            containerId = containerId
                        )
                    }
                }

                val modeHint = when (command.type) {
                    SlashCommandType.ALARM -> AgentModeHint.PREFER_ALARM
                    SlashCommandType.NAG -> AgentModeHint.FORCE_URGENT
                    else -> AgentModeHint.AUTO
                }

                // AI-first whenever online AND AI is configured (or explicit /ai)
                if ((online && hasAiConfigured) || command.type == SlashCommandType.AI) {
                    if (command.type == SlashCommandType.AI && !hasAiConfigured) {
                        insertBotChat(
                            chatMessageDao = chatMessageDao,
                            containerId = containerId,
                            timestampMs = createdAtMs + 1L,
                            text = encodeActionHintJson(
                                text = "Configure an AI provider in Settings to use `/ai`.",
                                action = "open_settings"
                            )
                        )
                        return@withContext IngestResult.Handled("AI not configured")
                    }

                    if (online && hasAiConfigured) {
                        val activeSnapshot = reminderDao.getUpcomingActive(limit = 20)
                        val containerNames = containerDao.getAll().associate { it.id to it.name }
                        val obsidianContext = ObsidianVaultManager.readSelectedContextMarkdown(appContext)
                        val agentOutcome = executeAgentRoute(
                            appContext = appContext,
                            reminderDao = reminderDao,
                            chatMessageDao = chatMessageDao,
                            userMessage = userMessage,
                            userMsgId = userMsgId,
                            agentPrompt = effectiveText,
                            recentTurns = recentTurns,
                            activeSnapshot = activeSnapshot,
                            containerNames = containerNames,
                            obsidianContext = obsidianContext,
                            modeHint = modeHint,
                            forceUrgent = forceUrgent,
                            allowOfflineFallback = command.type != SlashCommandType.AI,
                            source = source,
                            createdAtMs = createdAtMs,
                            zoneId = zoneId,
                            containerId = containerId,
                            primary = primary,
                            backup = backup
                        )
                        if (agentOutcome != null) {
                            return@withContext agentOutcome
                        }
                    }
                }

                // Offline / fallback path: Tier 1 regex (unless explicitly /ai)
                if (command.type != SlashCommandType.AI) {
                    val fastParsed = OfflineFastParser.parse(effectiveText, createdAtMs, zoneId)
                    if (fastParsed != null) {
                        val parsed = if (forceUrgent) fastParsed.copy(isUrgent = true) else fastParsed
                        val saved = saveAndScheduleReminder(
                            appContext = appContext,
                            reminderDao = reminderDao,
                            chatMessageDao = chatMessageDao,
                            parsed = parsed,
                            source = source,
                            createdAtMs = createdAtMs,
                            zoneId = zoneId,
                            containerId = containerId,
                            sourceLabel = SOURCE_LOCAL_REGEX
                        )
                        return@withContext IngestResult.Scheduled(saved)
                    }
                }

                // Tier 3: Queue for WorkManager retry preserving exact created_at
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
                        containerId = containerId,
                        sourceLabel = SOURCE_LOCAL_QUEUED
                    )
                )
                enqueuePendingParseWork(appContext)
                return@withContext IngestResult.Queued(userMsgId)
            }
        }
    }

    private suspend fun executeAgentRoute(
        appContext: Context,
        reminderDao: com.reminderapp.data.dao.ReminderDao,
        chatMessageDao: com.reminderapp.data.dao.ChatMessageDao,
        userMessage: ChatMessageEntity,
        userMsgId: Long,
        agentPrompt: String,
        recentTurns: List<AgentChatTurn>,
        activeSnapshot: List<ReminderEntity>,
        containerNames: Map<Long, String>,
        obsidianContext: String?,
        modeHint: AgentModeHint,
        forceUrgent: Boolean,
        allowOfflineFallback: Boolean,
        source: ReminderSource,
        createdAtMs: Long,
        zoneId: ZoneId,
        containerId: Long,
        primary: com.reminderapp.data.AiEndpointConfig,
        backup: com.reminderapp.data.AiEndpointConfig
    ): IngestResult? {
        return when (
            val agentResult = OpenAiCompatibleClient.runAgentWithFailover(
                userText = agentPrompt,
                createdAtMs = createdAtMs,
                zoneId = zoneId,
                recentMessages = recentTurns,
                activeRemindersSnapshot = activeSnapshot,
                containerNamesById = containerNames,
                obsidianContext = obsidianContext,
                modeHint = modeHint,
                primary = primary,
                backup = backup
            )
        ) {
            is AgentRunResult.Success -> {
                val aiSourceLabel = OpenAiCompatibleClient.formatAiSourceLabel(
                    isBackup = agentResult.usedBackup,
                    modelName = agentResult.modelName
                )
                applyAgentAction(
                    appContext = appContext,
                    reminderDao = reminderDao,
                    chatMessageDao = chatMessageDao,
                    action = agentResult.action,
                    forceUrgent = forceUrgent,
                    source = source,
                    createdAtMs = createdAtMs,
                    zoneId = zoneId,
                    containerId = containerId,
                    sourceLabel = aiSourceLabel
                )
            }

            is AgentRunResult.PermanentFailure -> {
                chatMessageDao.update(
                    userMessage.copy(id = userMsgId, parseStatus = ParseStatus.FAILED)
                )
                chatMessageDao.insert(
                    ChatMessageEntity(
                        text = "AI config error (${agentResult.reason}) — check provider settings or use `/off` with a time like 'tomorrow 5pm'.",
                        isFromUser = false,
                        timestampMs = createdAtMs + 1L,
                        linkedReminderId = null,
                        parseStatus = ParseStatus.FAILED,
                        messageType = MessageType.BOT_QUEUED,
                        containerId = containerId,
                        sourceLabel = SOURCE_LOCAL
                    )
                )
                IngestResult.Failed(userMsgId, agentResult.reason)
            }

            is AgentRunResult.RetryableFailure -> {
                if (allowOfflineFallback) {
                    null
                } else {
                    chatMessageDao.update(
                        userMessage.copy(id = userMsgId, parseStatus = ParseStatus.PENDING_PARSE)
                    )
                    chatMessageDao.insert(
                        ChatMessageEntity(
                            text = QUEUED_BOT_TEXT,
                            isFromUser = false,
                            timestampMs = createdAtMs + 1L,
                            linkedReminderId = null,
                            parseStatus = ParseStatus.PENDING_PARSE,
                            messageType = MessageType.BOT_QUEUED,
                            containerId = containerId,
                            sourceLabel = SOURCE_LOCAL_QUEUED
                        )
                    )
                    enqueuePendingParseWork(appContext)
                    IngestResult.Queued(userMsgId)
                }
            }
        }
    }

    private suspend fun applyAgentAction(
        appContext: Context,
        reminderDao: com.reminderapp.data.dao.ReminderDao,
        chatMessageDao: com.reminderapp.data.dao.ChatMessageDao,
        action: AgentAction,
        forceUrgent: Boolean,
        source: ReminderSource,
        createdAtMs: Long,
        zoneId: ZoneId,
        containerId: Long,
        sourceLabel: String
    ): IngestResult {
        return when (action) {
            is AgentAction.CreateReminder -> {
                var firstSaved: ReminderEntity? = null
                action.reminders.forEachIndexed { index, spec ->
                    val parsed = ParsedReminder(
                        title = spec.title,
                        triggerAtMs = spec.triggerAtMs,
                        isUrgent = forceUrgent || spec.isUrgent
                    )
                    val customText = if (index == 0 && action.reminders.size == 1 && action.reply.isNotBlank()) {
                        action.reply
                    } else {
                        null
                    }
                    val saved = saveAndScheduleReminder(
                        appContext = appContext,
                        reminderDao = reminderDao,
                        chatMessageDao = chatMessageDao,
                        parsed = parsed,
                        source = source,
                        createdAtMs = createdAtMs + index,
                        zoneId = zoneId,
                        containerId = containerId,
                        sourceLabel = sourceLabel,
                        customConfirmationText = customText
                    )
                    if (firstSaved == null) firstSaved = saved
                }
                if (action.reminders.size > 1 && action.reply.isNotBlank()) {
                    insertBotChat(
                        chatMessageDao = chatMessageDao,
                        containerId = containerId,
                        timestampMs = createdAtMs + action.reminders.size + 1L,
                        text = action.reply,
                        sourceLabel = sourceLabel
                    )
                }
                IngestResult.Scheduled(firstSaved!!)
            }

            is AgentAction.ProposePlan -> {
                val steps = action.proposals.mapIndexed { idx, spec ->
                    val offsetMin = ((spec.triggerAtMs - createdAtMs) / 60_000L)
                        .toInt()
                        .coerceAtLeast((idx + 1) * 15)
                    BreakdownStep(
                        title = spec.title,
                        offsetMinutes = offsetMin,
                        durationMinutes = 20,
                        triggerAtMs = spec.triggerAtMs,
                        isUrgent = forceUrgent || spec.isUrgent
                    )
                }
                val payload = encodeBreakdownProposalJson(
                    parentTitle = "",
                    baseMs = createdAtMs,
                    steps = steps,
                    replyText = action.reply
                )
                chatMessageDao.insert(
                    ChatMessageEntity(
                        text = payload,
                        isFromUser = false,
                        timestampMs = createdAtMs + 1L,
                        linkedReminderId = null,
                        parseStatus = ParseStatus.PARSED,
                        messageType = MessageType.BREAKDOWN_PROPOSAL,
                        containerId = containerId,
                        sourceLabel = sourceLabel
                    )
                )
                IngestResult.Handled("Proposed ${steps.size} tasks")
            }

            is AgentAction.SetAlarm -> {
                val alarm = action.alarm
                val launchResult = AlarmLauncher.launchSystemAlarm(
                    context = appContext,
                    hour = alarm.hour,
                    minute = alarm.minute,
                    label = alarm.label,
                    daysOfWeek = alarm.daysOfWeek
                )
                if (launchResult.usedSystemClock) {
                    chatMessageDao.insert(
                        ChatMessageEntity(
                            text = encodeAlarmBubbleJson(
                                reply = action.reply,
                                timeLabel = launchResult.timeLabel,
                                label = launchResult.label
                            ),
                            isFromUser = false,
                            timestampMs = createdAtMs + 1L,
                            linkedReminderId = null,
                            parseStatus = ParseStatus.PARSED,
                            messageType = MessageType.BOT_ALARM,
                            containerId = containerId,
                            sourceLabel = sourceLabel
                        )
                    )
                    IngestResult.Handled("Alarm set for ${launchResult.timeLabel}")
                } else {
                    val nextTriggerMs = AlarmLauncher.computeNextAlarmTriggerMs(
                        hour = alarm.hour,
                        minute = alarm.minute,
                        nowMs = createdAtMs,
                        zoneId = zoneId
                    )
                    val fallbackText = "${launchResult.fallbackReason ?: "No Clock app found."} Set an urgent nag reminder for ${launchResult.timeLabel} instead."
                    val saved = saveAndScheduleReminder(
                        appContext = appContext,
                        reminderDao = reminderDao,
                        chatMessageDao = chatMessageDao,
                        parsed = ParsedReminder(alarm.label, nextTriggerMs, isUrgent = true),
                        source = source,
                        createdAtMs = createdAtMs,
                        zoneId = zoneId,
                        containerId = containerId,
                        sourceLabel = sourceLabel,
                        customConfirmationText = fallbackText
                    )
                    IngestResult.Scheduled(saved)
                }
            }

            is AgentAction.EditReminder -> {
                val existing = reminderDao.getById(action.reminderId)
                if (existing == null) {
                    insertBotChat(
                        chatMessageDao = chatMessageDao,
                        containerId = containerId,
                        timestampMs = createdAtMs + 1L,
                        text = "I couldn't find reminder #${action.reminderId} — it may have already been deleted.",
                        sourceLabel = sourceLabel
                    )
                    IngestResult.Handled("Reminder not found")
                } else {
                    val updated = existing.copy(
                        title = action.title ?: existing.title,
                        triggerAtMs = action.triggerAtMs ?: existing.triggerAtMs,
                        isUrgentNag = action.isUrgent ?: existing.isUrgentNag
                    )
                    reminderDao.update(updated)
                    if (updated.status != ReminderStatus.DONE) {
                        AlarmScheduler.scheduleReminder(appContext, updated)
                    }
                    val linkedMsg = chatMessageDao.getByLinkedReminderId(updated.id)
                    if (linkedMsg != null && linkedMsg.messageType == MessageType.BOT_CONFIRMATION) {
                        chatMessageDao.update(
                            linkedMsg.copy(text = formatConfirmationText(updated, zoneId, createdAtMs))
                        )
                    }
                    triggerAsyncVaultSync(appContext)
                    BeaconWidgetUpdater.refreshAll(appContext)
                    insertBotChat(
                        chatMessageDao = chatMessageDao,
                        containerId = containerId,
                        timestampMs = createdAtMs + 1L,
                        text = action.reply,
                        sourceLabel = sourceLabel
                    )
                    IngestResult.Handled("Updated reminder #${updated.id}")
                }
            }

            is AgentAction.DeleteReminder -> {
                val existing = reminderDao.getById(action.reminderId)
                if (existing == null) {
                    insertBotChat(
                        chatMessageDao = chatMessageDao,
                        containerId = containerId,
                        timestampMs = createdAtMs + 1L,
                        text = "That reminder isn't on your schedule anymore.",
                        sourceLabel = sourceLabel
                    )
                    IngestResult.Handled("Reminder already removed")
                } else {
                    AlarmScheduler.cancelReminder(appContext, existing.id)
                    NotificationHelper.cancelNotification(appContext, existing.id)
                    chatMessageDao.deleteByLinkedReminderId(existing.id)
                    reminderDao.deleteById(existing.id)
                    triggerAsyncVaultSync(appContext)
                    BeaconWidgetUpdater.refreshAll(appContext)
                    insertBotChat(
                        chatMessageDao = chatMessageDao,
                        containerId = containerId,
                        timestampMs = createdAtMs + 1L,
                        text = action.reply,
                        sourceLabel = sourceLabel
                    )
                    IngestResult.Handled("Deleted reminder #${existing.id}")
                }
            }

            is AgentAction.SaveNote -> {
                handleSaveNote(
                    appContext = appContext,
                    chatMessageDao = chatMessageDao,
                    containerId = containerId,
                    timestampMs = createdAtMs + 1L,
                    noteText = action.noteText,
                    zoneId = zoneId,
                    customReply = action.reply,
                    sourceLabel = sourceLabel
                )
            }

            is AgentAction.Chat -> {
                insertBotChat(
                    chatMessageDao = chatMessageDao,
                    containerId = containerId,
                    timestampMs = createdAtMs + 1L,
                    text = action.reply,
                    sourceLabel = sourceLabel
                )
                IngestResult.Handled(action.reply)
            }
        }
    }

    private suspend fun triggerAlarmOrFallback(
        appContext: Context,
        reminderDao: com.reminderapp.data.dao.ReminderDao,
        chatMessageDao: com.reminderapp.data.dao.ChatMessageDao,
        triggerAtMs: Long,
        label: String,
        daysOfWeek: List<Int>,
        customReply: String?,
        source: ReminderSource,
        createdAtMs: Long,
        zoneId: ZoneId,
        containerId: Long
    ): IngestResult {
        if (AlarmLauncher.isWithin24Hours(triggerAtMs, createdAtMs)) {
            val zdt = Instant.ofEpochMilli(triggerAtMs).atZone(zoneId)
            val launchResult = AlarmLauncher.launchSystemAlarm(
                context = appContext,
                hour = zdt.hour,
                minute = zdt.minute,
                label = label,
                daysOfWeek = daysOfWeek
            )
            if (launchResult.usedSystemClock) {
                val reply = customReply ?: "Set a ringing system alarm for ${launchResult.timeLabel}."
                chatMessageDao.insert(
                    ChatMessageEntity(
                        text = encodeAlarmBubbleJson(
                            reply = reply,
                            timeLabel = launchResult.timeLabel,
                            label = launchResult.label
                        ),
                        isFromUser = false,
                        timestampMs = createdAtMs + 1L,
                        linkedReminderId = null,
                        parseStatus = ParseStatus.PARSED,
                        messageType = MessageType.BOT_ALARM,
                        containerId = containerId,
                        sourceLabel = SOURCE_LOCAL_ALARM
                    )
                )
                return IngestResult.Handled("Alarm set for ${launchResult.timeLabel}")
            } else {
                val fallbackMsg = "${launchResult.fallbackReason ?: "Couldn't open Clock app."} Scheduled an urgent nag reminder for ${launchResult.timeLabel} instead."
                val saved = saveAndScheduleReminder(
                    appContext = appContext,
                    reminderDao = reminderDao,
                    chatMessageDao = chatMessageDao,
                    parsed = ParsedReminder(label, triggerAtMs, isUrgent = true),
                    source = source,
                    createdAtMs = createdAtMs,
                    zoneId = zoneId,
                    containerId = containerId,
                    sourceLabel = SOURCE_LOCAL_ALARM,
                    customConfirmationText = fallbackMsg
                )
                return IngestResult.Scheduled(saved)
            }
        } else {
            val formatted = Instant.ofEpochMilli(triggerAtMs).atZone(zoneId).format(DATE_TIME_FORMATTER)
            val fallbackMsg = "Android's Clock alarm only supports the next 24 hours, so I set an urgent nag reminder for $formatted instead."
            val saved = saveAndScheduleReminder(
                appContext = appContext,
                reminderDao = reminderDao,
                chatMessageDao = chatMessageDao,
                parsed = ParsedReminder(label, triggerAtMs, isUrgent = true),
                source = source,
                createdAtMs = createdAtMs,
                zoneId = zoneId,
                containerId = containerId,
                sourceLabel = SOURCE_LOCAL_ALARM,
                customConfirmationText = fallbackMsg
            )
            return IngestResult.Scheduled(saved)
        }
    }

    private suspend fun handleSaveNote(
        appContext: Context,
        chatMessageDao: com.reminderapp.data.dao.ChatMessageDao,
        containerId: Long,
        timestampMs: Long,
        noteText: String,
        zoneId: ZoneId,
        customReply: String?,
        sourceLabel: String = SOURCE_LOCAL_OBSIDIAN
    ): IngestResult {
        return when (
            val result = ObsidianVaultManager.appendInboxNote(
                context = appContext,
                noteText = noteText,
                timestampMs = timestampMs,
                zoneId = zoneId
            )
        ) {
            is ObsidianNoteResult.Saved -> {
                val replyText = customReply?.takeIf { it.isNotBlank() }
                    ?: "Saved to Inbox.md:\n${result.line}"
                insertBotChat(
                    chatMessageDao = chatMessageDao,
                    containerId = containerId,
                    timestampMs = timestampMs,
                    text = replyText,
                    sourceLabel = sourceLabel
                )
                IngestResult.Handled("Saved note to Inbox.md")
            }

            ObsidianNoteResult.NotConnected -> {
                insertBotChat(
                    chatMessageDao = chatMessageDao,
                    containerId = containerId,
                    timestampMs = timestampMs,
                    text = encodeActionHintJson(
                        text = "Connect your Obsidian vault in Settings to save \"$noteText\" to Inbox.md.",
                        action = "open_settings"
                    ),
                    sourceLabel = SOURCE_LOCAL
                )
                IngestResult.Handled("Vault not connected")
            }

            is ObsidianNoteResult.Error -> {
                insertBotChat(
                    chatMessageDao = chatMessageDao,
                    containerId = containerId,
                    timestampMs = timestampMs,
                    text = encodeActionHintJson(
                        text = "Couldn't write to Inbox.md (${result.reason}). Check vault folder permissions in Settings.",
                        action = "open_settings"
                    ),
                    sourceLabel = SOURCE_LOCAL
                )
                IngestResult.Handled("Vault write error")
            }
        }
    }

    private fun triggerAsyncVaultSync(appContext: Context) {
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            ObsidianVaultManager.syncBotRemindersIfEnabled(appContext)
        }
    }

    private fun summarizeMessageForMemory(msg: ChatMessageEntity): String {
        return when (msg.messageType) {
            MessageType.BREAKDOWN_PROPOSAL -> "Proposed a task plan to the user."
            MessageType.BOT_LIST -> "Showed the upcoming reminders list."
            MessageType.BOT_ALARM -> {
                runCatching {
                    val obj = JSONObject(msg.text)
                    "Set alarm ${obj.optString("timeLabel")} (${obj.optString("label")})"
                }.getOrDefault(msg.text)
            }
            MessageType.BOT_CHAT -> {
                if (msg.text.trimStart().startsWith("{")) {
                    runCatching { JSONObject(msg.text).optString("text", msg.text) }
                        .getOrDefault(msg.text)
                } else {
                    msg.text
                }
            }
            else -> msg.text
        }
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

    internal fun encodeBreakdownProposalJson(
        parentTitle: String,
        baseMs: Long,
        steps: List<BreakdownStep>,
        replyText: String = ""
    ): String {
        val stepsArray = JSONArray()
        steps.forEach { step ->
            stepsArray.put(
                JSONObject().apply {
                    put("title", step.title)
                    put("offsetMinutes", step.offsetMinutes)
                    put("durationMinutes", step.durationMinutes)
                    if (step.triggerAtMs != null) {
                        put("triggerAtMs", step.triggerAtMs)
                    }
                    put("isUrgent", step.isUrgent)
                    put("selected", true)
                }
            )
        }
        return JSONObject().apply {
            put("parentTitle", parentTitle)
            if (replyText.isNotBlank()) {
                put("reply", replyText)
            }
            put("baseMs", baseMs)
            put("added", false)
            put("steps", stepsArray)
        }.toString()
    }

    internal fun encodeAlarmBubbleJson(
        reply: String,
        timeLabel: String,
        label: String
    ): String {
        return JSONObject().apply {
            put("reply", reply)
            put("timeLabel", timeLabel)
            put("label", label)
        }.toString()
    }

    internal fun encodeActionHintJson(text: String, action: String): String {
        return JSONObject().apply {
            put("text", text)
            put("action", action)
        }.toString()
    }

    internal fun encodeUpcomingListJson(
        reminders: List<ReminderEntity>,
        containersById: Map<Long, com.reminderapp.data.entity.ChatContainerEntity>
    ): String {
        val arr = JSONArray()
        reminders.forEach { r ->
            val space = containersById[r.containerId]
            val spaceLabel = if (space != null) "${space.iconKey} ${space.name}" else "💬 Main"
            arr.put(
                JSONObject().apply {
                    put("id", r.id)
                    put("title", r.title)
                    put("triggerAtMs", r.triggerAtMs)
                    put("space", spaceLabel)
                    put("isUrgent", r.isUrgentNag)
                }
            )
        }
        return JSONObject().apply {
            put("items", arr)
        }.toString()
    }

    private suspend fun insertBotChat(
        chatMessageDao: com.reminderapp.data.dao.ChatMessageDao,
        containerId: Long,
        timestampMs: Long,
        text: String,
        sourceLabel: String = SOURCE_LOCAL
    ) {
        chatMessageDao.insert(
            ChatMessageEntity(
                text = text,
                isFromUser = false,
                timestampMs = timestampMs,
                linkedReminderId = null,
                parseStatus = ParseStatus.PARSED,
                messageType = MessageType.BOT_CHAT,
                containerId = containerId,
                sourceLabel = sourceLabel
            )
        )
    }

    private suspend fun saveAndScheduleReminder(
        appContext: Context,
        reminderDao: com.reminderapp.data.dao.ReminderDao,
        chatMessageDao: com.reminderapp.data.dao.ChatMessageDao,
        parsed: ParsedReminder,
        source: ReminderSource,
        createdAtMs: Long,
        zoneId: ZoneId,
        containerId: Long,
        sourceLabel: String,
        customConfirmationText: String? = null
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
        triggerAsyncVaultSync(appContext)
        BeaconWidgetUpdater.refreshAll(appContext)

        chatMessageDao.insert(
            ChatMessageEntity(
                text = customConfirmationText?.takeIf { it.isNotBlank() }
                    ?: formatConfirmationText(savedReminder, zoneId, createdAtMs),
                isFromUser = false,
                timestampMs = createdAtMs + 1L,
                linkedReminderId = reminderId,
                parseStatus = ParseStatus.PARSED,
                messageType = MessageType.BOT_CONFIRMATION,
                containerId = containerId,
                sourceLabel = sourceLabel
            )
        )
        return savedReminder
    }
}
