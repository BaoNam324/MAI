# MAI — Master Plan, Progress Tracker & Multi-AI Roadmap

> **Tài liệu sống (Living Document):** Mọi AI Agent và lập trình viên khi hoàn thành task, thay đổi kiến trúc hoặc cải tiến UI/UX đều **phải cập nhật trạng thái** trong file này trước khi merge PR.
> Đọc kỹ [AGENTS.md](AGENTS.md) trước khi bắt đầu code.

---

## 1. Tổng quan tiến độ (Status Dashboard)

| Giai đoạn | Mục tiêu chính | Trạng thái | Tỷ lệ |
| :--- | :--- | :--- | :--- |
| **Giai đoạn 1** | Khung Gradle Kotlin/Compose, CI build APK, OEM Onboarding, `AiProvider`, JSON Action Schema & Unit Tests | **Hoàn thành (v0.1)** | 100% |
| **Giai đoạn 2** | Lõi Zero-ADB (`AccessibilityService`, UI Compressor, Batch Executor, Event-Driven Wait, Safety Guardrail) + 1 API Provider + 1 WebView Session Bridge | **Sẵn sàng triển khai** | 0% |
| **Giai đoạn 3** | Overlay quả cầu sóng âm AGSL/Canvas, Glowing Edge Border, Voice Loop (STT/TTS + Barge-in), Lối tắt ROM nội địa | Chưa bắt đầu | 0% |
| **Giai đoạn 4** | Vision Fallback (`MediaProjection`), Wake Word offline chế độ kép, Local Action Cache (Room), mở rộng đủ Providers & Docs v1.0 | Chưa bắt đầu | 0% |

---

## 2. Chi tiết từng Giai đoạn & Checklist công việc

### Giai đoạn 1 — Khung dự án, Schema & CI (`v0.1`)
- [x] Khởi tạo project Gradle Kotlin 2.0 + Jetpack Compose (`minSdk = 26`, `targetSdk = 35`, `compileSdk = 35`)
- [x] Tạo cấu hình GitHub Actions build APK mẫu tại `docs/ci/build-apk.yml` (sẵn sàng kích hoạt ở `.github/workflows/build-apk.yml`)
- [x] Tài liệu đa AI: `README.md`, `PLAN.md`, `AGENTS.md`, `LICENSE` (Apache 2.0)
- [x] Thiết kế `AiProvider` interface + `AiProviderRegistry` hỗ trợ song song API & Web Bridge
- [x] Thiết kế JSON Action Schema v1 (`ActionEnvelope`, 10 polymorphic `AgentAction`, `ScreenSnapshot`, `SystemPrompts`, `StreamJsonParser` cho Early Stream Abort)
- [x] Xây dựng `OemProfile` + `OemPermissionNavigator` nhận diện `Build.MANUFACTURER` (OriginOS, HyperOS, ColorOS, OneUI, Pixel/AOSP)
- [x] Xây dựng màn hình `OnboardingScreen` & `DashboardScreen` (Jetpack Compose Material 3, phản hồi trạng thái quyền thời gian thực)
- [x] Thiết lập Room Database khung (`MaiDatabase`, `ActionCacheEntity`, `ActionCacheDao`)
- [x] Viết Unit Tests cho `StreamJsonParser`, `ActionEnvelope` serialization và `OemProfile`

### Giai đoạn 2 — Lõi Zero-ADB & Provider đầu tiên (`v0.2`)
*(Các AI có thể chia làm 3 luồng song song: Track A = Engine, Track B = API Provider, Track C = Web Bridge)*

