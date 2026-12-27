package com.mai.agent.engine

import android.content.Context
import com.mai.agent.ai.AiProviderRegistry
import com.mai.agent.ai.AiRequest
import com.mai.agent.ai.AiStreamEvent
import com.mai.agent.ai.schema.ActionEnvelope
import com.mai.agent.ai.schema.BatchOutcome
import com.mai.agent.ai.schema.CacheCandidate
import com.mai.agent.ai.schema.EnvelopeStatus
import com.mai.agent.ai.schema.PlanFollowUp
import com.mai.agent.ai.schema.decidePlanFollowUp
import com.mai.agent.data.LocalActionCache
import com.mai.agent.engine.accessibility.AgentAccessibilityService
import com.mai.agent.engine.accessibility.CompressedTreeSnapshot
import com.mai.agent.engine.executor.BatchExecutionResult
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
import java.util.concurrent.atomic.AtomicInteger

sealed interface AgentRunUiState {
    data object Idle : AgentRunUiState
    data class Working(val statusText: String, val stepCount: Int) : AgentRunUiState
    data class Completed(val reply: String) : AgentRunUiState
    data class NeedsUser(val question: String) : AgentRunUiState
    data class Failed(val error: String) : AgentRunUiState
}

/** Kết quả một lần thử chạy kế hoạch lấy từ Local Action Cache. */
private enum class CacheReplay { NOT_USED, HANDLED, REPLAYED, FAILED_AFTER_ACTING }

/**
 * Coordinates the autonomous Zero-ADB loop:
 * Capture Compressed UI Tree -> Stream AI Provider (Early Stream Abort)
 * -> Execute Batch with SafetyGuardrails -> Repeat until Done/Stopped.
 *
 * Local Action Cache (Phase 4): ở turn đầu, trước khi gọi AI, MAI thử tìm kế hoạch
 * đã chạy thành công cho cùng câu lệnh. Chỉ chạy lại khi kế hoạch an toàn và đúng
 * màn hình (xem `LocalActionCache`); mọi bước vẫn đi qua SafetyGuardrail. Kế hoạch
 * hỏng bị xóa ngay và AI sinh lại kế hoạch mới trong cùng turn (không đốt thêm turn).
 *
 * Vision Fallback (Phase 4): khi cây UI rỗng (Canvas/Game/WebView custom) hoặc
 * AI trả `need_vision`, MAI xin quyền MediaProjection 1 lần, chụp ảnh màn hình
 * (JPEG 80%, cạnh dài <= 1080px) và đính kèm vào lượt gọi kế tiếp. Projection
 * được giữ trong suốt lượt chạy, mỗi turn refresh ảnh mới, và luôn giải phóng
 * trong `finally` (kể cả khi dừng khẩn cấp).
 */
