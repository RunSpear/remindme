package com.reminderapp.data

data class AiEndpointConfig(
    val baseUrl: String,
    val apiKey: String,
    val modelName: String
) {
    val normalizedBaseUrl: String
        get() = baseUrl.trim().trimEnd('/')

    val isConfigured: Boolean
        get() = normalizedBaseUrl.isNotBlank() &&
            apiKey.trim().isNotBlank() &&
            modelName.trim().isNotBlank()
}
