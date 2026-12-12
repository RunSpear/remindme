package com.reminderapp.ui

import android.text.format.DateFormat
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.reminderapp.data.entity.ChatContainerEntity
import com.reminderapp.data.entity.ChatMessageEntity
import com.reminderapp.data.entity.MessageType
import com.reminderapp.data.entity.ParseStatus
import com.reminderapp.data.entity.ReminderEntity
import com.reminderapp.data.entity.ReminderStatus
import com.reminderapp.parser.BreakdownStep
import com.reminderapp.parser.SlashCommandSpec
import com.reminderapp.parser.SlashCommands
import com.reminderapp.ui.theme.ExpressiveMotion
import com.reminderapp.ui.theme.LocalExpressiveColors
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

private const val MESSAGE_GROUP_WINDOW_MS = 180_000L

private sealed interface ChatFeedItem {
    val key: String

    data class DateDivider(
        val date: LocalDate,
        val label: String
    ) : ChatFeedItem {
        override val key: String = "date_$date"
    }

    data class MessageRow(
        val message: ChatMessageEntity,
        val isGroupStart: Boolean,
        val isGroupEnd: Boolean,
        val topSpacing: Dp
    ) : ChatFeedItem {
        override val key: String = "msg_${message.id}"
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun ChatScreen(
    activeContainer: ChatContainerEntity,
    messages: List<ChatMessageEntity>,
    remindersById: Map<Long, ReminderEntity>,
    isAiThinking: Boolean,
    onSendMessage: (String) -> Unit,
    onMarkDone: (Long) -> Unit,
    onToggleUrgent: (Long) -> Unit,
    onDeleteReminder: (Long) -> Unit,
    onEditReminder: (Long, String, Long) -> Unit,
    onAddBreakdownSteps: (Long, List<BreakdownStep>) -> Unit,
    onOpenSettings: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val haptics = LocalHapticFeedback.current
    val coroutineScope = rememberCoroutineScope()
    val zoneId = remember { ZoneId.systemDefault() }
    var inputFieldValue by remember { mutableStateOf(TextFieldValue("")) }
    var isUrgentMode by rememberSaveable { mutableStateOf(false) }
    var editingReminder by remember { mutableStateOf<ReminderEntity?>(null) }
    val listState = rememberLazyListState()
    val composerFocusRequester = remember { FocusRequester() }

    val slashSuggestions = remember(inputFieldValue.text) {
        SlashCommands.filterForInput(inputFieldValue.text)
    }
    val parsedSlash = remember(inputFieldValue.text) {
        SlashCommands.parse(inputFieldValue.text)
    }
    val activeSlashSpec = remember(slashSuggestions, parsedSlash) {
        if (slashSuggestions.isEmpty() && parsedSlash.type != null) {
            SlashCommands.ALL.firstOrNull { it.type == parsedSlash.type }
        } else {
            null
        }
    }

    val feedItems = remember(messages, zoneId) {
        buildChatFeedItems(messages = messages, zoneId = zoneId)
    }
    val totalFeedCount = feedItems.size + if (isAiThinking) 1 else 0
    val showScrollToBottom by remember(totalFeedCount) {
        derivedStateOf {
            if (totalFeedCount <= 2) {
                false
            } else {
                val lastVisibleIndex = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
                lastVisibleIndex in 0..(totalFeedCount - 3)
            }
        }
    }

    LaunchedEffect(messages.size, isAiThinking, activeContainer.id) {
        if (totalFeedCount > 0) {
            listState.animateScrollToItem(totalFeedCount - 1)
        }
    }

    val submitMessage = {
        val trimmed = inputFieldValue.text.trim()
        if (trimmed.isNotEmpty()) {
            val outbound = if (
                isUrgentMode &&
                !trimmed.startsWith("/") &&
                !trimmed.startsWith("!") &&
                !trimmed.contains("urgent", ignoreCase = true)
            ) {
                "! $trimmed"
            } else {
                trimmed
            }
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onSendMessage(outbound)
            inputFieldValue = TextFieldValue("")
            isUrgentMode = false
        }
    }

    Column(
        modifier = modifier.fillMaxSize()
    ) {
        if (messages.isEmpty() && !isAiThinking) {
            EmptyChatPlaceholder(
                activeContainer = activeContainer,
                onExampleClick = { example ->
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onSendMessage(example)
                },
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            )
        } else {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp)
                ) {
                    items(
                        items = feedItems,
                        key = { it.key }
                    ) { item ->
                        when (item) {
                            is ChatFeedItem.DateDivider -> {
                                DateDividerPill(
                                    label = item.label,
                                    modifier = Modifier
                                        .animateItemPlacement(animationSpec = ExpressiveMotion.gentleSpring())
                                        .padding(vertical = 8.dp)
                                )
                            }
                            is ChatFeedItem.MessageRow -> {
                                Box(
                                    modifier = Modifier
                                        .animateItemPlacement(animationSpec = ExpressiveMotion.gentleSpring())
                                        .padding(top = item.topSpacing)
                                ) {
                                    ChatMessageItem(
                                        activeContainer = activeContainer,
                                        message = item.message,
                                        reminder = item.message.linkedReminderId?.let { remindersById[it] },
                                        isGroupStart = item.isGroupStart,
                                        isGroupEnd = item.isGroupEnd,
                                        onMarkDone = onMarkDone,
                                        onToggleUrgent = onToggleUrgent,
                                        onDeleteReminder = onDeleteReminder,
                                        onOpenEdit = { reminder -> editingReminder = reminder },
                                        onAddBreakdownSteps = onAddBreakdownSteps,
                                        onOpenSettings = onOpenSettings
                                    )
                                }
                            }
                        }
                    }

                    if (isAiThinking) {
                        item(key = "typing_indicator") {
                            Box(
                                modifier = Modifier
                                    .animateItemPlacement(animationSpec = ExpressiveMotion.gentleSpring())
                                    .padding(top = if (feedItems.isNotEmpty()) 12.dp else 0.dp)
                            ) {
                                TypingIndicatorBubble()
                            }
                        }
                    }
                }

                androidx.compose.animation.AnimatedVisibility(
                    visible = showScrollToBottom,
                    enter = fadeIn(animationSpec = ExpressiveMotion.snappy()) +
                        slideInVertically(
                            animationSpec = ExpressiveMotion.spatialBouncy(),
                            initialOffsetY = { it / 2 }
                        ),
                    exit = fadeOut(animationSpec = ExpressiveMotion.snappy()) +
                        slideOutVertically(
                            animationSpec = ExpressiveMotion.snappy(),
                            targetOffsetY = { it / 2 }
                        ),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(16.dp)
                ) {
                    Surface(
                        onClick = {
                            if (totalFeedCount > 0) {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                coroutineScope.launch {
                                    listState.animateScrollToItem(totalFeedCount - 1)
                                }
                            }
                        },
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        shape = RoundedCornerShape(50),
                        shadowElevation = 4.dp,
                        border = BorderStroke(
                            width = 1.dp,
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                        )
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.KeyboardArrowDown,
                                contentDescription = "Scroll to latest",
                                modifier = Modifier.size(18.dp),
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "Latest",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
        ) {
            AnimatedVisibility(
                visible = slashSuggestions.isNotEmpty(),
                enter = fadeIn() + slideInVertically(
                    animationSpec = ExpressiveMotion.spatialBouncy(),
                    initialOffsetY = { it / 2 }
                ),
                exit = fadeOut() + slideOutVertically(targetOffsetY = { it / 2 })
            ) {
                SlashCommandPalette(
                    suggestions = slashSuggestions,
                    onSelectCommand = { spec ->
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        val replacement = "${spec.command} "
                        inputFieldValue = TextFieldValue(
                            text = replacement,
                            selection = TextRange(replacement.length)
                        )
                        composerFocusRequester.requestFocus()
                    }
                )
            }

            AnimatedVisibility(
                visible = activeSlashSpec != null,
                enter = fadeIn(animationSpec = ExpressiveMotion.snappy()) +
                    slideInVertically(
                        animationSpec = ExpressiveMotion.spatialBouncy(),
                        initialOffsetY = { it / 2 }
                    ),
                exit = fadeOut(animationSpec = ExpressiveMotion.snappy())
            ) {
                activeSlashSpec?.let { spec ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .padding(bottom = 2.dp)
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f),
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            shape = RoundedCornerShape(50),
                            border = BorderStroke(
                                width = 1.dp,
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
                            )
                        ) {
                            Row(
                                modifier = Modifier.padding(start = 12.dp, end = 6.dp, top = 5.dp, bottom = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "${spec.command} · ${spec.hint}",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Box(
                                    modifier = Modifier
                                        .size(20.dp)
                                        .clip(CircleShape)
                                        .clickable {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            val remaining = SlashCommands.parse(inputFieldValue.text).body
                                            inputFieldValue = TextFieldValue(
                                                text = remaining,
                                                selection = TextRange(remaining.length)
                                            )
                                            composerFocusRequester.requestFocus()
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Clear command",
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            FloatingChatComposer(
                containerName = activeContainer.name,
                value = inputFieldValue,
                isUrgentMode = isUrgentMode,
                focusRequester = composerFocusRequester,
                onValueChange = { inputFieldValue = it },
                onToggleUrgent = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    isUrgentMode = !isUrgentMode
                },
                onSlashClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    if (inputFieldValue.text == "/") {
                        inputFieldValue = TextFieldValue("")
                    } else {
                        inputFieldValue = TextFieldValue("/", TextRange(1))
                        composerFocusRequester.requestFocus()
                    }
                },
                onSend = submitMessage
            )
        }
    }

    editingReminder?.let { target ->
        EditReminderDialog(
            reminder = target,
            onDismiss = { editingReminder = null },
            onSave = { newTitle, newTriggerAtMs ->
                onEditReminder(target.id, newTitle, newTriggerAtMs)
                editingReminder = null
            }
        )
    }
}

private fun buildChatFeedItems(
    messages: List<ChatMessageEntity>,
    zoneId: ZoneId
): List<ChatFeedItem> {
    if (messages.isEmpty()) return emptyList()
    val today = LocalDate.now(zoneId)
    val items = ArrayList<ChatFeedItem>(messages.size + 4)

    for (index in messages.indices) {
        val curr = messages[index]
        val prev = messages.getOrNull(index - 1)
        val next = messages.getOrNull(index + 1)

        val currDate = Instant.ofEpochMilli(curr.timestampMs).atZone(zoneId).toLocalDate()
        val prevDate = prev?.let { Instant.ofEpochMilli(it.timestampMs).atZone(zoneId).toLocalDate() }
        val nextDate = next?.let { Instant.ofEpochMilli(it.timestampMs).atZone(zoneId).toLocalDate() }

        val dateChanged = prevDate == null || prevDate != currDate
        if (dateChanged) {
            items.add(
                ChatFeedItem.DateDivider(
                    date = currDate,
                    label = formatDateDividerLabel(currDate, today)
                )
            )
        }

        val samePrevGroup = prev != null &&
            prev.isFromUser == curr.isFromUser &&
            prevDate == currDate &&
            abs(curr.timestampMs - prev.timestampMs) <= MESSAGE_GROUP_WINDOW_MS

        val sameNextGroup = next != null &&
            next.isFromUser == curr.isFromUser &&
            nextDate == currDate &&
            abs(next.timestampMs - curr.timestampMs) <= MESSAGE_GROUP_WINDOW_MS

        val topSpacing = when {
            dateChanged -> 2.dp
            samePrevGroup -> 3.dp
            else -> 12.dp
        }

        items.add(
            ChatFeedItem.MessageRow(
                message = curr,
                isGroupStart = !samePrevGroup,
                isGroupEnd = !sameNextGroup,
                topSpacing = topSpacing
            )
        )
    }
    return items
}

private fun formatDateDividerLabel(date: LocalDate, today: LocalDate): String {
    return when {
        date == today -> "Today"
        date == today.minusDays(1) -> "Yesterday"
        date.year == today.year -> date.format(DateTimeFormatter.ofPattern("MMM d", Locale.getDefault()))
        else -> date.format(DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.getDefault()))
    }
}

private fun bubbleShape(
    isFromUser: Boolean,
    isGroupStart: Boolean
): RoundedCornerShape {
    val outer = 22.dp
    val tail = 6.dp
    return if (isFromUser) {
        RoundedCornerShape(
            topStart = outer,
            topEnd = if (isGroupStart) outer else tail,
            bottomStart = outer,
            bottomEnd = tail
        )
    } else {
        RoundedCornerShape(
            topStart = if (isGroupStart) outer else tail,
            topEnd = outer,
            bottomStart = tail,
            bottomEnd = outer
        )
    }
}

@Composable
private fun DateDividerPill(
    label: String,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            shape = RoundedCornerShape(50)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EmptyChatPlaceholder(
    activeContainer: ChatContainerEntity,
    onExampleClick: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val examples = listOf(
        "in 20m stretch",
        "tmrw 9am check notes",
        "/alarm 7am wake up",
        "/plan clean desk"
    )
    Box(
        modifier = modifier.padding(20.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            shape = RoundedCornerShape(28.dp),
            border = BorderStroke(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
            ),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 22.dp, vertical = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.size(96.dp)
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.10f),
                        shape = RoundedCornerShape(32.dp),
                        modifier = Modifier.size(96.dp)
                    ) {}
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(24.dp),
                        modifier = Modifier.size(72.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = activeContainer.iconKey,
                                fontSize = 34.sp
                            )
                        }
                    }
                }

                Text(
                    text = "Hey!",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )

                Text(
                    text = "Drop anything you don't want to forget in ${activeContainer.name}.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(4.dp))

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    examples.forEach { sample ->
                        AssistChip(
                            onClick = { onExampleClick(sample) },
                            label = {
                                Text(
                                    text = sample,
                                    style = MaterialTheme.typography.labelMedium
                                )
                            },
                            shape = RoundedCornerShape(16.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ChatMessageItem(
    activeContainer: ChatContainerEntity,
    message: ChatMessageEntity,
    reminder: ReminderEntity?,
    isGroupStart: Boolean,
    isGroupEnd: Boolean,
    onMarkDone: (Long) -> Unit,
    onToggleUrgent: (Long) -> Unit,
    onDeleteReminder: (Long) -> Unit,
    onOpenEdit: (ReminderEntity) -> Unit,
    onAddBreakdownSteps: (Long, List<BreakdownStep>) -> Unit,
    onOpenSettings: () -> Unit
) {
    val shape = bubbleShape(
        isFromUser = message.isFromUser,
        isGroupStart = isGroupStart
    )

    if (message.isFromUser) {
        UserMessageBubble(
            message = message,
            shape = shape,
            showTimestamp = isGroupEnd
        )
    } else {
        when {
            message.parseStatus == ParseStatus.FAILED -> {
                FailedBotBubble(
                    message = message,
                    shape = shape,
                    showTimestamp = isGroupEnd
                )
            }
            message.messageType == MessageType.BOT_QUEUED ||
                message.parseStatus == ParseStatus.PENDING_PARSE -> {
                QueuedBotBubble(
                    message = message,
                    shape = shape,
                    showTimestamp = isGroupEnd
                )
            }
            message.messageType == MessageType.BOT_CONFIRMATION -> {
                ConfirmationBotBubble(
                    activeContainer = activeContainer,
                    message = message,
                    reminder = reminder,
                    shape = shape,
                    showTimestamp = isGroupEnd,
                    onMarkDone = onMarkDone,
                    onToggleUrgent = onToggleUrgent,
                    onDeleteReminder = onDeleteReminder,
                    onOpenEdit = onOpenEdit
                )
            }
            message.messageType == MessageType.BREAKDOWN_PROPOSAL -> {
                BreakdownProposalBubble(
                    message = message,
                    shape = shape,
                    showTimestamp = isGroupEnd,
                    onAddBreakdownSteps = onAddBreakdownSteps
                )
            }
            message.messageType == MessageType.BOT_LIST -> {
                UpcomingListBotBubble(
                    message = message,
                    shape = shape,
                    showTimestamp = isGroupEnd
                )
            }
            message.messageType == MessageType.BOT_ALARM -> {
                AlarmBotBubble(
                    message = message,
                    shape = shape,
                    showTimestamp = isGroupEnd
                )
            }
            else -> {
                GenericBotBubble(
                    text = message.text,
                    timestampMs = message.timestampMs,
                    shape = shape,
                    showTimestamp = isGroupEnd,
                    onOpenSettings = onOpenSettings,
                    sourceLabel = message.sourceLabel
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun UserMessageBubble(
    message: ChatMessageEntity,
    shape: RoundedCornerShape,
    showTimestamp: Boolean
) {
    val clipboardManager = LocalClipboardManager.current
    val haptics = LocalHapticFeedback.current
    val context = LocalContext.current

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.End
    ) {
        Surface(
            color = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            shape = shape,
            modifier = Modifier
                .widthIn(max = 300.dp)
                .clip(shape)
                .combinedClickable(
                    onClick = {},
                    onLongClick = {
                        if (message.text.isNotBlank()) {
                            clipboardManager.setText(AnnotatedString(message.text))
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            Toast.makeText(context, "Copied", Toast.LENGTH_SHORT).show()
                        }
                    }
                )
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = message.text,
                    style = MaterialTheme.typography.bodyLarge
                )
                if (message.parseStatus == ParseStatus.PENDING_PARSE ||
                    message.parseStatus == ParseStatus.FAILED
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = if (message.parseStatus == ParseStatus.FAILED) {
                                Icons.Outlined.Info
                            } else {
                                Icons.Outlined.Schedule
                            },
                            contentDescription = null,
                            modifier = Modifier.size(13.dp),
                            tint = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.8f)
                        )
                        Text(
                            text = if (message.parseStatus == ParseStatus.FAILED) {
                                "Needs a time or retry"
                            } else {
                                "Pending online parse"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.8f)
                        )
                    }
                }
                if (showTimestamp) {
                    Text(
                        text = formatReminderTime(message.timestampMs),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.72f),
                        modifier = Modifier.align(Alignment.End)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
private fun ConfirmationBotBubble(
    activeContainer: ChatContainerEntity,
    message: ChatMessageEntity,
    reminder: ReminderEntity?,
    shape: RoundedCornerShape,
    showTimestamp: Boolean,
    onMarkDone: (Long) -> Unit,
    onToggleUrgent: (Long) -> Unit,
    onDeleteReminder: (Long) -> Unit,
    onOpenEdit: (ReminderEntity) -> Unit
) {
    val haptics = LocalHapticFeedback.current
    val clipboardManager = LocalClipboardManager.current
    val context = LocalContext.current
    val expressiveColors = LocalExpressiveColors.current
    val isDone = reminder?.status == ReminderStatus.DONE
    val isUrgent = reminder?.isUrgentNag == true
    val accentColor = when {
        isDone -> expressiveColors.success
        isUrgent -> MaterialTheme.colorScheme.tertiary
        else -> MaterialTheme.colorScheme.primary
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Start
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurface,
            shape = shape,
            modifier = Modifier
                .widthIn(max = 336.dp)
                .clip(shape)
                .combinedClickable(
                    onClick = {},
                    onLongClick = {
                        val copyText = if (reminder != null) {
                            "${reminder.title} — ${formatReminderDateTime(reminder.triggerAtMs)}"
                        } else {
                            message.text
                        }
                        if (copyText.isNotBlank()) {
                            clipboardManager.setText(AnnotatedString(copyText))
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            Toast.makeText(context, "Copied", Toast.LENGTH_SHORT).show()
                        }
                    }
                )
                .animateContentSize(animationSpec = ExpressiveMotion.spatialBouncy())
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (reminder != null) {
                    if (message.text.isNotBlank()) {
                        Text(
                            text = message.text,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerHighest,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(
                            width = 1.dp,
                            color = accentColor.copy(alpha = 0.20f)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(IntrinsicSize.Min)
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(3.5.dp)
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(accentColor)
                            )

                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = reminder.title,
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        fontWeight = FontWeight.SemiBold,
                                        textDecoration = if (isDone) TextDecoration.LineThrough else TextDecoration.None
                                    ),
                                    color = if (isDone) {
                                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    }
                                )

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Schedule,
                                        contentDescription = null,
                                        modifier = Modifier.size(15.dp),
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = formatReminderDateTime(reminder.triggerAtMs),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Surface(
                                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                        shape = RoundedCornerShape(8.dp)
                                    ) {
                                        Text(
                                            text = "${activeContainer.iconKey} ${activeContainer.name}",
                                            style = MaterialTheme.typography.labelSmall,
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                        )
                                    }
                                    ReminderStatusBadges(
                                        reminder = reminder,
                                        showDoneBadge = true
                                    )
                                }
                            }
                        }
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        FilterChip(
                            selected = isDone,
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                onMarkDone(reminder.id)
                            },
                            label = { Text("Done") },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = expressiveColors.successContainer,
                                selectedLabelColor = expressiveColors.onSuccessContainer,
                                selectedLeadingIconColor = expressiveColors.onSuccessContainer
                            )
                        )
                        AssistChip(
                            onClick = { onOpenEdit(reminder) },
                            label = { Text("Edit") },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.Edit,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        )
                        FilterChip(
                            selected = isUrgent,
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onToggleUrgent(reminder.id)
                            },
                            label = { Text("Nag") },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.NotificationsActive,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onTertiaryContainer,
                                selectedLeadingIconColor = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                        )
                        AssistChip(
                            onClick = { onDeleteReminder(reminder.id) },
                            label = { Text("Delete") },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        )
                    }
                } else {
                    Text(
                        text = message.text,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                BotBubbleFooter(
                    sourceLabel = message.sourceLabel,
                    timestampMs = message.timestampMs,
                    showTimestamp = showTimestamp
                )
            }
        }
    }
}

@Composable
private fun QueuedBotBubble(
    message: ChatMessageEntity,
    shape: RoundedCornerShape,
    showTimestamp: Boolean
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Start
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurface,
            shape = shape,
            border = BorderStroke(
                width = 1.dp,
                color = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.35f)
            ),
            modifier = Modifier.widthIn(max = 310.dp)
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Schedule,
                        contentDescription = "Queued",
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.tertiary
                    )
                    Text(
                        text = message.text.ifBlank { "Queued — will schedule once online." },
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
                BotBubbleFooter(
                    sourceLabel = message.sourceLabel,
                    timestampMs = message.timestampMs,
                    showTimestamp = showTimestamp
                )
            }
        }
    }
}

