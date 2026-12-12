package com.reminderapp.data.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import com.reminderapp.data.entity.ReminderEntity
import com.reminderapp.data.entity.ReminderStatus
import kotlinx.coroutines.flow.Flow

@Dao
interface ReminderDao {
    @Query("SELECT * FROM reminders ORDER BY triggerAtMs ASC")
    fun observeAll(): Flow<List<ReminderEntity>>

    @Query("SELECT * FROM reminders ORDER BY triggerAtMs ASC")
    suspend fun getAllSnapshot(): List<ReminderEntity>

    @Query("SELECT * FROM reminders WHERE containerId = :containerId ORDER BY triggerAtMs ASC")
    fun observeByContainer(containerId: Long): Flow<List<ReminderEntity>>

    @Query("SELECT * FROM reminders WHERE status = :status ORDER BY triggerAtMs ASC")
    fun observeByStatus(status: ReminderStatus): Flow<List<ReminderEntity>>

    @Query("SELECT * FROM reminders WHERE status = :status ORDER BY triggerAtMs ASC")
    suspend fun getByStatus(status: ReminderStatus): List<ReminderEntity>

    @Query("SELECT * FROM reminders WHERE status != :doneStatus ORDER BY triggerAtMs ASC LIMIT :limit")
    suspend fun getUpcomingActive(
        limit: Int = 20,
        doneStatus: ReminderStatus = ReminderStatus.DONE
    ): List<ReminderEntity>

    @Query("SELECT * FROM reminders WHERE containerId = :containerId AND status != :doneStatus")
    suspend fun getActiveByContainer(
        containerId: Long,
        doneStatus: ReminderStatus = ReminderStatus.DONE
    ): List<ReminderEntity>

    @Query("SELECT * FROM reminders WHERE id = :id")
    suspend fun getById(id: Long): ReminderEntity?

    @Insert
    suspend fun insert(reminder: ReminderEntity): Long

    @Update
    suspend fun update(reminder: ReminderEntity)

    @Delete
    suspend fun delete(reminder: ReminderEntity)

    @Query("DELETE FROM reminders WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM reminders WHERE containerId = :containerId AND status != :doneStatus")
    suspend fun deleteActiveByContainer(
        containerId: Long,
        doneStatus: ReminderStatus = ReminderStatus.DONE
    )

    @Query("UPDATE reminders SET containerId = :targetContainerId WHERE containerId = :sourceContainerId")
    suspend fun reassignContainer(sourceContainerId: Long, targetContainerId: Long)
}
