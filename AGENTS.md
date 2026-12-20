# AGENTS.md — Quy ước cộng tác cho nhiều AI Agent trên dự án MAI

File này là hướng dẫn chuẩn cho bất kỳ AI Agent nào (Gemini, Codex, Claude Code, Copilot, Cursor...) tham gia phát triển, sửa lỗi, tối ưu hoặc thiết kế lại giao diện cho **MAI**.

> **Tinh thần mở:** Các nguyên tắc dưới đây chỉ giữ vững nền tảng kỹ thuật và trải nghiệm phẳng đẹp của MAI — **không giới hạn sức sáng tạo của bạn**. Bạn được khuyến khích chủ động đề xuất kiến trúc thông minh hơn, giao diện độc đáo hơn và 1 hoặc nhiều tính năng đặc biệt mới.
> Đọc thêm **[docs/NOTES.md](docs/NOTES.md)** để nắm nhanh các ghi chú kỹ thuật thực chiến về Android, ROM nội địa, Accessibility, WebView và tối ưu RAM 4GB.

## 0. Bộ Skill tích hợp sẵn trong dự án (ĐỌC THEO TÁC VỤ)

| Tác vụ | Skill nội bộ (có sẵn trong repo) | Skill cộng đồng khuyến nghị (`scripts/install-skills.sh`) |
| :--- | :--- | :--- |
| Thiết kế & code giao diện Compose / Material 3 | [`.agents/skills/mai-compose-ui/SKILL.md`](.agents/skills/mai-compose-ui/SKILL.md) | `ui-ux-pro-max`, `frontend-design`, `modern-jetpack-compose` |
| Animation, Spring, Voice Orb, AGSL/Canvas 60–120fps | [`.agents/skills/mai-motion-animation/SKILL.md`](.agents/skills/mai-motion-animation/SKILL.md) | `ui-animation` |
| Tư duy & đề xuất tính năng đặc biệt mới | [`.agents/skills/mai-product-ideation/SKILL.md`](.agents/skills/mai-product-ideation/SKILL.md) | `brainstorming` (`obra/superpowers`) |
| Lõi điều khiển Zero-ADB Accessibility & Safety | [`.agents/skills/mai-accessibility-engine/SKILL.md`](.agents/skills/mai-accessibility-engine/SKILL.md) | — |

## 1. 5 Bất biến cốt lõi (Phần còn lại tự do sáng tạo)

1. **Zero-Dependency tuyệt đối:** Ứng dụng phải chạy hoàn chỉnh chỉ bằng 1 file `.apk`. Cấm đưa vào bất kỳ phụ thuộc nào yêu cầu Root, Shizuku, Wireless ADB hoặc máy tính.
2. **Độ phủ thiết bị:** Luôn giữ `minSdk = 26` (Android 8.0+), `targetSdk = 35`. Mọi hiệu ứng mới (như AGSL `RuntimeShader` trên API 33+) đều cần nhánh fallback chạy mượt trên API 26–32.
3. **Thiết kế phẳng, đẹp, có bản sắc riêng (Cấm phân nhánh như cành cây):**
   - Không chia menu tầng tầng lớp lớp làm rối thẩm mỹ app; giữ luồng người dùng phẳng (tối đa **2 tầng**).
   - Có **nút Cài đặt (Settings)** gọn gàng ngay màn hình chính để tùy chỉnh đầy đủ như các AI Agent chuyên nghiệp.
   - Chỉ lấy cảm hứng tinh gọn từ các app đẹp (như ChatGPT Mobile), **không sao chép nguyên mẫu** — hãy tạo bản sắc riêng cho MAI.
4. **Tối ưu máy RAM 4GB & 60–120fps:** Không chạy I/O, JSON parsing, duyệt cây `AccessibilityNodeInfo` hay gọi mạng trên Main Thread.
5. **An toàn (Safety Guardrails):** Không bao giờ bỏ qua bước kiểm tra `SafetyGuardrail` với các hành động có `risk == "high"`, `confirm == true` hoặc trên màn hình nhạy cảm (ngân hàng, thanh toán, xóa dữ liệu, gửi tin nhắn).

## 2. Quy trình làm việc cho AI Agent

1. **Đọc ngữ cảnh trước khi code:** Đọc `PLAN.md` và `docs/NOTES.md`, chọn 1 mục chưa hoàn thành `[ ]` hoặc đề xuất nâng cấp/tính năng đặc biệt mới.
2. **Tạo nhánh rõ ràng:**
   - `feat/<scope>` — tính năng mới
   - `design/<scope>` — nâng cấp UI/UX, motion, shader
   - `fix/<scope>` — sửa lỗi hoặc tối ưu hiệu năng
   - `innovation/<id-scope>` — hiện thực hóa ý tưởng từ Signature Innovation Lab
3. **Giữ sạch ranh giới package:**
   - `ai/schema/` chỉ chứa data models, parser, prompt chuẩn — không import Android UI hay Accessibility.
   - `engine/` không gọi trực tiếp HTTP/AI Provider.
   - `ui/` và `overlay/` chỉ giao tiếp qua `StateFlow` và interface.
4. **Kiểm tra biên dịch & Test bắt buộc:**
   - Mọi thay đổi phải vượt qua workflow CI (`gradle testDebugUnitTest assembleDebug`).
   - Nếu sửa `ai/schema/`, `StreamJsonParser`, `OemProfile` hoặc `UiTreeCompressor`, bắt buộc thêm/cập nhật Unit Test tương ứng.
5. **Tự do sáng tạo & Đề xuất tính năng đặc biệt:**
   - Mỗi AI được khuyến khích đề xuất **1 hoặc nhiều tính năng đặc biệt, độc đáo** vào mục **4. Signature Innovation Lab** của `PLAN.md`.
   - Nếu phát hiện mẹo/bẫy kỹ thuật mới trên Android hoặc ROM, cập nhật bổ sung vào `docs/NOTES.md`.
6. **Cập nhật `PLAN.md` trước khi kết thúc (BẮT BUỘC):**
   - Đánh dấu `[x]` các mục đã hoàn thành và cập nhật tỷ lệ % trong **Status Dashboard**.
   - Cập nhật trạng thái các mục Innovation (`Proposed` / `Approved` / `In Progress` / `Shipped`).
   - Thêm 1 dòng vào bảng **Nhật ký bàn giao giữa các AI (Handoff Log)**.

## 3. Quy tắc tiến hóa JSON Action Schema

- Hiện tại là `schema v1` (`ActionEnvelope.v = 1`).
- Khi thêm thuộc tính mới vào `AgentAction`, **luôn đặt giá trị mặc định** để không làm hỏng prompt hoặc cache cũ.
- Khi thêm loại action mới, cập nhật đồng bộ `ActionEnvelope.kt`, `SystemPrompts.kt`, `engine/executor/` và `ActionEnvelopeTest.kt`.
