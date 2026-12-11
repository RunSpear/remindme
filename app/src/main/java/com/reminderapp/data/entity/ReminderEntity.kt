package com.reminderapp.data.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "reminders")
data class ReminderEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String,
    val triggerAtMs: Long,
    val createdAtMs: Long,
    val status: ReminderStatus = ReminderStatus.PENDING,
    val isUrgentNag: Boolean = false,
    val rolloverCount: Int = 0,
    val source: ReminderSource = ReminderSource.CHAT,
    val containerId: Long = 1L
)
