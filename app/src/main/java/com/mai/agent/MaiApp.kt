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
import com.mai.agent.engine.AgentLoopCoordinator

class MaiApp : Application() {
    lateinit var providerPreferences: ProviderPreferences
        private set

    val providerRegistry: AiProviderRegistry = AiProviderRegistry()
    lateinit var coordinator: AgentLoopCoordinator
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

        coordinator = AgentLoopCoordinator(providerRegistry)
    }

    fun updateProviderSettings(updated: SavedProviderSettings) {
        currentSettings = updated
        providerPreferences.save(updated)
        providerRegistry.select(updated.activeProviderId)
    }
}
