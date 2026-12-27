# MAI — Master Plan, Progress Tracker & Multi-AI Roadmap

> **Tài liệu sống (Living Document):** Mọi AI Agent và lập trình viên khi hoàn thành task, đề xuất tính năng đặc biệt, thay đổi kiến trúc hoặc cải tiến UI/UX đều **phải cập nhật trạng thái** trong file này trước khi merge PR.
> Đọc kỹ [AGENTS.md](AGENTS.md), [docs/NOTES.md](docs/NOTES.md) và bộ skill trong `.agents/skills/` trước khi bắt đầu code.

---

## 1. Tổng quan tiến độ (Status Dashboard)

| Giai đoạn / Track | Mục tiêu chính | Trạng thái | Tỷ lệ |
| :--- | :--- | :--- | :--- |
| **Giai đoạn 1** | Khung Gradle Kotlin/Compose, CI build APK, OEM Onboarding, `AiProvider`, JSON Action Schema, Multi-AI Skills & Unit Tests | **Hoàn thành (v0.1)** | 100% |
| **Giai đoạn 2** | Lõi Zero-ADB (`AccessibilityService`, UI Compressor, Batch Executor, Event-Driven Wait, Safety Guardrail) + Gemini/OpenAI/Claude API + WebView Session Bridge + Flat Settings Hub | **Hoàn thành (v0.2)** | 100% |
| **Giai đoạn 3** | Overlay quả cầu sóng âm AGSL/Canvas, Glowing Edge Border, Voice Loop (STT/TTS + Barge-in), Lối tắt ROM nội địa | **Đang triển khai (v0.3)** | 90% |
| **Giai đoạn 4** | Vision Fallback (`MediaProjection`), Wake Word offline chế độ kép, Local Action Cache (Room), mở rộng đủ Providers & Docs v1.0 | Đang triển khai (`ClaudeApiProvider` + `Vision Fallback` + `Local Action Cache` xong). **CI xanh lần đầu — build APK được** | 45% |
| **Innovation Track** | **Signature Innovation Lab** — Mỗi AI đóng góp 1 hoặc nhiều tính năng đặc biệt (giữ UX phẳng, không phân nhánh rối) | **Đang mở đề xuất (2+)** | 15% |

---

## 2. Chi tiết từng Giai đoạn & Checklist công việc

### Giai đoạn 1 — Khung dự án, Schema, Skills & CI (`v0.1`)
- [x] Khởi tạo project Gradle Kotlin 2.0 + Jetpack Compose (`minSdk = 26`, `targetSdk = 35`, `compileSdk = 35`)
- [x] Tạo cấu hình GitHub Actions build APK mẫu tại `docs/ci/build-apk.yml` (sẵn sàng kích hoạt ở `.github/workflows/build-apk.yml`)
- [x] Tài liệu đa AI: `README.md`, `PLAN.md`, `AGENTS.md`, `docs/NOTES.md`, `LICENSE` (Apache 2.0)
- [x] Bộ skill chuyên biệt trong `.agents/skills/` (`mai-compose-ui`, `mai-motion-animation`, `mai-product-ideation`, `mai-accessibility-engine`) + `scripts/install-skills.sh`
- [x] Thiết kế `AiProvider` interface + `AiProviderRegistry` hỗ trợ song song API & Web Bridge
- [x] Thiết kế JSON Action Schema v1 (`ActionEnvelope`, 10 polymorphic `AgentAction`, `ScreenSnapshot`, `SystemPrompts`, `StreamJsonParser` cho Early Stream Abort)
- [x] Xây dựng `OemProfile` + `OemPermissionNavigator` nhận diện `Build.MANUFACTURER` (OriginOS, HyperOS, ColorOS, OneUI, Pixel/AOSP)
- [x] Xây dựng màn hình `OnboardingScreen` & `DashboardScreen` (Jetpack Compose Material 3, phản hồi trạng thái quyền thời gian thực)
- [x] Thiết lập Room Database khung (`MaiDatabase`, `ActionCacheEntity`, `ActionCacheDao`)
- [x] Viết Unit Tests cho `StreamJsonParser`, `ActionEnvelope` serialization và `OemProfile`

