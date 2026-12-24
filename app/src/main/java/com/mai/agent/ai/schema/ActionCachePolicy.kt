package com.mai.agent.ai.schema

/**
 * Quy tắc thuần cho Local Action Cache (không Android, không I/O).
 * Đặt trong `ai.schema` để `data/` chỉ phụ thuộc một chiều vào hợp đồng lõi.
 */

/**
 * Hành động này có đụng vào một node cụ thể của cây UI không?
 * - Có: cần đúng màn hình (chữ ký trùng khít) mới được chạy lại từ cache.
 * - Không: intent / system_control / global_action / done — chạy lại được ở bất kỳ đâu
 *   (miễn đọc được package thật).
 * Xét cả chuỗi `fallback` lồng nhau vì fallback cũng có thể trỏ tới node.
 */
fun AgentAction.touchesUiNodes(): Boolean = when (this) {
    is ClickNodeAction, is SetTextAction, is ScrollNodeAction -> true
    else -> fallback?.touchesUiNodes() ?: false
}

/** Cả kế hoạch có ít nhất 1 hành động đụng vào node UI hay không. */
fun ActionEnvelope.touchesUiNodes(): Boolean = actions.any { it.touchesUiNodes() }

/**
 * Kế hoạch này có được phép lưu và chạy lại từ Local Action Cache ngay bây giờ không?
 * Fail-closed — chỉ cho phép khi đồng thời thỏa:
 * - có ít nhất 1 hành động;
 * - mức rủi ro không phải HIGH;
 * - không hành động nào bật `confirm`;
 * - không chứa `webhook` (gửi dữ liệu ra ngoài luôn phải do AI sinh và người dùng duyệt).
 */
fun ActionEnvelope.isSafeToCacheNow(): Boolean {
    if (actions.isEmpty()) return false
    if (risk == RiskLevel.HIGH) return false
    return actions.none { it.requiresApproval() }
}

private fun AgentAction.requiresApproval(): Boolean {
    if (confirm) return true
    if (this is WebhookAction) return true
    return fallback?.requiresApproval() ?: false
}
