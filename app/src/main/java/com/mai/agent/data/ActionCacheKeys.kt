package com.mai.agent.data

import com.mai.agent.ai.schema.ScreenSnapshot

/**
 * Hàm thuần (không Android) dùng chung cho Local Action Cache:
 * - [commandKey] chuẩn hóa câu lệnh thành khóa ổn định để tìm kế hoạch đã lưu.
 * - [screenSignature] băm cấu trúc màn hình để tự động invalidate khi UI đổi.
 * - [canReplayOn] kiểm tra một kế hoạch đã lưu có chạy lại an toàn trên màn hình
 *   hiện tại hay không (dùng cho cả lúc đọc lẫn lúc ghi cache).
 *
 * Tách riêng để dễ viết Unit Test thuần JVM (không cần Robolectric/Room).
 */

/** packageName giả mà UiTreeCompressor trả về khi không đọc được cửa sổ nào. */
const val UNKNOWN_PACKAGE = "unknown"

private val WAKE_PHRASES = listOf(
    // Cụm dài phải đứng trước từ đơn "mai" để khớp cụm ưu tiên.
    "mai ơi", "mai oi", "hey mai", "chào mai", "chao mai",
    "ơi mai", "ok mai", "bạn mai", "trợ lý mai",
    "mai",
)

private val NOISE_ONLY = setOf(
    "mai", "ơi", "oi", "a", "à", "ừ", "um", "hừ", "được", "ok", "okay", "trợ lý",
)

private const val EDGE_PUNCTUATION = "\"“”'.,!?…-—:;"
private const val WAKE_SEPARATORS = " \t,.;:!?—-…"

/**
 * Chuẩn hóa mục tiêu thành khóa cache ổn định:
 * - viết thường, gộp khoảng trắng, bỏ dấu câu thừa, giữ nguyên dấu tiếng Việt.
 * - bỏ các cụm thức tỉnh (wake phrase) ở đầu câu, có kiểm tra ranh giới từ.
 * - trả về chuỗi rỗng nếu câu chỉ toàn từ nhiễu → không dùng cache cho lệnh đó.
 */
fun commandKey(rawGoal: String): String {
    var text = collapseSpaces(rawGoal)
        .trim()
        .trim { it in EDGE_PUNCTUATION }
        .trim()

    if (text.isEmpty()) return ""

    val lower = text.lowercase()
    for (phrase in WAKE_PHRASES) {
        if (lower.startsWith(phrase)) {
            val rest = text.substring(phrase.length)
            val boundary = rest.isEmpty() || rest.first() in WAKE_SEPARATORS
            if (boundary) {
                text = rest.trimStart { it in WAKE_SEPARATORS }.trim()
                break
            }
        }
    }

    val normalized = collapseSpaces(text)
        .trim()
        .trim { it in EDGE_PUNCTUATION }
        .trim()
        .lowercase()

    if (normalized.isEmpty() || normalized in NOISE_ONLY) return ""
    return normalized
}

private fun collapseSpaces(input: String): String =
    input.replace('\u00A0', ' ').replace(Regex("\\s+"), " ")

/**
 * Chữ ký màn hình: băm FNV-1a 32-bit của cấu trúc UI
 * (package + activity + danh sách node [id:role:label]).
 * Cùng một màn hình luôn ra cùng một chữ ký; UI đổi → chữ ký đổi → cache tự invalidate.
 *
 * Không đưa tọa độ x/y vào chữ ký: vị trí nút trên cùng một màn hình có thể xê dịch
 * vài pixel (bàn phím, cuộn nhẹ, thanh thông báo) mà ngữ nghĩa không đổi. Việc bấm
 * theo tọa độ vẫn được SafetyGuardrail phê duyệt lại mỗi lần chạy.
 */
fun screenSignature(snapshot: ScreenSnapshot): String {
    val sb = StringBuilder()
    sb.append(snapshot.packageName).append('|')
    sb.append(snapshot.activityName.orEmpty()).append('|')
    for (node in snapshot.nodes) {
        sb.append(node.id).append(':')
            .append(node.role).append(':')
            .append(node.label).append(';')
    }
    return fnv1a32Hex(sb.toString())
}

/**
 * Màn hình có đủ tin cậy để làm mốc cho cache không?
 * - Phải đọc được package thật ("unknown" = không có cửa sổ nào → không cache).
 * - Phải có ít nhất 1 node (Canvas/Game/WebView custom không có cây UI → không cache).
 */
fun isCacheableScreen(snapshot: ScreenSnapshot): Boolean =
    snapshot.packageName.isNotBlank() &&
        snapshot.packageName != UNKNOWN_PACKAGE &&
        snapshot.nodes.isNotEmpty()

/**
 * Được phép chạy lại một kế hoạch đã lưu trên màn hình [current] không?
 * - Kế hoạch không được đụng vào node cụ thể (intent, system_control, global_action)
 *   → chạy lại được trên bất kỳ màn hình đọc được package thật.
 * - Kế hoạch có node (click_node, set_text, scroll_node)
 *   → chỉ chạy lại khi chữ ký màn hình trùng khít với lúc ghi.
 *
 * Trả về null nếu được phép, ngược lại trả lý do từ chối (để ghi log/test).
 */
fun canReplayOn(cachedSignature: String, touchesNodes: Boolean, current: ScreenSnapshot): String? {
    if (!isCacheableScreen(current)) return "screen_not_cacheable"
    if (!touchesNodes) return null
    return if (screenSignature(current) == cachedSignature) null else "screen_signature_changed"
}

/** FNV-1a 32-bit, trả về chuỗi hex 8 ký tự — ổn định qua các lần chạy. */
private fun fnv1a32Hex(input: String): String {
    var hash = 0x811c9dc5u
    for (b in input.encodeToByteArray()) {
        hash = hash xor b.toUByte().toUInt()
        hash = (hash * 0x01000193u) and 0xffffffffu
    }
    return hash.toString(16).padStart(8, '0')
}
