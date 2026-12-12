package com.reminderapp.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.reminderapp.data.entity.ChatContainerEntity
import com.reminderapp.data.entity.ReminderEntity
import com.reminderapp.data.entity.ReminderStatus
import com.reminderapp.ui.theme.ExpressiveMotion
import com.reminderapp.ui.theme.LocalExpressiveColors
import com.reminderapp.ui.theme.accentColorForThemeKey
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

@Composable
fun CalendarScreen(
    reminders: List<ReminderEntity>,
    containersById: Map<Long, ChatContainerEntity>,
    darkTheme: Boolean,
    selectedDate: LocalDate,
    currentMonth: YearMonth,
    onSelectDate: (LocalDate) -> Unit,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onGoToToday: () -> Unit,
    onToggleDone: (Long) -> Unit,
    onEditReminder: (Long, String, Long) -> Unit,
    onDeleteReminder: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val zoneId = remember { ZoneId.systemDefault() }
    val today = LocalDate.now(zoneId)
    var editingReminder by remember { mutableStateOf<ReminderEntity?>(null) }

    val remindersByDate = remember(reminders, zoneId) {
        reminders.groupBy { reminder ->
            Instant.ofEpochMilli(reminder.triggerAtMs).atZone(zoneId).toLocalDate()
        }
    }

    val pendingDotsByDate = remember(remindersByDate, containersById, darkTheme) {
        remindersByDate.mapValues { (_, dayReminders) ->
            dayReminders
                .filter { it.status == ReminderStatus.PENDING || it.status == ReminderStatus.SNOOZED }
                .distinctBy { it.containerId }
                .map { reminder ->
                    val themeKey = containersById[reminder.containerId]?.themeKey ?: "COBALT"
                    accentColorForThemeKey(themeKey, darkTheme)
                }
                .distinct()
                .take(3)
        }.filterValues { it.isNotEmpty() }
    }

    val selectedDayReminders = remember(remindersByDate, selectedDate) {
        remindersByDate[selectedDate].orEmpty().sortedBy { it.triggerAtMs }
    }

    val (todayPendingCount, totalUpcomingCount) = remember(reminders, today, zoneId) {
        var todayCount = 0
        var upcomingCount = 0
        reminders.forEach { reminder ->
            if (reminder.status == ReminderStatus.PENDING || reminder.status == ReminderStatus.SNOOZED) {
                val date = Instant.ofEpochMilli(reminder.triggerAtMs).atZone(zoneId).toLocalDate()
                if (date == today) todayCount++
                if (!date.isBefore(today)) upcomingCount++
            }
        }
        todayCount to upcomingCount
    }

    Column(modifier = modifier.fillMaxSize()) {
        CalendarSummaryStrip(
            todayPendingCount = todayPendingCount,
            totalUpcomingCount = totalUpcomingCount
        )

        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            shape = RoundedCornerShape(24.dp),
            border = BorderStroke(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
            ),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 4.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 10.dp)
            ) {
                CalendarMonthHeader(
                    currentMonth = currentMonth,
                    onPreviousMonth = onPreviousMonth,
                    onNextMonth = onNextMonth,
                    onGoToToday = onGoToToday
                )

                DaysOfWeekRow()

                AnimatedContent(
                    targetState = currentMonth,
                    transitionSpec = {
                        val forward = targetState > initialState
                        (slideInHorizontally(animationSpec = ExpressiveMotion.gentleSpring()) { width ->
                            if (forward) width / 3 else -width / 3
                        } + fadeIn(animationSpec = ExpressiveMotion.gentleSpring())) togetherWith
                            (slideOutHorizontally(animationSpec = ExpressiveMotion.gentleSpring()) { width ->
                                if (forward) -width / 3 else width / 3
                            } + fadeOut(animationSpec = ExpressiveMotion.gentleSpring()))
                    },
                    label = "calendar_month_transition"
                ) { month ->
                    MonthGrid(
                        currentMonth = month,
                        selectedDate = selectedDate,
                        today = today,
                        pendingDotsByDate = pendingDotsByDate,
                        onSelectDate = onSelectDate
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        HorizontalDivider(
            thickness = 0.75.dp,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
        )

        SelectedDateHeader(
            selectedDate = selectedDate,
            count = selectedDayReminders.size
        )

        if (selectedDayReminders.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "No reminders scheduled for this day.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(
                    items = selectedDayReminders,
                    key = { it.id }
                ) { reminder ->
                    CalendarReminderCard(
                        reminder = reminder,
                        container = containersById[reminder.containerId],
                        darkTheme = darkTheme,
                        onToggleDone = { onToggleDone(reminder.id) },
                        onEdit = { editingReminder = reminder },
                        onDelete = { onDeleteReminder(reminder.id) }
                    )
                }
            }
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

@Composable
private fun CalendarSummaryStrip(
    todayPendingCount: Int,
    totalUpcomingCount: Int
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        SummaryMetricPill(
            text = "$todayPendingCount Today",
            containerColor = if (todayPendingCount > 0) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceContainerHigh
            },
            contentColor = if (todayPendingCount > 0) {
                MaterialTheme.colorScheme.onPrimaryContainer
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            }
        )
        SummaryMetricPill(
            text = "$totalUpcomingCount Upcoming",
            containerColor = if (totalUpcomingCount > 0) {
                MaterialTheme.colorScheme.secondaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceContainerHigh
            },
            contentColor = if (totalUpcomingCount > 0) {
                MaterialTheme.colorScheme.onSecondaryContainer
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            }
        )
    }
}

