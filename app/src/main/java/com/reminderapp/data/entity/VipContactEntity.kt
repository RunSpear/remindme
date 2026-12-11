package com.reminderapp.data.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "vip_contacts")
data class VipContactEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val contactName: String,
    val delayMinutes: Int = 30,
    val isEnabled: Boolean = true
)
