package com.reminderapp.data

import android.content.Context
import android.content.SharedPreferences

class SettingsStore(context: Context) {
    private val prefs: SharedPreferences = context.applicationContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    var apiKey: String
        get() = prefs.getString(KEY_API_KEY, DEFAULT_API_KEY) ?: DEFAULT_API_KEY
        set(value) {
            prefs.edit().putString(KEY_API_KEY, value).apply()
        }

    var modelName: String
        get() = prefs.getString(KEY_MODEL_NAME, DEFAULT_MODEL_NAME) ?: DEFAULT_MODEL_NAME
        set(value) {
            prefs.edit().putString(KEY_MODEL_NAME, value).apply()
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

    companion object {
        private const val PREFS_NAME = "reminder_app_prefs"
        private const val KEY_API_KEY = "api_key"
        private const val KEY_MODEL_NAME = "model_name"
        private const val KEY_DAILY_CHECKIN_ENABLED = "daily_checkin_enabled"
        private const val KEY_DAILY_CHECKIN_HOUR = "daily_checkin_hour"
        private const val KEY_DAILY_CHECKIN_MINUTE = "daily_checkin_minute"

        private const val DEFAULT_API_KEY = ""
        private const val DEFAULT_MODEL_NAME = "gemini-2.5-flash-lite"
        private const val DEFAULT_DAILY_CHECKIN_ENABLED = true
        private const val DEFAULT_DAILY_CHECKIN_HOUR = 21
        private const val DEFAULT_DAILY_CHECKIN_MINUTE = 0
    }
}
