package com.mai.agent.ai.api

import android.content.Context
import android.content.SharedPreferences

data class SavedProviderSettings(
    val activeProviderId: String = "gemini_api",
    val geminiApiKey: String = "",
    val geminiModel: String = "gemini-2.5-flash",
    val openAiBaseUrl: String = "https://api.openai.com/v1",
    val openAiApiKey: String = "",
    val openAiModel: String = "gpt-4o-mini",
    val claudeApiKey: String = "",
    val claudeModel: String = ClaudeApiProvider.DEFAULT_MODEL,
    /** Local Action Cache: chạy lại lệnh quen thuộc ngay trên máy, không gọi AI. */
    val localCacheEnabled: Boolean = true,
)

class ProviderPreferences(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("mai_provider_prefs", Context.MODE_PRIVATE)

    fun load(): SavedProviderSettings = SavedProviderSettings(
        activeProviderId = prefs.getString("active_provider_id", "gemini_api") ?: "gemini_api",
        geminiApiKey = prefs.getString("gemini_api_key", "") ?: "",
        geminiModel = prefs.getString("gemini_model", "gemini-2.5-flash") ?: "gemini-2.5-flash",
        openAiBaseUrl = prefs.getString("openai_base_url", "https://api.openai.com/v1") ?: "https://api.openai.com/v1",
        openAiApiKey = prefs.getString("openai_api_key", "") ?: "",
        openAiModel = prefs.getString("openai_model", "gpt-4o-mini") ?: "gpt-4o-mini",
        claudeApiKey = prefs.getString("claude_api_key", "") ?: "",
        claudeModel = prefs.getString("claude_model", ClaudeApiProvider.DEFAULT_MODEL) ?: ClaudeApiProvider.DEFAULT_MODEL,
        localCacheEnabled = prefs.getBoolean("local_cache_enabled", true),
    )

    fun save(settings: SavedProviderSettings) {
        prefs.edit()
            .putString("active_provider_id", settings.activeProviderId)
            .putString("gemini_api_key", settings.geminiApiKey.trim())
            .putString("gemini_model", settings.geminiModel.trim().ifBlank { "gemini-2.5-flash" })
            .putString("openai_base_url", settings.openAiBaseUrl.trim().ifBlank { "https://api.openai.com/v1" })
            .putString("openai_api_key", settings.openAiApiKey.trim())
            .putString("openai_model", settings.openAiModel.trim().ifBlank { "gpt-4o-mini" })
            .putString("claude_api_key", settings.claudeApiKey.trim())
            .putString("claude_model", settings.claudeModel.trim().ifBlank { ClaudeApiProvider.DEFAULT_MODEL })
            .putBoolean("local_cache_enabled", settings.localCacheEnabled)
            .apply()
    }
}