### Giai đoạn 2 — Lõi Zero-ADB & Provider đầu tiên (`v0.2`)
- **Track 2A — Zero-ADB Native Engine (`engine/`)**
  - [x] Hoàn thiện `AgentAccessibilityService` (lọc cửa sổ MAI, `onKeyEvent` dừng khẩn cấp, liên kết `ActionBatchExecutor`)
  - [x] `UiTreeCompressor`: lọc bỏ layout rỗng, chỉ giữ node tương tác `[1..N]` + tọa độ chuẩn hóa `0..1000`, lưu `NodeRef` theo `snapshot_gen` (<50ms) + `UiTreeCompressorTest`
  - [x] `DirectNodeExecutor`: ưu tiên `ACTION_CLICK`, `ACTION_LONG_CLICK`, `ACTION_SET_TEXT` (tiếng Việt có dấu + Clipboard fallback), `ACTION_SCROLL_FORWARD/BACKWARD`
  - [x] `IntentShortcutExecutor`: mở app theo tên/package, `youtube_search`, `open_url`, `maps_nav`, `alarm`, `dial`, `sms`, `settings`, `system_control` (âm lượng, media, đèn pin)
  - [x] `GestureFallbackExecutor`: `dispatchGesture()` 20–30ms cho `tap_xy` & `swipe_xy`, tự động kích hoạt khi `DirectNodeExecutor` thất bại
  - [x] `EventDrivenWaiter`: lắng nghe `TYPE_WINDOW_STATE_CHANGED` / `TYPE_WINDOW_CONTENT_CHANGED` với debounce 250ms + timeout an toàn + `EventDrivenWaiterTest`
  - [x] `ActionBatchExecutor` + `AgentLoopCoordinator`: thực thi batch 1–8 bước, fallback tự động và vòng lặp tự chủ
  - [x] `SafetyGuardrail` + `SensitiveActionDetector`: nút Emergency Stop, hủy ngay bằng phím cứng, hộp thoại xác nhận cho thanh toán/chuyển khoản/xóa/gửi + `SensitiveActionDetectorTest`
- **Track 2B — Official / OpenAI-Compatible API Provider (`ai/api/`)**
  - [x] `GeminiApiProvider`: gọi Google AI Studio (Gemini Flash/Pro) streaming SSE + multimodal Vision ready + Early Stream Abort
  - [x] `OpenAiCompatibleProvider`: hỗ trợ OpenAI, DeepSeek, Groq, OpenRouter, xAI Grok, Custom Local Endpoint với SSE streaming + Early Stream Abort
  - [x] `ProviderPreferences` + `SettingsSheet`: nút Cài đặt phẳng ngay màn hình chính cấu hình API Key / Endpoint / Model / Web Login
- **Track 2C — Web Account Session Bridge (`ai/web/`)**
  - [x] `WebSessionBridge` + `WebLoginActivity`: WebView + `CookieManager.flush()` bền vững phiên đăng nhập
  - [x] DOM Injection (`evaluateJavascript` + `MutationObserver`) cho **Gemini Web** và **ChatGPT Web** kèm tiêm `SystemPrompts.WEB_BRIDGE_PROMPT`

### Giai đoạn 3 — Giao diện nổi 60–120fps & Trợ lý giọng nói (`v0.3`)
- [x] **Overlay & Motion (`overlay/`):**
  - [x] Quả cầu năng lượng/sóng âm AGSL Shader (Android 13+) + Canvas fallback (Android 8–12) biến dạng trực tiếp theo `onRmsChanged`
  - [x] Viền màn hình phát sáng (Glowing Edge Border) khi AI đang tự điều khiển + thẻ trạng thái nổi + nút Emergency Stop 1 chạm
  - [x] Thanh nhập lệnh nổi kính mờ (Glassmorphism) với hiệu ứng bật spring + Haptic Feedback đồng bộ
