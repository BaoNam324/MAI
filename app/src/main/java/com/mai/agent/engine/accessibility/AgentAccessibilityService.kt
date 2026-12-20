package com.mai.agent.engine.accessibility

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Phase 1 stub for MAI Zero-ADB Accessibility Engine.
 * Track 2A (see PLAN.md) will attach UiTreeCompressor, EventDrivenWaiter,
 * ActionBatchExecutor, and hardware key triggers here.
 */
class AgentAccessibilityService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        _isConnected.value = true
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Implemented in Phase 2 (EventDrivenWaiter + UiTreeCompressor)
    }

    override fun onInterrupt() {
        // Handled in Phase 2 SafetyGuardrail
    }

    override fun onDestroy() {
        _isConnected.value = false
        super.onDestroy()
    }

    companion object {
        private val _isConnected = MutableStateFlow(false)
        val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()
    }
}