@Composable
private fun FailedBotBubble(
    message: ChatMessageEntity,
    shape: RoundedCornerShape,
    showTimestamp: Boolean
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Start
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            shape = shape,
            border = BorderStroke(
                width = 1.dp,
                color = MaterialTheme.colorScheme.error.copy(alpha = 0.3f)
            ),
            modifier = Modifier.widthIn(max = 310.dp)
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Info,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.error
                    )
                    Text(
                        text = message.text.ifBlank {
                            "Couldn't schedule automatically — try adding a time like 'tomorrow 5pm'."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                BotBubbleFooter(
                    sourceLabel = message.sourceLabel,
                    timestampMs = message.timestampMs,
                    showTimestamp = showTimestamp
                )
            }
        }
    }
}

private data class ProposalStepUi(
    val step: BreakdownStep,
    val selected: Boolean
)

private data class ProposalPayload(
    val parentTitle: String,
    val replyText: String,
    val baseMs: Long,
    val added: Boolean,
    val steps: List<ProposalStepUi>
)

private fun parseBreakdownProposalPayload(jsonText: String): ProposalPayload? {
    return try {
        val root = JSONObject(jsonText)
        val parentTitle = root.optString("parentTitle", "").trim()
        val replyText = root.optString("reply", "").trim()
        val baseMs = root.optLong("baseMs", System.currentTimeMillis())
        val added = root.optBoolean("added", false)
        val stepsArr = root.optJSONArray("steps") ?: return null
        val steps = buildList {
            for (i in 0 until stepsArr.length()) {
                val obj = stepsArr.optJSONObject(i) ?: continue
                val title = obj.optString("title", "").trim()
                if (title.isEmpty()) continue
                val offsetMinutes = obj.optInt("offsetMinutes", (i + 1) * 15).coerceAtLeast(1)
                val durationMinutes = obj.optInt("durationMinutes", 20).coerceAtLeast(1)
                val triggerAtMs = if (obj.has("triggerAtMs") && !obj.isNull("triggerAtMs")) {
                    obj.optLong("triggerAtMs").takeIf { it > 0L }
                } else {
                    null
                }
                val isUrgent = obj.optBoolean("isUrgent", false)
                val selected = obj.optBoolean("selected", true)
                add(
                    ProposalStepUi(
                        step = BreakdownStep(
                            title = title,
                            offsetMinutes = offsetMinutes,
                            durationMinutes = durationMinutes,
                            triggerAtMs = triggerAtMs,
                            isUrgent = isUrgent
                        ),
                        selected = selected
                    )
                )
            }
        }
        if (steps.isEmpty()) null else ProposalPayload(parentTitle, replyText, baseMs, added, steps)
    } catch (_: Exception) {
        null
    }
}

