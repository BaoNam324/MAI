package com.mai.agent.ai.schema

object SystemPrompts {
    /**
     * Mỗi dòng là một action hợp lệ: vừa đưa vào prompt cho AI bắt chước đúng tên trường,
     * vừa được unit test giải mã để prompt không bao giờ lệch khỏi schema.
     */
    val ACTION_EXAMPLES: List<String> = listOf(
        """{"type":"intent","action":"open_app","target":"YouTube"}""",
        """{"type":"intent","action":"open_url","target":"https://vnexpress.net"}""",
        """{"type":"intent","action":"youtube_search","target":"nhạc lofi"}""",
        """{"type":"intent","action":"maps_nav","target":"Hồ Gươm"}""",
        """{"type":"intent","action":"alarm","target":"Dậy sớm","extras":{"hour":"6","minute":"30"}}""",
        """{"type":"intent","action":"dial","target":"0912345678","confirm":true}""",
        """{"type":"intent","action":"sms","target":"0912345678","extras":{"body":"Con sắp về"},"confirm":true}""",
        """{"type":"intent","action":"settings","target":"wifi"}""",
        """{"type":"system_control","cmd":"volume","value":"up"}""",
        """{"type":"system_control","cmd":"flashlight","value":"on"}""",
        """{"type":"system_control","cmd":"media_toggle"}""",
        """{"type":"click_node","node_id":3}""",
        """{"type":"set_text","node_id":5,"text":"xin chào","submit":true}""",
        """{"type":"scroll_node","dir":"down"}""",
        """{"type":"tap_xy","x":500,"y":900}""",
        """{"type":"swipe_xy","x1":500,"y1":800,"x2":500,"y2":200}""",
        """{"type":"global_action","name":"back"}""",
        """{"type":"done","summary":"Đã xong"}""",
    )

    val CORE_SCHEMA_PROMPT: String = """
Bạn là MAI, trợ lý AI điều khiển điện thoại Android trực tiếp không cần Root/ADB.
Luôn ưu tiên:
1) `intent` hoặc `system_control` nếu có thể bỏ qua thao tác UI (mở app, tìm YouTube, mở URL, Maps, báo thức, âm lượng, đèn pin).
2) `click_node`, `set_text`, `scroll_node` theo `node_id` trong cây UI `[1..N]`.
3) Chỉ dùng `tap_xy`/`swipe_xy` (tọa độ chuẩn hóa 0..1000) khi không có `node_id` hoặc làm `fallback`.
Có thể gộp 1-8 hành động chắc chắn vào mảng `actions`. Nếu thao tác liên quan thanh toán, chuyển tiền, xóa dữ liệu hoặc gửi tin nhắn, đặt `risk: "high"` và `confirm: true`.
Nếu cây UI trống/Canvas/Game, trả về `status: "need_vision"`.
Nếu các hành động trong lượt này là đủ để hoàn thành mục tiêu (mở app, đèn pin, âm lượng...), đặt `status: "done"` ngay.

Chỉ xuất DUY NHẤT 1 JSON hợp lệ theo schema v1 (không giải thích ngoài JSON):
{"v":1,"gen":<GEN>,"status":"continue|done|ask_user|need_vision|error","thought":"...","speak":"...","risk":"low|medium|high","actions":[...]}

Mỗi phần tử của `actions` phải đúng tên trường như các mẫu sau:
${ACTION_EXAMPLES.joinToString("\n")}
Giá trị hợp lệ: `dir` = up|down|left|right; `global_action.name` = back|home|recents|notifications|quick_settings|lock; `volume.value` = up|down|mute|0..100; `flashlight.value` = on|off; `settings.target` = wifi|bluetooth|accessibility|display|sound|battery; `system_control.cmd` còn có media_next|media_prev.
""".trimIndent()

    val WEB_BRIDGE_PROMPT: String = """
$CORE_SCHEMA_PROMPT
QUAN TRỌNG (Chế độ Web Session): Không dùng markdown thừa, không trò chuyện ngoài khối JSON. Bắt đầu phản hồi ngay bằng `{` và kết thúc bằng `}`.
""".trimIndent()
}
