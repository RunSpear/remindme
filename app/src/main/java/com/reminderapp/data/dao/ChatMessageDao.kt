package com.reminderapp.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import com.reminderapp.data.entity.ChatMessageEntity
import com.reminderapp.data.entity.ParseStatus
import kotlinx.coroutines.flow.Flow

@Dao
interface ChatMessageDao {
    @Query("SELECT * FROM chat_messages ORDER BY timestampMs ASC, id ASC")
    fun observeAll(): Flow<List<ChatMessageEntity>>

    @Query("SELECT * FROM chat_messages WHERE containerId = :containerId ORDER BY timestampMs ASC, id ASC")
    fun observeByContainer(containerId: Long): Flow<List<ChatMessageEntity>>

    @Query("SELECT * FROM chat_messages WHERE containerId = :containerId ORDER BY timestampMs DESC, id DESC LIMIT :limit")
    suspend fun getRecentByContainer(containerId: Long, limit: Int = 6): List<ChatMessageEntity>

    @Insert
    suspend fun insert(message: ChatMessageEntity): Long

    @Update
    suspend fun update(message: ChatMessageEntity)

    @Query("SELECT * FROM chat_messages WHERE id = :id")
    suspend fun getById(id: Long): ChatMessageEntity?

    @Query("SELECT * FROM chat_messages WHERE parseStatus = :status ORDER BY timestampMs ASC")
    suspend fun getByParseStatus(status: ParseStatus): List<ChatMessageEntity>

    @Query("DELETE FROM chat_messages WHERE linkedReminderId = :reminderId")
    suspend fun deleteByLinkedReminderId(reminderId: Long)

    @Query("SELECT * FROM chat_messages WHERE linkedReminderId = :reminderId LIMIT 1")
    suspend fun getByLinkedReminderId(reminderId: Long): ChatMessageEntity?

    @Query("DELETE FROM chat_messages WHERE containerId = :containerId")
    suspend fun deleteByContainer(containerId: Long)

    @Query("UPDATE chat_messages SET containerId = :targetContainerId WHERE containerId = :sourceContainerId")
    suspend fun reassignContainer(sourceContainerId: Long, targetContainerId: Long)
}
