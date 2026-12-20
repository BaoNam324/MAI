# AGENTS.md — Quy ước cộng tác cho nhiều AI Agent trên dự án MAI

File này là hướng dẫn chuẩn cho bất kỳ AI Agent nào (Gemini, Codex, Claude Code, Copilot, Cursor...) tham gia phát triển, sửa lỗi, tối ưu hoặc thiết kế lại giao diện cho **MAI**.

## 0. Bộ Skill tích hợp sẵn trong dự án (BẮT BUỘC ĐỌC THEO TÁC VỤ)

Mọi AI Agent trước khi thực hiện công việc chuyên môn hãy đọc đúng skill tương ứng trong `.agents/skills/`:

| Tác vụ | Skill nội bộ (có sẵn trong repo) | Skill cộng đồng khuyến nghị (`scripts/install-skills.sh`) |
| :--- | :--- | :--- |
| Thiết kế & code giao diện Compose / Material 3 | [`.agents/skills/mai-compose-ui/SKILL.md`](.agents/skills/mai-compose-ui/SKILL.md) | `ui-ux-pro-max`, `frontend-design`, `modern-jetpack-compose` |
| Animation, Spring, Voice Orb, AGSL/Canvas 60–120fps | [`.agents/skills/mai-motion-animation/SKILL.md`](.agents/skills/mai-motion-animation/SKILL.md) | `ui-animation` |
| Tư duy & đề xuất tính năng đặc biệt mới | [`.agents/skills/mai-product-ideation/SKILL.md`](.agents/skills/mai-product-ideation/SKILL.md) | `brainstorming` (`obra/superpowers`) |
| Lõi điều khiển Zero-ADB Accessibility & Safety | [`.agents/skills/mai-accessibility-engine/SKILL.md`](.agents/skills/mai-accessibility-engine/SKILL.md) | — |

## 1. Bất biến kiến trúc & Thiết kế (KHÔNG ĐƯỢC VI PHẠM)

1. **Zero-Dependency tuyệt đối:** Ứng dụng phải chạy hoàn chỉnh chỉ bằng 1 file `.apk`. Cấm đưa vào bất kỳ phụ thuộc nào yêu cầu Root, Shizuku, Wireless ADB hoặc máy tính.
2. **Độ phủ thiết bị:** Luôn giữ `minSdk = 26` (Android 8.0+), `targetSdk = 35`. Không sử dụng API chỉ có trên Android 13/14+ (như AGSL `RuntimeShader`) mà không có nhánh fallback chạy mượt trên API 26–32.
3. **Thiết kế phẳng, tinh gọn (Cấm phân nhánh như cành cây):**
   - Không chia menu tầng tầng lớp lớp, không đẻ thêm nhiều nhánh màn hình phụ hay tab lồng tab làm rối thẩm mỹ app.
   - Luồng người dùng tối đa **2 tầng** (màn hình/quả cầu chính → tối đa 1 sheet hoặc thẻ chi tiết gọn gàng). Tính năng mới phải hòa nhập tự nhiên qua giọng nói, thanh lệnh hoặc thẻ ngữ cảnh.
4. **Tối ưu máy RAM 4GB & 60–120fps:**
   - Cấm thực hiện I/O, JSON parsing, duyệt cây `AccessibilityNodeInfo` hoặc gọi mạng trên Main Thread.
   - Luôn giải phóng tài nguyên (hủy `CoroutineScope`, đóng stream ngay khi Early Stream Abort kích hoạt).
5. **An toàn (Safety Guardrails):** Không bao giờ bỏ qua bước kiểm tra `SafetyGuardrail` với các hành động có `risk == "high"`, `confirm == true` hoặc trên màn hình nhạy cảm (ngân hàng, thanh toán, xóa dữ liệu, gửi tin nhắn).
6. **Tương thích ROM nội địa Trung:** Mọi tính năng nền/gọi nhanh phải cân nhắc hạn chế của OriginOS (iQOO/vivo), HyperOS/MIUI (Xiaomi), ColorOS (OPPO/Realme/OnePlus).