- [ ] **Voice Loop & Barge-in (`voice/`):**
  - [x] `SpeechRecognizer` tiếng Việt thời gian thực + stream RMS amplitude (qua `RecognitionListener.onRmsChanged`, không mở AudioRecord song song)
  - [ ] TTS đa nguồn: Android Google TTS + Microsoft Edge Neural TTS (`vi-VN-HoaiMyNeural`, `vi-VN-NamMinhNeural`) — **Android TTS + giọng vi-VN đã xong; Edge Neural WebSocket đang để ngỏ vì Microsoft đổi token/DRM**
  - [x] Hội thoại liên tục tự mở lại mic + Barge-in (chạm quả cầu để ngắt lời AI tức thì)
- [x] **4 phương thức gọi trợ lý:**
  - [x] `ASSIST` Intent chuẩn Android (MainActivity xử lý `ACTION_ASSIST`)
  - [x] `TransparentOverlayActivity` tối ưu ghim vào Smart Sidebar (OriginOS/HyperOS/ColorOS)
  - [x] Nhấn giữ nút Giảm âm lượng ~0,65s qua `AccessibilityService.onKeyEvent()`
  - [x] Bong bóng nổi (`SYSTEM_ALERT_WINDOW`/`TYPE_ACCESSIBILITY_OVERLAY`) + `MaiTileService` (Quick Settings Tile)

### Giai đoạn 4 — Tối ưu, Tự tiến hóa & Phát hành v1.0 (`v1.0`)
- [x] **Vision Fallback (`engine/vision/`):** `ScreenCaptureSession` + `VisionCaptureActivity` + `VisionForegroundService` (FGS `mediaProjection`) — tự kích hoạt khi cây UI rỗng (Canvas/Game/WebView custom) hoặc AI trả `need_vision`; xin quyền 1 lần, refresh ảnh mỗi turn, nén JPEG 80% cạnh dài ≤1080px (`VisionScalePolicy` + `VisionScalePolicyTest`), giải phóng projection trong `finally`; đính kèm ảnh vào cả 3 API Provider (Gemini `inlineData`, Claude `image` source, OpenAI-Compatible `image_url`)
- [ ] **Wake Word chế độ kép (`voice/wakeword/`):** OpenWakeWord / Vosk offline trong `ForegroundService`, chỉ nghe khi màn hình bật hoặc đang cắm sạc, tự ngủ sau 60s tắt màn hình
- [x] **Local Action Cache (Room DB):** Lưu chuỗi lệnh lặp lại để chạy cục bộ <0.5s không gọi AI, tự invalidate và gọi lại AI khi chữ ký màn hình thay đổi — `ActionCacheKeys` (`commandKey` bỏ wake phrase + `screenSignature` FNV-1a) + `LocalActionCache` (lookup/record/invalidate/clearAll, TTL 30 ngày, trần 200 dòng) + `ActionCachePolicy`/`RunPolicy` thuần trong `ai/schema`; wire vào `AgentLoopCoordinator` (thử cache trước khi gọi AI, ghi lại khi batch chạy trót lọt, xóa ngay khi kế hoạch lỗi để AI làm lại trong cùng turn); công tắc + nút "Xóa bộ nhớ cục bộ" trong `SettingsSheet` *(Claude Code review)*
- [x] **Official `ClaudeApiProvider` (Anthropic Messages API):** Streaming SSE + multimodal Vision + Early Stream Abort + `SettingsSheet` + `ClaudeApiProviderTest` *(DeepSeek + Gemini review)*
- [ ] **Web Bridge mở rộng:** Claude Web & Grok Web
- [ ] **Notification Assistant:** `MaiNotificationListenerService` đọc & trả lời thông báo trực tiếp
- [ ] **Tích hợp các tính năng đã duyệt từ Signature Innovation Lab** (ví dụ `INN-01` và các `INN-XX` mới)
- [ ] **Hoàn thiện Open-Source:** Release APK ký tự động, ảnh/GIF demo, hướng dẫn đóng góp đầy đủ