@Composable
private fun BreakdownProposalBubble(
    message: ChatMessageEntity,
    shape: RoundedCornerShape,
    showTimestamp: Boolean,
    onAddBreakdownSteps: (Long, List<BreakdownStep>) -> Unit
) {
    val payload = remember(message.id, message.text) {
        parseBreakdownProposalPayload(message.text)
    }
    if (payload == null) {
        GenericBotBubble(
            text = message.text,
            timestampMs = message.timestampMs,
            shape = shape,
            showTimestamp = showTimestamp,
            onOpenSettings = {},
            sourceLabel = message.sourceLabel
        )
        return
    }

    var checkedStates by remember(message.id, message.text) {
        mutableStateOf(payload.steps.map { it.selected })
    }
    val selectedSteps = payload.steps.mapIndexedNotNull { index, item ->
        if (checkedStates.getOrElse(index) { false }) item.step else null
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Start
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            shape = shape,
            modifier = Modifier
                .widthIn(max = 336.dp)
                .animateContentSize(animationSpec = ExpressiveMotion.spatialBouncy())
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = when {
                            payload.replyText.isNotBlank() -> payload.replyText
                            payload.parentTitle.isNotBlank() -> "Plan for ${payload.parentTitle}"
                            else -> "Suggested plan"
                        },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        payload.steps.forEachIndexed { index, item ->
                            val isChecked = checkedStates.getOrElse(index) { false }
                            val subtitleText = if (item.step.triggerAtMs != null) {
                                formatReminderDateTime(item.step.triggerAtMs) +
                                    if (item.step.isUrgent) " · Urgent" else ""
                            } else {
                                val stepTime = formatReminderTime(
                                    payload.baseMs + item.step.offsetMinutes * 60_000L
                                )
                                "~${item.step.durationMinutes}m · +${item.step.offsetMinutes}m ($stepTime)"
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable(enabled = !payload.added) {
                                        checkedStates = checkedStates.toMutableList().apply {
                                            this[index] = !isChecked
                                        }
                                    }
                                    .padding(vertical = 2.dp, horizontal = 2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = isChecked,
                                    enabled = !payload.added,
                                    onCheckedChange = { checked ->
                                        checkedStates = checkedStates.toMutableList().apply {
                                            this[index] = checked
                                        }
                                    }
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.step.title,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = if (payload.added && !isChecked) {
                                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        }
                                    )
                                    Text(
                                        text = subtitleText,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }

                FilledTonalButton(
                    onClick = { onAddBreakdownSteps(message.id, selectedSteps) },
                    enabled = !payload.added && selectedSteps.isNotEmpty(),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (payload.added) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Added to reminders")
                    } else {
                        Text("Add Selected (${selectedSteps.size})")
                    }
                }

                BotBubbleFooter(
                    sourceLabel = message.sourceLabel,
                    timestampMs = message.timestampMs,
                    showTimestamp = showTimestamp
                )
            }
        }
    }
}

