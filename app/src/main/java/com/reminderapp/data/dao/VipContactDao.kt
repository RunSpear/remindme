package com.reminderapp.data.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import com.reminderapp.data.entity.VipContactEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface VipContactDao {
    @Query("SELECT * FROM vip_contacts ORDER BY contactName ASC")
    fun observeAll(): Flow<List<VipContactEntity>>

    @Query("SELECT * FROM vip_contacts WHERE isEnabled = 1")
    suspend fun getEnabled(): List<VipContactEntity>

    @Insert
    suspend fun insert(contact: VipContactEntity): Long

    @Update
    suspend fun update(contact: VipContactEntity)

    @Delete
    suspend fun delete(contact: VipContactEntity)
}