- **Track 2A — Zero-ADB Native Engine (`engine/`)**
  - [ ] Hoàn thiện `AgentAccessibilityService` (lọc sự kiện, `onKeyEvent` bắt giữ nút Giảm âm lượng, liên kết lifecycle với `EngineCoordinator`)
  - [ ] `UiTreeCompressor`: lọc bỏ layout rỗng, chỉ giữ node `clickable`/`editable`/`scrollable`, gán ID `[1..N]` + tọa độ chuẩn hóa `0..1000`, lưu `NodeRef` map theo `snapshot_gen` (<50ms)
  - [ ] `DirectNodeExecutor`: ưu tiên `ACTION_CLICK`, `ACTION_LONG_CLICK`, `ACTION_SET_TEXT` (tiếng Việt có dấu), `ACTION_SCROLL_FORWARD/BACKWARD`
  - [ ] `IntentShortcutExecutor`: mở app theo tên/package, `youtube_search`, `open_url`, `maps_nav`, `alarm`, `dial`, `sms`, `settings`, `system_control` (âm lượng, media, đèn pin)
  - [ ] `GestureFallbackExecutor`: `dispatchGesture()` 20–30ms cho `tap_xy` & `swipe_xy`, tự động kích hoạt khi `DirectNodeExecutor` thất bại
  - [ ] `EventDrivenWaiter`: lắng nghe `TYPE_WINDOW_STATE_CHANGED` / `TYPE_WINDOW_CONTENT_CHANGED` với debounce 250ms + timeout an toàn
  - [ ] `ActionBatchExecutor`: thực thi mảng 3–8 bước, kiểm tra `snapshot_gen`, xử lý `fallback` inline và báo cáo tiến độ qua `StateFlow`
  - [ ] `SafetyGuardrail` + `SensitiveActionDetector`: nút Emergency Stop nổi trên màn hình, hủy ngay khi chạm tay/phím nguồn, hộp thoại xác nhận cho thanh toán/chuyển khoản/xóa/gửi tin nhắn
- **Track 2B — Official / OpenAI-Compatible API Provider (`ai/api/`)**
  - [ ] `GeminiApiProvider`: gọi Google AI Studio (Gemini Flash/Pro) streaming SSE + hỗ trợ multimodal (text + ảnh cho Vision Fallback)
  - [ ] `OpenAiCompatibleProvider`: hỗ trợ OpenAI, DeepSeek, Groq, OpenRouter, xAI Grok, Custom Local Endpoint với SSE streaming + `StreamJsonParser` Early Stream Abort
  - [ ] Màn hình cấu hình API Key / Endpoint / Model lưu bảo mật (Encrypted storage)
- **Track 2C — Web Account Session Bridge (`ai/web/`)**
  - [ ] `WebSessionBridge`: WebView + `CookieManager` bền vững phiên đăng nhập, màn hình đăng nhập thủ công cho người dùng
  - [ ] Script DOM Injection (`evaluateJavascript` + `MutationObserver`) cho **Gemini Web** và **ChatGPT Web** kèm tiêm `SystemPrompts.WEB_BRIDGE_PROMPT`

### Giai đoạn 3 — Giao diện nổi 60–120fps & Trợ lý giọng nói (`v0.3`)
- [ ] **Overlay & Motion (`overlay/`):**
  - [ ] Quả cầu năng lượng/sóng âm AGSL Shader (Android 13+) + Canvas fallback (Android 8–12) biến dạng trực tiếp theo `onRmsChanged`
  - [ ] Viền màn hình phát sáng (Glowing Edge Border) khi AI đang tự điều khiển + thẻ trạng thái nổi + nút Emergency Stop 1 chạm
  - [ ] Thanh nhập lệnh nổi kính mờ (Glassmorphism) với `spring()` & Haptic Feedback đồng bộ
- [ ] **Voice Loop & Barge-in (`voice/`):**
  - [ ] `SpeechRecognizer` tiếng Việt thời gian thực + stream RMS amplitude
  - [ ] TTS đa nguồn: Android Google TTS (tức thì) + Microsoft Edge Neural TTS (`vi-VN-HoaiMyNeural`, `vi-VN-NamMinhNeural`)
  - [ ] Hội thoại liên tục tự mở lại mic + Barge-in (chạm quả cầu để ngắt lời AI tức thì)
- [ ] **4 phương thức gọi trợ lý:**
  - [ ] `ASSIST` Intent chuẩn Android
  - [ ] `TransparentOverlayActivity` tối ưu ghim vào Smart Sidebar (OriginOS/HyperOS/ColorOS)
  - [ ] Nhấn giữ nút Giảm âm lượng qua `AccessibilityService.onKeyEvent()`
  - [ ] Bong bóng nổi (`SYSTEM_ALERT_WINDOW`) + `MaiTileService` (Quick Settings Tile)

