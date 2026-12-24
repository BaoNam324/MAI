# MAI — Technical Field Notes & Creative Freedom Charter

> **Hiến chương tự do sáng tạo cho mọi AI Agent:**
> Tài liệu này là **bản đồ địa hình** giúp các AI nắm nhanh các bẫy thực tế của Android/ROM/Accessibility/WebView để không mất thời gian dò lại từ đầu — **KHÔNG phải khung sắt giới hạn tư duy**.
> Miễn là bạn tôn trọng 5 bất biến cốt lõi trong `AGENTS.md` (*Zero-Dependency*, *API 26–35*, *RAM 4GB / 60–120fps*, *Safety Guardrails*, *UX phẳng không phân nhánh rối*), bạn có **toàn quyền sáng tạo**: cải tiến kiến trúc, phát minh cơ chế nén UI mới, nâng cấp hiệu ứng/shader, tối ưu luồng tương tác hoặc nghĩ ra bất kỳ tính năng đặc biệt nào làm MAI xuất sắc hơn. Khi bạn tìm ra giải pháp tốt hơn ghi chú ở đây, hãy cập nhật thẳng vào file này cho các AI sau.

---

## 1. Ghi chú thực chiến về ROM nội địa Trung & Android 13–15

1. **Android 13+ "Restricted Settings" khi cài file `.apk` ngoài (Sideload):**
   - Khi người dùng cài `.apk` trực tiếp từ GitHub Actions (không qua Play Store), Android 13+ sẽ khóa công tắc bật *Accessibility* và *Notification Listener* với thông báo *"Restricted setting"*.
   - **Hướng dẫn cần có trong Onboarding:** Nhắc người dùng vào *Thông tin ứng dụng (App Info) → biểu tượng 3 chấm góc trên phải → Cho phép cài đặt bị hạn chế (Allow restricted settings)*, sau đó quay lại bật Trợ năng.
2. **OriginOS (iQOO / vivo):**
   - Rất mạnh tay đóng dịch vụ chạy nền nếu không bật **Tự khởi chạy (Autostart)** và **Tiêu thụ pin nền cao (High background power consumption)** trong iManager.
   - Ẩn mục chọn trợ lý mặc định (`ASSIST`) trên nhiều bản ROM nội địa → ưu tiên hỗ trợ gọi qua **Smart Sidebar** (Activity trong suốt), **nhấn giữ nút Giảm âm lượng** và **Quick Settings Tile**.
3. **HyperOS / MIUI (Xiaomi / Redmi / POCO):**
   - Ngoài *Autostart* và *Không hạn chế pin*, cần thêm quyền **"Hiển thị cửa sổ pop-up khi chạy nền" (Display pop-up windows while running in the background)** để MAI có thể bật Activity/Intent từ trạng thái nền.
4. **ColorOS / Realme UI / OxygenOS (OPPO / Realme / OnePlus):**
   - Nên nhắc người dùng khóa thẻ MAI trong trình đa nhiệm (Recents Lock) để hệ thống không dọn tiến trình khi dọn RAM.

---

## 2. Ghi chú kỹ thuật cho Lõi Zero-ADB (`engine/`)

1. **Lọc bỏ cửa sổ của chính MAI khi nén cây UI:**
   - Khi MAI hiển thị nút Emergency Stop, thanh trạng thái nổi hoặc quả cầu sóng âm (`TYPE_ACCESSIBILITY_OVERLAY` / `SYSTEM_ALERT_WINDOW`), `AccessibilityService.windows` sẽ chứa cả cửa sổ của chính MAI.
   - `UiTreeCompressor` **bắt buộc bỏ qua** mọi window có `root.packageName == context.packageName` (trừ khi người dùng đang cố tình tương tác trong chính app MAI) để tránh AI tự bấm vào overlay của mình.
