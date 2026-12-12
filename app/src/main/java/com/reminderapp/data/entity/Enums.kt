package com.reminderapp.data.entity

enum class ParseStatus {
    PARSED,
    PENDING_PARSE,
    FAILED
}

enum class MessageType {
    USER_INPUT,
    BOT_CONFIRMATION,
    BOT_QUEUED,
    BREAKDOWN_PROPOSAL,
    BOT_CHAT,
    BOT_LIST,
    BOT_ALARM
}

enum class ReminderStatus {
    PENDING,
    DONE,
    SNOOZED
}

enum class ReminderSource {
    CHAT,
    SHARE_SHEET,
    QUICK_TILE,
    VIP_WATCH,
    CHECKIN,
    BREAKDOWN
}