class AgentLoopCoordinator(
    private val providerRegistry: AiProviderRegistry,
    /** Local Action Cache (Phase 4). Null hoặc đang tắt trong Cài đặt = chạy như cũ. */
    private val actionCache: LocalActionCache? = null,
    /** Công tắc trong Cài đặt, đọc ở mỗi lượt chạy. Mặc định: bật. */
    private val isCacheEnabled: () -> Boolean = { true },
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var activeJob: Job? = null
    /** Chỉ lượt chạy mới nhất được ghi trạng thái / nhả MediaProjection. */
    private val runCounter = AtomicInteger()

    private val _uiState = MutableStateFlow<AgentRunUiState>(AgentRunUiState.Idle)
    val uiState: StateFlow<AgentRunUiState> = _uiState.asStateFlow()

    fun runGoal(goal: String, maxTurns: Int = 8) {
        val trimmed = goal.trim()
        if (trimmed.isBlank()) return

        val runId = runCounter.incrementAndGet()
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

        val publish: (AgentRunUiState) -> Unit = { state ->
            if (runCounter.get() == runId) _uiState.value = state
        }

        activeJob = scope.launch {
            val cacheCandidate = CacheCandidate<CompressedTreeSnapshot>()
            val history = mutableListOf<String>()
            var visionBytes: ByteArray? = null
            var visionActive = false
            var visionRequests = 0
            try {
                var turn = 0
                while (turn < maxTurns) {
                    if (service.safetyGuardrail.isStopped()) {
                        publish(AgentRunUiState.Completed("Đã dừng khẩn cấp."))
                        return@launch
                    }
                    turn++

                    publish(AgentRunUiState.Working("Đang đọc màn hình & gọi ${provider.displayName}...", turn))
                    var compressed = service.captureCompressedTree()

                    // Local Action Cache (Phase 4): lệnh lặp → thực thi cục bộ <0.5s,
                    // không gọi AI (kể cả khi mất mạng). Chỉ thử ở turn 1 (màn hình xuất phát)
                    // để một kế hoạch đã lưu không bị chạy lặp lại mãi.
                    if (turn == 1) {
                        when (replayFromCache(service, trimmed, compressed, history, turn, publish)) {
                            CacheReplay.HANDLED -> return@launch
                            CacheReplay.REPLAYED -> {
                                cacheCandidate.discard()
                                delay(CACHED_SETTLE_DELAY_MS)
                                continue
                            }
                            CacheReplay.FAILED_AFTER_ACTING -> {
                                // Màn hình đã đổi: đọc lại cây UI trước khi hỏi AI.
                                cacheCandidate.discard()
                                delay(STEP_SETTLE_DELAY_MS)
                                compressed = service.captureCompressedTree()
                            }
                            CacheReplay.NOT_USED -> Unit
                        }
                    }
                    val treeEmpty = compressed.snapshot.nodes.isEmpty()

                    // Vision đã bật → refresh ảnh mỗi turn (màn hình Canvas/Game thay đổi liên tục).
                    if (visionActive && ScreenCaptureSession.isReady) {
                        visionBytes = ScreenCaptureSession.capture()
                    }

                    // Cây UI rỗng trên Canvas/Game → tự động kích hoạt Vision ngay lập tức.
                    if (visionBytes == null && treeEmpty) {
                        if (visionRequests >= MAX_VISION_REQUESTS_PER_RUN) {
                            publish(
                                AgentRunUiState.Failed(
                                    "Màn hình không có cây UI chuẩn và MAI chưa được cấp quyền chụp màn hình.",
                                ),
                            )
                            return@launch
                        }
                        visionRequests++
                        if (!ensureVision(service, provider.capabilities.supportsVision, turn, publish)) {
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
                        publish(AgentRunUiState.Failed(streamError!!))
                        return@launch
                    }

                    val plan = envelope ?: run {
                        publish(AgentRunUiState.Failed("AI không trả về hành động hợp lệ."))
                        return@launch
                    }

                    when (plan.status) {
                        EnvelopeStatus.ASK_USER -> {
                            publish(AgentRunUiState.NeedsUser(plan.speak ?: plan.thought ?: "MAI cần bạn xác nhận thêm."))
                            return@launch
                        }
                        EnvelopeStatus.NEED_VISION -> {
                            if (visionBytes != null) {
                                // Đã gửi ảnh nhưng AI muốn nhìn lại — refresh frame rồi thử lại turn kế.
                                history.add("AI yêu cầu ảnh màn hình mới nhất")
                            } else {
                                if (visionRequests >= MAX_VISION_REQUESTS_PER_RUN) {
                                    publish(
                                        AgentRunUiState.NeedsUser(
                                            "Màn hình cần Vision nhưng MAI chưa được cấp quyền chụp màn hình.",
                                        ),
                                    )
                                    return@launch
                                }
                                visionRequests++
                                if (!ensureVision(service, provider.capabilities.supportsVision, turn, publish)) {
                                    return@launch
                                }
                            }
                            visionActive = true
                            continue
                        }
                        EnvelopeStatus.ERROR -> {
                            publish(AgentRunUiState.Failed(plan.speak ?: plan.thought ?: "AI báo lỗi không thể tiếp tục."))
                            return@launch
                        }
                        EnvelopeStatus.DONE, EnvelopeStatus.CONTINUE -> {
                            publish(AgentRunUiState.Working(plan.speak ?: "Đang thực thi ${plan.actions.size} bước...", turn))
                            val result = service.batchExecutor.executeBatch(plan, compressed)
                            val outcome = result.toOutcome()
                            cacheCandidate.onBatch(compressed, plan, outcome, visionActive)
                            when (val followUp = decidePlanFollowUp(plan, outcome)) {
                                is PlanFollowUp.Complete -> {
                                    recordSuccessfulPlan(trimmed, cacheCandidate)
                                    publish(AgentRunUiState.Completed(followUp.reply))
                                    return@launch
                                }
                                is PlanFollowUp.ContinueLoop -> {
                                    history.add(followUp.historyNote)
                                }
                                is PlanFollowUp.AskUser -> {
                                    publish(AgentRunUiState.NeedsUser(followUp.question))
                                    return@launch
                                }
                                is PlanFollowUp.Fail -> {
                                    publish(AgentRunUiState.Failed(followUp.reason))
                                    return@launch
                                }
                                PlanFollowUp.NeedVision -> history.add("AI yêu cầu ảnh màn hình mới nhất")
                            }
                            delay(STEP_SETTLE_DELAY_MS)
                        }
                    }
                }
                publish(AgentRunUiState.Completed("Đã đạt giới hạn $maxTurns vòng lặp cho tác vụ này."))
            } catch (e: CancellationException) {
                // Không ghi Idle: lượt mới / emergencyStop() đã tự đặt trạng thái.
                throw e
            } catch (t: Throwable) {
                publish(AgentRunUiState.Failed("Lỗi thực thi: ${t.message}"))
            } finally {
                // Giải phóng MediaProjection + FGS, trừ khi đã có lượt mới đang dùng.
                if (runCounter.get() == runId) ScreenCaptureSession.stop()
            }
        }
    }

    /**
     * Thử chạy kế hoạch đã lưu trong Local Action Cache.
     * - [CacheReplay.NOT_USED]: không có kế hoạch (hoặc cache tắt/lỗi) → gọi AI như thường.
     * - [CacheReplay.HANDLED]: đã đặt trạng thái cuối (xong / dừng khẩn cấp).
     * - [CacheReplay.REPLAYED]: đã chạy các bước, vòng lặp đi tiếp với màn hình mới.
     * - [CacheReplay.FAILED_AFTER_ACTING]: hỏng giữa chừng, cần đọc lại màn hình.
     *
     * Kế hoạch chạy lỗi sẽ bị xóa khỏi cache để AI sinh lại ngay trong turn này.
     */
    private suspend fun replayFromCache(
        service: AgentAccessibilityService,
        goal: String,
        compressed: CompressedTreeSnapshot,
        history: MutableList<String>,
        turn: Int,
        publish: (AgentRunUiState) -> Unit,
    ): CacheReplay {
        val cache = activeCache() ?: return CacheReplay.NOT_USED
        val cached = runCatching { cache.lookup(goal, compressed.snapshot) }.getOrNull()
            ?: return CacheReplay.NOT_USED
        val cachedPlan = cached.envelope

        publish(AgentRunUiState.Working("Phản hồi nhanh từ bộ nhớ cục bộ...", turn))
        val result = service.batchExecutor.executeBatch(cachedPlan, compressed)
        val outcome = result.toOutcome()
        val retry = if (result.completedSteps > 0) CacheReplay.FAILED_AFTER_ACTING else CacheReplay.NOT_USED

        if (outcome.failureMessage != null) {
            // Kế hoạch đã lỗi thời: bỏ đi để AI làm lại từ đầu trong cùng turn.
            runCatching { cache.invalidate(goal) }
            history.add("Kế hoạch lưu sẵn không còn đúng (${outcome.failureMessage}) — đang lập lại bằng AI")
            return retry
        }

        return when (val followUp = decidePlanFollowUp(cachedPlan, outcome, fromCache = true)) {
            is PlanFollowUp.Complete -> {
                publish(AgentRunUiState.Completed(followUp.reply))
                CacheReplay.HANDLED
            }
            is PlanFollowUp.Fail -> {
                runCatching { cache.invalidate(goal) }
                history.add("Kế hoạch lưu sẵn báo lỗi (${followUp.reason}) — đang lập lại bằng AI")
                retry
            }
            is PlanFollowUp.AskUser -> {
                publish(AgentRunUiState.NeedsUser(followUp.question))
                CacheReplay.HANDLED
            }
            PlanFollowUp.NeedVision -> {
                // Kế hoạch lưu sẵn không giải quyết được màn hình này — để AI xử lý bằng ảnh.
                runCatching { cache.invalidate(goal) }
                retry
            }
            is PlanFollowUp.ContinueLoop -> {
                history.add("Chạy nhanh từ bộ nhớ cục bộ: ${outcome.completedSteps} bước")
                CacheReplay.REPLAYED
            }
        }
    }

    /** Ghi cache khi cả lượt chạy là 1 batch trót lọt. Lỗi ghi cache không làm hỏng lượt chạy. */
    private suspend fun recordSuccessfulPlan(goal: String, candidate: CacheCandidate<CompressedTreeSnapshot>) {
        val cache = activeCache() ?: return
        val (screen, plan) = candidate.result() ?: return
        runCatching { cache.record(goal, screen.snapshot, plan) }
    }

    /** Cache đang sẵn dùng (có khởi tạo + người dùng chưa tắt trong Cài đặt). */
    private fun activeCache(): LocalActionCache? =
        actionCache?.takeIf { runCatching { isCacheEnabled() }.getOrDefault(true) }

    private fun BatchExecutionResult.toOutcome() = BatchOutcome(
        completedSteps = completedSteps,
        abortedBySafety = abortedBySafety,
        finishedSummary = finishedSummary,
        failureMessage = failureMessage,
    )

    /**
     * Xin quyền chụp màn hình 1 lần cho cả lượt chạy.
     * Trả về false (và tự đặt trạng thái) khi người dùng từ chối hoặc Provider không hỗ trợ Vision.
     */
    private suspend fun ensureVision(
        context: Context,
        providerSupportsVision: Boolean,
        turn: Int,
        publish: (AgentRunUiState) -> Unit,
    ): Boolean {
        if (!providerSupportsVision) {
            publish(
                AgentRunUiState.NeedsUser(
                    "Màn hình là Canvas/Game nhưng Provider hiện tại không hỗ trợ nhìn ảnh. Hãy đổi sang Gemini/Claude/OpenAI API.",
                ),
            )
            return false
        }
        publish(AgentRunUiState.Working("Màn hình cần Vision — đang xin quyền chụp màn hình...", turn))
        val granted = ScreenCaptureSession.requestProjection(context)
        if (!granted) {
            publish(
                AgentRunUiState.NeedsUser(
                    "Hãy cấp quyền chia sẻ màn hình để MAI nhìn được Canvas/Game, rồi chạy lại lệnh.",
                ),
            )
            return false
        }
        return true
    }

    fun emergencyStop() {
        runCounter.incrementAndGet()
        AgentAccessibilityService.current()?.safetyGuardrail?.triggerEmergencyStop()
        activeJob?.cancel()
        ScreenCaptureSession.stop()
        _uiState.value = AgentRunUiState.Completed("Đã dừng khẩn cấp.")
    }

    companion object {
        private const val MAX_VISION_REQUESTS_PER_RUN = 2
        private const val CACHED_SETTLE_DELAY_MS = 120L
        private const val STEP_SETTLE_DELAY_MS = 220L
    }
}