2. **Chiến lược `ACTION_SET_TEXT` & tiếng Việt có dấu:**
   - `ACTION_SET_TEXT` với `ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE` hỗ trợ hoàn hảo Unicode/tiếng Việt có dấu và chạy <5ms.
   - **Bẫy thực tế:** Một số ô nhập liệu custom (WebView, Flutter, React Native, game) từ chối `ACTION_SET_TEXT`. Khi `performAction(ACTION_SET_TEXT)` trả `false`, fallback sạch là: focus node → lưu tạm nội dung clipboard cũ → đặt text vào `ClipboardManager` → gửi `ACTION_PASTE` → khôi phục clipboard cũ.
3. **Tọa độ chuẩn hóa `0..1000` & `dispatchGesture()`:**
   - Luôn chuyển đổi tọa độ `0..1000` sang pixel thực bằng `WindowMetrics` (API 30+) hoặc `DisplayMetrics` (API 26–29) tính đủ kích thước màn hình thật (bao gồm status bar / navigation bar / camera cutout).
   - `GestureDescription.StrokeDescription` phải có `duration >= 1L` (tối ưu `20–30ms` cho tap, `160–220ms` cho swipe) và tránh tọa độ âm hoặc vượt biên màn hình (sẽ ném `IllegalArgumentException`).
4. **Chống stale Node ID (`snapshot_gen`):**
   - Mỗi lần `UiTreeCompressor` chụp cây UI mới, tăng `generation++` và lưu `Map<Int, NodeRef>` (gồm `AccessibilityNodeInfo` hoặc đường dẫn/bounds dự phòng + tọa độ tâm chuẩn hóa).
   - Nếu `ActionEnvelope.gen` lệch quá nhiều hoặc `node.refresh()` trả `false`, tự động fallback sang tọa độ tâm hoặc yêu cầu re-snapshot thay vì bấm nhầm nút.
5. **Event-Driven Wait thông minh:**
   - Không dùng `delay(2000)` cứng giữa các bước. Lắng nghe `TYPE_WINDOW_STATE_CHANGED` (đổi màn hình/app) và `TYPE_WINDOW_CONTENT_CHANGED` (cập nhật nội dung), kết hợp debounce `~250ms` và trần `timeout_ms` để chạy mượt mà không bị treo.
6. **Vision Fallback MediaProjection (`engine/vision/`) — thứ tự bắt buộc trên Android 14:**
   - Luồng chuẩn: user bấm → `VisionCaptureActivity.createScreenCaptureIntent()` → user đồng ý → **start FGS type `mediaProjection` TRƯỚC** → mới gọi `getMediaProjection(resultCode, data)`. Đảo ngược thứ tự trên API 34+ sẽ bị `SecurityException`.
   - **1 consent = 1 lượt chạy:** Android 14 không cho tái dùng token projection cũ, nên `ScreenCaptureSession` xin quyền 1 lần, giữ projection sống cho cả lượt `runGoal`, refresh ảnh mỗi turn (màn hình Game/Canvas thay đổi liên tục), và **luôn** `stop()` trong `finally` (kể cả Emergency Stop) — `stop()` sẽ tắt luôn FGS qua `stopService`.
   - **Chụp per-capture:** tạo `ImageReader` + `VirtualDisplay` theo kích thước đã thu nhỏ sẵn (`VisionScalePolicy.targetSize`, cạnh dài ≤1080px) rồi release ngay sau khi lấy frame — VirtualDisplay mirror chạy liên tục rất tốn GPU trên máy RAM 4GB, không giữ nó qua turn.
   - Frame đầu có thể mất 100–300ms: dùng `OnImageAvailableListener` + `CountDownLatch` timeout 3s, `acquireLatestImage()`, `image.toBitmap()` (androidx core-ktx), nén JPEG 80% trên `Dispatchers.Default`, `bitmap.recycle()` ngay.
   - **Quyền & quyền riêng tư:** chỉ khai báo `FOREGROUND_SERVICE_MEDIA_PROJECTION`, không cần runtime permission riêng. Ảnh chỉ tồn tại trong RAM lượt chạy, chỉ gửi tới Provider đang cấu hình; khi dùng Web Bridge (không hỗ trợ Vision) thì `need_vision` sẽ hạ cấp thành thông báo yêu cầu đổi Provider thay vì treo vòng lặp.
   - **Bẫy:** đừng gọi `stopService(FGS)` trong `onProjectionReady` — `ScreenCaptureSession.stopProjection()` chỉ tắt FGS khi thật sự có projection cũ, nếu không sẽ giết chính service vừa start.