@Composable
private fun UpcomingListBotBubble(
    message: ChatMessageEntity,
    shape: RoundedCornerShape,
    showTimestamp: Boolean
) {
    val items = remember(message.id, message.text) {
        runCatching {
            val arr = JSONObject(message.text).optJSONArray("items") ?: return@runCatching emptyList()
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    add(
                        Triple(
                            obj.optString("title", ""),
                            obj.optLong("triggerAtMs", 0L),
                            obj.optString("space", "") to obj.optBoolean("isUrgent", false)
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Start
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurface,
            shape = shape,
            modifier = Modifier.widthIn(max = 336.dp)
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.FormatListBulleted,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = if (items.isEmpty()) {
                            "You're all clear — no upcoming reminders"
                        } else {
                            "Upcoming (${items.size})"
                        },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                if (items.isNotEmpty()) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerHighest,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items.forEachIndexed { index, (title, triggerAtMs, meta) ->
                                val (space, isUrgent) = meta
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = title,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium,
                                            modifier = Modifier.weight(1f)
                                        )
                                        if (isUrgent) {
                                            Icon(
                                                imageVector = Icons.Rounded.NotificationsActive,
                                                contentDescription = "Urgent",
                                                modifier = Modifier.size(14.dp),
                                                tint = MaterialTheme.colorScheme.tertiary
                                            )
                                        }
                                    }
                                    Text(
                                        text = "${formatReminderDateTime(triggerAtMs)} · $space",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (index < items.lastIndex) {
                                    HorizontalDivider(
                                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                                    )
                                }
                            }
                        }
                    }
                }

                BotBubbleFooter(
                    sourceLabel = message.sourceLabel,
                    timestampMs = message.timestampMs,
                    showTimestamp = showTimestamp
                )
            }
        }
    }
}