### Giai đoạn 4 — Tối ưu, Mở rộng & Phát hành v1.0 (`v1.0`)
- [ ] **Vision Fallback (`engine/vision/`):** `MediaProjection` chụp màn hình theo yêu cầu (`status == "need_vision"` hoặc cây UI rỗng trên Canvas/Game/WebView)
- [ ] **Wake Word chế độ kép (`voice/wakeword/`):** OpenWakeWord / Vosk offline trong `ForegroundService`, chỉ nghe khi màn hình bật hoặc đang cắm sạc, tự ngủ sau 60s tắt màn hình
- [ ] **Local Action Cache (Room DB):** Lưu chuỗi lệnh lặp lại để chạy cục bộ <0.5s không gọi AI, tự invalidate và gọi lại AI khi chữ ký màn hình thay đổi
- [ ] **Mở rộng nhà cung cấp:** `ClaudeApiProvider`, Web Bridge cho Claude Web & Grok Web
- [ ] **Notification Assistant:** `MaiNotificationListenerService` đọc & trả lời thông báo trực tiếp
- [ ] **Hoàn thiện Open-Source:** Release APK ký tự động, ảnh/GIF demo, hướng dẫn đóng góp đầy đủ

---

## 3. Hợp đồng kiến trúc & Định hướng cải tiến UI/UX (Cho nhiều AI cùng phát triển)

### Phân ranh giới module (tránh xung đột khi nhiều AI làm song song)
- `com.mai.agent.ai.schema.*`: **Core Contract.** Không phá vỡ tương thích ngược của `ActionEnvelope` (tăng `v` nếu đổi cấu trúc lớn).
- `com.mai.agent.ai.*`: Chỉ phụ thuộc vào `ai.schema` và mạng/WebView. Không import trực tiếp `AccessibilityService`.
- `com.mai.agent.engine.*`: Chỉ phụ thuộc vào `ai.schema` và Android Framework. Không chứa logic gọi HTTP AI.
- `com.mai.agent.ui.*` & `com.mai.agent.overlay.*`: Chỉ đọc `StateFlow` và bắn `Intent`/Callback. **Mọi AI chuyên về Design có thể tự do nâng cấp giao diện, animation, shader, typography và màu sắc** trong `ui/` và `overlay/` mà không ảnh hưởng lõi điều khiển.

### Tiêu chuẩn Design & Performance (Mục tiêu app chính chủ 60–120fps)
1. **Main Thread sạch:** Toàn bộ parse JSON, nén cây UI, truy vấn Room, mạng chạy trên `Dispatchers.Default` / `Dispatchers.IO`.
2. **Chuyển động tự nhiên:** Dùng `spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow)` cho overlay & card; đồng bộ `HapticFeedbackType` cho thao tác chính.
3. **Thẩm mỹ tối giản hiện đại:** Hỗ trợ Dark Mode ưu tiên AMOLED (`#0B0D12` surface), glassmorphism tinh tế (tránh lạm dụng blur nặng gây tụt FPS trên máy RAM 4GB), tương phản chữ đạt WCAG AA.

---

## 4. Nhật ký bàn giao giữa các AI (Handoff Log)

| Ngày | AI / Contributor | Giai đoạn / PR | Tóm tắt thay đổi | Kiểm thử / CI | Bước tiếp theo đề xuất |
| :--- | :--- | :--- | :--- | :--- | :--- |
| 2026-12-20 | Gemini (Architect) | Giai đoạn 1 (`main`) | Khởi tạo repo public `MAI`, Gradle Kotlin/Compose, cấu hình CI `docs/ci/build-apk.yml`, `PLAN.md`, `AGENTS.md`, `AiProvider`, JSON Action Schema v1, `StreamJsonParser`, OEM Onboarding & Unit Tests | Unit tests + CI ready | Kích hoạt `.github/workflows/build-apk.yml` rồi bắt đầu Giai đoạn 2: Track 2A (`AgentAccessibilityService` + `UiTreeCompressor`) và Track 2B (`GeminiApiProvider` / `OpenAiCompatibleProvider`) |
