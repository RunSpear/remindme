package com.reminderapp.data.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "chat_messages")
data class ChatMessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val text: String,
    val isFromUser: Boolean,
    val timestampMs: Long,
    val linkedReminderId: Long? = null,
    val parseStatus: ParseStatus = ParseStatus.PARSED,
    val messageType: MessageType = MessageType.USER_INPUT,
    val containerId: Long = 1L,
    val sourceLabel: String? = null
)
