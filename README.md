# MAI — Mobile AI Automation & Voice Assistant

[![Build Android APK](https://github.com/BaoNam324/MAI/actions/workflows/build-apk.yml/badge.svg)](https://github.com/BaoNam324/MAI/actions/workflows/build-apk.yml)
[![License](https://img.shields.io/badge/License-Apache_2.0-blue.svg)](LICENSE)
[![Android](https://img.shields.io/badge/Android-8.0%2B_(API_26--35)-3DDC84.svg)](app/build.gradle.kts)

**MAI** là trợ lý AI tự động hóa toàn diện mã nguồn mở 100% miễn phí chạy trực tiếp trên Android.

- **Zero-Dependency:** Cài đúng 1 file `.apk` là dùng ngay — **không Root, không Shizuku, không PC/ADB không dây**.
- **Đa nhà cung cấp AI (Pluggable Provider):** Hỗ trợ song song **API chính thức/miễn phí** (Gemini, OpenAI, Claude, DeepSeek, Groq, OpenRouter, Grok, Local/Self-hosted) và **Web Account Session Bridge** (tận dụng tài khoản Gemini/ChatGPT/Claude/Grok Web qua WebView + DOM Injection).
- **Lõi điều khiển thuần Android siêu mượt (Zero-ADB Native Engine):** Nén cây UI gắn mã số `[1..N]` (<50ms), thực thi trực tiếp `AccessibilityNodeInfo`, hệ thống `Intent`/Deep Link tức thì (~100ms), Event-Driven Wait, Early Stream Abort và Safety Guardrails (Emergency Stop + xác nhận hành động nhạy cảm). **Vision Fallback** qua `MediaProjection`: khi màn hình là Canvas/Game (cây UI rỗng), MAI xin quyền chụp 1 lần rồi "nhìn" ảnh màn hình (JPEG ≤1080px) cùng cả 3 API Provider để vẫn điều khiển được.
- **Tương thích sâu ROM nội địa Trung & Quốc tế:** Tự nhận diện hãng máy (`OriginOS/iQOO/vivo`, `HyperOS/MIUI/Xiaomi`, `ColorOS/OPPO/Realme/OnePlus`, `OneUI/Samsung`, `Pixel/AOSP`) và hướng dẫn cấp quyền trực quan.
- **Trợ lý giọng nói & Giao diện 60–120fps:** Quả cầu sóng âm AGSL (Android 13+) với fallback Canvas, viền phát sáng khi AI điều khiển, hội thoại tiếng Việt liên tục + Barge-in, đọc câu trả lời bằng TTS trên máy; gọi MAI bằng `ASSIST`, giữ nút Giảm âm lượng, Quick Settings Tile hoặc Activity trong suốt để ghim Smart Sidebar. Wake Word offline nằm ở Giai đoạn 4.

## Tải APK trực tiếp (Không cần Android Studio)

Mỗi lần có commit mới lên nhánh `main`, GitHub Actions tự động biên dịch file APK:
1. Mở tab **Actions** → chọn workflow **Build Android APK** mới nhất có dấu tích xanh.
2. Kéo xuống mục **Artifacts** và tải `MAI-debug-apk`.
3. Giải nén và cài trực tiếp trên điện thoại Android 8.0+.

*(Lưu ý: Nếu workflow chưa có trong `.github/workflows/build-apk.yml`, sao chép file mẫu từ [`docs/ci/build-apk.yml`](docs/ci/build-apk.yml) vào `.github/workflows/build-apk.yml`.)*

## Tài liệu cho lập trình viên & Nhiều AI cùng phát triển

Dự án được thiết kế để nhiều AI Agent (Gemini, Codex, Claude, Copilot...) và lập trình viên có thể cùng phát triển, cải tiến thiết kế và tối ưu song song:

- **[PLAN.md](PLAN.md):** Lộ trình 4 giai đoạn chi tiết, bảng tiến độ, hợp đồng giao diện giữa các module và định hướng nâng cấp UI/UX.
- **[AGENTS.md](AGENTS.md):** Quy ước bắt buộc cho AI Agent (bất biến kiến trúc, quy tắc branch/PR, tiêu chuẩn 60–120fps, bảo mật & an toàn, cách cập nhật tiến độ).

## Giấy phép

Phát hành theo giấy phép [Apache License 2.0](LICENSE).