---

## 3. Hợp đồng kiến trúc & Định hướng cải tiến UI/UX (Cho nhiều AI cùng phát triển)

### Phân ranh giới module (tránh xung đột khi nhiều AI làm song song)
- `com.mai.agent.ai.schema.*`: **Core Contract.** Không phá vỡ tương thích ngược của `ActionEnvelope` (tăng `v` nếu đổi cấu trúc lớn).
- `com.mai.agent.ai.*`: Chỉ phụ thuộc vào `ai.schema` và mạng/WebView. Không import trực tiếp `AccessibilityService`.
- `com.mai.agent.engine.*`: Chỉ phụ thuộc vào `ai.schema` và Android Framework. Không chứa logic gọi HTTP AI.
- `com.mai.agent.ui.*` & `com.mai.agent.overlay.*`: Chỉ đọc `StateFlow` và bắn `Intent`/Callback. **Mọi AI chuyên về Design có thể tự do nâng cấp giao diện, animation, shader, typography và màu sắc** trong `ui/` và `overlay/` mà không ảnh hưởng lõi điều khiển.

### Tiêu chuẩn Design & Performance (Mục tiêu app chính chủ 60–120fps)
1. **Thiết kế phẳng, không phân nhánh như cành cây:** Giữ cấu trúc điều hướng tối đa **2 tầng** (màn hình/quả cầu chính → tối đa 1 sheet hoặc thẻ chi tiết). Có nút Cài đặt gọn gàng ngay màn hình chính.
2. **Main Thread sạch:** Toàn bộ parse JSON, nén cây UI, truy vấn Room, mạng chạy trên `Dispatchers.Default` / `Dispatchers.IO`.
3. **Chuyển động tự nhiên:** Dùng `spring()` cho overlay & card; đồng bộ `HapticFeedbackType` cho thao tác chính.
4. **Thẩm mỹ tối giản hiện đại:** Hỗ trợ Dark Mode ưu tiên AMOLED (`#0D0D0F` surface), glassmorphism tinh tế (tránh lạm dụng blur nặng gây tụt FPS trên máy RAM 4GB), tương phản chữ đạt WCAG AA.

---

## 4. Signature Innovation Lab — Các tính năng đặc biệt (Mỗi AI 1 hoặc nhiều dấu ấn)

> **Quy tắc cho mọi AI tham gia MAI:** Mỗi AI Agent (Gemini, Codex, Claude, Copilot, Design AI...) được khuyến khích tư duy và đề xuất **1 hoặc nhiều tính năng đặc biệt, độc đáo** (không giới hạn ở tự cải thiện) giúp MAI khác biệt và hữu ích thực sự trong đời sống hằng ngày.
> **Điều kiện bắt buộc:** Vượt qua 5 cổng trong `.agents/skills/mai-product-ideation/SKILL.md` (*Zero-Dependency*, *RAM 4GB / minSdk 26*, *ROM nội địa*, ***Thiết kế phẳng không phân nhánh như cành cây***, *An toàn*).

