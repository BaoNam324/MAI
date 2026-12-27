package com.mai.agent.ai.schema

/**
 * Quyết định thuần cho vòng lặp tự chủ của `AgentLoopCoordinator` — không Android,
 * không I/O — để có thể test bằng Unit Test thuần JVM thay vì phải dựng AccessibilityService.
 */

/** Kết quả thực thi một batch, rút gọn đúng phần vòng lặp cần để quyết định. */
data class BatchOutcome(
    val completedSteps: Int = 0,
    val abortedBySafety: Boolean = false,
    val finishedSummary: String? = null,
    val failureMessage: String? = null,
)

/** Việc cần làm sau khi có kế hoạch của AI (hoặc của cache) và đã thực thi batch. */
sealed interface PlanFollowUp {
    /** Dừng lượt chạy và trả lời người dùng. */
    data class Complete(val reply: String) : PlanFollowUp

    /** Hỏi người dùng thêm thông tin rồi dừng. */
    data class AskUser(val question: String) : PlanFollowUp

    /** Dừng vì lỗi (AI báo lỗi / không có kế hoạch hợp lệ). */
    data class Fail(val reason: String) : PlanFollowUp

    /** Cần ảnh màn hình — bật Vision rồi thử lại lượt sau. */
    data object NeedVision : PlanFollowUp

    /** Ghi chú lại rồi chạy tiếp vòng lặp với màn hình mới. */
    data class ContinueLoop(val historyNote: String) : PlanFollowUp
}

/**
 * Quyết định tiếp theo từ trạng thái của kế hoạch và kết quả thực thi.
 * Thứ tự ưu tiên: an toàn → lỗi → trạng thái của kế hoạch → xong/chạy tiếp.
 * [fromCache] chỉ đổi lời nhắn cho người dùng, không đổi luồng điều khiển.
 */
fun decidePlanFollowUp(
    plan: ActionEnvelope,
    outcome: BatchOutcome,
    fromCache: Boolean = false,
): PlanFollowUp {
    if (outcome.abortedBySafety) {
        return PlanFollowUp.Complete("Đã dừng theo yêu cầu an toàn.")
    }

    val speak = plan.speak?.takeIf { it.isNotBlank() }
    val summary = outcome.finishedSummary?.takeIf { it.isNotBlank() }

    return when (plan.status) {
        EnvelopeStatus.ASK_USER -> PlanFollowUp.AskUser(
            speak ?: plan.thought ?: "MAI cần bạn xác nhận thêm.",
        )
        EnvelopeStatus.NEED_VISION -> PlanFollowUp.NeedVision
        EnvelopeStatus.ERROR -> PlanFollowUp.Fail(
            speak ?: plan.thought ?: "AI báo lỗi không thể tiếp tục.",
        )
        EnvelopeStatus.DONE -> {
            val failure = outcome.failureMessage
            if (failure != null) {
                PlanFollowUp.Fail(failure)
            } else {
                PlanFollowUp.Complete(
                    speak ?: summary
                        ?: if (fromCache) "Đã thực hiện lệnh từ bộ nhớ cục bộ." else "Đã xong.",
                )
            }
        }
        EnvelopeStatus.CONTINUE -> {
            val failure = outcome.failureMessage
            val finishedByDoneAction = summary != null && plan.actions.any { it is DoneAction }
            when {
                failure != null -> PlanFollowUp.ContinueLoop("Lỗi bước: $failure")
                finishedByDoneAction -> PlanFollowUp.Complete(speak ?: summary.orEmpty())
                else -> PlanFollowUp.ContinueLoop(
                    plan.thought?.takeIf { it.isNotBlank() } ?: "Hoàn thành ${outcome.completedSteps} bước",
                )
            }
        }
    }
}

/**
 * Kế hoạch của AI có nên được ghi vào Local Action Cache không?
 * Chỉ ghi khi: batch chạy trọn vẹn, có hành động, đang KHÔNG bật Vision
 * (ảnh màn hình không nằm trong chữ ký nên không đủ an toàn để chạy lại), và
 * bản thân kế hoạch an toàn để cache ([isSafeToCacheNow]).
 */
fun shouldRecordPlan(
    plan: ActionEnvelope,
    outcome: BatchOutcome,
    visionActive: Boolean,
): Boolean =
    !visionActive && outcome.failureMessage == null && !outcome.abortedBySafety && plan.isSafeToCacheNow()

/**
 * Chọn kế hoạch được phép lưu cache cho CẢ lượt chạy. Chỉ lưu khi lượt chạy gồm đúng
 * 1 batch hành động và không lỗi: chạy lại 1 batch giữa chừng của tác vụ nhiều bước sẽ
 * làm sai thứ tự hoặc lặp vô hạn.
 */
class CacheCandidate<S> {
    private var batches = 0
    private var screen: S? = null
    private var plan: ActionEnvelope? = null
    private var clean = true

    fun onBatch(screenBefore: S, executed: ActionEnvelope, outcome: BatchOutcome, visionActive: Boolean) {
        if (outcome.failureMessage != null || outcome.abortedBySafety) clean = false
        if (executed.actions.all { it is DoneAction }) return
        batches++
        if (shouldRecordPlan(executed, outcome, visionActive)) {
            screen = screenBefore
            plan = executed.copy(status = EnvelopeStatus.DONE)
        }
    }

    /** Lượt chạy đã có thao tác từ cache: không lưu gì thêm. */
    fun discard() {
        clean = false
    }

    /** Gọi khi mục tiêu đã hoàn thành. */
    fun result(): Pair<S, ActionEnvelope>? {
        val s = screen ?: return null
        val p = plan ?: return null
        return if (clean && batches == 1) s to p else null
    }
}