## 2. Quy trình làm việc cho AI Agent

1. **Đọc ngữ cảnh trước khi code:** Đọc `PLAN.md` để biết tiến độ hiện tại và chọn 1 mục chưa hoàn thành `[ ]` (hoặc mục cải tiến UI/UX/Refactor cụ thể).
2. **Tạo nhánh rõ ràng:**
   - `feat/<scope>` — tính năng mới (ví dụ `feat/accessibility-compressor`, `feat/gemini-api-provider`)
   - `design/<scope>` — nâng cấp UI/UX, motion, shader (ví dụ `design/onboarding-glass-refresh`)
   - `fix/<scope>` — sửa lỗi hoặc tối ưu hiệu năng
   - `innovation/<id-scope>` — hiện thực hóa ý tưởng từ Signature Innovation Lab (ví dụ `innovation/inn01-self-evolving-harness`)
3. **Giữ sạch ranh giới package:**
   - `ai/schema/` chỉ chứa data models, parser, prompt chuẩn — không import Android UI hay Accessibility.
   - `engine/` không gọi trực tiếp HTTP/AI Provider.
   - `ui/` và `overlay/` chỉ giao tiếp qua `StateFlow` và interface.
4. **Kiểm tra biên dịch & Test bắt buộc:**
   - Mọi thay đổi phải vượt qua workflow CI (`gradle testDebugUnitTest assembleDebug`).
   - Nếu sửa `ai/schema/`, `StreamJsonParser`, `OemProfile` hoặc `UiTreeCompressor`, bắt buộc thêm/cập nhật Unit Test tương ứng.
5. **Đề xuất tính năng đặc biệt (Signature Innovation):**
   - Mỗi AI khi tham gia được khuyến khích tư duy và đóng góp **1 hoặc nhiều tính năng đặc biệt, độc đáo** (không giới hạn ở tự cải thiện) vào mục **4. Signature Innovation Lab** của `PLAN.md`, miễn là giữ giao diện phẳng, đẹp, không phân nhánh rối rắm.
6. **Cập nhật `PLAN.md` trước khi kết thúc (BẮT BUỘC):**
   - Đánh dấu `[x]` các mục đã hoàn thành và cập nhật tỷ lệ % trong **Status Dashboard**.
   - Cập nhật trạng thái các mục Innovation (`Proposed` / `Approved` / `In Progress` / `Shipped`).
   - Thêm 1 dòng vào bảng **Nhật ký bàn giao giữa các AI (Handoff Log)** nêu rõ bạn đã làm gì và gợi ý bước tiếp theo cho AI kế tiếp.

## 3. Hướng dẫn cho AI chuyên cải tiến Design / UI / UX

Bạn được toàn quyền đề xuất và nâng cấp giao diện trong `app/src/main/java/com/mai/agent/ui/`, `onboarding/` và `overlay/` với các nguyên tắc:
- **Phẳng & tinh tế (First-Party OS Feel):** Tối giản cấu trúc điều hướng (<= 2 tầng), không phân nhánh rối như cành cây, ít chữ thừa, nhấn mạnh trạng thái trực quan (badge quyền, nhịp sóng âm, viền phát sáng).
- Tách component nhỏ có `@Preview` để dễ kiểm tra và tái sử dụng.
- Giữ hỗ trợ tiếng Việt có dấu tự nhiên, rõ ràng; tránh hardcode chuỗi nếu có thể đưa vào `strings.xml` hoặc object resource có cấu trúc.

## 4. Quy tắc tiến hóa JSON Action Schema

- Hiện tại là `schema v1` (`ActionEnvelope.v = 1`).
- Khi thêm thuộc tính mới vào `AgentAction`, **luôn đặt giá trị mặc định** để không làm hỏng prompt hoặc cache cũ.
- Khi thêm loại action mới, cập nhật đồng bộ:
  1. `AgentAction` sealed interface trong `ActionEnvelope.kt`
  2. `SystemPrompts.kt`
  3. Bộ thực thi tương ứng trong `engine/executor/`
  4. Unit test trong `ActionEnvelopeTest.kt`