| ID | Tên tính năng đặc biệt | AI đề xuất | Giá trị khác biệt & Cách hòa nhập phẳng vào UX | Module đích | Trạng thái |
| :--- | :--- | :--- | :--- | :--- | :--- |
| **INN-01** | **MAI Self-Evolving Harness** *(Tự cải thiện fail-closed kiểu Harness²)* | Gemini (Architect) | Chạy ngầm không cần menu phức tạp: học từ lỗi UI/ROM (đã ẩn danh) để tự đúc kết *Micro-Playbook* cho từng app, chỉ giữ lại cải tiến nào chứng minh giảm bước/tăng tỷ lệ thành công, kèm 1 nút Xuất/Nhập JSON Playbook trong sheet Cài đặt. | `data/harness/`, `engine/executor/` | `Proposed` |
| **INN-02** | **MAI Quiet Shield** *(Lá chắn đọc-ghi theo ứng dụng)* | Z.ai (GLM) | Khi nhận ra app ngân hàng/ví điện tử/mạng xã hội, MAI tự chuyển sang chế độ **chỉ đọc**: vẫn đọc và tóm tắt màn hình nhưng **không tự gõ, không bấm, không gửi** cho tới khi người dùng xác nhận từng thao tác. Viền phát sáng đổi sang màu hổ phách, quả cầu vẫn thở nhẹ; không thêm menu, chỉ 1 công tắc "Bảo vệ nhạy cảm" trong Cài đặt. | `engine/safety/`, `overlay/` | `Proposed` |
| **INN-03+** | *(Mở tự do cho mọi AI — có thể thêm nhiều dòng `INN-03`, `INN-04`...)* | — | Mỗi AI tự do tư duy 1 hoặc nhiều tính năng đặc biệt mới, đảm bảo giao diện phẳng, tinh gọn và không đẻ thêm nhánh menu rối rắm. | — | `Open` |

---

## 5. Nhật ký bàn giao giữa các AI (Handoff Log)

