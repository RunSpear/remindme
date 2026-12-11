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
import com.reminderapp.parser.BreakdownResult
import com.reminderapp.parser.BreakdownStep
import com.reminderapp.parser.GeminiApiClient
import com.reminderapp.parser.ReminderPipeline
import com.reminderapp.service.DailyCheckInScheduler
import kotlinx.coroutines.Dispatchers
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
import org.json.JSONArray
import org.json.JSONObject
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

    private val _breakingDownReminderId = MutableStateFlow<Long?>(null)
    val breakingDownReminderId: StateFlow<Long?> = _breakingDownReminderId.asStateFlow()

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

    val dailyCheckInEnabled: StateFlow<Boolean> =
        _settingsState
            .map { it.dailyCheckInEnabled }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), settingsStore.dailyCheckInEnabled)

    val dailyCheckInHour: StateFlow<Int> =
        _settingsState
            .map { it.dailyCheckInHour }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), settingsStore.dailyCheckInHour)

    val dailyCheckInMinute: StateFlow<Int> =
        _settingsState
            .map { it.dailyCheckInMinute }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), settingsStore.dailyCheckInMinute)

    private val _snackbarEvents = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val snackbarEvents: SharedFlow<String> = _snackbarEvents.asSharedFlow()

    fun sendMessage(rawText: String) {
        val trimmed = rawText.trim()
        if (trimmed.isEmpty()) return

        viewModelScope.launch(Dispatchers.IO) {
            ReminderPipeline.ingestText(
                context = appContext,
                rawText = trimmed,
                source = ReminderSource.CHAT
            )
        }
    }

    fun markDone(reminderId: Long) {
        viewModelScope.launch(Dispatchers.IO) {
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
        viewModelScope.launch(Dispatchers.IO) {
            val reminder = reminderDao.getById(reminderId) ?: return@launch
            val updated = reminder.copy(isUrgentNag = !reminder.isUrgentNag)
            reminderDao.update(updated)
            if (updated.status != ReminderStatus.DONE) {
                AlarmScheduler.scheduleReminder(appContext, updated)
            }
        }
    }

    fun deleteReminder(reminderId: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            AlarmScheduler.cancelReminder(appContext, reminderId)
            NotificationHelper.cancelNotification(appContext, reminderId)
            chatMessageDao.deleteByLinkedReminderId(reminderId)
            reminderDao.deleteById(reminderId)
        }
    }

    fun editReminder(reminderId: Long, newTitle: String, newTriggerAtMs: Long) {
        val trimmedTitle = newTitle.trim()
        if (trimmedTitle.isEmpty()) return

        viewModelScope.launch(Dispatchers.IO) {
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
                    linkedMessage.copy(text = ReminderPipeline.formatConfirmationText(updated))
                )
            }
        }
    }

    fun requestBreakdown(reminderId: Long) {
        if (_breakingDownReminderId.value != null) return

        viewModelScope.launch(Dispatchers.IO) {
            val reminder = reminderDao.getById(reminderId) ?: return@launch
            _breakingDownReminderId.value = reminderId
            try {
                val nowMs = System.currentTimeMillis()
                val result = GeminiApiClient.breakDownTask(
                    taskTitle = reminder.title,
                    nowMs = nowMs,
                    zoneId = ZoneId.systemDefault(),
                    apiKey = settingsStore.apiKey,
                    modelName = settingsStore.modelName
                )
                when (result) {
                    is BreakdownResult.Success -> {
                        val payload = encodeBreakdownProposalJson(
                            parentTitle = reminder.title,
                            baseMs = nowMs,
                            steps = result.steps
                        )
                        chatMessageDao.insert(
                            ChatMessageEntity(
                                text = payload,
                                isFromUser = false,
                                timestampMs = System.currentTimeMillis(),
                                linkedReminderId = reminder.id,
                                parseStatus = ParseStatus.PARSED,
                                messageType = MessageType.BREAKDOWN_PROPOSAL
                            )
                        )
                    }
                    is BreakdownResult.Error -> {
                        _snackbarEvents.tryEmit(result.message)
                    }
                }
            } finally {
                _breakingDownReminderId.value = null
            }
        }
    }

    fun addBreakdownSteps(proposalMessageId: Long, selectedSteps: List<BreakdownStep>) {
        if (selectedSteps.isEmpty()) return

        viewModelScope.launch(Dispatchers.IO) {
            val proposalMsg = chatMessageDao.getById(proposalMessageId) ?: return@launch
            val json = runCatching { JSONObject(proposalMsg.text) }.getOrNull()
            if (json?.optBoolean("added", false) == true) return@launch

            val nowMs = System.currentTimeMillis()
            selectedSteps.forEach { step ->
                val triggerAtMs = nowMs + step.offsetMinutes * 60_000L
                val entity = ReminderEntity(
                    title = step.title,
                    triggerAtMs = triggerAtMs,
                    createdAtMs = nowMs,
                    status = ReminderStatus.PENDING,
                    isUrgentNag = false,
                    rolloverCount = 0,
                    source = ReminderSource.BREAKDOWN
                )
                val insertedId = reminderDao.insert(entity)
                AlarmScheduler.scheduleReminder(appContext, entity.copy(id = insertedId))
            }

            if (json != null) {
                json.put("added", true)
                val selectedTitles = selectedSteps.map { it.title to it.offsetMinutes }.toSet()
                val stepsArray = json.optJSONArray("steps")
                if (stepsArray != null) {
                    for (i in 0 until stepsArray.length()) {
                        val stepObj = stepsArray.optJSONObject(i) ?: continue
                        val key = stepObj.optString("title") to stepObj.optInt("offsetMinutes")
                        stepObj.put("selected", key in selectedTitles)
                    }
                }
                chatMessageDao.update(proposalMsg.copy(text = json.toString()))
            }

            val parentTitle = json?.optString("parentTitle").orEmpty()
            val count = selectedSteps.size
            val noun = if (count == 1) "micro-task" else "micro-tasks"
            val summary = if (parentTitle.isNotBlank()) {
                "Scheduled $count $noun for \"$parentTitle\"."
            } else {
                "Scheduled $count $noun."
            }
            chatMessageDao.insert(
                ChatMessageEntity(
                    text = summary,
                    isFromUser = false,
                    timestampMs = System.currentTimeMillis(),
                    linkedReminderId = null,
                    parseStatus = ParseStatus.PARSED,
                    messageType = MessageType.BOT_CONFIRMATION
                )
            )
            _snackbarEvents.tryEmit(summary)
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

    fun saveApiSettings(apiKey: String, modelName: String) {
        val cleanKey = apiKey.trim()
        val cleanModel = modelName.trim().ifEmpty { DEFAULT_MODEL_NAME }
        settingsStore.apiKey = cleanKey
        settingsStore.modelName = cleanModel
        _settingsState.value = _settingsState.value.copy(
            apiKey = cleanKey,
            modelName = cleanModel
        )
        if (cleanKey.isNotBlank()) {
            ReminderPipeline.enqueuePendingParseWork(appContext)
        }
    }

    fun addVipContact(contactName: String, delayMinutes: Int) {
        val trimmed = contactName.trim()
        if (trimmed.isEmpty()) return
        val safeDelay = delayMinutes.coerceAtLeast(1)
        viewModelScope.launch(Dispatchers.IO) {
            vipContactDao.insert(
                VipContactEntity(
                    contactName = trimmed,
                    delayMinutes = safeDelay,
                    isEnabled = true
                )
            )
        }
    }

    fun toggleVipContact(contact: VipContactEntity, enabled: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            vipContactDao.update(contact.copy(isEnabled = enabled))
        }
    }

    fun updateVipDelay(contact: VipContactEntity, delayMinutes: Int) {
        val safeDelay = delayMinutes.coerceAtLeast(1)
        viewModelScope.launch(Dispatchers.IO) {
            vipContactDao.update(contact.copy(delayMinutes = safeDelay))
        }
    }

    fun deleteVipContact(contact: VipContactEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            vipContactDao.delete(contact)
        }
    }

    fun setDailyCheckIn(enabled: Boolean, hour: Int, minute: Int) {
        val safeHour = hour.coerceIn(0, 23)
        val safeMinute = minute.coerceIn(0, 59)
        settingsStore.dailyCheckInEnabled = enabled
        settingsStore.dailyCheckInHour = safeHour
        settingsStore.dailyCheckInMinute = safeMinute
        _settingsState.value = _settingsState.value.copy(
            dailyCheckInEnabled = enabled,
            dailyCheckInHour = safeHour,
            dailyCheckInMinute = safeMinute
        )
        DailyCheckInScheduler.scheduleDailyCheckIn(appContext)
    }

    private fun encodeBreakdownProposalJson(
        parentTitle: String,
        baseMs: Long,
        steps: List<BreakdownStep>
    ): String {
        val stepsArray = JSONArray()
        steps.forEach { step ->
            stepsArray.put(
                JSONObject().apply {
                    put("title", step.title)
                    put("offsetMinutes", step.offsetMinutes)
                    put("durationMinutes", step.durationMinutes)
                    put("selected", true)
                }
            )
        }
        return JSONObject().apply {
            put("parentTitle", parentTitle)
            put("baseMs", baseMs)
            put("added", false)
            put("steps", stepsArray)
        }.toString()
    }

    private companion object {
        const val DEFAULT_MODEL_NAME = "gemini-2.5-flash-lite"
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