@Composable
private fun AlarmBotBubble(
    message: ChatMessageEntity,
    shape: RoundedCornerShape,
    showTimestamp: Boolean
) {
    val parsed = remember(message.id, message.text) {
        runCatching {
            val obj = JSONObject(message.text)
            Triple(
                obj.optString("reply", ""),
                obj.optString("timeLabel", ""),
                obj.optString("label", "Alarm")
            )
        }.getOrNull()
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Start
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurface,
            shape = shape,
            modifier = Modifier.widthIn(max = 330.dp)
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (parsed != null) {
                    if (parsed.first.isNotBlank()) {
                        Text(
                            text = parsed.first,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Alarm,
                                contentDescription = "Alarm set",
                                modifier = Modifier.size(22.dp)
                            )
                            Column {
                                Text(
                                    text = parsed.second,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = parsed.third,
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                    }
                } else {
                    Text(
                        text = message.text,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }

                BotBubbleFooter(
                    sourceLabel = message.sourceLabel,
                    timestampMs = message.timestampMs,
                    showTimestamp = showTimestamp
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun GenericBotBubble(
    text: String,
    timestampMs: Long,
    shape: RoundedCornerShape,
    showTimestamp: Boolean,
    onOpenSettings: () -> Unit,
    sourceLabel: String? = null
) {
    val clipboardManager = LocalClipboardManager.current
    val haptics = LocalHapticFeedback.current
    val context = LocalContext.current

    val hintPayload = remember(text) {
        if (text.trimStart().startsWith("{")) {
            runCatching {
                val obj = JSONObject(text)
                val body = obj.optString("text", "")
                val action = obj.optString("action", "")
                if (body.isNotBlank()) body to action else null
            }.getOrNull()
        } else {
            null
        }
    }
    val displayText = hintPayload?.first ?: text
    val action = hintPayload?.second.orEmpty()

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Start
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurface,
            shape = shape,
            modifier = Modifier
                .widthIn(max = 310.dp)
                .clip(shape)
                .combinedClickable(
                    onClick = {},
                    onLongClick = {
                        if (displayText.isNotBlank()) {
                            clipboardManager.setText(AnnotatedString(displayText))
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            Toast.makeText(context, "Copied", Toast.LENGTH_SHORT).show()
                        }
                    }
                )
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = displayText,
                    style = MaterialTheme.typography.bodyMedium
                )
                if (action == "open_settings") {
                    AssistChip(
                        onClick = onOpenSettings,
                        label = { Text("Open Settings") },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Settings,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    )
                }
                BotBubbleFooter(
                    sourceLabel = sourceLabel,
                    timestampMs = timestampMs,
                    showTimestamp = showTimestamp
                )
            }
        }
    }
}

@Composable
private fun BotBubbleFooter(
    sourceLabel: String?,
    timestampMs: Long,
    showTimestamp: Boolean
) {
    val cleanSource = sourceLabel?.trim()?.takeIf { it.isNotEmpty() }
    if (cleanSource == null && !showTimestamp) return

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(modifier = Modifier.weight(1f)) {
            if (cleanSource != null) {
                val dotColor = when {
                    cleanSource.startsWith("Primary", ignoreCase = true) -> MaterialTheme.colorScheme.primary
                    cleanSource.startsWith("Backup", ignoreCase = true) -> MaterialTheme.colorScheme.tertiary
                    else -> MaterialTheme.colorScheme.secondary.copy(alpha = 0.75f)
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(dotColor)
                    )
                    Text(
                        text = cleanSource,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        if (showTimestamp) {
            Text(
                text = formatReminderTime(timestampMs),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
            )
        }
    }
}

@Composable
private fun SlashCommandPalette(
    suggestions: List<SlashCommandSpec>,
    onSelectCommand: (SlashCommandSpec) -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp)
            .padding(bottom = 4.dp)
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            shape = RoundedCornerShape(22.dp),
            shadowElevation = 6.dp,
            border = BorderStroke(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
            ),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(vertical = 6.dp, horizontal = 8.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                suggestions.forEach { spec ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onSelectCommand(spec) }
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = spec.command,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = spec.hint,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TypingIndicatorBubble() {
    val transition = rememberInfiniteTransition(label = "typing_dots")
    val dotOffsets = listOf(0, 150, 300).map { delayMs ->
        transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 520, delayMillis = delayMs),
                repeatMode = RepeatMode.Reverse
            ),
            label = "dot_wave_$delayMs"
        )
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Start
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            shape = bubbleShape(isFromUser = false, isGroupStart = true)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                dotOffsets.forEach { waveState ->
                    val progress = waveState.value
                    Box(
                        modifier = Modifier
                            .offset(y = (-4f * progress).dp)
                            .alpha(0.35f + 0.65f * progress)
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary)
                    )
                }
            }
        }
    }
}

