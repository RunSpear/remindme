package com.reminderapp.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import com.reminderapp.data.dao.ChatMessageDao
import com.reminderapp.data.dao.ReminderDao
import com.reminderapp.data.dao.VipContactDao
import com.reminderapp.data.entity.ChatMessageEntity
import com.reminderapp.data.entity.MessageType
import com.reminderapp.data.entity.ParseStatus
import com.reminderapp.data.entity.ReminderEntity
import com.reminderapp.data.entity.ReminderSource
import com.reminderapp.data.entity.ReminderStatus
import com.reminderapp.data.entity.VipContactEntity

class Converters {
    @TypeConverter
    fun fromParseStatus(value: ParseStatus): String = value.name

    @TypeConverter
    fun toParseStatus(value: String): ParseStatus = ParseStatus.valueOf(value)

    @TypeConverter
    fun fromMessageType(value: MessageType): String = value.name

    @TypeConverter
    fun toMessageType(value: String): MessageType = MessageType.valueOf(value)

    @TypeConverter
    fun fromReminderStatus(value: ReminderStatus): String = value.name

    @TypeConverter
    fun toReminderStatus(value: String): ReminderStatus = ReminderStatus.valueOf(value)

    @TypeConverter
    fun fromReminderSource(value: ReminderSource): String = value.name

    @TypeConverter
    fun toReminderSource(value: String): ReminderSource = ReminderSource.valueOf(value)
}

@Database(
    entities = [
        ChatMessageEntity::class,
        ReminderEntity::class,
        VipContactEntity::class
    ],
    version = 1,
    exportSchema = false
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun chatMessageDao(): ChatMessageDao
    abstract fun reminderDao(): ReminderDao
    abstract fun vipContactDao(): VipContactDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "reminder_app.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