7. **Local Action Cache (`data/`) — nhớ lệnh để chạy <0.5s không cần AI:**
   - Khóa cache là câu lệnh đã chuẩn hóa (`commandKey`: viết thường, gộp khoảng trắng, bỏ dấu câu và cụm thức tỉnh *"mai ơi"/"ok mai"/"trợ lý mai"…* có kiểm tra ranh giới từ, **giữ nguyên dấu tiếng Việt**). Câu chỉ toàn từ nhiễu ("mai", "um", "ok") trả khóa rỗng → không bao giờ đụng tới cache.
   - Chữ ký màn hình (`screenSignature`) là băm **FNV-1a 32-bit** của `packageName|activityName|id:role:label;…` — **cố tình không đưa tọa độ x/y và `generation` vào chữ ký** để bàn phím bung ra hay layout xê dịch vài pixel không làm cache mất tác dụng. Đổi lại, mọi bước khi chạy lại vẫn đi qua `SafetyGuardrail` như thường.
   - `packageName == "unknown"` (không đọc được cửa sổ nào) hoặc cây UI rỗng (Canvas/Game/WebView custom) → **không đọc và không ghi cache**, nếu không một chữ ký rỗng sẽ khớp với mọi màn hình.
   - Kế hoạch **đụng node** (`click_node` / `set_text` / `scroll_node`, kể cả khi nằm trong `fallback`) chỉ chạy lại được khi chữ ký trùng khít; kế hoạch thuần **intent / system_control / global_action** chạy lại được ở bất kỳ màn hình nào đọc được package thật (ví dụ "mở YouTube").
   - Fail-closed về an toàn: **không lưu và không chạy lại** kế hoạch `risk == high`, hành động `confirm == true`, `webhook`, kế hoạch rỗng; dòng cũ trong DB vi phạm các luật này bị xóa ngay khi chạm tới.
   - Kế hoạch chạy lỗi → xóa khỏi cache rồi **để AI làm lại trong cùng turn** (không `continue` để khỏi đốt mất 1 turn trong giới hạn `maxTurns`).
   - Gói tin vào `runCatching` quanh mọi thao tác cache: DB hỏng không bao giờ được làm hỏng lượt chạy.
   - Giới hạn tài nguyên: TTL 30 ngày + tối đa 200 dòng (`trimOldest` dùng `DELETE … NOT IN (SELECT … LIMIT n)` của SQLite, chạy được từ API 26). Toàn bộ I/O nằm trong coroutine của `AgentLoopCoordinator` (`Dispatchers.Default`), **không** chạm Main Thread.
   - **R8/ProGuard:** `app/proguard-rules.pro` phải giữ `@androidx.room.Entity`, `@androidx.room.Dao`, lớp con `RoomDatabase` và các model `ai.schema.**`, nếu không bản release minify sẽ mất serializer hoặc crash khi mở DB.

