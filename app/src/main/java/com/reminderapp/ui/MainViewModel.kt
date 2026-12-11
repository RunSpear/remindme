package com.reminderapp.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.reminderapp.data.AiEndpointConfig
import com.reminderapp.data.AppDatabase
import com.reminderapp.data.SettingsStore
import com.reminderapp.data.entity.ChatContainerEntity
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
import com.reminderapp.parser.ConnectionTestResult
import com.reminderapp.parser.IngestResult
import com.reminderapp.parser.OpenAiCompatibleClient
import com.reminderapp.parser.ReminderPipeline
import com.reminderapp.service.DailyCheckInScheduler
import com.reminderapp.ui.theme.AppThemePreset
import com.reminderapp.ui.theme.AppearanceMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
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
    val primaryEndpoint: AiEndpointConfig = AiEndpointConfig(
        baseUrl = SettingsStore.DEFAULT_PRIMARY_BASE_URL,
        apiKey = "",
        modelName = SettingsStore.DEFAULT_PRIMARY_MODEL
    ),
    val backupEndpoint: AiEndpointConfig = AiEndpointConfig(
        baseUrl = "",
        apiKey = "",
        modelName = ""
    ),
    val dailyCheckInEnabled: Boolean = true,
    val dailyCheckInHour: Int = 21,
    val dailyCheckInMinute: Int = 0,
    val appThemeKey: String = SettingsStore.DEFAULT_APP_THEME_KEY,
    val appearanceMode: String = SettingsStore.DEFAULT_APPEARANCE_MODE
)