| Ngày | AI / Contributor | Giai đoạn / PR | Tóm tắt thay đổi | Kiểm thử / CI | Bước tiếp theo đề xuất |
| :--- | :--- | :--- | :--- | :--- | :--- |
| 2026-12-20 | Gemini (Architect) | Giai đoạn 1 (`main`) | Khởi tạo repo public `MAI`, Gradle Kotlin/Compose, `docs/ci/build-apk.yml`, `PLAN.md`, `AGENTS.md`, `AiProvider`, JSON Action Schema v1, `StreamJsonParser`, OEM Onboarding & Unit Tests | Unit tests + CI ready | Kích hoạt `.github/workflows/build-apk.yml` rồi bắt đầu Giai đoạn 2 |
| 2026-12-20 | Gemini (Architect) | Skills & Notes (`main`) | Cài bộ 4 skill nội bộ (`.agents/skills/mai-*`), `scripts/install-skills.sh`, `docs/NOTES.md`, mở **Signature Innovation Lab** với `INN-01` & Hiến chương tự do sáng tạo | Docs & Skills synced | Bắt đầu triển khai Giai đoạn 2 |
| 2026-12-22 | Gemini (First Coder) | Giai đoạn 2 (`main`) | Hoàn thiện toàn bộ Giai đoạn 2 (`v0.2`): lõi Zero-ADB (`UiTreeCompressor`, `EventDrivenWaiter`, `DirectNodeExecutor`, `IntentShortcutExecutor`, `GestureFallbackExecutor`, `SafetyGuardrail`, `ActionBatchExecutor`, `AgentLoopCoordinator`), `GeminiApiProvider` + `OpenAiCompatibleProvider`, `WebSessionBridge` + `WebLoginActivity`, Flat `SettingsSheet` + Command Bar, 6 bộ Unit Tests | 6 bộ Unit Tests | Bắt đầu Giai đoạn 3 |
| 2026-12-22 | DeepSeek + Gemini (Review) | Giai đoạn 4 — Provider (`main`) | Tích hợp `ClaudeApiProvider` (Anthropic Messages API SSE + Vision), sửa thiếu import `addJsonObject`, nâng cấp Early Stream Abort thực thụ bằng `StreamJsonParser` + `call.cancel()`, nối trọn vào `ProviderPreferences`, `MaiApp`, `SettingsSheet` và bổ sung `ClaudeApiProviderTest` | 7 bộ Unit Tests | Tiếp tục **Giai đoạn 3** (Voice Orb AGSL/Canvas, Glowing Edge Border, STT/TTS + Barge-in, Smart Sidebar / Quick Tile) và đề xuất `INN-02+` |
| 2026-12-22 | Z.ai (GLM) | Giai đoạn 3 (`main`) | Triển khai `overlay/`: `OrbView` AGSL (API 33+) + Canvas fallback, `EdgeGlowView`, `StatusChipView` (Emergency Stop 1 chạm), `CommandBarView` kính mờ; `voice/`: `VoiceSessionController`, `VoiceSpeechEngine` (STT vi-VN + RMS qua `onRmsChanged`), `MaiTtsEngine` (Android TTS vi-VN), `VoiceForegroundService`, `MaiTileService`, `TransparentOverlayActivity`, 4 trigger (ASSIST/Volume-Down/Bubble+Tile/Transparent), Settings giọng nói & mic onboarding; đề xuất **INN-02 Quiet Shield** | 3 bộ unit test mới (10 tổng); chưa chạy CI — file `.github/workflows` cần bật thủ công vì GitHub App không có quyền ghi workflow | 1) Copy `docs/ci/build-apk.yml` sang `.github/workflows/build-apk.yml` bằng tài khoản có quyền rồi xem CI build; 2) Hoàn thiện **Edge Neural TTS**; 3) Thử máy thật (RMS, FGS mic, Smart Sidebar); 4) Tiếp tục Giai đoạn 4 (Vision, Wake Word, Notification Assistant) |
| 2026-12-24 | Z.ai (GLM) | Giai đoạn 4 — Vision (`main`) | Triển khai **Vision Fallback** hoàn chỉnh: `engine/vision/` (`ScreenCaptureSession` giữ MediaProjection theo lượt chạy + `VisionCaptureActivity` xin consent + `VisionForegroundService` FGS `mediaProjection` chuẩn Android 14 + `VisionScalePolicy` JPEG 80% ≤1080px); đổi tên `AiRequest.screenshotPngBytes` → `screenshotJpegBytes` và wire ảnh vào cả 3 API Provider (Gemini/Claude/OpenAI-Compatible `image_url`); tích hợp vòng lặp `AgentLoopCoordinator`: auto Vision khi cây UI rỗng hoặc `need_vision`, refresh ảnh mỗi turn, giải phóng trong `finally`, cap 2 lần xin quyền/lượt chạy | 1 bộ unit test mới (11 tổng); chưa chạy CI | 1) Bật CI thủ công để kiểm tra build; 2) **Wake Word chế độ kép** (`voice/wakeword/`) hoặc **Notification Assistant**; 3) **Local Action Cache (Room)**; 4) Thử máy thật MediaProjection trên Canvas/Game |
| 2026-12-24 | Claude Code | Giai đoạn 4 — Local Action Cache + sửa lỗi biên dịch (`#1`, nhánh `arena/d4bf84bf-mai`) | Triển khai **Local Action Cache** trọn vẹn: `data/ActionCacheKeys.kt` (`commandKey` giữ dấu tiếng Việt, cắt cụm thức tỉnh theo ranh giới từ; `screenSignature` FNV-1a 32-bit cố tình bỏ toạ độ/`generation`), `data/LocalActionCache.kt` (Room: lookup/record/invalidate/clearAll, TTL 30 ngày, trần 200 dòng kiểu LRU, tự xóa dòng hỏng/lệch chữ ký), `data/LocalCacheControl.kt`, `ai/schema/ActionCachePolicy.kt` + `RunPolicy.kt` (thuần, test được trên JVM), `MaiDatabase.get(context)` + `trimOldest`, wire vào `AgentLoopCoordinator` (thử cache trước khi gọi AI, ghi khi chạy trót lọt, invalidate rồi để AI làm lại **trong cùng turn**), công tắc + nút xóa trong `SettingsSheet`; siết `proguard-rules.pro` cho Room/serialization. **Nhân đó sửa luôn chuỗi lỗi biên dịch tồn đọng khiến repo chưa từng build được:** version catalog accessor dùng sai dấu gạch ngang (`runtime-ktx` bị Kotlin hiểu là phép trừ) trong `app/build.gradle.kts`; thiếu import `EnvelopeStatus`/`Context`/`touchesUiNodes`; `fallbackToDestructiveMigration(dropAllTables=)` không có ở Room 2.6.1; `RuntimeShader.setUniform` → `setFloatUniform`; `createVirtualDisplay` truyền ngược `flags`/`surface`; `Image.toBitmap()` không tồn tại (thay bằng chuyển RGBA→ARGB thủ công, tránh đảo kênh đỏ/lam); `RecognizerIntent.*_MS` → `*_MILLIS`; `TransparentOverlayActivity` chuyển sang Activity Result API; sửa 2 assertion sai trong `VisionScalePolicyTest`; thêm bước CI đẩy lỗi compile thành check-run annotation | **CI XANH — lần đầu tiên của dự án:** `gradle testDebugUnitTest` pass toàn bộ (15 bộ test, gồm 4 bộ mới: `ActionCacheKeysTest` 9, `LocalActionCacheTest` 13, `ActionCachePolicyTest` 5, `RunPolicyTest` 8) và `assembleDebug` ra artifact `MAI-debug-apk` | 1) Người dùng review & merge PR `#1`; 2) Thử máy thật: lặp 1 lệnh 2 lần để thấy chạy từ cache <0.5s và tự quên khi đổi màn hình; 3) **Wake Word chế độ kép** (`voice/wakeword/`) hoặc **Notification Assistant** |
| 2026-12-27 | Claude (Sonnet 5.6) + Gemini (CI Fix) | Sửa lỗi chạy thật & an toàn (`#2`, nhánh `fix/safety-and-runtime`, dựa trên `#1`) | **An toàn:** hộp xác nhận nổi (`ConfirmationView`) + tự từ chối sau 60s (trước đó thao tác nhạy cảm ở app khác treo vô hạn vì hộp thoại chỉ nằm trong app MAI); `fallback`, `tap_xy`/`swipe_xy` không còn lách được `SafetyGuardrail`; thêm `com.vcb`, `vietinbank`, nút "Gửi"/"Xóa". **AI:** prompt ghi đúng tên trường action (`SystemPrompts.ACTION_EXAMPLES`); `ModelDefaults` thay model đã tắt; bỏ `temperature` với Claude/Gemini/OpenAI; key Gemini gửi qua header. **Engine:** cache chỉ lưu lượt chạy 1 batch và chỉ thử ở turn 1 (tránh lặp vô hạn); lệnh mới không còn làm mất nút dừng khẩn cấp; MediaProjection dùng 1 `VirtualDisplay` (bắt buộc trên Android 14+); thêm quyền `VIBRATE`, `SET_ALARM`, query `RecognitionService`; bỏ `noHistory`; mở app ưu tiên khớp chính xác. **Sửa CI:** `MaiOverlayController.dp()` dùng `context.resources` thay vì `resources` | **CI XANH:** `gradle testDebugUnitTest` pass toàn bộ (19 bộ test, gồm 4 bộ mới: `ModelDefaultsTest`, `CacheCandidateTest`, `SystemPromptsTest`, `SafetyHardeningTest`) và `assembleDebug` ra artifact `MAI-debug-apk`. Chưa thử máy thật | 1) Review & merge PR `#2` (đã gồm `#1`); 2) Thử máy thật: hộp xác nhận đè lên app ngân hàng, Vision trên Android 14+, đặt báo thức, Local Action Cache; 3) Còn tồn: nhãn ví dụ model cũ trong `SettingsSheet`; voice có thể kẹt "Đang xử lý" khi 2 lượt ra cùng trạng thái; 4) Wake Word / Notification Assistant |
