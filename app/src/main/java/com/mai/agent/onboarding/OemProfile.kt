package com.mai.agent.onboarding

enum class OemType {
    ORIGIN_OS,
    HYPER_OS,
    COLOR_OS,
    ONE_UI,
    PIXEL_AOSP,
    GENERIC,
}

enum class PermissionActionType {
    ACCESSIBILITY,
    OVERLAY,
    MICROPHONE,
    AUTOSTART_BATTERY,
    NOTIFICATION_LISTENER,
    LOCK_RECENTS_GUIDE,
}

data class OemGuidanceStep(
    val id: String,
    val title: String,
    val description: String,
    val actionType: PermissionActionType,
    val required: Boolean = true,
)

data class OemProfile(
    val type: OemType,
    val romName: String,
    val manufacturerLabel: String,
    val isChineseRom: Boolean,
    val steps: List<OemGuidanceStep>,
)

object OemProfileDetector {
    fun detect(
        manufacturer: String,
        brand: String = "",
        display: String = "",
    ): OemProfile {
        val combined = "$manufacturer $brand $display".lowercase()
        val label = manufacturer.ifBlank { brand }.ifBlank { "Android" }

        return when {
            combined.contains("vivo") || combined.contains("iqoo") -> OemProfile(
                type = OemType.ORIGIN_OS,
                romName = "OriginOS / FuntouchOS",
                manufacturerLabel = label,
                isChineseRom = true,
                steps = buildSteps(
                    autostartHint = "Vào iManager → Quản lý ứng dụng → Tự khởi chạy & Cho phép tiêu thụ pin nền cao cho MAI.",
                    recentsHint = "Mở đa nhiệm, vuốt xuống thẻ MAI để bấm biểu tượng Khóa, đồng thời có thể ghim MAI vào Thanh bên thông minh (Smart Sidebar).",
                ),
            )

            combined.contains("xiaomi") || combined.contains("redmi") || combined.contains("poco") -> OemProfile(
                type = OemType.HYPER_OS,
                romName = "HyperOS / MIUI",
                manufacturerLabel = label,
                isChineseRom = true,
                steps = buildSteps(
                    autostartHint = "Bật Tự khởi chạy nền + chọn Tiết kiệm pin: Không hạn chế + cấp quyền Hiển thị cửa sổ pop-up khi chạy nền.",
                    recentsHint = "Mở đa nhiệm, nhấn giữ thẻ MAI rồi chọn biểu tượng Khóa để HyperOS không đóng dịch vụ trợ năng.",
                ),
            )

            combined.contains("oppo") || combined.contains("realme") || combined.contains("oneplus") -> OemProfile(
                type = OemType.COLOR_OS,
                romName = "ColorOS / Realme UI / OxygenOS",
                manufacturerLabel = label,
                isChineseRom = true,
                steps = buildSteps(
                    autostartHint = "Vào Thông tin ứng dụng → Sử dụng pin → Bật Cho phép hoạt động nền & Tự khởi chạy.",
                    recentsHint = "Mở đa nhiệm, bấm dấu 3 chấm trên thẻ MAI → chọn Khóa để giữ dịch vụ chạy ổn định.",
                ),
            )

            combined.contains("samsung") -> OemProfile(
                type = OemType.ONE_UI,
                romName = "One UI",
                manufacturerLabel = label,
                isChineseRom = false,
                steps = buildSteps(
                    autostartHint = "Vào Thông tin ứng dụng → Pin → chọn Không hạn chế (Unrestricted).",
                    recentsHint = "Mở đa nhiệm, chạm vào biểu tượng MAI ở đầu thẻ → chọn Giữ mở (Keep open).",
                ),
            )

            combined.contains("google") -> OemProfile(
                type = OemType.PIXEL_AOSP,
                romName = "Pixel / AOSP",
                manufacturerLabel = label,
                isChineseRom = false,
                steps = buildSteps(
                    autostartHint = "Vào Thông tin ứng dụng → Sử dụng pin của ứng dụng → chọn Không hạn chế.",
                    recentsHint = "Trên Android gốc không cần khóa đa nhiệm; bạn có thể đặt MAI làm trợ lý mặc định (ASSIST).",
                ),
            )

            else -> OemProfile(
                type = OemType.GENERIC,
                romName = "Android",
                manufacturerLabel = label,
                isChineseRom = false,
                steps = buildSteps(
                    autostartHint = "Tắt tối ưu hóa pin cho MAI trong Cài đặt ứng dụng để dịch vụ không bị hệ thống đóng.",
                    recentsHint = "Nếu máy có tính năng khóa app trong đa nhiệm, hãy khóa thẻ MAI để chạy ổn định.",
                ),
            )
        }
    }

    private fun buildSteps(
        autostartHint: String,
        recentsHint: String,
    ): List<OemGuidanceStep> = listOf(
        OemGuidanceStep(
            id = "accessibility",
            title = "1. Quyền Trợ năng (Accessibility)",
            description = "Lõi Zero-ADB để MAI đọc cấu trúc màn hình và bấm/nhập liệu trực tiếp không cần Root hay Shizuku.",
            actionType = PermissionActionType.ACCESSIBILITY,
            required = true,
        ),
        OemGuidanceStep(
            id = "overlay",
            title = "2. Hiển thị trên ứng dụng khác",
            description = "Dùng cho quả cầu sóng âm, viền phát sáng khi AI chạy và nút Dừng khẩn cấp (Emergency Stop).",
            actionType = PermissionActionType.OVERLAY,
            required = true,
        ),
        OemGuidanceStep(
            id = "microphone",
            title = "3. Quyền micro & thông báo",
            description = "Cấp quyền micro để nói chuyện với MAI và quyền thông báo để giữ phiên nghe ổn định ở nền.",
            actionType = PermissionActionType.MICROPHONE,
            required = false,
        ),
        OemGuidanceStep(
            id = "autostart",
            title = "4. Tự khởi chạy & Pin nền không hạn chế",
            description = autostartHint,
            actionType = PermissionActionType.AUTOSTART_BATTERY,
            required = true,
        ),
        OemGuidanceStep(
            id = "notifications",
            title = "5. Quyền đọc thông báo (Tùy chọn)",
            description = "Cho phép MAI đọc tóm tắt và trả lời nhanh tin nhắn đến mà không cần mở ứng dụng.",
            actionType = PermissionActionType.NOTIFICATION_LISTENER,
            required = false,
        ),
        OemGuidanceStep(
            id = "lock_recents",
            title = "6. Khóa MAI trong đa nhiệm",
            description = recentsHint,
            actionType = PermissionActionType.LOCK_RECENTS_GUIDE,
            required = false,
        ),
    )
}
