package com.reminderapp.data.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "chat_containers")
data class ChatContainerEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val iconKey: String = "💬",
    val themeKey: String = "COBALT",
    val isDefault: Boolean = false,
    val createdAtMs: Long = System.currentTimeMillis()
)
