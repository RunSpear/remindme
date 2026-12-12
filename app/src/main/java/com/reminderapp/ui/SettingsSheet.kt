package com.reminderapp.ui

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.text.format.DateFormat
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.reminderapp.data.AiEndpointConfig
import com.reminderapp.data.ObsidianVaultManager
import com.reminderapp.data.SettingsStore
import com.reminderapp.data.entity.VipContactEntity
import com.reminderapp.engine.AlarmScheduler
import com.reminderapp.ui.theme.AppThemePreset
import com.reminderapp.ui.theme.AppearanceMode
import com.reminderapp.ui.theme.LocalExpressiveColors
import com.reminderapp.ui.theme.accentColorForThemeKey
import com.reminderapp.ui.theme.resolveDarkTheme
import kotlinx.coroutines.delay
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

private data class PermissionStatuses(
    val notificationsGranted: Boolean,
    val exactAlarmsGranted: Boolean,
    val notificationAccessGranted: Boolean
)

private data class AiProviderPreset(
    val label: String,
    val baseUrl: String,
    val modelName: String
)

private val AI_PROVIDER_PRESETS = listOf(
    AiProviderPreset(
        label = "Groq",
        baseUrl = "https://api.groq.com/openai/v1",
        modelName = "qwen/qwen3.8-27b"
    ),
    AiProviderPreset(
        label = "OpenRouter Free",
        baseUrl = "https://openrouter.ai/api/v1",
        modelName = "openrouter/free"
    ),
    AiProviderPreset(
        label = "Gemini",
        baseUrl = "https://generativelanguage.googleapis.com/v1beta/openai",
        modelName = "gemini-3.8-flash"
    )
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsSheet(
    settingsState: SettingsUiState,
    primaryTestState: TestEndpointUiState,
    backupTestState: TestEndpointUiState,
    vipContacts: List<VipContactEntity>,
    onSaveAiSettings: (AiEndpointConfig, AiEndpointConfig) -> Unit,
    onTestPrimary: (AiEndpointConfig) -> Unit,
    onTestBackup: (AiEndpointConfig) -> Unit,
    onClearPrimaryTest: () -> Unit = {},
    onClearBackupTest: () -> Unit = {},
    onAddVipContact: (String, Int) -> Unit,
    onToggleVipContact: (VipContactEntity, Boolean) -> Unit,
    onDeleteVipContact: (VipContactEntity) -> Unit,
    onSetDailyCheckIn: (Boolean, Int, Int) -> Unit,
    onSetAppTheme: (String) -> Unit = {},
    onSetAppearanceMode: (String) -> Unit = {},
    onConnectObsidianVault: (Uri) -> Unit = {},
    onDisconnectObsidianVault: () -> Unit = {},
    onSetObsidianAutoSync: (Boolean) -> Unit = {},
    onToggleObsidianContextFile: (String) -> Unit = {},
    onRefreshObsidianFiles: () -> Unit = {},
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val haptics = LocalHapticFeedback.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val selectedAppearanceMode = AppearanceMode.fromKey(settingsState.appearanceMode)
    val isDarkPreview = resolveDarkTheme(selectedAppearanceMode)

    val vaultTreeLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        if (treeUri != null) {
            onConnectObsidianVault(treeUri)
        }
    }

    LaunchedEffect(Unit) {
        onRefreshObsidianFiles()
    }

    var primaryBaseUrl by remember(settingsState.primaryEndpoint) {
        mutableStateOf(settingsState.primaryEndpoint.baseUrl)
    }
    var primaryApiKey by remember(settingsState.primaryEndpoint) {
        mutableStateOf(settingsState.primaryEndpoint.apiKey)
    }
    var primaryModelName by remember(settingsState.primaryEndpoint) {
        mutableStateOf(settingsState.primaryEndpoint.modelName)
    }

    var backupBaseUrl by remember(settingsState.backupEndpoint) {
        mutableStateOf(settingsState.backupEndpoint.baseUrl)
    }
    var backupApiKey by remember(settingsState.backupEndpoint) {
        mutableStateOf(settingsState.backupEndpoint.apiKey)
    }
    var backupModelName by remember(settingsState.backupEndpoint) {
        mutableStateOf(settingsState.backupEndpoint.modelName)
    }

    var backupExpanded by remember {
        mutableStateOf(settingsState.backupEndpoint.isConfigured)
    }
    var showSavedBadge by remember { mutableStateOf(false) }

    var newVipName by remember { mutableStateOf("") }
    var newVipDelayText by remember { mutableStateOf("30") }
    var showCheckInTimePicker by remember { mutableStateOf(false) }

    var permissions by remember { mutableStateOf(readPermissionStatuses(context)) }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                permissions = readPermissionStatuses(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    LaunchedEffect(showSavedBadge) {
        if (showSavedBadge) {
            delay(2_000L)
            showSavedBadge = false
        }
    }

    val checkInTimeFormatted = remember(
        settingsState.dailyCheckInHour,
        settingsState.dailyCheckInMinute
    ) {
        LocalTime.of(
            settingsState.dailyCheckInHour.coerceIn(0, 23),
            settingsState.dailyCheckInMinute.coerceIn(0, 59)
        ).format(DateTimeFormatter.ofPattern("h:mm a", Locale.getDefault()))
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "Settings",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold
            )

            // Appearance & Theme Section
            SettingsSectionCard(title = "Appearance & Theme") {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Appearance",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AppearanceMode.entries.forEach { mode ->
                            val isSelected = selectedAppearanceMode == mode
                            Surface(
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSetAppearanceMode(mode.key)
                                },
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainer
                                },
                                contentColor = if (isSelected) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(
                                    width = if (isSelected) 1.5.dp else 1.dp,
                                    color = if (isSelected) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                                    }
                                ),
                                modifier = Modifier.weight(1f)
                            ) {
                                Box(
                                    modifier = Modifier.padding(vertical = 10.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = mode.label,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                    )
                                }
                            }
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "App Theme (Calendar & Global)",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AppThemePreset.entries.forEach { preset ->
                            val isSelected = settingsState.appThemeKey.equals(preset.key, ignoreCase = true)
                            ThemeSwatchChip(
                                label = preset.label,
                                swatchColor = accentColorForThemeKey(preset.key, isDarkPreview),
                                selected = isSelected,
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSetAppTheme(preset.key)
                                }
                            )
                        }
                    }
                }
            }

            // AI Providers Section (Primary + Optional Backup + Security Posture)
            val isBackupActive = backupBaseUrl.isNotBlank() &&
                backupApiKey.isNotBlank() &&
                backupModelName.isNotBlank()

            SettingsSectionCard(
                title = "AI Providers",
                subtitle = "Configure your primary endpoint and optional automatic fallback."
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Primary Endpoint",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    AiEndpointEditorSection(
                        baseUrl = primaryBaseUrl,
                        onBaseUrlChange = {
                            primaryBaseUrl = it
                            showSavedBadge = false
                            onClearPrimaryTest()
                        },
                        apiKey = primaryApiKey,
                        onApiKeyChange = {
                            primaryApiKey = it
                            showSavedBadge = false
                            onClearPrimaryTest()
                        },
                        modelName = primaryModelName,
                        onModelNameChange = {
                            primaryModelName = it
                            showSavedBadge = false
                            onClearPrimaryTest()
                        },
                        onSelectPreset = { preset ->
                            primaryBaseUrl = preset.baseUrl
                            primaryModelName = preset.modelName
                            showSavedBadge = false
                            onClearPrimaryTest()
                        },
                        baseUrlPlaceholder = SettingsStore.DEFAULT_PRIMARY_BASE_URL,
                        modelPlaceholder = SettingsStore.DEFAULT_PRIMARY_MODEL,
                        testButtonLabel = "Test Primary",
                        testState = primaryTestState,
                        onTestConnection = {
                            onTestPrimary(
                                AiEndpointConfig(
                                    baseUrl = primaryBaseUrl,
                                    apiKey = primaryApiKey,
                                    modelName = primaryModelName
                                )
                            )
                        }
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(
                            width = 1.dp,
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { backupExpanded = !backupExpanded }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Backup AI Provider (Optional)",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Surface(
                                    color = if (isBackupActive) {
                                        MaterialTheme.colorScheme.primaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.surfaceContainerHigh
                                    },
                                    contentColor = if (isBackupActive) {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text(
                                        text = if (isBackupActive) "Active" else "Off",
                                        style = MaterialTheme.typography.labelSmall,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                    )
                                }
                                Icon(
                                    imageVector = if (backupExpanded) {
                                        Icons.Rounded.ExpandLess
                                    } else {
                                        Icons.Rounded.ExpandMore
                                    },
                                    contentDescription = if (backupExpanded) {
                                        "Collapse backup AI provider"
                                    } else {
                                        "Expand backup AI provider"
                                    },
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    AnimatedVisibility(visible = backupExpanded) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            AiEndpointEditorSection(
                                baseUrl = backupBaseUrl,
                                onBaseUrlChange = {
                                    backupBaseUrl = it
                                    showSavedBadge = false
                                    onClearBackupTest()
                                },
                                apiKey = backupApiKey,
                                onApiKeyChange = {
                                    backupApiKey = it
                                    showSavedBadge = false
                                    onClearBackupTest()
                                },
                                modelName = backupModelName,
                                onModelNameChange = {
                                    backupModelName = it
                                    showSavedBadge = false
                                    onClearBackupTest()
                                },
                                onSelectPreset = { preset ->
                                    backupBaseUrl = preset.baseUrl
                                    backupModelName = preset.modelName
                                    showSavedBadge = false
                                    onClearBackupTest()
                                },
                                baseUrlPlaceholder = "https://openrouter.ai/api/v1",
                                modelPlaceholder = "openrouter/free",
                                testButtonLabel = "Test Backup",
                                testState = backupTestState,
                                onTestConnection = {
                                    onTestBackup(
                                        AiEndpointConfig(
                                            baseUrl = backupBaseUrl,
                                            apiKey = backupApiKey,
                                            modelName = backupModelName
                                        )
                                    )
                                }
                            )
                            Text(
                                text = "Auto-enabled when all 3 fields are filled. Clear to disable.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    FilledTonalButton(
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSaveAiSettings(
                                AiEndpointConfig(
                                    baseUrl = primaryBaseUrl,
                                    apiKey = primaryApiKey,
                                    modelName = primaryModelName
                                ),
                                AiEndpointConfig(
                                    baseUrl = backupBaseUrl,
                                    apiKey = backupApiKey,
                                    modelName = backupModelName
                                )
                            )
                            showSavedBadge = true
                        }
                    ) {
                        Text("Save AI Settings")
                    }
                    if (showSavedBadge) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                                tint = LocalExpressiveColors.current.success
                            )
                            Text(
                                text = "Saved",
                                style = MaterialTheme.typography.labelMedium,
                                color = LocalExpressiveColors.current.success
                            )
                        }
                    }
                }

                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(
                        width = 1.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = LocalExpressiveColors.current.success
                        )
                        Text(
                            text = "API keys are encrypted on-device with Android Keystore and sent only over HTTPS (or local loopback).",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // Obsidian Vault Section
            SettingsSectionCard(
                title = "Obsidian Vault",
                subtitle = "Connect your local Obsidian vault folder (safe with FIT Git sync) for `/note` → Inbox.md, auto-mirrored Bot-Reminders.md, and optional AI context."
            ) {
                if (settingsState.obsidianTreeUri.isBlank()) {
                    FilledTonalButton(
                        onClick = { vaultTreeLauncher.launch(null) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.FolderOpen,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Select Obsidian Vault Folder")
                    }
                } else {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(
                            width = 1.dp,
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.FolderOpen,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = settingsState.obsidianVaultName.ifBlank { "Obsidian Vault" },
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = "Connected for Inbox.md & Bot-Reminders.md",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = { vaultTreeLauncher.launch(null) },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Change Folder")
                                }
                                OutlinedButton(
                                    onClick = onDisconnectObsidianVault,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(
                                        text = "Disconnect",
                                        color = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Auto-sync Bot-Reminders.md",
                                style = MaterialTheme.typography.bodyLarge
                            )
                            Text(
                                text = "Regenerates a conflict-free markdown summary on changes.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = settingsState.obsidianAutoSync,
                            onCheckedChange = onSetObsidianAutoSync
                        )
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "AI Context Files (Optional, max ${ObsidianVaultManager.MAX_CONTEXT_FILES})",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (settingsState.obsidianAvailableFiles.isEmpty()) {
                            Text(
                                text = "No other .md files found in the vault root.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            settingsState.obsidianAvailableFiles.forEach { fileName ->
                                val isChecked = fileName in settingsState.obsidianSelectedContextFiles
                                Surface(
                                    onClick = { onToggleObsidianContextFile(fileName) },
                                    color = if (isChecked) {
                                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                                    } else {
                                        MaterialTheme.colorScheme.surfaceContainer
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(
                                        width = 1.dp,
                                        color = if (isChecked) {
                                            MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                                        } else {
                                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                                        }
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 10.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Checkbox(
                                            checked = isChecked,
                                            onCheckedChange = { onToggleObsidianContextFile(fileName) }
                                        )
                                        Icon(
                                            imageVector = Icons.Rounded.Description,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = fileName,
                                            style = MaterialTheme.typography.bodyMedium,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // VIP Watchlist Section
            SettingsSectionCard(
                title = "VIP Watchlist",
                subtitle = "Nudge you when messages from VIP contacts go unanswered."
            ) {
                if (vipContacts.isEmpty()) {
                    Text(
                        text = "No VIP contacts yet.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        vipContacts.forEach { contact ->
                            VipContactRow(
                                contact = contact,
                                onToggle = { enabled -> onToggleVipContact(contact, enabled) },
                                onDelete = { onDeleteVipContact(contact) }
                            )
                        }
                    }
                }

                val parsedDelay = newVipDelayText.toIntOrNull()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = newVipName,
                        onValueChange = { newVipName = it },
                        label = { Text("Name") },
                        placeholder = { Text("Dad") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = newVipDelayText,
                        onValueChange = { input ->
                            if (input.all { it.isDigit() } && input.length <= 4) {
                                newVipDelayText = input
                            }
                        },
                        label = { Text("Min") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.width(84.dp)
                    )
                    FilledTonalButton(
                        enabled = newVipName.isNotBlank() && parsedDelay != null && parsedDelay > 0,
                        onClick = {
                            val delay = parsedDelay ?: 30
                            onAddVipContact(newVipName.trim(), delay)
                            newVipName = ""
                            newVipDelayText = "30"
                        }
                    ) {
                        Text("Add")
                    }
                }
            }

            // Daily Check-In Section
            SettingsSectionCard(title = "Daily Check-In") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Evening check-in summary",
                            style = MaterialTheme.typography.bodyLarge
                        )
                        Text(
                            text = "Review remaining tasks calmly before tomorrow.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = settingsState.dailyCheckInEnabled,
                        onCheckedChange = { enabled ->
                            onSetDailyCheckIn(
                                enabled,
                                settingsState.dailyCheckInHour,
                                settingsState.dailyCheckInMinute
                            )
                        }
                    )
                }

                OutlinedButton(
                    onClick = { showCheckInTimePicker = true },
                    enabled = settingsState.dailyCheckInEnabled,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AccessTime,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Check-in time: $checkInTimeFormatted")
                }
            }

            // Permissions Status Section
            SettingsSectionCard(
                title = "Permissions",
                subtitle = "Tap any item to review or grant access in Android Settings."
            ) {
                PermissionStatusCard(
                    title = "Notifications",
                    description = "Required to alert you when reminders trigger.",
                    granted = permissions.notificationsGranted,
                    onClick = { openNotificationSettings(context) }
                )

                PermissionStatusCard(
                    title = "Exact Alarms",
                    description = "Delivers reminders precisely on time even in Doze mode.",
                    granted = permissions.exactAlarmsGranted,
                    onClick = { openExactAlarmSettings(context) }
                )

                PermissionStatusCard(
                    title = "Notification Access",
                    description = "Enables VIP Watchlist missed-message nudges.",
                    granted = permissions.notificationAccessGranted,
                    onClick = { openNotificationListenerSettings(context) }
                )
            }

            Spacer(modifier = Modifier.height(20.dp))
        }
    }

    if (showCheckInTimePicker) {
        val is24Hour = DateFormat.is24HourFormat(context)
        val timePickerState = rememberTimePickerState(
            initialHour = settingsState.dailyCheckInHour.coerceIn(0, 23),
            initialMinute = settingsState.dailyCheckInMinute.coerceIn(0, 59),
            is24Hour = is24Hour
        )
        AlertDialog(
            onDismissRequest = { showCheckInTimePicker = false },
            title = { Text("Daily check-in time") },
            text = {
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    TimePicker(state = timePickerState)
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onSetDailyCheckIn(
                            settingsState.dailyCheckInEnabled,
                            timePickerState.hour,
                            timePickerState.minute
                        )
                        showCheckInTimePicker = false
                    }
                ) {
                    Text("OK")
                }
            },
            dismissButton = {
                TextButton(onClick = { showCheckInTimePicker = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    subtitle: String? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(
            width = 1.dp,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                if (subtitle != null) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            content()
        }
    }
}

@Composable
private fun AiEndpointEditorSection(
    baseUrl: String,
    onBaseUrlChange: (String) -> Unit,
    apiKey: String,
    onApiKeyChange: (String) -> Unit,
    modelName: String,
    onModelNameChange: (String) -> Unit,
    onSelectPreset: (AiProviderPreset) -> Unit,
    baseUrlPlaceholder: String,
    modelPlaceholder: String,
    testButtonLabel: String,
    testState: TestEndpointUiState,
    onTestConnection: () -> Unit
) {
    var showApiKey by remember { mutableStateOf(false) }
    val isTesting = testState is TestEndpointUiState.Testing
    val successColor = LocalExpressiveColors.current.success

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            AI_PROVIDER_PRESETS.forEach { preset ->
                val isSelected = baseUrl.trim().equals(preset.baseUrl, ignoreCase = true) &&
                    modelName.trim() == preset.modelName
                FilterChip(
                    selected = isSelected,
                    onClick = { onSelectPreset(preset) },
                    label = { Text(preset.label) }
                )
            }
        }

        OutlinedTextField(
            value = baseUrl,
            onValueChange = onBaseUrlChange,
            label = { Text("Base URL") },
            placeholder = { Text(baseUrlPlaceholder) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
            modifier = Modifier.fillMaxWidth()
        )

        OutlinedTextField(
            value = apiKey,
            onValueChange = onApiKeyChange,
            label = { Text("API Key") },
            placeholder = { Text("sk-... or gsk_...") },
            singleLine = true,
            visualTransformation = if (showApiKey) {
                VisualTransformation.None
            } else {
                PasswordVisualTransformation()
            },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            trailingIcon = {
                IconButton(onClick = { showApiKey = !showApiKey }) {
                    Icon(
                        imageVector = if (showApiKey) {
                            Icons.Rounded.VisibilityOff
                        } else {
                            Icons.Rounded.Visibility
                        },
                        contentDescription = if (showApiKey) "Hide API key" else "Show API key"
                    )
                }
            },
            modifier = Modifier.fillMaxWidth()
        )

        OutlinedTextField(
            value = modelName,
            onValueChange = onModelNameChange,
            label = { Text("Model Name") },
            placeholder = { Text(modelPlaceholder) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedButton(
                onClick = onTestConnection,
                enabled = !isTesting
            ) {
                if (isTesting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                }
                Text(testButtonLabel)
            }

            when (testState) {
                TestEndpointUiState.Idle,
                TestEndpointUiState.Testing -> Unit
                is TestEndpointUiState.Success -> {
                    Text(
                        text = "Connected (${testState.latencyMs} ms)",
                        style = MaterialTheme.typography.bodySmall,
                        color = successColor
                    )
                }
                is TestEndpointUiState.Error -> {
                    Text(
                        text = testState.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    }
}

@Composable
private fun VipContactRow(
    contact: VipContactEntity,
    onToggle: (Boolean) -> Unit,
    onDelete: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(
            width = 1.dp,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = contact.contactName,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = "${contact.delayMinutes} min delay",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(
                checked = contact.isEnabled,
                onCheckedChange = onToggle
            )
            IconButton(onClick = onDelete) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = "Delete VIP contact",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun PermissionStatusCard(
    title: String,
    description: String,
    granted: Boolean,
    onClick: () -> Unit
) {
    val semanticColors = LocalExpressiveColors.current
    Surface(
        onClick = onClick,
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(
            width = 1.dp,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.weight(1f)
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        color = if (granted) {
                            semanticColors.successContainer
                        } else {
                            semanticColors.warningContainer
                        },
                        contentColor = if (granted) {
                            semanticColors.onSuccessContainer
                        } else {
                            semanticColors.onWarningContainer
                        },
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = if (granted) "Granted" else "Needs Attention",
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                        contentDescription = "Open settings",
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

private fun readPermissionStatuses(context: Context): PermissionStatuses {
    val notificationsGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    } else {
        NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    val exactAlarmsGranted = AlarmScheduler.canScheduleExactAlarms(context)

    val notificationAccessGranted = Settings.Secure.getString(
        context.contentResolver,
        "enabled_notification_listeners"
    )?.contains(context.packageName) == true

    return PermissionStatuses(
        notificationsGranted = notificationsGranted,
        exactAlarmsGranted = exactAlarmsGranted,
        notificationAccessGranted = notificationAccessGranted
    )
}

private fun openNotificationSettings(context: Context) {
    val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
        putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
    }
    launchSettingsIntent(context, intent)
}

private fun openExactAlarmSettings(context: Context) {
    val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        Intent(
            Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
            Uri.parse("package:${context.packageName}")
        )
    } else {
        Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.parse("package:${context.packageName}")
        )
    }
    launchSettingsIntent(context, intent)
}

private fun openNotificationListenerSettings(context: Context) {
    launchSettingsIntent(context, Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
}

private fun launchSettingsIntent(context: Context, intent: Intent) {
    try {
        context.startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        val fallback = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.parse("package:${context.packageName}")
        )
        runCatching { context.startActivity(fallback) }
    }
}