@Composable
private fun FloatingChatComposer(
    containerName: String,
    value: TextFieldValue,
    isUrgentMode: Boolean,
    focusRequester: FocusRequester,
    onValueChange: (TextFieldValue) -> Unit,
    onToggleUrgent: () -> Unit,
    onSlashClick: () -> Unit,
    onSend: () -> Unit
) {
    val hasText = value.text.isNotBlank()
    val isSlashActive = value.text.startsWith("/")
    var isFocused by remember { mutableStateOf(false) }

    val borderColor by animateColorAsState(
        targetValue = if (isFocused) {
            MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
        } else {
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
        },
        animationSpec = ExpressiveMotion.snappy(),
        label = "composer_border_color"
    )

    val urgentScale by animateFloatAsState(
        targetValue = if (isUrgentMode) 1.08f else 1f,
        animationSpec = ExpressiveMotion.spatialBouncy(),
        label = "composer_urgent_scale"
    )
    val urgentBg by animateColorAsState(
        targetValue = if (isUrgentMode) {
            MaterialTheme.colorScheme.tertiary
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        animationSpec = ExpressiveMotion.snappy(),
        label = "composer_urgent_bg"
    )
    val urgentFg by animateColorAsState(
        targetValue = if (isUrgentMode) {
            MaterialTheme.colorScheme.onTertiary
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        animationSpec = ExpressiveMotion.snappy(),
        label = "composer_urgent_fg"
    )

    val slashBg by animateColorAsState(
        targetValue = if (isSlashActive) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        animationSpec = ExpressiveMotion.snappy(),
        label = "composer_slash_bg"
    )
    val slashFg by animateColorAsState(
        targetValue = if (isSlashActive) {
            MaterialTheme.colorScheme.onPrimaryContainer
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        animationSpec = ExpressiveMotion.snappy(),
        label = "composer_slash_fg"
    )

    val sendScale by animateFloatAsState(
        targetValue = if (hasText) 1.04f else 0.94f,
        animationSpec = ExpressiveMotion.spatialBouncy(),
        label = "composer_send_scale"
    )
    val sendBg by animateColorAsState(
        targetValue = if (hasText) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        animationSpec = ExpressiveMotion.snappy(),
        label = "composer_send_bg"
    )
    val sendFg by animateColorAsState(
        targetValue = if (hasText) {
            MaterialTheme.colorScheme.onPrimary
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
        },
        animationSpec = ExpressiveMotion.snappy(),
        label = "composer_send_fg"
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerHighest,
            shape = RoundedCornerShape(28.dp),
            shadowElevation = 4.dp,
            border = BorderStroke(
                width = 1.dp,
                color = borderColor
            ),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Surface(
                    onClick = onToggleUrgent,
                    color = urgentBg,
                    contentColor = urgentFg,
                    shape = CircleShape,
                    modifier = Modifier
                        .size(36.dp)
                        .scale(urgentScale)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = "!",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }

                Surface(
                    onClick = onSlashClick,
                    color = slashBg,
                    contentColor = slashFg,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.size(34.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = "/",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 2.dp, vertical = 8.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    if (value.text.isEmpty()) {
                        Text(
                            text = "Message $containerName... (try /)",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.68f)
                        )
                    }
                    BasicTextField(
                        value = value,
                        onValueChange = onValueChange,
                        textStyle = MaterialTheme.typography.bodyLarge.copy(
                            color = MaterialTheme.colorScheme.onSurface
                        ),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        maxLines = 4,
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.Sentences,
                            imeAction = ImeAction.Send
                        ),
                        keyboardActions = KeyboardActions(onSend = { onSend() }),
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(focusRequester)
                            .onFocusChanged { isFocused = it.isFocused }
                    )
                }

                Surface(
                    onClick = onSend,
                    enabled = hasText,
                    color = sendBg,
                    contentColor = sendFg,
                    shape = CircleShape,
                    modifier = Modifier
                        .size(42.dp)
                        .scale(sendScale)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Send,
                            contentDescription = "Send",
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun EditReminderDialog(
    reminder: ReminderEntity,
    onDismiss: () -> Unit,
    onSave: (newTitle: String, newTriggerAtMs: Long) -> Unit
) {
    val zoneId = remember { ZoneId.systemDefault() }
    val initialDateTime = remember(reminder.id, reminder.triggerAtMs) {
        Instant.ofEpochMilli(reminder.triggerAtMs).atZone(zoneId).toLocalDateTime()
    }

    var title by remember(reminder.id) { mutableStateOf(reminder.title) }
    var selectedDate by remember(reminder.id) { mutableStateOf(initialDateTime.toLocalDate()) }
    var selectedTime by remember(reminder.id) { mutableStateOf(initialDateTime.toLocalTime()) }
    var showDatePicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }

    val dateFormatter = remember {
        DateTimeFormatter.ofPattern("EEE, MMM d, yyyy", Locale.getDefault())
    }
    val timeFormatter = remember {
        DateTimeFormatter.ofPattern("h:mm a", Locale.getDefault())
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit reminder") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Title") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedButton(
                    onClick = { showDatePicker = true },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Event,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(selectedDate.format(dateFormatter))
                }
                OutlinedButton(
                    onClick = { showTimePicker = true },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AccessTime,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(selectedTime.format(timeFormatter))
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = title.isNotBlank(),
                onClick = {
                    val combinedMs = LocalDateTime.of(selectedDate, selectedTime)
                        .atZone(zoneId)
                        .toInstant()
                        .toEpochMilli()
                    onSave(title.trim(), combinedMs)
                }
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )

    if (showDatePicker) {
        val initialUtcMillis = remember(selectedDate) {
            selectedDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        }
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = initialUtcMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { millis ->
                            selectedDate = Instant.ofEpochMilli(millis)
                                .atZone(ZoneOffset.UTC)
                                .toLocalDate()
                        }
                        showDatePicker = false
                    }
                ) {
                    Text("OK")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text("Cancel")
                }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }

    if (showTimePicker) {
        val is24Hour = DateFormat.is24HourFormat(LocalContext.current)
        val timePickerState = rememberTimePickerState(
            initialHour = selectedTime.hour,
            initialMinute = selectedTime.minute,
            is24Hour = is24Hour
        )
        AlertDialog(
            onDismissRequest = { showTimePicker = false },
            title = { Text("Select time") },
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
                        selectedTime = LocalTime.of(timePickerState.hour, timePickerState.minute)
                        showTimePicker = false
                    }
                ) {
                    Text("OK")
                }
            },
            dismissButton = {
                TextButton(onClick = { showTimePicker = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ReminderStatusBadges(
    reminder: ReminderEntity,
    showDoneBadge: Boolean,
    modifier: Modifier = Modifier
) {
    val isDone = reminder.status == ReminderStatus.DONE
    val isUrgent = !isDone && reminder.isUrgentNag
    val isSnoozed = reminder.status == ReminderStatus.SNOOZED
    val isRolled = !isDone && reminder.rolloverCount > 0

    if (!(showDoneBadge && isDone) && !isUrgent && !isSnoozed && !isRolled) return

    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        if (showDoneBadge && isDone) {
            StatusBadgePill(
                text = "Done",
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer
            )
        }
        if (isUrgent) {
            StatusBadgePill(
                text = "Urgent",
                containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                icon = Icons.Rounded.NotificationsActive
            )
        }
        if (isSnoozed) {
            StatusBadgePill(
                text = "Snoozed",
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                icon = Icons.Outlined.Schedule
            )
        }
        if (isRolled) {
            val rolloverLabel = if (reminder.rolloverCount == 1) {
                "Moved to today"
            } else {
                "Moved to today · ×${reminder.rolloverCount}"
            }
            StatusBadgePill(
                text = rolloverLabel,
                containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer
            )
        }
    }
}

@Composable
private fun StatusBadgePill(
    text: String,
    containerColor: Color,
    contentColor: Color,
    icon: ImageVector? = null
) {
    Surface(
        color = containerColor,
        contentColor = contentColor,
        shape = RoundedCornerShape(8.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = text,
                    modifier = Modifier.size(12.dp)
                )
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall
            )
        }
    }
}