8. **Bẫy biên dịch thực tế (repo từng KHÔNG build được cho tới 24/12/2026 — đừng lặp lại):**
   - **Version catalog accessor dùng dấu CHẤM, không dùng gạch ngang.** Alias `androidx-lifecycle-runtime-ktx` trong `gradle/libs.versions.toml` được Gradle phơi ra thành `libs.androidx.lifecycle.runtime.ktx`. Viết `libs.androidx.lifecycle.runtime-ktx` sẽ bị Kotlin hiểu là **phép trừ** `runtime - ktx` và báo lỗi khó hiểu: *"None of the following candidates is applicable because of receiver type mismatch"* kèm gợi ý `BigInteger.minus`.
   - **`Room 2.6.1` KHÔNG có `fallbackToDestructiveMigration(dropAllTables = true)`** — tham số đó chỉ có từ Room 2.7.0. Dùng `fallbackToDestructiveMigration()` trơn.
   - **`androidx.core.graphics.toBitmap()` KHÔNG tồn tại cho `android.media.Image`.** Phải tự chuyển `RGBA_8888` → `ARGB_8888`. Và **đừng dùng `copyPixelsFromBuffer()` trực tiếp**: buffer là thứ tự byte R,G,B,A còn Bitmap `ARGB_8888` trên máy little-endian mong đợi B,G,R,A — copy thẳng sẽ **đảo kênh đỏ và lam** (ảnh ra xanh đỏ lẫn lộn). Phải ghép int `(a shl 24) or (r shl 16) or (g shl 8) or b` rồi `setPixels()`.
   - **`MediaProjection.createVirtualDisplay` có `flags` đứng TRƯỚC `surface`:** `(name, width, height, densityDpi, flags, surface, callback, handler)`. Đảo hai tham số này sẽ không biên dịch được (báo *Argument type mismatch* `Int` ↔ `Surface?`).
   - **`RuntimeShader` (API 33+) KHÔNG có `setUniform()`** — API đúng là `setFloatUniform(name, value)` / `setFloatUniform(name, v1, v2)` / `setIntUniform` / `setColorUniform`. AGSL khai báo `uniform vec2 uSize;` thì khớp với overload 2 tham số float.
   - **Hằng số của `android.speech.RecognizerIntent` có đuôi `_MILLIS`, không phải `_MS`:** `EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS`, `EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS`.
   - **`androidx.activity` 1.9.3 đổi chữ ký `onRequestPermissionsResult`** thành `(Int, Array<String>, IntArray, Int)` — thêm tham số `deviceId` và `Array<String>` (invariant) thay vì `Array<out String>`. Override kiểu cũ sẽ báo *"overrides nothing"*. **Cách sạch: dùng Activity Result API** (`registerForActivityResult(ActivityResultContracts.RequestPermission())`) như `MainActivity` đang làm.
   - **Extension function phải import tường minh.** `isSafeToCacheNow()` / `touchesUiNodes()` nằm khác package thì `import com.mai.agent.ai.schema.touchesUiNodes`, nếu không sẽ *"Unresolved reference"*.
   - **Đừng tin unit test chưa từng chạy.** `VisionScalePolicyTest` có 2 assertion sai ngay từ lúc viết (`targetSize(1080,1920)` bị đòi giữ nguyên dù cạnh dài 1920 > 1080) và nằm im cho tới lần build đầu tiên. **Bật CI sớm** — `docs/ci/build-apk.yml` cần được copy sang `.github/workflows/build-apk.yml` thì GitHub Actions mới chạy.
   - **Mẹo đọc log CI khi môi trường bị chặn `blob.core.windows.net`:** cho bước build chạy với `continue-on-error: true` rồi dùng workflow command `::error::<dòng lỗi>` để đẩy lỗi compile/test thành *check-run annotation*, đọc lại được qua `gh api repos/<owner>/<repo>/check-runs/<job_id>/annotations`.

---

## 3. Ghi chú cho Web Account Session Bridge (`ai/web/`)

1. **Bền vững phiên đăng nhập:** Bật `CookieManager.getInstance().setAcceptCookie(true)`, `setAcceptThirdPartyCookies(webView, true)`, `domStorageEnabled = true`, và gọi `CookieManager.getInstance().flush()` ngay sau khi người dùng đăng nhập xong.
2. **Tránh selector CSS dễ gãy:** Các trang Gemini Web / ChatGPT Web / Claude Web / Grok Web thường đổi tên class CSS ngẫu nhiên (obfuscated). Luôn ưu tiên selector ngữ nghĩa (`textarea`, `[contenteditable="true"]`, `button[aria-label]`, `role="textbox"`, `[data-testid]`) kết hợp chiến lược fallback đa tầng.
3. **Phát hiện AI trả lời xong:** Kết hợp `MutationObserver` theo dõi node phản hồi mới nhất với bộ đếm ổn định (ví dụ text không đổi trong `600–900ms` + nút "Stop generating" biến mất) và đưa từng chunk mới qua `StreamJsonParser` để kích hoạt **Early Stream Abort** ngay khi khối JSON khép kín.
4. **Tôn trọng người dùng & chống khóa tài khoản:** Luôn cho phép người dùng tự đăng nhập trong WebView hiển thị thật (xử lý CAPTCHA/2FA tự nhiên); không giả mạo hành vi spam tốc độ máy móc.

