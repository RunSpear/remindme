package com.reminderapp.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.reminderapp.data.dao.ChatContainerDao
import com.reminderapp.data.dao.ChatMessageDao
import com.reminderapp.data.dao.ReminderDao
import com.reminderapp.data.dao.VipContactDao
import com.reminderapp.data.entity.ChatContainerEntity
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
        VipContactEntity::class,
        ChatContainerEntity::class
    ],
    version = 3,
    exportSchema = false
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun chatMessageDao(): ChatMessageDao
    abstract fun reminderDao(): ReminderDao
    abstract fun vipContactDao(): VipContactDao
    abstract fun chatContainerDao(): ChatContainerDao

    companion object {
        const val DEFAULT_CONTAINER_ID = 1L

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `chat_containers` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `name` TEXT NOT NULL,
                        `iconKey` TEXT NOT NULL,
                        `themeKey` TEXT NOT NULL,
                        `isDefault` INTEGER NOT NULL,
                        `createdAtMs` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT OR IGNORE INTO `chat_containers`
                        (`id`, `name`, `iconKey`, `themeKey`, `isDefault`, `createdAtMs`)
                    VALUES (1, 'Main', '💬', 'COBALT', 1, ${System.currentTimeMillis()})
                    """.trimIndent()
                )
                db.execSQL(
                    "ALTER TABLE `chat_messages` ADD COLUMN `containerId` INTEGER NOT NULL DEFAULT 1"
                )
                db.execSQL(
                    "ALTER TABLE `reminders` ADD COLUMN `containerId` INTEGER NOT NULL DEFAULT 1"
                )
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE `chat_messages` ADD COLUMN `sourceLabel` TEXT"
                )
            }
        }

        private val DEFAULT_CONTAINER_CALLBACK = object : Callback() {
            override fun onCreate(db: SupportSQLiteDatabase) {
                super.onCreate(db)
                db.execSQL(
                    """
                    INSERT OR IGNORE INTO `chat_containers`
                        (`id`, `name`, `iconKey`, `themeKey`, `isDefault`, `createdAtMs`)
                    VALUES (1, 'Main', '💬', 'COBALT', 1, ${System.currentTimeMillis()})
                    """.trimIndent()
                )
            }

            override fun onOpen(db: SupportSQLiteDatabase) {
                super.onOpen(db)
                db.execSQL(
                    """
                    INSERT INTO `chat_containers`
                        (`id`, `name`, `iconKey`, `themeKey`, `isDefault`, `createdAtMs`)
                    SELECT 1, 'Main', '💬', 'COBALT', 1, ${System.currentTimeMillis()}
                    WHERE NOT EXISTS (SELECT 1 FROM `chat_containers`)
                    """.trimIndent()
                )
            }
        }

        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "reminder_app.db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                    .addCallback(DEFAULT_CONTAINER_CALLBACK)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
