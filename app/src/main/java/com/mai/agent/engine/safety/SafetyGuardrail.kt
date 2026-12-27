package com.mai.agent.engine.safety

import com.mai.agent.ai.schema.ActionEnvelope
import com.mai.agent.ai.schema.AgentAction
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.atomic.AtomicBoolean

data class PendingConfirmation(
    val title: String,
    val reason: String,
    val actionSummary: String,
)

/**
 * Enforces MAI's non-negotiable Safety Guardrails:
 * 1) Instant Emergency Stop (overlay button, hardware key, or user touch).
 * 2) Explicit user confirmation before high-risk/sensitive actions execute.
 */
class SafetyGuardrail(
    private val confirmationTimeoutMs: Long = DEFAULT_CONFIRMATION_TIMEOUT_MS,
) {
    private val stoppedFlag = AtomicBoolean(false)
    private val _emergencyStopped = MutableStateFlow(false)
    val emergencyStopped: StateFlow<Boolean> = _emergencyStopped.asStateFlow()

    private val _pendingConfirmation = MutableStateFlow<PendingConfirmation?>(null)
    val pendingConfirmation: StateFlow<PendingConfirmation?> = _pendingConfirmation.asStateFlow()

    @Volatile
    private var activeDeferred: CompletableDeferred<Boolean>? = null

    fun resetEmergencyStop() {
        stoppedFlag.set(false)
        _emergencyStopped.value = false
    }

    fun triggerEmergencyStop() {
        stoppedFlag.set(true)
        _emergencyStopped.value = true
        activeDeferred?.complete(false)
        activeDeferred = null
        _pendingConfirmation.value = null
    }

    fun isStopped(): Boolean = stoppedFlag.get()

    suspend fun approveIfNeeded(
        envelope: ActionEnvelope,
        action: AgentAction,
        currentPackage: String,
        targetNodeLabel: String = "",
    ): Boolean {
        if (isStopped()) return false
        val assessment = SensitiveActionDetector.assess(
            envelope = envelope,
            action = action,
            currentPackage = currentPackage,
            targetNodeLabel = targetNodeLabel,
        )
        if (!assessment.requiresConfirmation) return true

        val deferred = CompletableDeferred<Boolean>()
        activeDeferred = deferred
        _pendingConfirmation.value = PendingConfirmation(
            title = "Xác nhận thao tác nhạy cảm",
            reason = assessment.reason,
            actionSummary = targetNodeLabel.ifBlank { action::class.simpleName.orEmpty() },
        )

        return try {
            // Fail-closed: không ai trả lời trong thời hạn thì coi như từ chối.
            val answer = withTimeoutOrNull(confirmationTimeoutMs) { deferred.await() }
            answer == true && !isStopped()
        } finally {
            _pendingConfirmation.value = null
            if (activeDeferred === deferred) activeDeferred = null
        }
    }

    fun resolveConfirmation(approved: Boolean) {
        activeDeferred?.complete(approved)
        activeDeferred = null
        _pendingConfirmation.value = null
    }

    companion object {
        const val DEFAULT_CONFIRMATION_TIMEOUT_MS = 60_000L
    }
}