---

## 4. Ghi chú cho Giọng nói, Wake Word & Pin (`voice/`)

1. **STT tiếng Việt miễn phí:** `SpeechRecognizer` mặc định hoạt động tốt trên máy có Google Speech Services; trên máy ROM nội địa không có GMS, cần kiểm tra `SpeechRecognizer.isRecognitionAvailable(context)` và báo nhẹ/fallback sang nhập chữ hoặc engine offline (Vosk) thay vì crash.
2. **RMS cho quả cầu sóng âm — không mở AudioRecord song song:** `RecognitionListener.onRmsChanged(rms)` đã có sẵn từ API 13 và trả dB thô. Dùng `RmsNormalizer` (0..1) + `RmsSmoother` low-pass trước khi đưa vào shader. Nếu engine không gọi callback này (một số ROM), quả cầu vẫn thở bằng sóng sin trong `OrbView`; **không** mở `AudioRecord` song song vì sẽ tranh chấp mic với `SpeechRecognizer` và tốn pin trên máy RAM 4GB.
3. **Barge-in tức thì:** Khi người dùng chạm vào quả cầu sóng âm lúc MAI đang nói TTS, phải gọi `tts.stop()` / dừng `MediaPlayer` ngay trong <50ms, rung Haptic xác nhận nhẹ và mở mic liền mạch. Trong `VoiceSessionController.interruptSpeaking()`, hủy `speakJob` trước rồi mới `startListening()` để tránh TTS và mic cùng chạy.
4. **TTS đa nguồn:** `MaiTtsEngine` khởi tạo `TextToSpeech` bất đồng bộ, phải chờ `onInit` có timeout (4s) trước khi speak. Ưu tiên `Voice` có `locale.language == "vi"` và không yêu cầu mạng; nếu `LANG_MISSING_DATA`/`LANG_NOT_SUPPORTED` thì fallback `Locale.getDefault()`. `UtteranceProgressListener` resume suspend caller; `setSpeechRate` giới hạn 0.6..1.6. Edge Neural TTS cần WebSocket + token Microsoft (Sec-MS-GEC) hay đổi — chỉ thêm khi có test thật, luôn fallback về Android TTS.
5. **Foreground Service microphone:** API 29+ phải khai báo `foregroundServiceType="microphone"` + quyền `FOREGROUND_SERVICE_MICROPHONE`; API 34 chặn FGS từ nền nếu không đủ điều kiện. Luôn `runCatching` quanh `startForegroundService` và trong `onStartCommand`, không crash; chỉ chạy khi phiên nghe active và `stopService` ngay khi idle.
6. **Wake Word tiết kiệm pin (Chế độ kép):**
   - Đăng ký `BroadcastReceiver` nghe `ACTION_SCREEN_ON`, `ACTION_SCREEN_OFF`, `ACTION_POWER_CONNECTED`, `ACTION_POWER_DISCONNECTED`.
   - Khi màn hình tắt và **không cắm sạc**, đặt timer 60 giây rồi tạm dừng thu âm hoàn toàn; bật lại ngay khi mở sáng màn hình hoặc cắm sạc.

---

## 5. Ghi chú cho Giao diện, Settings & Tối ưu RAM 4GB (`ui/`, `overlay/`)

