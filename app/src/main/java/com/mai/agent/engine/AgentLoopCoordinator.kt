package com.mai.agent.engine

import android.content.Context
import com.mai.agent.ai.AiProviderRegistry
import com.mai.agent.ai.AiRequest
import com.mai.agent.ai.AiStreamEvent
import com.mai.agent.ai.schema.ActionEnvelope
import com.mai.agent.ai.schema.EnvelopeStatus
import com.mai.agent.engine.accessibility.AgentAccessibilityService
import com.mai.agent.engine.vision.ScreenCaptureSession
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
 *
 * Vision Fallback (Phase 4): khi cây UI rỗng (Canvas/Game/WebView custom) hoặc
 * AI trả `need_vision`, MAI xin quyền MediaProjection 1 lần, chụp ảnh màn hình
 * (JPEG 80%, cạnh dài <= 1080px) và đính kèm vào lượt gọi kế tiếp. Projection
 * được giữ trong suốt lượt chạy, mỗi turn refresh ảnh mới, và luôn giải phóng
 * trong `finally` (kể cả khi dừng khẩn cấp).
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
            var visionBytes: ByteArray? = null
            var visionActive = false
            var visionRequests = 0
            try {
                var turn = 0
                while (turn < maxTurns) {
                    if (service.safetyGuardrail.isStopped()) {
                        _uiState.value = AgentRunUiState.Completed("Đã dừng khẩn cấp.")
                        return@launch
                    }
                    turn++

                    _uiState.value = AgentRunUiState.Working("Đang đọc màn hình & gọi ${provider.displayName}...", turn)
                    val compressed = service.captureCompressedTree()
                    val treeEmpty = compressed.snapshot.nodes.isEmpty()

                    // Vision đã bật → refresh ảnh mỗi turn (màn hình Canvas/Game thay đổi liên tục).
                    if (visionActive && ScreenCaptureSession.isReady) {
                        visionBytes = ScreenCaptureSession.capture()
                    }

                    // Cây UI rỗng trên Canvas/Game → tự động kích hoạt Vision ngay lập tức.
                    if (visionBytes == null && treeEmpty) {
                        if (visionRequests >= MAX_VISION_REQUESTS_PER_RUN) {
                            _uiState.value = AgentRunUiState.Failed(
                                "Màn hình không có cây UI chuẩn và MAI chưa được cấp quyền chụp màn hình.",
                            )
                            return@launch
                        }
                        visionRequests++
                        if (!ensureVision(service, provider.capabilities.supportsVision, turn)) {
                            return@launch
                        }
                        visionActive = true
                        visionBytes = ScreenCaptureSession.capture()
                    }

                    var envelope: ActionEnvelope? = null
                    var streamError: String? = null

                    provider.streamActions(
                        AiRequest(
                            userGoal = trimmed,
                            snapshot = compressed.snapshot,
                            historySummary = history.toList(),
                            screenshotJpegBytes = visionBytes,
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

                    var retryWithVision = false
                    when (plan.status) {
                        EnvelopeStatus.ASK_USER -> {
                            _uiState.value = AgentRunUiState.NeedsUser(plan.speak ?: plan.thought ?: "MAI cần bạn xác nhận thêm.")
                            return@launch
                        }
                        EnvelopeStatus.NEED_VISION -> {
                            if (visionBytes != null) {
                                // Đã gửi ảnh nhưng AI muốn nhìn lại — refresh frame rồi thử lại turn kế.
                                history.add("AI yêu cầu ảnh màn hình mới nhất")
                            } else {
                                if (visionRequests >= MAX_VISION_REQUESTS_PER_RUN) {
                                    _uiState.value = AgentRunUiState.NeedsUser(
                                        "Màn hình cần Vision nhưng MAI chưa được cấp quyền chụp màn hình.",
                                    )
                                    return@launch
                                }
                                visionRequests++
                                if (!ensureVision(service, provider.capabilities.supportsVision, turn)) {
                                    return@launch
                                }
                            }
                            visionActive = true
                            retryWithVision = true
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
                    if (retryWithVision) continue
                }
                _uiState.value = AgentRunUiState.Completed("Đã đạt giới hạn $maxTurns vòng lặp cho tác vụ này.")
            } catch (_: CancellationException) {
                _uiState.value = AgentRunUiState.Idle
            } catch (t: Throwable) {
                _uiState.value = AgentRunUiState.Failed("Lỗi thực thi: ${t.message}")
            } finally {
                // Luôn giải phóng MediaProjection + FGS sau mỗi lượt chạy.
                ScreenCaptureSession.stop()
            }
        }
    }

    /**
     * Xin quyền chụp màn hình 1 lần cho cả lượt chạy.
     * Trả về false (và tự đặt trạng thái) khi người dùng từ chối hoặc Provider không hỗ trợ Vision.
     */
    private suspend fun ensureVision(context: Context, providerSupportsVision: Boolean, turn: Int): Boolean {
        if (!providerSupportsVision) {
            _uiState.value = AgentRunUiState.NeedsUser(
                "Màn hình là Canvas/Game nhưng Provider hiện tại không hỗ trợ nhìn ảnh. Hãy đổi sang Gemini/Claude/OpenAI API.",
            )
            return false
        }
        _uiState.value = AgentRunUiState.Working("Màn hình cần Vision — đang xin quyền chụp màn hình...", turn)
        val granted = ScreenCaptureSession.requestProjection(context)
        if (!granted) {
            _uiState.value = AgentRunUiState.NeedsUser(
                "Hãy cấp quyền chia sẻ màn hình để MAI nhìn được Canvas/Game, rồi chạy lại lệnh.",
            )
            return false
        }
        return true
    }

    fun emergencyStop() {
        AgentAccessibilityService.current()?.safetyGuardrail?.triggerEmergencyStop()
        activeJob?.cancel()
        _uiState.value = AgentRunUiState.Completed("Đã dừng khẩn cấp.")
    }

    companion object {
        private const val MAX_VISION_REQUESTS_PER_RUN = 2
    }
}