@Composable
private fun SummaryMetricPill(
    text: String,
    containerColor: Color,
    contentColor: Color
) {
    Surface(
        color = containerColor,
        contentColor = contentColor,
        shape = RoundedCornerShape(999.dp),
        border = BorderStroke(
            width = 1.dp,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
        )
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
        )
    }
}

@Composable
private fun CalendarMonthHeader(
    currentMonth: YearMonth,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onGoToToday: () -> Unit
) {
    val monthFormatter = remember {
        DateTimeFormatter.ofPattern("MMMM yyyy", Locale.getDefault())
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onPreviousMonth) {
            Icon(
                imageVector = Icons.Rounded.ChevronLeft,
                contentDescription = "Previous month"
            )
        }
        Text(
            text = currentMonth.format(monthFormatter),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1f),
            textAlign = TextAlign.Center
        )
        IconButton(onClick = onNextMonth) {
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = "Next month"
            )
        }
        TextButton(onClick = onGoToToday) {
            Text("Today")
        }
    }
}

@Composable
private fun DaysOfWeekRow() {
    val daysOfWeek = remember {
        listOf(
            DayOfWeek.SUNDAY,
            DayOfWeek.MONDAY,
            DayOfWeek.TUESDAY,
            DayOfWeek.WEDNESDAY,
            DayOfWeek.THURSDAY,
            DayOfWeek.FRIDAY,
            DayOfWeek.SATURDAY
        )
    }
    val locale = Locale.getDefault()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        daysOfWeek.forEach { dayOfWeek ->
            Text(
                text = dayOfWeek.getDisplayName(TextStyle.SHORT, locale),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun MonthGrid(
    currentMonth: YearMonth,
    selectedDate: LocalDate,
    today: LocalDate,
    pendingDotsByDate: Map<LocalDate, List<Color>>,
    onSelectDate: (LocalDate) -> Unit
) {
    val firstDayOfMonth = currentMonth.atDay(1)
    // DayOfWeek.value: Mon=1..Sat=6, Sun=7 -> Sun=0..Sat=6
    val leadingEmptyCells = firstDayOfMonth.dayOfWeek.value % 7
    val daysInMonth = currentMonth.lengthOfMonth()
    val totalCells = ((leadingEmptyCells + daysInMonth + 6) / 7) * 7
    val rowCount = totalCells / 7

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        for (rowIndex in 0 until rowCount) {
            Row(modifier = Modifier.fillMaxWidth()) {
                for (colIndex in 0 until 7) {
                    val cellIndex = rowIndex * 7 + colIndex
                    val dayNumber = cellIndex - leadingEmptyCells + 1
                    if (dayNumber in 1..daysInMonth) {
                        val date = currentMonth.atDay(dayNumber)
                        CalendarDayCell(
                            dayNumber = dayNumber,
                            isSelected = date == selectedDate,
                            isToday = date == today,
                            dotColors = pendingDotsByDate[date].orEmpty(),
                            onClick = { onSelectDate(date) },
                            modifier = Modifier.weight(1f)
                        )
                    } else {
                        Spacer(
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CalendarDayCell(
    dayNumber: Int,
    isSelected: Boolean,
    isToday: Boolean,
    dotColors: List<Color>,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val containerColor by animateColorAsState(
        targetValue = if (isSelected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            Color.Transparent
        },
        animationSpec = ExpressiveMotion.snappy(),
        label = "calendar_day_bg"
    )
    val textColor by animateColorAsState(
        targetValue = when {
            isSelected -> MaterialTheme.colorScheme.onPrimaryContainer
            isToday -> MaterialTheme.colorScheme.primary
            else -> MaterialTheme.colorScheme.onSurface
        },
        animationSpec = ExpressiveMotion.snappy(),
        label = "calendar_day_fg"
    )

    Box(
        modifier = modifier
            .height(46.dp)
            .padding(2.dp),
        contentAlignment = Alignment.Center
    ) {
        val circleModifier = Modifier
            .size(42.dp)
            .clip(CircleShape)
            .background(containerColor)
            .then(
                if (isToday) {
                    Modifier.border(
                        width = 1.5.dp,
                        color = MaterialTheme.colorScheme.primary,
                        shape = CircleShape
                    )
                } else {
                    Modifier
                }
            )
            .clickable(onClick = onClick)

        Column(
            modifier = circleModifier,
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = dayNumber.toString(),
                style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                fontWeight = if (isSelected || isToday) FontWeight.Bold else FontWeight.Normal,
                color = textColor
            )
            if (dotColors.isNotEmpty()) {
                Spacer(modifier = Modifier.height(2.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    dotColors.forEach { dotColor ->
                        Box(
                            modifier = Modifier
                                .size(5.dp)
                                .clip(CircleShape)
                                .background(dotColor)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SelectedDateHeader(
    selectedDate: LocalDate,
    count: Int
) {
    val headerFormatter = remember {
        DateTimeFormatter.ofPattern("EEEE, MMM d", Locale.getDefault())
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = selectedDate.format(headerFormatter),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = when (count) {
                0 -> "No reminders"
                1 -> "1 reminder"
                else -> "$count reminders"
            },
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CalendarReminderCard(
    reminder: ReminderEntity,
    container: ChatContainerEntity?,
    darkTheme: Boolean,
    onToggleDone: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val haptics = LocalHapticFeedback.current
    val semanticColors = LocalExpressiveColors.current
    val isDone = reminder.status == ReminderStatus.DONE
    val containerName = container?.name ?: "Main"
    val containerIcon = container?.iconKey ?: "💬"
    val accentColor = accentColorForThemeKey(container?.themeKey ?: "COBALT", darkTheme)
    val barColor = if (isDone) semanticColors.success else accentColor

    Card(
        colors = CardDefaults.cardColors(
            containerColor = if (isDone) {
                MaterialTheme.colorScheme.surfaceContainerLow
            } else {
                MaterialTheme.colorScheme.surfaceContainer
            }
        ),
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(
            width = 1.dp,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.38f)
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min)
                .padding(start = 10.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .width(3.5.dp)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(4.dp))
                    .background(barColor)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Checkbox(
                checked = isDone,
                onCheckedChange = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onToggleDone()
                }
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = reminder.title,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontWeight = FontWeight.Medium,
                        textDecoration = if (isDone) TextDecoration.LineThrough else TextDecoration.None
                    ),
                    color = if (isDone) {
                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    }
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = formatReminderTime(reminder.triggerAtMs),
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.Bold,
                            fontFeatureSettings = "tnum"
                        ),
                        color = if (isDone) {
                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                        modifier = Modifier.align(Alignment.CenterVertically)
                    )
                    Surface(
                        color = accentColor.copy(alpha = 0.16f),
                        contentColor = accentColor,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.35f)),
                        modifier = Modifier.align(Alignment.CenterVertically)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = containerIcon,
                                style = MaterialTheme.typography.labelSmall
                            )
                            Text(
                                text = containerName,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    ReminderStatusBadges(
                        reminder = reminder,
                        showDoneBadge = false
                    )
                }
            }
            Spacer(modifier = Modifier.width(4.dp))
            IconButton(onClick = onEdit) {
                Icon(
                    imageVector = Icons.Rounded.Edit,
                    contentDescription = "Edit reminder",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(onClick = onDelete) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = "Delete reminder",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
