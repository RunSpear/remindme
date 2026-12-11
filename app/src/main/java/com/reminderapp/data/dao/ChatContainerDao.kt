package com.reminderapp.data.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import com.reminderapp.data.entity.ChatContainerEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ChatContainerDao {
    @Query("SELECT * FROM chat_containers ORDER BY isDefault DESC, createdAtMs ASC, id ASC")
    fun observeAll(): Flow<List<ChatContainerEntity>>

    @Query("SELECT * FROM chat_containers ORDER BY isDefault DESC, createdAtMs ASC, id ASC")
    suspend fun getAll(): List<ChatContainerEntity>

    @Query("SELECT * FROM chat_containers WHERE id = :id")
    suspend fun getById(id: Long): ChatContainerEntity?

    @Query("SELECT * FROM chat_containers WHERE isDefault = 1 LIMIT 1")
    suspend fun getDefault(): ChatContainerEntity?

    @Query("SELECT COUNT(*) FROM chat_containers")
    suspend fun count(): Int

    @Insert
    suspend fun insert(container: ChatContainerEntity): Long

    @Update
    suspend fun update(container: ChatContainerEntity)

    @Delete
    suspend fun delete(container: ChatContainerEntity)
}