sealed class TestEndpointUiState {
    data object Idle : TestEndpointUiState()
    data object Testing : TestEndpointUiState()
    data class Success(val latencyMs: Long) : TestEndpointUiState()
    data class Error(val message: String) : TestEndpointUiState()
}

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val database = AppDatabase.getInstance(application)
    private val chatContainerDao = database.chatContainerDao()
    private val chatMessageDao = database.chatMessageDao()
    private val reminderDao = database.reminderDao()
    private val vipContactDao = database.vipContactDao()
    private val settingsStore = SettingsStore(application)

    private val _selectedContainerId = MutableStateFlow(settingsStore.lastContainerId)

    val containers: StateFlow<List<ChatContainerEntity>> =
        chatContainerDao.observeAll()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val containersById: StateFlow<Map<Long, ChatContainerEntity>> =
        containers
            .map { list -> list.associateBy { it.id } }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    val activeContainerId: StateFlow<Long> =
        combine(_selectedContainerId, containers) { selectedId, list ->
            if (list.isEmpty()) {
                selectedId
            } else {
                list.firstOrNull { it.id == selectedId }?.id
                    ?: list.firstOrNull { it.isDefault }?.id
                    ?: list.first().id
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), settingsStore.lastContainerId)

    val activeContainer: StateFlow<ChatContainerEntity> =
        combine(activeContainerId, containers) { activeId, list ->
            list.firstOrNull { it.id == activeId }
                ?: list.firstOrNull { it.isDefault }
                ?: list.firstOrNull()
                ?: DEFAULT_CONTAINER_FALLBACK
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DEFAULT_CONTAINER_FALLBACK)

    @OptIn(ExperimentalCoroutinesApi::class)
    val chatMessages: StateFlow<List<ChatMessageEntity>> =
        activeContainerId
            .flatMapLatest { containerId ->
                chatMessageDao.observeByContainer(containerId)
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val reminders: StateFlow<List<ReminderEntity>> =
        reminderDao.observeAll()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val remindersById: StateFlow<Map<Long, ReminderEntity>> =
        reminders
            .map { list -> list.associateBy { it.id } }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    val activeReminderCountForContainer: StateFlow<Int> =
        combine(reminders, activeContainerId) { allReminders, containerId ->
            allReminders.count {
                it.containerId == containerId &&
                    (it.status == ReminderStatus.PENDING || it.status == ReminderStatus.SNOOZED)
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    val queuedOfflineCountForContainer: StateFlow<Int> =
        chatMessages
            .map { messages ->
                messages.count { it.isFromUser && it.parseStatus == ParseStatus.PENDING_PARSE }
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    val vipContacts: StateFlow<List<VipContactEntity>> =
        vipContactDao.observeAll()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _selectedDate = MutableStateFlow(LocalDate.now())
    val selectedDate: StateFlow<LocalDate> = _selectedDate.asStateFlow()

    private val _currentMonth = MutableStateFlow(YearMonth.now())
    val currentMonth: StateFlow<YearMonth> = _currentMonth.asStateFlow()

    private val _breakingDownReminderId = MutableStateFlow<Long?>(null)
    val breakingDownReminderId: StateFlow<Long?> = _breakingDownReminderId.asStateFlow()

    private val _pendingSendCount = MutableStateFlow(0)
    val isAiThinking: StateFlow<Boolean> =
        combine(_pendingSendCount, _breakingDownReminderId) { pendingSends, breakingId ->
            pendingSends > 0 || breakingId != null
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    private val _settingsState = MutableStateFlow(
        SettingsUiState(
            primaryEndpoint = settingsStore.primaryEndpoint,
            backupEndpoint = settingsStore.backupEndpoint,
            dailyCheckInEnabled = settingsStore.dailyCheckInEnabled,
            dailyCheckInHour = settingsStore.dailyCheckInHour,
            dailyCheckInMinute = settingsStore.dailyCheckInMinute,
            appThemeKey = settingsStore.appThemeKey,
            appearanceMode = settingsStore.appearanceMode
        )
    )
    val settingsState: StateFlow<SettingsUiState> = _settingsState.asStateFlow()

    private val _primaryTestState = MutableStateFlow<TestEndpointUiState>(TestEndpointUiState.Idle)
    val primaryTestState: StateFlow<TestEndpointUiState> = _primaryTestState.asStateFlow()

    private val _backupTestState = MutableStateFlow<TestEndpointUiState>(TestEndpointUiState.Idle)
    val backupTestState: StateFlow<TestEndpointUiState> = _backupTestState.asStateFlow()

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

        val targetContainerId = activeContainerId.value
        viewModelScope.launch(Dispatchers.IO) {
            _pendingSendCount.update { it + 1 }
            try {
                when (val result = ReminderPipeline.ingestText(
                    context = appContext,
                    rawText = trimmed,
                    source = ReminderSource.CHAT,
                    containerId = targetContainerId
                )) {
                    is IngestResult.Scheduled -> Unit
                    is IngestResult.Queued -> Unit
                    is IngestResult.Failed -> _snackbarEvents.tryEmit(result.reason)
                }
            } finally {
                _pendingSendCount.update { (it - 1).coerceAtLeast(0) }
            }
        }
    }

    fun selectContainer(containerId: Long) {
        _selectedContainerId.value = containerId
        settingsStore.lastContainerId = containerId
    }

    fun createContainer(name: String, iconKey: String, themeKey: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        val resolvedIcon = iconKey.trim().ifEmpty { "💬" }
        val resolvedTheme = AppThemePreset.fromKey(themeKey).key
        viewModelScope.launch(Dispatchers.IO) {
            val newId = chatContainerDao.insert(
                ChatContainerEntity(
                    name = trimmed,
                    iconKey = resolvedIcon,
                    themeKey = resolvedTheme,
                    isDefault = false,
                    createdAtMs = System.currentTimeMillis()
                )
            )
            _selectedContainerId.value = newId
            settingsStore.lastContainerId = newId
        }
    }

    fun updateContainer(
        container: ChatContainerEntity,
        name: String,
        iconKey: String,
        themeKey: String
    ) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        val resolvedIcon = iconKey.trim().ifEmpty { container.iconKey }
        val resolvedTheme = AppThemePreset.fromKey(themeKey).key
        viewModelScope.launch(Dispatchers.IO) {
            chatContainerDao.update(
                container.copy(
                    name = trimmed,
                    iconKey = resolvedIcon,
                    themeKey = resolvedTheme
                )
            )
        }
    }

    fun deleteContainer(container: ChatContainerEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            val currentList = chatContainerDao.getAll()
            if (currentList.size <= 1) {
                _snackbarEvents.tryEmit("Can't delete your last space")
                return@launch
            }
            val remaining = currentList.filter { it.id != container.id }
            val fallback = remaining.firstOrNull { it.isDefault }
                ?: remaining.firstOrNull()
                ?: return@launch

            reminderDao.reassignContainer(container.id, fallback.id)
            chatMessageDao.deleteByContainer(container.id)
            chatContainerDao.delete(container)

            if (_selectedContainerId.value == container.id || activeContainerId.value == container.id) {
                _selectedContainerId.value = fallback.id
                settingsStore.lastContainerId = fallback.id
            }
        }
    }

    fun clearChatMessagesOnly(containerId: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            chatMessageDao.deleteByContainer(containerId)
            _snackbarEvents.tryEmit("Cleared chat messages — reminders kept safe")
        }
    }

    fun clearChatAndPendingReminders(containerId: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            val activeReminders = reminderDao.getActiveByContainer(containerId)
            activeReminders.forEach { reminder ->
                AlarmScheduler.cancelReminder(appContext, reminder.id)
                NotificationHelper.cancelNotification(appContext, reminder.id)
            }
            reminderDao.deleteActiveByContainer(containerId)
            chatMessageDao.deleteByContainer(containerId)
            _snackbarEvents.tryEmit("Cleared chat and pending reminders")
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
                val result = OpenAiCompatibleClient.breakDownTaskWithFailover(
                    taskTitle = reminder.title,
                    nowMs = nowMs,
                    zoneId = ZoneId.systemDefault(),
                    primary = settingsStore.primaryEndpoint,
                    backup = settingsStore.backupEndpoint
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
                                messageType = MessageType.BREAKDOWN_PROPOSAL,
                                containerId = reminder.containerId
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

            val parentReminder = proposalMsg.linkedReminderId?.let { reminderDao.getById(it) }
            val targetContainerId = parentReminder?.containerId ?: proposalMsg.containerId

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
                    source = ReminderSource.BREAKDOWN,
                    containerId = targetContainerId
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
                    messageType = MessageType.BOT_CONFIRMATION,
                    containerId = targetContainerId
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

    fun saveAiSettings(primary: AiEndpointConfig, backup: AiEndpointConfig) {
        val cleanPrimary = AiEndpointConfig(
            baseUrl = primary.baseUrl.trim().ifEmpty { SettingsStore.DEFAULT_PRIMARY_BASE_URL },
            apiKey = primary.apiKey.trim(),
            modelName = primary.modelName.trim().ifEmpty { SettingsStore.DEFAULT_PRIMARY_MODEL }
        )
        val cleanBackup = AiEndpointConfig(
            baseUrl = backup.baseUrl.trim(),
            apiKey = backup.apiKey.trim(),
            modelName = backup.modelName.trim()
        )
        settingsStore.primaryEndpoint = cleanPrimary
        settingsStore.backupEndpoint = cleanBackup
        _settingsState.value = _settingsState.value.copy(
            primaryEndpoint = cleanPrimary,
            backupEndpoint = cleanBackup
        )
        if (cleanPrimary.isConfigured || cleanBackup.isConfigured) {
            ReminderPipeline.enqueuePendingParseWork(appContext)
        }
    }

    fun testPrimaryConnection(endpoint: AiEndpointConfig) {
        runEndpointTest(endpoint, _primaryTestState)
    }

    fun testBackupConnection(endpoint: AiEndpointConfig) {
        runEndpointTest(endpoint, _backupTestState)
    }

    fun clearPrimaryTestState() {
        _primaryTestState.value = TestEndpointUiState.Idle
    }

    fun clearBackupTestState() {
        _backupTestState.value = TestEndpointUiState.Idle
    }

    fun clearTestStates() {
        clearPrimaryTestState()
        clearBackupTestState()
    }

    private fun runEndpointTest(
        endpoint: AiEndpointConfig,
        targetState: MutableStateFlow<TestEndpointUiState>
    ) {
        if (targetState.value is TestEndpointUiState.Testing) return
        val trimmed = AiEndpointConfig(
            baseUrl = endpoint.baseUrl.trim(),
            apiKey = endpoint.apiKey.trim(),
            modelName = endpoint.modelName.trim()
        )
        targetState.value = TestEndpointUiState.Testing
        viewModelScope.launch(Dispatchers.IO) {
            when (val result = OpenAiCompatibleClient.testConnection(trimmed)) {
                is ConnectionTestResult.Success -> {
                    targetState.value = TestEndpointUiState.Success(result.latencyMs)
                }
                is ConnectionTestResult.Failure -> {
                    targetState.value = TestEndpointUiState.Error(result.message)
                }
            }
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

    fun setAppTheme(themeKey: String) {
        val resolved = AppThemePreset.fromKey(themeKey).key
        settingsStore.appThemeKey = resolved
        _settingsState.value = _settingsState.value.copy(appThemeKey = resolved)
    }

    fun setAppearanceMode(mode: String) {
        val resolved = AppearanceMode.fromKey(mode).key
        settingsStore.appearanceMode = resolved
        _settingsState.value = _settingsState.value.copy(appearanceMode = resolved)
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

    companion object {
        private val DEFAULT_CONTAINER_FALLBACK = ChatContainerEntity(
            id = AppDatabase.DEFAULT_CONTAINER_ID,
            name = "Main",
            iconKey = "💬",
            themeKey = SettingsStore.DEFAULT_APP_THEME_KEY,
            isDefault = true
        )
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
