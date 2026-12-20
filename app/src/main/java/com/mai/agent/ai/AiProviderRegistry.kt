package com.mai.agent.ai

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class AiProviderRegistry {
    private val _providers = MutableStateFlow<List<AiProvider>>(emptyList())
    val providers: StateFlow<List<AiProvider>> = _providers.asStateFlow()

    private val _activeProviderId = MutableStateFlow<String?>(null)
    val activeProviderId: StateFlow<String?> = _activeProviderId.asStateFlow()

    fun register(provider: AiProvider) {
        val updated = _providers.value.filterNot { it.id == provider.id } + provider
        _providers.value = updated
        if (_activeProviderId.value == null) {
            _activeProviderId.value = provider.id
        }
    }

    fun select(providerId: String): Boolean {
        if (_providers.value.none { it.id == providerId }) return false
        _activeProviderId.value = providerId
        return true
    }

    fun activeProvider(): AiProvider? {
        val currentId = _activeProviderId.value ?: return _providers.value.firstOrNull()
        return _providers.value.firstOrNull { it.id == currentId }
    }
}
