package com.reminderapp.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.reminderapp.data.AppDatabase
import com.reminderapp.data.SettingsStore
import com.reminderapp.data.entity.ChatMessageEntity
import com.reminderapp.data.entity.MessageType
import com.reminderapp.data.entity.ParseStatus
import com.reminderapp.data.entity.ReminderEntity
import com.reminderapp.data.entity.ReminderSource
import com.reminderapp.data.entity.ReminderStatus
import com.reminderapp.data.entity.VipContactEntity
import com.reminderapp.engine.AlarmScheduler
import com.reminderapp.engine.NotificationHelper
import com.reminderapp.parser.OfflineFastParser
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

data class SettingsUiState(
    val apiKey: String = "",
    val modelName: String = "gemini-2.5-flash-lite",
    val dailyCheckInEnabled: Boolean = true,
    val dailyCheckInHour: Int = 21,
    val dailyCheckInMinute: Int = 0
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val database = AppDatabase.getInstance(application)
    private val chatMessageDao = database.chatMessageDao()
    private val reminderDao = database.reminderDao()
    private val vipContactDao = database.vipContactDao()
    private val settingsStore = SettingsStore(application)

    val chatMessages: StateFlow<List<ChatMessageEntity>> =
        chatMessageDao.observeAll()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val reminders: StateFlow<List<ReminderEntity>> =
        reminderDao.observeAll()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val remindersById: StateFlow<Map<Long, ReminderEntity>> =
        reminders
            .map { list -> list.associateBy { it.id } }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    val vipContacts: StateFlow<List<VipContactEntity>> =
        vipContactDao.observeAll()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _selectedDate = MutableStateFlow(LocalDate.now())
    val selectedDate: StateFlow<LocalDate> = _selectedDate.asStateFlow()

    private val _currentMonth = MutableStateFlow(YearMonth.now())
    val currentMonth: StateFlow<YearMonth> = _currentMonth.asStateFlow()

    private val _settingsState = MutableStateFlow(
        SettingsUiState(
            apiKey = settingsStore.apiKey,
            modelName = settingsStore.modelName,
            dailyCheckInEnabled = settingsStore.dailyCheckInEnabled,
            dailyCheckInHour = settingsStore.dailyCheckInHour,
            dailyCheckInMinute = settingsStore.dailyCheckInMinute
        )
    )
    val settingsState: StateFlow<SettingsUiState> = _settingsState.asStateFlow()

    private val _snackbarEvents = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val snackbarEvents: SharedFlow<String> = _snackbarEvents.asSharedFlow()

    fun sendMessage(rawText: String) {
        val trimmed = rawText.trim()
        if (trimmed.isEmpty()) return

        val nowMs = System.currentTimeMillis()
        viewModelScope.launch {
            val userMessage = ChatMessageEntity(
                text = trimmed,
                isFromUser = true,
                timestampMs = nowMs,
                linkedReminderId = null,
                parseStatus = ParseStatus.PARSED,
                messageType = MessageType.USER_INPUT
            )
            val userMsgId = chatMessageDao.insert(userMessage)

            val parsed = OfflineFastParser.parse(trimmed, nowMs)
            if (parsed != null) {
                val reminder = ReminderEntity(
                    title = parsed.title,
                    triggerAtMs = parsed.triggerAtMs,
                    createdAtMs = nowMs,
                    status = ReminderStatus.PENDING,
                    isUrgentNag = parsed.isUrgent,
                    rolloverCount = 0,
                    source = ReminderSource.CHAT
                )
                val reminderId = reminderDao.insert(reminder)
                AlarmScheduler.scheduleReminder(appContext, reminder.copy(id = reminderId))

                val botMessage = ChatMessageEntity(
                    text = buildConfirmationText(parsed.title, parsed.triggerAtMs),
                    isFromUser = false,
                    timestampMs = System.currentTimeMillis(),
                    linkedReminderId = reminderId,
                    parseStatus = ParseStatus.PARSED,
                    messageType = MessageType.BOT_CONFIRMATION
                )
                chatMessageDao.insert(botMessage)
            } else {
                chatMessageDao.update(
                    userMessage.copy(
                        id = userMsgId,
                        parseStatus = ParseStatus.PENDING_PARSE
                    )
                )
                val queuedMessage = ChatMessageEntity(
                    text = "Queued — will schedule once online.",
                    isFromUser = false,
                    timestampMs = System.currentTimeMillis(),
                    linkedReminderId = null,
                    parseStatus = ParseStatus.PENDING_PARSE,
                    messageType = MessageType.BOT_QUEUED
                )
                chatMessageDao.insert(queuedMessage)
            }
        }
    }

    fun markDone(reminderId: Long) {
        viewModelScope.launch {
            val reminder = reminderDao.getById(reminderId) ?: return@launch
            val nextStatus = if (reminder.status == ReminderStatus.DONE) {
                ReminderStatus.PENDING
            } else {
                ReminderStatus.DONE
            }
            val updated = reminder.copy(status = nextStatus)
            reminderDao.update(updated)
            if (nextStatus == ReminderStatus.DONE) {
                AlarmScheduler.cancelReminder(appContext, reminderId)
                NotificationHelper.cancelNotification(appContext, reminderId)
            } else {
                AlarmScheduler.scheduleReminder(appContext, updated)
            }
        }
    }

    fun toggleUrgent(reminderId: Long) {
        viewModelScope.launch {
            val reminder = reminderDao.getById(reminderId) ?: return@launch
            val updated = reminder.copy(isUrgentNag = !reminder.isUrgentNag)
            reminderDao.update(updated)
            if (updated.status != ReminderStatus.DONE) {
                AlarmScheduler.scheduleReminder(appContext, updated)
            }
        }
    }

    fun deleteReminder(reminderId: Long) {
        viewModelScope.launch {
            AlarmScheduler.cancelReminder(appContext, reminderId)
            NotificationHelper.cancelNotification(appContext, reminderId)
            chatMessageDao.deleteByLinkedReminderId(reminderId)
            reminderDao.deleteById(reminderId)
        }
    }

    fun editReminder(reminderId: Long, newTitle: String, newTriggerAtMs: Long) {
        val trimmedTitle = newTitle.trim()
        if (trimmedTitle.isEmpty()) return

        viewModelScope.launch {
            val existing = reminderDao.getById(reminderId) ?: return@launch
            val updated = existing.copy(
                title = trimmedTitle,
                triggerAtMs = newTriggerAtMs
            )
            reminderDao.update(updated)
            if (updated.status != ReminderStatus.DONE) {
                AlarmScheduler.scheduleReminder(appContext, updated)
            }
            val linkedMessage = chatMessageDao.getByLinkedReminderId(reminderId)
            if (linkedMessage != null && linkedMessage.messageType == MessageType.BOT_CONFIRMATION) {
                chatMessageDao.update(
                    linkedMessage.copy(text = buildConfirmationText(trimmedTitle, newTriggerAtMs))
                )
            }
        }
    }

    fun requestBreakdownPlaceholder(reminderId: Long) {
        viewModelScope.launch {
            val reminder = reminderDao.getById(reminderId)
            val titlePart = reminder?.title?.let { " for \"$it\"" } ?: ""
            _snackbarEvents.tryEmit(
                "AI task breakdown$titlePart activates once Gemini is wired in Phase 3."
            )
        }
    }

    fun selectDate(date: LocalDate) {
        _selectedDate.value = date
        val targetMonth = YearMonth.from(date)
        if (_currentMonth.value != targetMonth) {
            _currentMonth.value = targetMonth
        }
    }

    fun previousMonth() {
        _currentMonth.value = _currentMonth.value.minusMonths(1)
    }

    fun nextMonth() {
        _currentMonth.value = _currentMonth.value.plusMonths(1)
    }

    fun goToToday() {
        val today = LocalDate.now()
        _selectedDate.value = today
        _currentMonth.value = YearMonth.from(today)
    }

    fun updateApiKey(apiKey: String) {
        settingsStore.apiKey = apiKey
        _settingsState.value = _settingsState.value.copy(apiKey = apiKey)
    }

    fun updateModelName(modelName: String) {
        settingsStore.modelName = modelName
        _settingsState.value = _settingsState.value.copy(modelName = modelName)
    }

    private fun buildConfirmationText(title: String, triggerAtMs: Long): String {
        return "Scheduled \"$title\" for ${formatReminderDateTime(triggerAtMs)}"
    }
}

internal fun formatReminderDateTime(
    epochMs: Long,
    zoneId: ZoneId = ZoneId.systemDefault()
): String {
    val dateTime = Instant.ofEpochMilli(epochMs).atZone(zoneId)
    return dateTime.format(REMINDER_DATE_TIME_FORMATTER)
}

internal fun formatReminderTime(
    epochMs: Long,
    zoneId: ZoneId = ZoneId.systemDefault()
): String {
    val dateTime = Instant.ofEpochMilli(epochMs).atZone(zoneId)
    return dateTime.format(REMINDER_TIME_FORMATTER)
}

private val REMINDER_DATE_TIME_FORMATTER: DateTimeFormatter =
    DateTimeFormatter.ofPattern("EEE, MMM d 'at' h:mm a", Locale.getDefault())

private val REMINDER_TIME_FORMATTER: DateTimeFormatter =
    DateTimeFormatter.ofPattern("h:mm a", Locale.getDefault())
