package com.mai.agent.engine.safety

import com.mai.agent.ai.schema.ActionEnvelope
import com.mai.agent.ai.schema.AgentAction
import com.mai.agent.ai.schema.ClickNodeAction
import com.mai.agent.ai.schema.IntentAction
import com.mai.agent.ai.schema.RiskLevel
import com.mai.agent.ai.schema.SetTextAction
import com.mai.agent.ai.schema.SwipeXyAction
import com.mai.agent.ai.schema.TapXyAction
import com.mai.agent.ai.schema.WebhookAction

data class SafetyAssessment(
    val requiresConfirmation: Boolean,
    val reason: String,
)

/**
 * Pure heuristic guardrail detector for financial, deletion, messaging, and
 * external webhook actions so MAI always pauses for explicit user approval.
 */
object SensitiveActionDetector {

    private val sensitivePackages = listOf(
        "momo", "zalopay", "vnpay", "vietcombank", "com.vcb", "vietinbank", "techcombank", "mbmobile",
        "bidv", "acb", "tpb", "vpbank", "vib", "sacombank", "shopeepay",
        "paypal", "banking", "wallet",
    )

    private val sensitiveKeywords = listOf(
        "chuyển tiền", "chuyển khoản", "thanh toán", "xác nhận giao dịch",
        "đặt hàng", "mua ngay", "xóa vĩnh viễn", "gỡ cài đặt", "gửi tin nhắn",
        "transfer", "pay now", "checkout", "confirm payment", "delete forever",
        "factory reset",
    )

    /** Khớp NGUYÊN nhãn để không bắt nhầm "Đã gửi", "Đã xóa gần đây"... */
    private val sensitiveExactLabels = setOf("gửi", "send", "xóa", "xoá", "delete")

    fun assess(
        envelope: ActionEnvelope,
        action: AgentAction,
        currentPackage: String,
        targetNodeLabel: String = "",
    ): SafetyAssessment {
        if (action.confirm) {
            return SafetyAssessment(true, "AI đánh dấu thao tác này cần xác nhận trước khi chạy.")
        }
        if (envelope.risk == RiskLevel.HIGH) {
            return SafetyAssessment(true, "Chuỗi tác vụ có mức rủi ro cao.")
        }
        if (action is WebhookAction) {
            return SafetyAssessment(true, "Gửi yêu cầu Webhook ra bên ngoài: ${action.url}")
        }
        if (action is IntentAction && (action.action.equals("sms", true) || action.action.equals("dial", true))) {
            return SafetyAssessment(true, "Chuẩn bị thực hiện liên lạc (${action.action}) tới ${action.target.orEmpty()}.")
        }

        val lowerPkg = currentPackage.lowercase()
        if (sensitivePackages.any { lowerPkg.contains(it) } && action.actsOnScreen()) {
            return SafetyAssessment(true, "Đang thao tác trên ứng dụng tài chính/ngân hàng ($currentPackage).")
        }

        val lowerLabel = targetNodeLabel.lowercase()
        val matchedKeyword = sensitiveKeywords.firstOrNull { lowerLabel.contains(it) }
        if (matchedKeyword != null || lowerLabel.trim() in sensitiveExactLabels) {
            return SafetyAssessment(true, "Phát hiện nút nhạy cảm \"$targetNodeLabel\".")
        }

        return SafetyAssessment(false, "")
    }

    /** Thao tác có thể kích hoạt nút trên màn hình (kể cả bấm/vuốt theo toạ độ). */
    private fun AgentAction.actsOnScreen(): Boolean = when (this) {
        is ClickNodeAction, is TapXyAction, is SwipeXyAction -> true
        is SetTextAction -> submit
        else -> false
    }
}
