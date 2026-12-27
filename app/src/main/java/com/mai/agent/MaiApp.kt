package com.mai.agent

import android.app.Application
import com.mai.agent.ai.AiProviderRegistry
import com.mai.agent.ai.api.ClaudeApiProvider
import com.mai.agent.ai.api.GeminiApiProvider
import com.mai.agent.ai.api.OpenAiCompatibleProvider
import com.mai.agent.ai.api.ProviderPreferences
import com.mai.agent.ai.api.SavedProviderSettings
import com.mai.agent.ai.web.WebProviderTarget
import com.mai.agent.ai.web.WebSessionBridge
import com.mai.agent.data.LocalActionCache
import com.mai.agent.data.LocalCacheControl
import com.mai.agent.data.MaiDatabase
import com.mai.agent.engine.AgentLoopCoordinator
import com.mai.agent.engine.accessibility.AgentAccessibilityService
import com.mai.agent.voice.SavedVoiceSettings
import com.mai.agent.voice.VoicePreferences
import com.mai.agent.voice.VoiceSessionController

class MaiApp : Application() {
    lateinit var providerPreferences: ProviderPreferences
        private set

    val providerRegistry: AiProviderRegistry = AiProviderRegistry()
    lateinit var coordinator: AgentLoopCoordinator
        private set

    lateinit var localCacheControl: LocalCacheControl
        private set

    lateinit var voicePreferences: VoicePreferences
        private set
    lateinit var voice: VoiceSessionController
        private set

    @Volatile
    var currentSettings: SavedProviderSettings = SavedProviderSettings()
        private set

    override fun onCreate() {
        super.onCreate()
        providerPreferences = ProviderPreferences(this)
        currentSettings = providerPreferences.load()

        providerRegistry.register(GeminiApiProvider(settingsProvider = { currentSettings }))
        providerRegistry.register(OpenAiCompatibleProvider(settingsProvider = { currentSettings }))
        providerRegistry.register(
            ClaudeApiProvider(
                apiKeyProvider = { currentSettings.claudeApiKey },
                modelProvider = { currentSettings.claudeModel },
            ),
        )
        providerRegistry.register(WebSessionBridge(this, WebProviderTarget.GEMINI_WEB))
        providerRegistry.register(WebSessionBridge(this, WebProviderTarget.CHATGPT_WEB))
        providerRegistry.select(currentSettings.activeProviderId)

        // Local Action Cache (Phase 4): 1 file Room duy nhất, khởi tạo lười,
        // mọi truy vấn chạy trên luồng nền (trong Dispatchers.Default của vòng lặp).
        val actionCache = LocalActionCache(MaiDatabase.get(this).actionCacheDao())
        localCacheControl = LocalCacheControl(actionCache)
        coordinator = AgentLoopCoordinator(
            providerRegistry = providerRegistry,
            actionCache = actionCache,
            isCacheEnabled = { currentSettings.localCacheEnabled },
        )

        voicePreferences = VoicePreferences(this)
        voice = VoiceSessionController(this, coordinator, voicePreferences)
    }

    fun updateProviderSettings(updated: SavedProviderSettings) {
        currentSettings = updated
        providerPreferences.save(updated)
        providerRegistry.select(updated.activeProviderId)
    }

    fun updateVoiceSettings(updated: SavedVoiceSettings) {
        voicePreferences.save(updated)
        voice.reloadPreferences()
        AgentAccessibilityService.current()?.overlayController?.reloadPreferences()
    }
}
