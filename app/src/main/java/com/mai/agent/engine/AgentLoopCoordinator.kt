package com.mai.agent.engine

import com.mai.agent.ai.AiProviderRegistry
import com.mai.agent.ai.AiRequest
import com.mai.agent.ai.AiStreamEvent
import com.mai.agent.ai.schema.ActionEnvelope
import com.mai.agent.ai.schema.EnvelopeStatus
import com.mai.agent.engine.accessibility.AgentAccessibilityService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface AgentRunUiState {
    data object Idle : AgentRunUiState
    data class Working(val statusText: String, val stepCount: Int) : AgentRunUiState
    data class Completed(val reply: String) : AgentRunUiState
    data class NeedsUser(val question: String) : AgentRunUiState
    data class Failed(val error: String) : AgentRunUiState
}

/**
 * Coordinates the autonomous Zero-ADB loop:
 * Capture Compressed UI Tree -> Stream AI Provider (Early Stream Abort)
 * -> Execute Batch with SafetyGuardrails -> Repeat until Done/Stopped.
 */
class AgentLoopCoordinator(
    private val providerRegistry: AiProviderRegistry,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var activeJob: Job? = null

    private val _uiState = MutableStateFlow<AgentRunUiState>(AgentRunUiState.Idle)
    val uiState: StateFlow<AgentRunUiState> = _uiState.asStateFlow()

    fun runGoal(goal: String, maxTurns: Int = 8) {
        val trimmed = goal.trim()
        if (trimmed.isBlank()) return

        activeJob?.cancel()
        val service = AgentAccessibilityService.current()
        if (service == null) {
            _uiState.value = AgentRunUiState.Failed("Hãy bật quyền Trợ năng (MAI Zero-ADB Engine) trước.")
            return
        }

        val provider = providerRegistry.activeProvider()
        if (provider == null) {
            _uiState.value = AgentRunUiState.Failed("Chưa có AI Provider nào được chọn.")
            return
        }

        service.safetyGuardrail.resetEmergencyStop()

        activeJob = scope.launch {
            val history = mutableListOf<String>()
            try {
                for (turn in 1..maxTurns) {
                    if (service.safetyGuardrail.isStopped()) {
                        _uiState.value = AgentRunUiState.Completed("Đã dừng khẩn cấp.")
                        return@launch
                    }

                    _uiState.value = AgentRunUiState.Working("Đang đọc màn hình & gọi ${provider.displayName}...", turn)
                    val compressed = service.captureCompressedTree()

                    var envelope: ActionEnvelope? = null
                    var streamError: String? = null

                    provider.streamActions(
                        AiRequest(
                            userGoal = trimmed,
                            snapshot = compressed.snapshot,
                            historySummary = history.toList(),
                        ),
                    ).collect { event ->
                        when (event) {
                            is AiStreamEvent.EnvelopeReady -> envelope = event.envelope
                            is AiStreamEvent.Failure -> streamError = event.message
                            is AiStreamEvent.TextDelta -> Unit
                        }
                    }

                    if (streamError != null) {
                        _uiState.value = AgentRunUiState.Failed(streamError!!)
                        return@launch
                    }

                    val plan = envelope ?: run {
                        _uiState.value = AgentRunUiState.Failed("AI không trả về hành động hợp lệ.")
                        return@launch
                    }

                    when (plan.status) {
                        EnvelopeStatus.ASK_USER -> {
                            _uiState.value = AgentRunUiState.NeedsUser(plan.speak ?: plan.thought ?: "MAI cần bạn xác nhận thêm.")
                            return@launch
                        }
                        EnvelopeStatus.NEED_VISION -> {
                            _uiState.value = AgentRunUiState.NeedsUser("Màn hình này không có cây UI chuẩn (Canvas/Game). Vision Fallback sẽ hỗ trợ ở Giai đoạn 4.")
                            return@launch
                        }
                        EnvelopeStatus.ERROR -> {
                            _uiState.value = AgentRunUiState.Failed(plan.speak ?: plan.thought ?: "AI báo lỗi không thể tiếp tục.")
                            return@launch
                        }
                        EnvelopeStatus.DONE, EnvelopeStatus.CONTINUE -> {
                            _uiState.value = AgentRunUiState.Working(plan.speak ?: "Đang thực thi ${plan.actions.size} bước...", turn)
                            val result = service.batchExecutor.executeBatch(plan, compressed)
                            if (result.abortedBySafety) {
                                _uiState.value = AgentRunUiState.Completed("Đã dừng theo yêu cầu an toàn.")
                                return@launch
                            }
                            if (result.failureMessage != null) {
                                history.add("Lỗi bước: ${result.failureMessage}")
                            } else {
                                history.add(plan.thought ?: "Hoàn thành ${result.completedSteps} bước")
                            }

                            if (plan.status == EnvelopeStatus.DONE || result.finishedSummary != null && plan.actions.any { it is com.mai.agent.ai.schema.DoneAction }) {
                                _uiState.value = AgentRunUiState.Completed(plan.speak ?: result.finishedSummary ?: "Đã xong.")
                                return@launch
                            }
                            delay(220L)
                        }
                    }
                }
                _uiState.value = AgentRunUiState.Completed("Đã đạt giới hạn $maxTurns vòng lặp cho tác vụ này.")
            } catch (_: CancellationException) {
                _uiState.value = AgentRunUiState.Idle
            } catch (t: Throwable) {
                _uiState.value = AgentRunUiState.Failed("Lỗi thực thi: ${t.message}")
            }
        }
    }

    fun emergencyStop() {
        AgentAccessibilityService.current()?.safetyGuardrail?.triggerEmergencyStop()
        activeJob?.cancel()
        _uiState.value = AgentRunUiState.Completed("Đã dừng khẩn cấp.")
    }
}
