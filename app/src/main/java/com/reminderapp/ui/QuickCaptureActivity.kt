package com.reminderapp.ui

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import com.reminderapp.data.AppDatabase
import com.reminderapp.data.SettingsStore
import com.reminderapp.data.entity.ChatContainerEntity
import com.reminderapp.data.entity.ReminderSource
import com.reminderapp.parser.IngestResult
import com.reminderapp.parser.ReminderPipeline
import com.reminderapp.ui.theme.AppThemePreset
import com.reminderapp.ui.theme.AppearanceMode
import com.reminderapp.ui.theme.ReminderAppTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class QuickCaptureLaunchData(
    val initialText: String,
    val source: ReminderSource
)

class QuickCaptureActivity : ComponentActivity() {

    private var launchData by mutableStateOf(QuickCaptureLaunchData("", ReminderSource.QUICK_TILE))
    private var launchCounter by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        launchData = extractLaunchData(intent)

        setContent {
            val containerDao = remember {
                AppDatabase.getInstance(applicationContext).chatContainerDao()
            }
            val settingsStore = remember { SettingsStore(applicationContext) }
            val containers by containerDao.observeAll().collectAsState(initial = emptyList())
            var selectedContainerId by remember { mutableLongStateOf(settingsStore.lastContainerId) }

            LaunchedEffect(containers) {
                if (containers.isNotEmpty() && containers.none { it.id == selectedContainerId }) {
                    selectedContainerId = containers.firstOrNull { it.isDefault }?.id
                        ?: containers.first().id
                }
            }

            val selectedContainer = containers.firstOrNull { it.id == selectedContainerId }
            val themePreset = AppThemePreset.fromKey(
                selectedContainer?.themeKey ?: settingsStore.appThemeKey
            )
            val appearanceMode = AppearanceMode.fromKey(settingsStore.appearanceMode)

            ReminderAppTheme(
                themePreset = themePreset,
                appearanceMode = appearanceMode
            ) {
                QuickCaptureOverlay(
                    launchData = launchData,
                    launchKey = launchCounter,
                    containers = containers,
                    selectedContainerId = selectedContainerId,
                    onSelectContainer = { selectedContainerId = it },
                    onDismiss = { finish() },
                    onSubmit = { rawText, onFailure ->
                        submitCapture(rawText, launchData.source, selectedContainerId, onFailure)
                    }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        launchData = extractLaunchData(intent)
        launchCounter++
    }

    private fun submitCapture(
        rawText: String,
        source: ReminderSource,
        containerId: Long,
        onFailure: () -> Unit
    ) {
        lifecycleScope.launch {
            try {
                val result = withContext(Dispatchers.IO) {
                    ReminderPipeline.ingestText(
                        context = applicationContext,
                        rawText = rawText,
                        source = source,
                        containerId = containerId
                    )
                }
                val toastMessage = when (result) {
                    is IngestResult.Scheduled -> "Scheduled: ${result.reminder.title}"
                    is IngestResult.Queued -> "Queued — will schedule once online"
                    is IngestResult.Failed -> "AI config error: ${result.reason}"
                    is IngestResult.Handled -> result.summary
                }
                Toast.makeText(applicationContext, toastMessage, Toast.LENGTH_SHORT).show()
                finish()
            } catch (_: Exception) {
                Toast.makeText(
                    applicationContext,
                    "Could not save reminder. Please try again.",
                    Toast.LENGTH_SHORT
                ).show()
                onFailure()
            }
        }
    }

    private fun extractLaunchData(intent: Intent?): QuickCaptureLaunchData {
        if (intent?.action == Intent.ACTION_SEND && intent.type == "text/plain") {
            val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty().trim()
            val sharedSubject = intent.getStringExtra(Intent.EXTRA_SUBJECT).orEmpty().trim()
            val combined = when {
                sharedText.isEmpty() -> sharedSubject
                sharedSubject.isEmpty() -> sharedText
                sharedText.contains(sharedSubject, ignoreCase = true) -> sharedText
                else -> "$sharedSubject — $sharedText"
            }
            return QuickCaptureLaunchData(
                initialText = capSharedText(combined),
                source = ReminderSource.SHARE_SHEET
            )
        }

        val sourceName = intent?.getStringExtra(EXTRA_SOURCE)
        val source = sourceName
            ?.let { name -> runCatching { ReminderSource.valueOf(name) }.getOrNull() }
            ?: ReminderSource.QUICK_TILE
        val prefill = intent?.getStringExtra(EXTRA_PREFILL_TEXT).orEmpty()

        return QuickCaptureLaunchData(
            initialText = capSharedText(prefill),
            source = source
        )
    }

    private fun capSharedText(text: String, maxLength: Int = MAX_SHARED_TEXT_LENGTH): String {
        if (text.length <= maxLength) return text
        val end = if (maxLength > 0 && Character.isHighSurrogate(text[maxLength - 1])) {
            maxLength - 1
        } else {
            maxLength
        }
        return text.substring(0, end).trimEnd()
    }

    companion object {
        const val EXTRA_SOURCE = "extra_source"
        const val EXTRA_PREFILL_TEXT = "extra_prefill_text"
        private const val MAX_SHARED_TEXT_LENGTH = 2_000
    }
}

@Composable
private fun QuickCaptureOverlay(
    launchData: QuickCaptureLaunchData,
    launchKey: Int,
    containers: List<ChatContainerEntity>,
    selectedContainerId: Long,
    onSelectContainer: (Long) -> Unit,
    onDismiss: () -> Unit,
    onSubmit: (rawText: String, onFailure: () -> Unit) -> Unit
) {
    var textFieldValue by remember(launchKey, launchData.initialText) {
        mutableStateOf(
            TextFieldValue(
                text = launchData.initialText,
                selection = TextRange(launchData.initialText.length)
            )
        )
    }
    var isSubmitting by remember(launchKey) { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }
    val haptics = LocalHapticFeedback.current

    LaunchedEffect(launchKey) {
        focusRequester.requestFocus()
    }

    val performSubmit = {
        val trimmed = textFieldValue.text.trim()
        if (trimmed.isNotEmpty() && !isSubmitting) {
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            isSubmitting = true
            onSubmit(trimmed) {
                isSubmitting = false
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss
            ),
        contentAlignment = Alignment.BottomCenter
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            contentColor = MaterialTheme.colorScheme.onSurface,
            shape = RoundedCornerShape(24.dp),
            border = BorderStroke(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
            ),
            tonalElevation = 2.dp,
            shadowElevation = 10.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 16.dp)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = if (launchData.source == ReminderSource.SHARE_SHEET) {
                            "Save to Beacon"
                        } else {
                            "Quick Beacon"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close"
                        )
                    }
                }

                if (containers.isNotEmpty()) {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        items(containers, key = { it.id }) { container ->
                            FilterChip(
                                selected = container.id == selectedContainerId,
                                onClick = { onSelectContainer(container.id) },
                                label = {
                                    Text(
                                        text = "${container.iconKey} ${container.name}",
                                        maxLines = 1
                                    )
                                }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = textFieldValue,
                    onValueChange = { textFieldValue = it },
                    enabled = !isSubmitting,
                    placeholder = { Text("Drop a reminder, /note, or /alarm...") },
                    supportingText = { Text("e.g. Call Mom 6pm · !urgent") },
                    maxLines = 4,
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Sentences,
                        imeAction = ImeAction.Send
                    ),
                    keyboardActions = KeyboardActions(onSend = { performSubmit() }),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester)
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    Button(
                        onClick = performSubmit,
                        enabled = textFieldValue.text.isNotBlank() && !isSubmitting
                    ) {
                        if (isSubmitting) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp
                            )
                        } else {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Send,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (isSubmitting) "Saving…" else "Send")
                    }
                }
            }
        }
    }
}
