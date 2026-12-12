package com.reminderapp.data

import android.content.Context
import android.content.SharedPreferences

class SettingsStore(context: Context) {
    private val prefs: SharedPreferences = context.applicationContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    var primaryEndpoint: AiEndpointConfig
        get() = AiEndpointConfig(
            baseUrl = prefs.getString(KEY_PRIMARY_BASE_URL, DEFAULT_PRIMARY_BASE_URL)
                ?: DEFAULT_PRIMARY_BASE_URL,
            apiKey = readSecret(KEY_PRIMARY_API_KEY),
            modelName = prefs.getString(KEY_PRIMARY_MODEL_NAME, DEFAULT_PRIMARY_MODEL)
                ?: DEFAULT_PRIMARY_MODEL
        )
        set(value) {
            prefs.edit()
                .putString(KEY_PRIMARY_BASE_URL, value.baseUrl)
                .putString(KEY_PRIMARY_API_KEY, KeystoreSecretBox.encrypt(value.apiKey))
                .putString(KEY_PRIMARY_MODEL_NAME, value.modelName)
                .apply()
        }

    var backupEndpoint: AiEndpointConfig
        get() = AiEndpointConfig(
            baseUrl = prefs.getString(KEY_BACKUP_BASE_URL, "") ?: "",
            apiKey = readSecret(KEY_BACKUP_API_KEY),
            modelName = prefs.getString(KEY_BACKUP_MODEL_NAME, "") ?: ""
        )
        set(value) {
            prefs.edit()
                .putString(KEY_BACKUP_BASE_URL, value.baseUrl)
                .putString(KEY_BACKUP_API_KEY, KeystoreSecretBox.encrypt(value.apiKey))
                .putString(KEY_BACKUP_MODEL_NAME, value.modelName)
                .apply()
        }

    private fun readSecret(key: String): String {
        val stored = prefs.getString(key, "") ?: ""
        if (stored.isBlank()) return ""
        val result = KeystoreSecretBox.decrypt(stored)
        if (result.needsMigration && result.value.isNotBlank()) {
            val encrypted = KeystoreSecretBox.encrypt(result.value)
            if (encrypted != stored && KeystoreSecretBox.isEncryptedPayload(encrypted)) {
                prefs.edit().putString(key, encrypted).apply()
            }
        }
        return result.value
    }

    var dailyCheckInEnabled: Boolean
        get() = prefs.getBoolean(KEY_DAILY_CHECKIN_ENABLED, DEFAULT_DAILY_CHECKIN_ENABLED)
        set(value) {
            prefs.edit().putBoolean(KEY_DAILY_CHECKIN_ENABLED, value).apply()
        }

    var dailyCheckInHour: Int
        get() = prefs.getInt(KEY_DAILY_CHECKIN_HOUR, DEFAULT_DAILY_CHECKIN_HOUR)
        set(value) {
            prefs.edit().putInt(KEY_DAILY_CHECKIN_HOUR, value).apply()
        }

    var dailyCheckInMinute: Int
        get() = prefs.getInt(KEY_DAILY_CHECKIN_MINUTE, DEFAULT_DAILY_CHECKIN_MINUTE)
        set(value) {
            prefs.edit().putInt(KEY_DAILY_CHECKIN_MINUTE, value).apply()
        }

    var appThemeKey: String
        get() = prefs.getString(KEY_APP_THEME_KEY, DEFAULT_APP_THEME_KEY)
            ?: DEFAULT_APP_THEME_KEY
        set(value) {
            prefs.edit().putString(KEY_APP_THEME_KEY, value).apply()
        }

    var appearanceMode: String
        get() = prefs.getString(KEY_APPEARANCE_MODE, DEFAULT_APPEARANCE_MODE)
            ?: DEFAULT_APPEARANCE_MODE
        set(value) {
            prefs.edit().putString(KEY_APPEARANCE_MODE, value).apply()
        }

    var lastContainerId: Long
        get() = prefs.getLong(KEY_LAST_CONTAINER_ID, AppDatabase.DEFAULT_CONTAINER_ID)
        set(value) {
            prefs.edit().putLong(KEY_LAST_CONTAINER_ID, value).apply()
        }

    var obsidianTreeUri: String
        get() = prefs.getString(KEY_OBSIDIAN_TREE_URI, "") ?: ""
        set(value) {
            prefs.edit().putString(KEY_OBSIDIAN_TREE_URI, value).apply()
        }

    var obsidianAutoSyncReminders: Boolean
        get() = prefs.getBoolean(KEY_OBSIDIAN_AUTO_SYNC, true)
        set(value) {
            prefs.edit().putBoolean(KEY_OBSIDIAN_AUTO_SYNC, value).apply()
        }

    var obsidianContextFileNames: Set<String>
        get() = prefs.getStringSet(KEY_OBSIDIAN_CONTEXT_FILES, emptySet())?.toSet() ?: emptySet()
        set(value) {
            prefs.edit().putStringSet(KEY_OBSIDIAN_CONTEXT_FILES, value.toSet()).apply()
        }

    companion object {
        const val DEFAULT_PRIMARY_BASE_URL = "https://api.groq.com/openai/v1"
        const val DEFAULT_PRIMARY_MODEL = "qwen/qwen3.8-27b"
        const val DEFAULT_APP_THEME_KEY = "COBALT"
        const val DEFAULT_APPEARANCE_MODE = "SYSTEM"

        private const val PREFS_NAME = "reminder_app_prefs"
        private const val KEY_PRIMARY_BASE_URL = "primary_base_url"
        private const val KEY_PRIMARY_API_KEY = "primary_api_key"
        private const val KEY_PRIMARY_MODEL_NAME = "primary_model_name"
        private const val KEY_BACKUP_BASE_URL = "backup_base_url"
        private const val KEY_BACKUP_API_KEY = "backup_api_key"
        private const val KEY_BACKUP_MODEL_NAME = "backup_model_name"
        private const val KEY_DAILY_CHECKIN_ENABLED = "daily_checkin_enabled"
        private const val KEY_DAILY_CHECKIN_HOUR = "daily_checkin_hour"
        private const val KEY_DAILY_CHECKIN_MINUTE = "daily_checkin_minute"
        private const val KEY_APP_THEME_KEY = "app_theme_key"
        private const val KEY_APPEARANCE_MODE = "appearance_mode"
        private const val KEY_LAST_CONTAINER_ID = "last_container_id"
        private const val KEY_OBSIDIAN_TREE_URI = "obsidian_tree_uri"
        private const val KEY_OBSIDIAN_AUTO_SYNC = "obsidian_auto_sync"
        private const val KEY_OBSIDIAN_CONTEXT_FILES = "obsidian_context_files"

        private const val DEFAULT_DAILY_CHECKIN_ENABLED = true
        private const val DEFAULT_DAILY_CHECKIN_HOUR = 21
        private const val DEFAULT_DAILY_CHECKIN_MINUTE = 0
    }
}
