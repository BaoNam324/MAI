package com.mai.agent.ai.api

import android.content.Context
import android.content.SharedPreferences

data class SavedProviderSettings(
    val activeProviderId: String = "gemini_api",
    val geminiApiKey: String = "",
    val geminiModel: String = ModelDefaults.GEMINI,
    val openAiBaseUrl: String = "https://api.openai.com/v1",
    val openAiApiKey: String = "",
    val openAiModel: String = ModelDefaults.OPENAI,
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
        geminiModel = ModelDefaults.gemini(prefs.getString("gemini_model", null).orEmpty()),
        openAiBaseUrl = prefs.getString("openai_base_url", "https://api.openai.com/v1") ?: "https://api.openai.com/v1",
        openAiApiKey = prefs.getString("openai_api_key", "") ?: "",
        openAiModel = ModelDefaults.openAi(
            prefs.getString("openai_model", null).orEmpty(),
            prefs.getString("openai_base_url", null) ?: "https://api.openai.com/v1",
        ),
        claudeApiKey = prefs.getString("claude_api_key", "") ?: "",
        claudeModel = ModelDefaults.claude(prefs.getString("claude_model", null).orEmpty()),
        localCacheEnabled = prefs.getBoolean("local_cache_enabled", true),
    )

    fun save(settings: SavedProviderSettings) {
        prefs.edit()
            .putString("active_provider_id", settings.activeProviderId)
            .putString("gemini_api_key", settings.geminiApiKey.trim())
            .putString("gemini_model", settings.geminiModel.trim().ifBlank { ModelDefaults.GEMINI })
            .putString("openai_base_url", settings.openAiBaseUrl.trim().ifBlank { "https://api.openai.com/v1" })
            .putString("openai_api_key", settings.openAiApiKey.trim())
            .putString("openai_model", settings.openAiModel.trim().ifBlank { ModelDefaults.OPENAI })
            .putString("claude_api_key", settings.claudeApiKey.trim())
            .putString("claude_model", settings.claudeModel.trim().ifBlank { ClaudeApiProvider.DEFAULT_MODEL })
            .putBoolean("local_cache_enabled", settings.localCacheEnabled)
            .apply()
    }
}
