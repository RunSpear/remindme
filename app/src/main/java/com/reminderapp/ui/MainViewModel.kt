package com.reminderapp.ui

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.reminderapp.data.AiEndpointConfig
import com.reminderapp.data.AppDatabase
import com.reminderapp.data.ObsidianVaultManager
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
import com.reminderapp.parser.BreakdownStep
import com.reminderapp.parser.ConnectionTestResult
import com.reminderapp.parser.IngestResult
import com.reminderapp.parser.OpenAiCompatibleClient
import com.reminderapp.parser.ReminderPipeline
import com.reminderapp.service.DailyCheckInScheduler
import com.reminderapp.ui.theme.AppThemePreset
import com.reminderapp.ui.theme.AppearanceMode
import com.reminderapp.widget.BeaconWidgetUpdater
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
    val appearanceMode: String = SettingsStore.DEFAULT_APPEARANCE_MODE,
    val obsidianTreeUri: String = "",
    val obsidianVaultName: String = "",
    val obsidianAutoSync: Boolean = true,
    val obsidianAvailableFiles: List<String> = emptyList(),
    val obsidianSelectedContextFiles: Set<String> = emptySet()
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

    val activeReminderCountsByContainer: StateFlow<Map<Long, Int>> =
        reminders
            .map { allReminders ->
                allReminders
                    .filter { it.status == ReminderStatus.PENDING || it.status == ReminderStatus.SNOOZED }
                    .groupingBy { it.containerId }
                    .eachCount()
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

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

    private val _pendingSendCount = MutableStateFlow(0)
    val isAiThinking: StateFlow<Boolean> =
        _pendingSendCount
            .map { it > 0 }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    private val _settingsState = MutableStateFlow(
        SettingsUiState(
            primaryEndpoint = settingsStore.primaryEndpoint,
            backupEndpoint = settingsStore.backupEndpoint,
            dailyCheckInEnabled = settingsStore.dailyCheckInEnabled,
            dailyCheckInHour = settingsStore.dailyCheckInHour,
            dailyCheckInMinute = settingsStore.dailyCheckInMinute,
            appThemeKey = settingsStore.appThemeKey,
            appearanceMode = settingsStore.appearanceMode,
            obsidianTreeUri = settingsStore.obsidianTreeUri,
            obsidianVaultName = ObsidianVaultManager.resolveVaultDisplayName(
                application,
                settingsStore.obsidianTreeUri
            ),
            obsidianAutoSync = settingsStore.obsidianAutoSyncReminders,
            obsidianSelectedContextFiles = settingsStore.obsidianContextFileNames
        )
    )
    val settingsState: StateFlow<SettingsUiState> = _settingsState.asStateFlow()

    init {
        refreshObsidianVaultState()
    }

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
                    is IngestResult.Handled -> Unit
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
            BeaconWidgetUpdater.refreshAll(appContext)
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
            BeaconWidgetUpdater.refreshAll(appContext)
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
            ObsidianVaultManager.syncBotRemindersIfEnabled(appContext)
            BeaconWidgetUpdater.refreshAll(appContext)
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
            ObsidianVaultManager.syncBotRemindersIfEnabled(appContext)
            BeaconWidgetUpdater.refreshAll(appContext)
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
            ObsidianVaultManager.syncBotRemindersIfEnabled(appContext)
            BeaconWidgetUpdater.refreshAll(appContext)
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
            ObsidianVaultManager.syncBotRemindersIfEnabled(appContext)
            BeaconWidgetUpdater.refreshAll(appContext)
        }
    }

    fun deleteReminder(reminderId: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            AlarmScheduler.cancelReminder(appContext, reminderId)
            NotificationHelper.cancelNotification(appContext, reminderId)
            chatMessageDao.deleteByLinkedReminderId(reminderId)
            reminderDao.deleteById(reminderId)
            ObsidianVaultManager.syncBotRemindersIfEnabled(appContext)
            BeaconWidgetUpdater.refreshAll(appContext)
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
            ObsidianVaultManager.syncBotRemindersIfEnabled(appContext)
            BeaconWidgetUpdater.refreshAll(appContext)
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
                val triggerAtMs = step.triggerAtMs ?: (nowMs + step.offsetMinutes * 60_000L)
                val entity = ReminderEntity(
                    title = step.title,
                    triggerAtMs = triggerAtMs,
                    createdAtMs = nowMs,
                    status = ReminderStatus.PENDING,
                    isUrgentNag = step.isUrgent,
                    rolloverCount = 0,
                    source = ReminderSource.BREAKDOWN,
                    containerId = targetContainerId
                )
                val insertedId = reminderDao.insert(entity)
                AlarmScheduler.scheduleReminder(appContext, entity.copy(id = insertedId))
            }

            if (json != null) {
                json.put("added", true)
                val selectedKeys = selectedSteps.map { it.title to (it.triggerAtMs ?: it.offsetMinutes.toLong()) }.toSet()
                val stepsArray = json.optJSONArray("steps")
                if (stepsArray != null) {
                    for (i in 0 until stepsArray.length()) {
                        val stepObj = stepsArray.optJSONObject(i) ?: continue
                        val stepKey = if (stepObj.has("triggerAtMs")) {
                            stepObj.optString("title") to stepObj.optLong("triggerAtMs")
                        } else {
                            stepObj.optString("title") to stepObj.optInt("offsetMinutes").toLong()
                        }
                        stepObj.put("selected", stepKey in selectedKeys)
                    }
                }
                chatMessageDao.update(proposalMsg.copy(text = json.toString()))
            }

            val parentTitle = json?.optString("parentTitle").orEmpty()
            val count = selectedSteps.size
            val noun = if (count == 1) "task" else "tasks"
            val summary = if (parentTitle.isNotBlank()) {
                "Added $count $noun for \"$parentTitle\"."
            } else {
                "Added $count $noun to your schedule."
            }
            chatMessageDao.insert(
                ChatMessageEntity(
                    text = summary,
                    isFromUser = false,
                    timestampMs = System.currentTimeMillis(),
                    linkedReminderId = null,
                    parseStatus = ParseStatus.PARSED,
                    messageType = MessageType.BOT_CHAT,
                    containerId = targetContainerId,
                    sourceLabel = "Local"
                )
            )
            _snackbarEvents.tryEmit(summary)
            ObsidianVaultManager.syncBotRemindersIfEnabled(appContext)
            BeaconWidgetUpdater.refreshAll(appContext)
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

    fun refreshObsidianVaultState() {
        viewModelScope.launch(Dispatchers.IO) {
            val uriStr = settingsStore.obsidianTreeUri
            if (uriStr.isBlank()) {
                _settingsState.update {
                    it.copy(
                        obsidianTreeUri = "",
                        obsidianVaultName = "",
                        obsidianAvailableFiles = emptyList(),
                        obsidianSelectedContextFiles = emptySet()
                    )
                }
                return@launch
            }
            val name = ObsidianVaultManager.resolveVaultDisplayName(appContext, uriStr)
            val files = ObsidianVaultManager.listVaultMarkdownFiles(appContext)
            val validSelected = settingsStore.obsidianContextFileNames
                .filter { it in files }
                .take(ObsidianVaultManager.MAX_CONTEXT_FILES)
                .toSet()
            if (validSelected != settingsStore.obsidianContextFileNames) {
                settingsStore.obsidianContextFileNames = validSelected
            }
            _settingsState.update {
                it.copy(
                    obsidianTreeUri = uriStr,
                    obsidianVaultName = name,
                    obsidianAutoSync = settingsStore.obsidianAutoSyncReminders,
                    obsidianAvailableFiles = files,
                    obsidianSelectedContextFiles = validSelected
                )
            }
        }
    }

    fun connectObsidianVault(treeUri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            runCatching {
                appContext.contentResolver.takePersistableUriPermission(treeUri, flags)
            }
            val uriStr = treeUri.toString()
            settingsStore.obsidianTreeUri = uriStr
            settingsStore.obsidianContextFileNames = emptySet()
            val vaultName = ObsidianVaultManager.resolveVaultDisplayName(appContext, uriStr)
            val files = ObsidianVaultManager.listVaultMarkdownFiles(appContext)
            _settingsState.update {
                it.copy(
                    obsidianTreeUri = uriStr,
                    obsidianVaultName = vaultName,
                    obsidianAvailableFiles = files,
                    obsidianSelectedContextFiles = emptySet()
                )
            }
            ObsidianVaultManager.syncBotRemindersIfEnabled(appContext)
            _snackbarEvents.tryEmit("Connected Obsidian vault: $vaultName")
        }
    }

    fun disconnectObsidianVault() {
        val prev = settingsStore.obsidianTreeUri
        if (prev.isNotBlank()) {
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            runCatching {
                appContext.contentResolver.releasePersistableUriPermission(Uri.parse(prev), flags)
            }
        }
        settingsStore.obsidianTreeUri = ""
        settingsStore.obsidianContextFileNames = emptySet()
        _settingsState.update {
            it.copy(
                obsidianTreeUri = "",
                obsidianVaultName = "",
                obsidianAvailableFiles = emptyList(),
                obsidianSelectedContextFiles = emptySet()
            )
        }
        _snackbarEvents.tryEmit("Disconnected Obsidian vault")
    }

    fun setObsidianAutoSync(enabled: Boolean) {
        settingsStore.obsidianAutoSyncReminders = enabled
        _settingsState.update { it.copy(obsidianAutoSync = enabled) }
        if (enabled) {
            viewModelScope.launch(Dispatchers.IO) {
                ObsidianVaultManager.syncBotRemindersIfEnabled(appContext)
            }
        }
    }

    fun toggleObsidianContextFile(fileName: String) {
        val current = _settingsState.value.obsidianSelectedContextFiles.toMutableSet()
        if (fileName in current) {
            current.remove(fileName)
        } else {
            if (current.size >= ObsidianVaultManager.MAX_CONTEXT_FILES) {
                _snackbarEvents.tryEmit("Select up to ${ObsidianVaultManager.MAX_CONTEXT_FILES} AI context files")
                return
            }
            current.add(fileName)
        }
        settingsStore.obsidianContextFileNames = current
        _settingsState.update { it.copy(obsidianSelectedContextFiles = current) }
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
