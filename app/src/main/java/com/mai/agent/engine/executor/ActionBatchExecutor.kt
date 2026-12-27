package com.mai.agent.engine.executor

import android.accessibilityservice.AccessibilityService
import com.mai.agent.ai.schema.ActionEnvelope
import com.mai.agent.ai.schema.AgentAction
import com.mai.agent.ai.schema.ClickNodeAction
import com.mai.agent.ai.schema.DoneAction
import com.mai.agent.ai.schema.GlobalAction
import com.mai.agent.ai.schema.IntentAction
import com.mai.agent.ai.schema.ScrollNodeAction
import com.mai.agent.ai.schema.SetTextAction
import com.mai.agent.ai.schema.SwipeXyAction
import com.mai.agent.ai.schema.SystemControlAction
import com.mai.agent.ai.schema.TapXyAction
import com.mai.agent.ai.schema.WebhookAction
import com.mai.agent.engine.accessibility.CompressedTreeSnapshot
import com.mai.agent.engine.accessibility.EventDrivenWaiter
import com.mai.agent.engine.safety.SafetyGuardrail
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class BatchExecutionResult(
    val completedSteps: Int,
    val totalSteps: Int,
    val abortedBySafety: Boolean = false,
    val finishedSummary: String? = null,
    val failureMessage: String? = null,
)

private enum class StepResult { OK, FAILED, BLOCKED }

sealed interface EngineExecutionState {
    data object Idle : EngineExecutionState
    data class Running(val stepLabel: String, val stepIndex: Int, val totalSteps: Int) : EngineExecutionState
    data class Done(val summary: String) : EngineExecutionState
    data object EmergencyStopped : EngineExecutionState
    data class Error(val message: String) : EngineExecutionState
}

/**
 * Executes a batch of 1-8 AgentActions sequentially with:
 * - SafetyGuardrail emergency-stop & confirmation checks
 * - Priority cascade (Intent/System -> DirectNode -> Explicit/Auto Gesture Fallback)
 * - Event-driven settling between steps
 */