1. **Cài đặt đầy đủ nhưng phẳng (Flat Settings Hub):**
   - Mọi tùy chỉnh của một AI Agent (Provider API/Web Bridge, Model, giọng nói/TTS, Wake Word, lối tắt kích hoạt, Safety Guardrails, trạng thái quyền OEM, quản lý Playbook/Cache) đều nên truy cập được từ **nút Cài đặt** ngay màn hình chính.
   - Gom nhóm theo thẻ rõ ràng trên 1 trang cuộn mượt (hoặc bottom sheet gọn), tối đa 2 tầng — tuyệt đối tránh cây menu sâu nhiều nhánh.
2. **Hiệu năng 60–120fps trên máy RAM 4GB:**
   - Không chạy `Modifier.blur()` toàn màn hình liên tục trên API 26–32.
   - Mọi ảnh chụp Vision Fallback (`MediaProjection`) nên thu nhỏ cạnh dài về `<= 1080px` và nén JPEG/WebP chất lượng `70–80%` trên `Dispatchers.Default`, giải phóng `Bitmap` ngay sau khi gửi.
3. **Overlay của AccessibilityService:** Dùng `TYPE_ACCESSIBILITY_OVERLAY` với **context của chính AccessibilityService** (`AgentAccessibilityService`), không dùng application context và không cần `SYSTEM_ALERT_WINDOW`. Tạo cửa sổ trong `onServiceConnected`, gỡ trong `onDestroy`; luôn `runCatching` quanh `addView`/`updateViewLayout` vì một số ROM từ chối overlay khi dịch vụ vừa khởi động. Quả cầu là cửa sổ nhỏ 112dp (không full-screen) nên chạm ngoài quả cầu tự đi xuyên xuống app bên dưới.
4. **Thanh nhập lệnh nổi:** Muốn bàn phím hiện được thì cửa sổ **không** được set `FLAG_NOT_FOCUSABLE`; dùng `FLAG_NOT_TOUCH_MODAL` để chạm ngoài thanh vẫn đi xuống dưới, `softInputMode = SOFT_INPUT_ADJUST_RESIZE | SOFT_INPUT_STATE_VISIBLE`. Trước khi mở thanh, gọi `voice.stopSession()` để không nghe và gõ cùng lúc.
5. **AGSL & Canvas:** `OrbRendererPolicy.select(sdk, isLowRam)` chọn `RuntimeShader` chỉ khi API 33+ và **không** phải máy low-RAM; còn lại dùng `CanvasOrbRenderer` (radial gradient + vòng sóng, không blur). `OrbView` chỉ `postOnAnimation` khi đang nghe/nghĩ/nói; khi idle và năng lượng ~0 thì dừng vòng lặp để tiết kiệm pin.
6. **Kéo quả cầu:** Lưu `downRawX/Y` + vị trí `LayoutParams` lúc chạm; khi `ACTION_MOVE` vượt `touchSlop` mới tính là kéo và `updateViewLayout`. Clamp theo `displayMetrics` để không kéo ra ngoài màn hình; nhấn giữ ~500ms mở thanh lệnh, chạm nhanh toggle nghe.

---

## 6. Không gian mở cho sáng tạo của AI

Các hướng gợi mở (chỉ là ví dụ, AI hoàn toàn có thể nghĩ ra hướng khác táo bạo hơn):
- **Tự tiến hóa kiểu Harness² (`INN-01`):** Học từ lỗi thực tế để sinh *Micro-Playbook* tối ưu theo từng app/ROM.
- **Tương tác ngữ cảnh tức thì:** Nhận diện nhanh nội dung đang mở trên màn hình để gợi ý 1–2 chip hành động hữu ích nhất mà không làm rối giao diện.
- **Học thói quen 1 chạm:** Biến 1 chuỗi thao tác người dùng hay làm thành lệnh giọng nói ngắn chạy cục bộ <0.5s.
- **Ngôn ngữ ánh sáng & Haptic tinh tế:** Biểu đạt trạng thái *Đang nghe → Đang suy nghĩ → Đang điều khiển → Chờ xác nhận an toàn* bằng chuyển động và độ rung tinh tế giúp người dùng luôn cảm thấy an tâm và kiểm soát hoàn toàn thiết bị.
