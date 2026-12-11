package com.reminderapp.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import com.reminderapp.ui.theme.ReminderAppTheme

private enum class AppTab(val label: String) {
    CHAT("Chat"),
    CALENDAR("Calendar")
}

class MainActivity : ComponentActivity() {
    private val requestNotificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { _ -> }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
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
            ReminderAppTheme {
                ReminderAppRoot()
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun ReminderAppRoot(
    viewModel: MainViewModel = viewModel()
) {
    var selectedTab by rememberSaveable { mutableStateOf(AppTab.CHAT) }
    var showSettings by rememberSaveable { mutableStateOf(false) }

    val chatMessages by viewModel.chatMessages.collectAsState()
    val reminders by viewModel.reminders.collectAsState()
    val remindersById by viewModel.remindersById.collectAsState()
    val selectedDate by viewModel.selectedDate.collectAsState()
    val currentMonth by viewModel.currentMonth.collectAsState()
    val vipContacts by viewModel.vipContacts.collectAsState()
    val settingsState by viewModel.settingsState.collectAsState()
    val primaryTestState by viewModel.primaryTestState.collectAsState()
    val backupTestState by viewModel.backupTestState.collectAsState()
    val breakingDownReminderId by viewModel.breakingDownReminderId.collectAsState()

    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(viewModel) {
        viewModel.snackbarEvents.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("RemindMe") },
                actions = {
                    IconButton(onClick = { showSettings = true }) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = "Settings"
                        )
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = selectedTab == AppTab.CHAT,
                    onClick = { selectedTab = AppTab.CHAT },
                    icon = {
                        Icon(
                            imageVector = if (selectedTab == AppTab.CHAT) {
                                Icons.Rounded.ChatBubble
                            } else {
                                Icons.Outlined.ChatBubbleOutline
                            },
                            contentDescription = "Chat"
                        )
                    },
                    label = { Text(AppTab.CHAT.label) }
                )
                NavigationBarItem(
                    selected = selectedTab == AppTab.CALENDAR,
                    onClick = { selectedTab = AppTab.CALENDAR },
                    icon = {
                        Icon(
                            imageVector = if (selectedTab == AppTab.CALENDAR) {
                                Icons.Rounded.CalendarMonth
                            } else {
                                Icons.Outlined.CalendarMonth
                            },
                            contentDescription = "Calendar"
                        )
                    },
                    label = { Text(AppTab.CALENDAR.label) }
                )
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
        ) {
            when (selectedTab) {
                AppTab.CHAT -> {
                    ChatScreen(
                        messages = chatMessages,
                        remindersById = remindersById,
                        breakingDownReminderId = breakingDownReminderId,
                        onSendMessage = viewModel::sendMessage,
                        onMarkDone = viewModel::markDone,
                        onToggleUrgent = viewModel::toggleUrgent,
                        onDeleteReminder = viewModel::deleteReminder,
                        onEditReminder = viewModel::editReminder,
                        onRequestBreakdown = viewModel::requestBreakdown,
                        onAddBreakdownSteps = viewModel::addBreakdownSteps
                    )
                }
                AppTab.CALENDAR -> {
                    CalendarScreen(
                        reminders = reminders,
                        selectedDate = selectedDate,
                        currentMonth = currentMonth,
                        onSelectDate = viewModel::selectDate,
                        onPreviousMonth = viewModel::previousMonth,
                        onNextMonth = viewModel::nextMonth,
                        onGoToToday = viewModel::goToToday,
                        onToggleDone = viewModel::markDone,
                        onEditReminder = viewModel::editReminder,
                        onDeleteReminder = viewModel::deleteReminder
                    )
                }
            }
        }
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
            onDismiss = {
                viewModel.clearTestStates()
                showSettings = false
            }
        )
    }
}