class ActionBatchExecutor(
    private val service: AccessibilityService,
    private val directNodeExecutor: DirectNodeExecutor,
    private val intentShortcutExecutor: IntentShortcutExecutor,
    private val gestureFallbackExecutor: GestureFallbackExecutor,
    private val eventDrivenWaiter: EventDrivenWaiter,
    private val safetyGuardrail: SafetyGuardrail,
) {
    private val _state = MutableStateFlow<EngineExecutionState>(EngineExecutionState.Idle)
    val state: StateFlow<EngineExecutionState> = _state.asStateFlow()

    suspend fun executeBatch(
        envelope: ActionEnvelope,
        tree: CompressedTreeSnapshot,
    ): BatchExecutionResult {
        val actions = envelope.actions
        if (actions.isEmpty()) {
            val doneMsg = envelope.speak ?: envelope.thought ?: "Hoàn tất."
            _state.value = EngineExecutionState.Done(doneMsg)
            return BatchExecutionResult(0, 0, finishedSummary = doneMsg)
        }

        var completed = 0
        for ((index, action) in actions.withIndex()) {
            // Lượt chạy bị hủy (lệnh mới / dừng khẩn cấp) thì không chạy thêm bước nào.
            currentCoroutineContext().ensureActive()
            if (safetyGuardrail.isStopped()) {
                _state.value = EngineExecutionState.EmergencyStopped
                return BatchExecutionResult(completed, actions.size, abortedBySafety = true)
            }

            val targetLabel = resolveLabel(action, tree)
            if (!approve(envelope, action, tree, targetLabel)) {
                _state.value = EngineExecutionState.EmergencyStopped
                return BatchExecutionResult(completed, actions.size, abortedBySafety = true)
            }

            val label = describeAction(action, targetLabel)
            _state.value = EngineExecutionState.Running(label, index + 1, actions.size)

            if (action is DoneAction) {
                completed++
                _state.value = EngineExecutionState.Done(action.summary)
                return BatchExecutionResult(completed, actions.size, finishedSummary = action.summary)
            }

            val stepResult = executeSingleWithFallback(envelope, action, tree)
            if (stepResult == StepResult.BLOCKED) {
                _state.value = EngineExecutionState.EmergencyStopped
                return BatchExecutionResult(completed, actions.size, abortedBySafety = true)
            }
            if (stepResult == StepResult.FAILED) {
                val msg = "Không thể thực hiện bước ${index + 1}: $label"
                _state.value = EngineExecutionState.Error(msg)
                return BatchExecutionResult(completed, actions.size, failureMessage = msg)
            }
            completed++

            if (index < actions.lastIndex) {
                eventDrivenWaiter.awaitSettled(action.wait, action.timeoutMs)
            }
        }

        val summary = envelope.speak ?: "Đã hoàn thành $completed bước."
        _state.value = EngineExecutionState.Done(summary)
        return BatchExecutionResult(completed, actions.size, finishedSummary = summary)
    }

    private suspend fun approve(
        envelope: ActionEnvelope,
        action: AgentAction,
        tree: CompressedTreeSnapshot,
        targetLabel: String,
    ): Boolean {
        // Xét cả app lúc chụp cây lẫn app đang mở THẬT (bước trước có thể đã mở app ngân hàng).
        val livePackage = service.rootInActiveWindow?.packageName?.toString()
        return safetyGuardrail.approveIfNeeded(
            envelope = envelope,
            action = action,
            currentPackage = listOfNotNull(tree.snapshot.packageName, livePackage).distinct().joinToString(" "),
            targetNodeLabel = targetLabel,
        )
    }

    private suspend fun executeSingleWithFallback(
        envelope: ActionEnvelope,
        action: AgentAction,
        tree: CompressedTreeSnapshot,
    ): StepResult {
        if (executeSingle(action, tree)) return StepResult.OK

        // 1) Explicit AI-provided fallback — cũng phải qua SafetyGuardrail như hành động chính.
        action.fallback?.let { fb ->
            if (!approve(envelope, fb, tree, resolveLabel(fb, tree))) return StepResult.BLOCKED
            if (executeSingle(fb, tree)) return StepResult.OK
        }

        // 2) Automatic coordinate fallback when DirectNode click fails
        if (action is ClickNodeAction) {
            val ref = tree.nodeRefs[action.nodeId]
            if (ref != null) {
                val tapped = gestureFallbackExecutor.tap(ref.centerXNorm, ref.centerYNorm)
                return if (tapped) StepResult.OK else StepResult.FAILED
            }
        }
        return StepResult.FAILED
    }

    private suspend fun executeSingle(
        action: AgentAction,
        tree: CompressedTreeSnapshot,
    ): Boolean = when (action) {
        is IntentAction -> intentShortcutExecutor.executeIntent(action)
        is SystemControlAction -> intentShortcutExecutor.executeSystemControl(action)
        is ClickNodeAction -> directNodeExecutor.click(action, tree.nodeRefs[action.nodeId])
        is SetTextAction -> directNodeExecutor.setText(action, tree.nodeRefs[action.nodeId])
        is ScrollNodeAction -> {
            val targetRef = action.nodeId?.let { tree.nodeRefs[it] }
                ?: tree.nodeRefs.values.firstOrNull { it.nodeInfo.isScrollable }
            directNodeExecutor.scroll(action, targetRef) || swipeFallbackForScroll(action.dir)
        }
        is TapXyAction -> gestureFallbackExecutor.tap(action.x, action.y, action.durationMs)
        is SwipeXyAction -> gestureFallbackExecutor.swipe(action.x1, action.y1, action.x2, action.y2, action.durationMs)
        is GlobalAction -> performGlobal(action.name)
        is WebhookAction -> false // Handled in Phase 4 with explicit domain whitelist
        is DoneAction -> true
    }

    private suspend fun swipeFallbackForScroll(dir: String): Boolean = when (dir.lowercase()) {
        "up" -> gestureFallbackExecutor.swipe(500, 300, 500, 750)
        "left" -> gestureFallbackExecutor.swipe(250, 500, 800, 500)
        "right" -> gestureFallbackExecutor.swipe(800, 500, 250, 500)
        else -> gestureFallbackExecutor.swipe(500, 750, 500, 280)
    }

    private fun performGlobal(name: String): Boolean {
        val code = when (name.lowercase()) {
            "back" -> AccessibilityService.GLOBAL_ACTION_BACK
            "home" -> AccessibilityService.GLOBAL_ACTION_HOME
            "recents" -> AccessibilityService.GLOBAL_ACTION_RECENTS
            "notifications" -> AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS
            "quick_settings" -> AccessibilityService.GLOBAL_ACTION_QUICK_SETTINGS
            "lock", "lock_screen" -> {
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
                    AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN
                } else {
                    return false
                }
            }
            else -> return false
        }
        return service.performGlobalAction(code)
    }

    private fun resolveLabel(action: AgentAction, tree: CompressedTreeSnapshot): String = when (action) {
        is ClickNodeAction -> tree.nodeRefs[action.nodeId]?.label.orEmpty()
        is SetTextAction -> tree.nodeRefs[action.nodeId]?.label.orEmpty()
        is IntentAction -> "${action.action} ${action.target.orEmpty()}".trim()
        is TapXyAction -> labelAt(action.x, action.y, tree)
        is SwipeXyAction -> labelAt(action.x1, action.y1, tree)
        else -> ""
    }

    /** Nhãn của node nhỏ nhất nằm dưới điểm chạm, để từ khóa nhạy cảm vẫn áp dụng cho tap_xy. */
    private fun labelAt(xNorm: Int, yNorm: Int, tree: CompressedTreeSnapshot): String {
        val (px, py) = gestureFallbackExecutor.toScreenPx(xNorm, yNorm)
        return tree.nodeRefs.values
            .filter { it.label.isNotBlank() && it.bounds.contains(px, py) }
            .minByOrNull { it.bounds.width().toLong() * it.bounds.height() }
            ?.label.orEmpty()
    }

    private fun describeAction(action: AgentAction, targetLabel: String): String = when (action) {
        is IntentAction -> "Mở nhanh ${action.target ?: action.action}"
        is ClickNodeAction -> "Chạm ${targetLabel.ifBlank { "[${action.nodeId}]" }}"
        is SetTextAction -> "Nhập \"${action.text.take(24)}\""
        is ScrollNodeAction -> "Cuộn ${action.dir}"
        is TapXyAction -> "Chạm tọa độ (${action.x}, ${action.y})"
        is SwipeXyAction -> "Vuốt màn hình"
        is GlobalAction -> "Hệ thống: ${action.name}"
        is SystemControlAction -> "Điều khiển: ${action.cmd}"
        is WebhookAction -> "Webhook"
        is DoneAction -> action.summary
    }
}
