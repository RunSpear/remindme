package com.reminderapp.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.reminderapp.ui.theme.AppThemePreset
import com.reminderapp.ui.theme.AppearanceMode
import com.reminderapp.ui.theme.ExpressiveMotion
import com.reminderapp.ui.theme.ExpressiveTheme
import com.reminderapp.ui.theme.resolveDarkTheme

private enum class AppScreen {
    CHAT,
    CALENDAR
}

class MainActivity : ComponentActivity() {
    private val requestNotificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { _ -> }
    private var pendingOpenContainerId by mutableStateOf<Long?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) {
            pendingOpenContainerId = extractOpenContainerId(intent)
        }
        if (savedInstanceState == null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                requestNotificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        setContent {
            val mainViewModel: MainViewModel = viewModel()
            val settingsState by mainViewModel.settingsState.collectAsState()
            val activeContainer by mainViewModel.activeContainer.collectAsState()
            var currentScreen by rememberSaveable { mutableStateOf(AppScreen.CHAT) }

            LaunchedEffect(pendingOpenContainerId) {
                val targetId = pendingOpenContainerId ?: return@LaunchedEffect
                mainViewModel.selectContainer(targetId)
                currentScreen = AppScreen.CHAT
                pendingOpenContainerId = null
            }

            val appearanceMode = AppearanceMode.fromKey(settingsState.appearanceMode)
            val darkTheme = resolveDarkTheme(appearanceMode)
            val activeThemePreset = if (currentScreen == AppScreen.CHAT) {
                AppThemePreset.fromKey(activeContainer.themeKey)
            } else {
                AppThemePreset.fromKey(settingsState.appThemeKey)
            }

            DisposableEffect(darkTheme) {
                enableEdgeToEdge(
                    statusBarStyle = if (darkTheme) {
                        SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(
                            android.graphics.Color.TRANSPARENT,
                            android.graphics.Color.TRANSPARENT
                        )
                    },
                    navigationBarStyle = if (darkTheme) {
                        SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(
                            android.graphics.Color.TRANSPARENT,
                            android.graphics.Color.TRANSPARENT
                        )
                    }
                )
                onDispose {}
            }

            ExpressiveTheme(
                themePreset = activeThemePreset,
                appearanceMode = appearanceMode,
                animateColors = true
            ) {
                ReminderAppRoot(
                    viewModel = mainViewModel,
                    currentScreen = currentScreen,
                    darkTheme = darkTheme,
                    onNavigateToScreen = { currentScreen = it }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        extractOpenContainerId(intent)?.let { pendingOpenContainerId = it }
    }

    private fun extractOpenContainerId(intent: Intent?): Long? {
        return intent?.getLongExtra(EXTRA_OPEN_CONTAINER_ID, -1L)?.takeIf { it > 0L }
    }

    companion object {
        const val EXTRA_OPEN_CONTAINER_ID = "extra_open_container_id"
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReminderAppRoot(
    viewModel: MainViewModel,
    currentScreen: AppScreen,
    darkTheme: Boolean,
    onNavigateToScreen: (AppScreen) -> Unit
) {
    var showSettings by rememberSaveable { mutableStateOf(false) }
    var showContainersSheet by rememberSaveable { mutableStateOf(false) }
    var showCreateEditSheet by rememberSaveable { mutableStateOf(false) }
    var editingContainerId by rememberSaveable { mutableStateOf<Long?>(null) }
    var showClearChatDialog by rememberSaveable { mutableStateOf(false) }

    val containers by viewModel.containers.collectAsState()
    val containersById by viewModel.containersById.collectAsState()
    val activeContainerId by viewModel.activeContainerId.collectAsState()
    val activeContainer by viewModel.activeContainer.collectAsState()
    val activeReminderCount by viewModel.activeReminderCountForContainer.collectAsState()
    val activeReminderCountsByContainer by viewModel.activeReminderCountsByContainer.collectAsState()
    val queuedOfflineCount by viewModel.queuedOfflineCountForContainer.collectAsState()
    val isAiThinking by viewModel.isAiThinking.collectAsState()

    val chatMessages by viewModel.chatMessages.collectAsState()
    val reminders by viewModel.reminders.collectAsState()
    val remindersById by viewModel.remindersById.collectAsState()
    val selectedDate by viewModel.selectedDate.collectAsState()
    val currentMonth by viewModel.currentMonth.collectAsState()
    val vipContacts by viewModel.vipContacts.collectAsState()
    val settingsState by viewModel.settingsState.collectAsState()
    val primaryTestState by viewModel.primaryTestState.collectAsState()
    val backupTestState by viewModel.backupTestState.collectAsState()

    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(viewModel) {
        viewModel.snackbarEvents.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    BackHandler(enabled = currentScreen == AppScreen.CALENDAR) {
        onNavigateToScreen(AppScreen.CHAT)
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.navigationBarsPadding()
            )
        }
    ) { innerPadding ->
        AnimatedContent(
            targetState = currentScreen,
            transitionSpec = {
                if (targetState == AppScreen.CALENDAR) {
                    (slideInHorizontally(animationSpec = ExpressiveMotion.gentleSpring()) { it / 5 } +
                        fadeIn(animationSpec = ExpressiveMotion.gentleSpring())) togetherWith
                        (slideOutHorizontally(animationSpec = ExpressiveMotion.gentleSpring()) { -it / 5 } +
                            fadeOut(animationSpec = ExpressiveMotion.gentleSpring()))
                } else {
                    (slideInHorizontally(animationSpec = ExpressiveMotion.gentleSpring()) { -it / 5 } +
                        fadeIn(animationSpec = ExpressiveMotion.gentleSpring())) togetherWith
                        (slideOutHorizontally(animationSpec = ExpressiveMotion.gentleSpring()) { it / 5 } +
                            fadeOut(animationSpec = ExpressiveMotion.gentleSpring()))
                }
            },
            label = "main_screen_transition",
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) { screen ->
            when (screen) {
                AppScreen.CHAT -> {
                    Column(modifier = Modifier.fillMaxSize()) {
                        LiveChatHeader(
                            activeContainer = activeContainer,
                            containers = containers,
                            activeReminderCount = activeReminderCount,
                            queuedOfflineCount = queuedOfflineCount,
                            isAiThinking = isAiThinking,
                            onSelectContainer = viewModel::selectContainer,
                            onOpenContainersSheet = { showContainersSheet = true },
                            onOpenCreateSpace = {
                                editingContainerId = null
                                showCreateEditSheet = true
                            },
                            onOpenCalendar = { onNavigateToScreen(AppScreen.CALENDAR) },
                            onEditCurrentSpace = {
                                editingContainerId = activeContainer.id
                                showCreateEditSheet = true
                            },
                            onClearChat = { showClearChatDialog = true },
                            onOpenSettings = { showSettings = true },
                            reminderCountsByContainer = activeReminderCountsByContainer
                        )
                        ChatScreen(
                            activeContainer = activeContainer,
                            messages = chatMessages,
                            remindersById = remindersById,
                            isAiThinking = isAiThinking,
                            onSendMessage = viewModel::sendMessage,
                            onMarkDone = viewModel::markDone,
                            onToggleUrgent = viewModel::toggleUrgent,
                            onDeleteReminder = viewModel::deleteReminder,
                            onEditReminder = viewModel::editReminder,
                            onAddBreakdownSteps = viewModel::addBreakdownSteps,
                            onOpenSettings = { showSettings = true },
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                        )
                    }
                }

                AppScreen.CALENDAR -> {
                    Column(modifier = Modifier.fillMaxSize()) {
                        CalendarTopHeader(
                            onBackToChat = { onNavigateToScreen(AppScreen.CHAT) },
                            onOpenSettings = { showSettings = true }
                        )
                        CalendarScreen(
                            reminders = reminders,
                            containersById = containersById,
                            darkTheme = darkTheme,
                            selectedDate = selectedDate,
                            currentMonth = currentMonth,
                            onSelectDate = viewModel::selectDate,
                            onPreviousMonth = viewModel::previousMonth,
                            onNextMonth = viewModel::nextMonth,
                            onGoToToday = viewModel::goToToday,
                            onToggleDone = viewModel::markDone,
                            onEditReminder = viewModel::editReminder,
                            onDeleteReminder = viewModel::deleteReminder,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .navigationBarsPadding()
                                .consumeWindowInsets(WindowInsets.navigationBars)
                        )
                    }
                }
            }
        }
    }

    if (showContainersSheet) {
        ContainersBottomSheet(
            containers = containers,
            activeContainerId = activeContainerId,
            darkTheme = darkTheme,
            onSelectContainer = { containerId ->
                viewModel.selectContainer(containerId)
                showContainersSheet = false
            },
            onCreateNewSpace = {
                showContainersSheet = false
                editingContainerId = null
                showCreateEditSheet = true
            },
            onEditSpace = { container ->
                showContainersSheet = false
                editingContainerId = container.id
                showCreateEditSheet = true
            },
            onDeleteSpace = { container ->
                viewModel.deleteContainer(container)
            },
            onDismiss = { showContainersSheet = false }
        )
    }

    if (showCreateEditSheet) {
        val editingTarget = editingContainerId?.let { targetId ->
            containers.firstOrNull { it.id == targetId }
        }
        val deletableTarget = editingTarget?.takeIf { containers.size > 1 && !it.isDefault }

        CreateEditSpaceSheet(
            editingContainer = editingTarget,
            canDelete = deletableTarget != null,
            darkTheme = darkTheme,
            onSave = { name, iconKey, themeKey ->
                if (editingTarget == null) {
                    viewModel.createContainer(name, iconKey, themeKey)
                } else {
                    viewModel.updateContainer(editingTarget, name, iconKey, themeKey)
                }
                showCreateEditSheet = false
                editingContainerId = null
            },
            onDelete = deletableTarget?.let { target ->
                {
                    viewModel.deleteContainer(target)
                    showCreateEditSheet = false
                    editingContainerId = null
                }
            },
            onDismiss = {
                showCreateEditSheet = false
                editingContainerId = null
            }
        )
    }

    if (showClearChatDialog) {
        ClearChatDialog(
            containerName = activeContainer.name,
            activeReminderCount = activeReminderCount,
            onClearMessagesOnly = {
                viewModel.clearChatMessagesOnly(activeContainer.id)
                showClearChatDialog = false
            },
            onClearChatAndReminders = {
                viewModel.clearChatAndPendingReminders(activeContainer.id)
                showClearChatDialog = false
            },
            onDismiss = { showClearChatDialog = false }
        )
    }

    if (showSettings) {
        SettingsSheet(
            settingsState = settingsState,
            primaryTestState = primaryTestState,
            backupTestState = backupTestState,
            vipContacts = vipContacts,
            onSaveAiSettings = viewModel::saveAiSettings,
            onTestPrimary = viewModel::testPrimaryConnection,
            onTestBackup = viewModel::testBackupConnection,
            onClearPrimaryTest = viewModel::clearPrimaryTestState,
            onClearBackupTest = viewModel::clearBackupTestState,
            onAddVipContact = viewModel::addVipContact,
            onToggleVipContact = viewModel::toggleVipContact,
            onDeleteVipContact = viewModel::deleteVipContact,
            onSetDailyCheckIn = viewModel::setDailyCheckIn,
            onSetAppTheme = viewModel::setAppTheme,
            onSetAppearanceMode = viewModel::setAppearanceMode,
            onConnectObsidianVault = viewModel::connectObsidianVault,
            onDisconnectObsidianVault = viewModel::disconnectObsidianVault,
            onSetObsidianAutoSync = viewModel::setObsidianAutoSync,
            onToggleObsidianContextFile = viewModel::toggleObsidianContextFile,
            onRefreshObsidianFiles = viewModel::refreshObsidianVaultState,
            onDismiss = {
                viewModel.clearTestStates()
                showSettings = false
            }
        )
    }
}

@Composable
private fun CalendarTopHeader(
    onBackToChat: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                FilledTonalIconButton(onClick = onBackToChat) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back to Chat"
                    )
                }
                Text(
                    text = "Calendar",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onOpenSettings) {
                    Icon(
                        imageVector = Icons.Rounded.Settings,
                        contentDescription = "Settings"
                    )
                }
            }
            HorizontalDivider(
                thickness = 0.75.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
            )
        }
    }
}
